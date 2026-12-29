package com.lagradost.cloudstream4.data

import com.googlecode.d2j.Method
import com.googlecode.d2j.dex.ClassVisitorFactory
import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.dex.DexExceptionHandler
import com.googlecode.d2j.dex.ExDex2Asm
import com.googlecode.d2j.node.DexFileNode
import com.googlecode.d2j.node.DexMethodNode
import com.googlecode.d2j.reader.DexFileReader
import com.googlecode.d2j.reader.MultiDexFileReader
import com.googlecode.dex2jar.ir.IrMethod
import com.googlecode.dex2jar.ir.expr.Local
import com.googlecode.dex2jar.ir.expr.RefExpr
import com.googlecode.dex2jar.ir.expr.Value
import com.googlecode.dex2jar.ir.stmt.AssignStmt
import com.googlecode.dex2jar.ir.stmt.Stmt
import com.lagradost.cloudstream4.DesktopPaths
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Translates Android `.cs3` archives containing Dalvik bytecode (`classes.dex`, `classes2.dex`, ...)
 * into cached JVM `.jar` files using dex2jar.
 *
 * Uses [Dex2jar.doTranslate] to a temporary directory and packs the resulting `.class` files with
 * [ZipOutputStream], completely avoiding any dependency on the `jdk.zipfs` filesystem provider.
 * A lenient [DexExceptionHandler] logs per-method translation failures without aborting the plugin.
 *
 * If dex2jar's liveness-based register allocator (`SimpleLiveAnalyze`) runs out of heap space on
 * very large or heavily obfuscated Kotlin methods, a per-dex streaming fallback with linear O(N)
 * register assignment rescues the plugin.
 */
object DexPluginTranslator {

    private const val CACHE_VERSION = "v8"
    private const val LIVENESS_COMPLEXITY_LIMIT = 25_000L
    private const val LARGE_DEX_THRESHOLD_BYTES = 2_000_000L

    private val cacheDir: File by lazy {
        File(DesktopPaths.cacheDir, "jvm-plugins").apply { mkdirs() }
    }

    /**
     * Returns a JVM-loadable JAR for [pluginFile]:
     * - If it already contains `.class` entries, returns [pluginFile] directly.
     * - If it contains `.dex` entries, translates them into a cached JAR under [targetCacheDir].
     */
    fun toJvmJar(pluginFile: File, targetCacheDir: File = cacheDir): Result<File> = runCatching {
        require(pluginFile.exists() && pluginFile.isFile) { "Plugin file does not exist: ${pluginFile.name}" }
        val info = PluginArchiveInspector.inspect(pluginFile)
        if (info.compatibility == PluginCompatibility.JvmCompatible) return@runCatching pluginFile
        require(info.compatibility == PluginCompatibility.AndroidDexOnly) {
            info.errorMessage ?: "Plugin archive contains no loadable .dex or .class bytecode"
        }

        targetCacheDir.mkdirs()
        val cachedJar = File(targetCacheDir, "${pluginFile.nameWithoutExtension}-$CACHE_VERSION-${sha256Short(pluginFile)}.jar")
        if (cachedJar.exists() && cachedJar.length() > 0L) return@runCatching cachedJar

        val workDir = Files.createTempDirectory("cs3-d2j-").toFile()
        val tempJar = File.createTempFile(pluginFile.nameWithoutExtension, ".jar.tmp", targetCacheDir)
        try {
            val (classFiles, methodErrors) = translateDexWithFallback(pluginFile, workDir)
            require(classFiles.isNotEmpty()) {
                "dex2jar produced no .class files for ${pluginFile.name} (method errors: $methodErrors)"
            }
            packTranslatedJar(tempJar, workDir, classFiles, pluginFile)
            moveAtomic(tempJar, cachedJar)
            cachedJar
        } finally {
            runCatching { workDir.deleteRecursively() }
            if (tempJar.exists()) tempJar.delete()
        }
    }

    private data class TranslatePass(
        val label: String,
        val computeFrames: Boolean,
        val reUseReg: Boolean,
        val topoLogicalSort: Boolean,
    )

    private val translatePasses = listOf(
        TranslatePass(label = "frames+topo", computeFrames = true, reUseReg = false, topoLogicalSort = true),
        TranslatePass(label = "no-frames+topo", computeFrames = false, reUseReg = false, topoLogicalSort = true),
        TranslatePass(label = "no-frames+reuse-reg", computeFrames = false, reUseReg = true, topoLogicalSort = false),
    )

    private fun uncompressedDexBytes(pluginFile: File): Long = runCatching {
        ZipFile(pluginFile).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".dex", ignoreCase = true) }
                .sumOf { it.size.coerceAtLeast(0L) }
        }
    }.getOrDefault(0L)

    private fun translateDexWithFallback(pluginFile: File, workDir: File): Pair<List<File>, Int> {
        var lastError: Throwable? = null
        var lastMethodErrors = 0
        var hitOom = false

        val totalDexBytes = uncompressedDexBytes(pluginFile)
        val skipStandardPasses = totalDexBytes > LARGE_DEX_THRESHOLD_BYTES
        if (skipStandardPasses) {
            System.err.println("[DexPluginTranslator] Large DEX (${totalDexBytes / 1024}KB) in ${pluginFile.name}; using streaming linear-reg pass")
        }

        if (!skipStandardPasses) {
            for ((index, pass) in translatePasses.withIndex()) {
                val passDir = File(workDir, "pass-$index").apply { mkdirs() }
                try {
                    val methodErrors = translateDex(pluginFile, passDir, pass)
                    lastMethodErrors = methodErrors
                    val relocated = collectAndRelocateClasses(passDir, workDir)
                    if (relocated.isNotEmpty()) {
                        if (index > 0) {
                            System.err.println("[DexPluginTranslator] Rescued ${pluginFile.name} using fallback pass '${pass.label}'")
                        }
                        return relocated to methodErrors
                    }
                } catch (oom: OutOfMemoryError) {
                    lastError = oom
                    hitOom = true
                    System.err.println("[DexPluginTranslator] Pass '${pass.label}' hit OOM for ${pluginFile.name}; switching to streaming linear-reg pass")
                    break
                } catch (vm: VirtualMachineError) {
                    throw vm
                } catch (t: Throwable) {
                    lastError = t
                    System.err.println("[DexPluginTranslator] Pass '${pass.label}' failed for ${pluginFile.name}: ${t.message ?: t::class.simpleName}")
                } finally {
                    runCatching { passDir.deleteRecursively() }
                }
            }
        }

        if (hitOom) {
            System.gc()
        }

        val linearDir = File(workDir, "pass-linear").apply { mkdirs() }
        try {
            val methodErrors = translateDexPerEntryLinearReg(pluginFile, linearDir)
            val relocated = collectAndRelocateClasses(linearDir, workDir)
            if (relocated.isNotEmpty()) {
                val reason = if (hitOom) "after OOM" else "after standard passes failed"
                System.err.println("[DexPluginTranslator] Rescued ${pluginFile.name} with streaming linear-reg pass ($reason)")
                return relocated to methodErrors
            }
            lastMethodErrors = methodErrors
        } catch (vm: VirtualMachineError) {
            throw vm
        } catch (t: Throwable) {
            lastError = t
        } finally {
            runCatching { linearDir.deleteRecursively() }
        }

        if (lastError != null) throw lastError
        return emptyList<File>() to lastMethodErrors
    }

    private fun collectAndRelocateClasses(passDir: File, workDir: File): List<File> {
        val classFiles = passDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".class", ignoreCase = true) }
            .toList()
        return classFiles.map { cf ->
            val rel = passDir.toPath().relativize(cf.toPath())
            val dest = workDir.toPath().resolve(rel).toFile()
            dest.parentFile?.mkdirs()
            moveAtomic(cf, dest)
            dest
        }
    }

    private fun translateDex(pluginFile: File, outputDir: File, pass: TranslatePass): Int {
        var methodErrors = 0
        val reader = MultiDexFileReader.open(pluginFile.readBytes())
        val lenientHandler = createLenientHandler(pluginFile.name) { methodErrors++ }
        val translator = Dex2jar.from(reader)
            .withExceptionHandler(lenientHandler)
            .reUseReg(pass.reUseReg)
            .skipDebug(true)
            .optimizeSynchronized(false)
            .printIR(false)
            .noCode(false)
            .skipExceptions(false)
            .dontSanitizeNames(true)
            .computeFrames(pass.computeFrames)
        if (pass.topoLogicalSort) {
            translator.topoLogicalSort()
        }
        translator.doTranslate(outputDir.toPath())
        return methodErrors
    }

    private fun translateDexPerEntryLinearReg(pluginFile: File, outputDir: File): Int {
        var methodErrors = 0
        val handler = createLenientHandler(pluginFile.name) { methodErrors++ }

        ZipFile(pluginFile).use { zip ->
            val dexEntries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".dex", ignoreCase = true) }
                .sortedBy { it.name }
                .toList()

            for (entry in dexEntries) {
                val dexBytes = zip.getInputStream(entry).use { it.readBytes() }
                val fileNode = DexFileNode()
                DexFileReader(dexBytes).accept(fileNode, DexFileReader.SKIP_DEBUG)

                val asm = createLinearRegAsm(handler)
                val failedClasses = mutableListOf<com.googlecode.d2j.node.DexClassNode>()

                val clzInfos = fileNode.clzs.orEmpty()
                for (clzNode in clzInfos) {
                    val cvf = ClassVisitorFactory { className ->
                        val cw = ClassWriter(ClassWriter.COMPUTE_MAXS)
                        object : ClassVisitor(Opcodes.ASM9, cw) {
                            override fun visitEnd() {
                                super.visitEnd()
                                try {
                                    val target = File(outputDir, "$className.class")
                                    target.parentFile?.mkdirs()
                                    target.writeBytes(cw.toByteArray())
                                } catch (e: Exception) {
                                    System.err.println("[DexPluginTranslator] Class write warning for $className in ${pluginFile.name}: ${e.message ?: e::class.simpleName}")
                                    failedClasses += clzNode
                                }
                            }
                        }
                    }
                    try {
                        asm.convertClass(clzNode, cvf, fileNode)
                    } catch (vm: VirtualMachineError) {
                        throw vm
                    } catch (e: Exception) {
                        methodErrors++
                        System.err.println("[DexPluginTranslator] Class fallback skipped ${clzNode.className} in ${pluginFile.name}: ${e.message ?: e::class.simpleName}")
                    }
                }

                // Retry any class that failed ClassWriter.toByteArray() by stubbing oversized methods.
                if (failedClasses.isNotEmpty()) {
                    val stubAsm = createOversizedStubbingAsm(handler)
                    for (clzNode in failedClasses) {
                        runCatching {
                            val cvf = ClassVisitorFactory { className ->
                                val cw = ClassWriter(ClassWriter.COMPUTE_MAXS)
                                object : ClassVisitor(Opcodes.ASM9, cw) {
                                    override fun visitEnd() {
                                        super.visitEnd()
                                        val target = File(outputDir, "$className.class")
                                        target.parentFile?.mkdirs()
                                        target.writeBytes(cw.toByteArray())
                                    }
                                }
                            }
                            stubAsm.convertClass(clzNode, cvf, fileNode)
                        }.onFailure {
                            methodErrors++
                            System.err.println("[DexPluginTranslator] Retry failed for ${clzNode.className} in ${pluginFile.name}: ${it.message ?: it::class.simpleName}")
                        }
                    }
                }
            }
        }
        return methodErrors
    }

    private fun createLinearRegAsm(handler: DexExceptionHandler): ExDex2Asm = object : ExDex2Asm(handler) {
        override fun optimize(irMethod: IrMethod) {
            runStandardIrTransforms(irMethod)
            val complexity = irMethod.locals.size.toLong() * irMethod.stmts.size.toLong()
            if (complexity <= LIVENESS_COMPLEXITY_LIMIT) {
                try {
                    T_IR_2_J_REG_ASSIGN.transform(irMethod)
                } catch (_: OutOfMemoryError) {
                    assignRegistersLinearly(irMethod)
                }
            } else {
                assignRegistersLinearly(irMethod)
            }
            T_TRIM_EX.transform(irMethod)
        }

        override fun convertCode(
            methodNode: DexMethodNode,
            mv: MethodVisitor,
            clzCtx: ClzCtx,
        ) {
            try {
                super.convertCode(methodNode, mv, clzCtx)
            } catch (oom: OutOfMemoryError) {
                System.gc()
                emitStubMethod(mv, methodNode.method, IllegalStateException("Method exceeded JVM heap during translation"))
            }
        }
    }

    private fun createOversizedStubbingAsm(handler: DexExceptionHandler): ExDex2Asm = object : ExDex2Asm(handler) {
        override fun optimize(irMethod: IrMethod) {
            runStandardIrTransforms(irMethod)
            val complexity = irMethod.locals.size.toLong() * irMethod.stmts.size.toLong()
            if (complexity <= LIVENESS_COMPLEXITY_LIMIT) {
                try {
                    T_IR_2_J_REG_ASSIGN.transform(irMethod)
                } catch (_: OutOfMemoryError) {
                    assignRegistersLinearly(irMethod)
                }
            } else {
                assignRegistersLinearly(irMethod)
            }
            T_TRIM_EX.transform(irMethod)
        }

        override fun convertCode(
            methodNode: DexMethodNode,
            mv: MethodVisitor,
            clzCtx: ClzCtx,
        ) {
            val insnCount = methodNode.codeNode?.stmts?.size ?: 0
            if (insnCount > 4_000) {
                emitStubMethod(mv, methodNode.method, IllegalStateException("Method too large for JVM bytecode ($insnCount ops)"))
                return
            }
            super.convertCode(methodNode, mv, clzCtx)
        }
    }

    private fun runStandardIrTransforms(irMethod: IrMethod) {
        Dex2AsmAccess.cleanLabel(irMethod)
        Dex2AsmAccess.deadCode(irMethod)
        Dex2AsmAccess.removeLocal(irMethod)
        Dex2AsmAccess.removeConst(irMethod)
        Dex2AsmAccess.zero(irMethod)
        if (Dex2AsmAccess.npeReportChanged(irMethod)) {
            Dex2AsmAccess.deadCode(irMethod)
            Dex2AsmAccess.removeLocal(irMethod)
            Dex2AsmAccess.removeConst(irMethod)
        }
        Dex2AsmAccess.newTransform(irMethod)
        Dex2AsmAccess.fillArray(irMethod)
        Dex2AsmAccess.agg(irMethod)
        Dex2AsmAccess.multiArray(irMethod)
        Dex2AsmAccess.voidInvoke(irMethod)
        Dex2AsmAccess.deadCode(irMethod)
        Dex2AsmAccess.removeLocal(irMethod)
        Dex2AsmAccess.removeConst(irMethod)
        Dex2AsmAccess.type(irMethod)
        Dex2AsmAccess.unSsa(irMethod)
    }

    private object Dex2AsmAccess : ExDex2Asm(null) {
        fun cleanLabel(ir: IrMethod) = T_CLEAN_LABEL.transform(ir)
        fun deadCode(ir: IrMethod) = T_DEAD_CODE.transform(ir)
        fun removeLocal(ir: IrMethod) = T_REMOVE_LOCAL.transform(ir)
        fun removeConst(ir: IrMethod) = T_REMOVE_CONST.transform(ir)
        fun zero(ir: IrMethod) = T_ZERO.transform(ir)
        fun npeReportChanged(ir: IrMethod): Boolean = T_NPE.transformReportChanged(ir)
        fun newTransform(ir: IrMethod) = T_NEW.transform(ir)
        fun fillArray(ir: IrMethod) = T_FILL_ARRAY.transform(ir)
        fun agg(ir: IrMethod) = T_AGG.transform(ir)
        fun multiArray(ir: IrMethod) = T_MULTI_ARRAY.transform(ir)
        fun voidInvoke(ir: IrMethod) = T_VOID_INVOKE.transform(ir)
        fun type(ir: IrMethod) = T_TYPE.transform(ir)
        fun unSsa(ir: IrMethod) = T_UNSSA.transform(ir)
    }

    /**
     * O(N) linear register allocator used when dex2jar's liveness graph (`SimpleLiveAnalyze`)
     * would explode in heap memory. Preserves `this` (slot 0) and parameter slots in order,
     * respecting 2-slot width for `long` (`J`) and `double` (`D`).
     */
    private fun assignRegistersLinearly(irMethod: IrMethod) {
        if (irMethod.locals.isEmpty()) return
        val assigned = HashSet<Local>(irMethod.locals.size * 2)
        var thisLocal: Local? = null
        val paramLocals = java.util.TreeMap<Int, Local>()

        for (stmt in irMethod.stmts) {
            if (stmt.st == Stmt.ST.IDENTITY && stmt is AssignStmt) {
                val lhs = stmt.op1
                val rhs = stmt.op2
                if (lhs is Local && rhs is RefExpr) {
                    when (rhs.vt) {
                        Value.VT.THIS_REF -> thisLocal = lhs
                        Value.VT.PARAMETER_REF -> paramLocals[rhs.parameterIndex] = lhs
                        else -> Unit
                    }
                }
            }
        }

        var nextSlot = 0
        if (!irMethod.isStatic && thisLocal != null) {
            thisLocal.lsIndex = nextSlot++
            assigned.add(thisLocal)
        }
        for ((_, local) in paramLocals) {
            if (assigned.add(local)) {
                local.lsIndex = nextSlot
                nextSlot += slotWidth(local)
            }
        }
        for (local in irMethod.locals) {
            if (assigned.add(local)) {
                local.lsIndex = nextSlot
                nextSlot += slotWidth(local)
            }
        }
    }

    private fun slotWidth(local: Local): Int = when (local.valueType) {
        "J", "D" -> 2
        else -> 1
    }

    private fun createLenientHandler(pluginName: String, onMethodError: () -> Unit): DexExceptionHandler =
        object : DexExceptionHandler {
            override fun handleFileException(e: Exception) {
                System.err.println("[DexPluginTranslator] File warning in $pluginName: ${e.message}")
            }

            override fun handleMethodTranslateException(
                method: Method,
                methodNode: DexMethodNode,
                mv: MethodVisitor,
                e: Exception,
            ) {
                onMethodError()
                emitStubMethod(mv, method, e)
                System.err.println("[DexPluginTranslator] Method warning in $pluginName (${method.owner}.${method.name}): ${e.message}")
            }
        }

    private fun emitStubMethod(mv: MethodVisitor, method: Method, e: Exception) {
        runCatching {
            mv.visitCode()
            mv.visitTypeInsn(Opcodes.NEW, "java/lang/UnsupportedOperationException")
            mv.visitInsn(Opcodes.DUP)
            mv.visitLdcInsn("Untranslated method ${method.owner}.${method.name}: ${e.message ?: e::class.simpleName}")
            mv.visitMethodInsn(
                Opcodes.INVOKESPECIAL,
                "java/lang/UnsupportedOperationException",
                "<init>",
                "(Ljava/lang/String;)V",
                false,
            )
            mv.visitInsn(Opcodes.ATHROW)
            mv.visitMaxs(3, 16)
            mv.visitEnd()
        }
    }

    private fun packTranslatedJar(tempJar: File, workDir: File, classFiles: List<File>, pluginFile: File) {
        val seenEntries = HashSet<String>(classFiles.size + 32)
        ZipOutputStream(tempJar.outputStream().buffered()).use { zos ->
            val basePath = workDir.toPath()
            for (cf in classFiles) {
                val entryName = basePath.relativize(cf.toPath()).toString().replace(File.separatorChar, '/')
                if (!seenEntries.add(entryName)) continue
                zos.putNextEntry(ZipEntry(entryName))
                cf.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            copyResourceEntries(pluginFile, zos, seenEntries)
        }
    }

    private fun copyResourceEntries(pluginFile: File, zos: ZipOutputStream, seenEntries: MutableSet<String>) {
        ZipFile(pluginFile).use { orig ->
            val entries = orig.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || shouldSkipResourceEntry(entry.name)) continue
                if (!seenEntries.add(entry.name)) continue
                runCatching {
                    zos.putNextEntry(ZipEntry(entry.name))
                    orig.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    private fun shouldSkipResourceEntry(name: String): Boolean {
        if (name.endsWith(".dex", ignoreCase = true) || name.endsWith(".class", ignoreCase = true)) return true
        return name.startsWith("META-INF/", ignoreCase = true) &&
            (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA"))
    }

    private fun moveAtomic(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /**
     * Checks whether [pluginFile] has a `manifest.json` inside it.
     */
    fun readManifest(pluginFile: File): PluginManifestJson? = runCatching {
        ZipFile(pluginFile).use { zip ->
            val entry = zip.getEntry("manifest.json") ?: return@use null
            val text = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            DesktopStorage.decodeJson<PluginManifestJson>(text)
        }
    }.getOrNull()

    private fun sha256Short(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().take(8).joinToString("") { "%02x".format(it) }
    }
}
