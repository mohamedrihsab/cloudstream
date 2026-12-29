@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content.res

import android.util.DisplayMetrics
import java.io.ByteArrayInputStream
import java.io.InputStream

open class Resources {
    private val metrics = DisplayMetrics()

    open fun getString(id: Int): String = ""
    open fun getString(id: Int, vararg formatArgs: Any?): String = ""
    open fun getIdentifier(name: String?, defType: String?, defPackage: String?): Int = 0
    open fun getDisplayMetrics(): DisplayMetrics = metrics
    open fun getBoolean(id: Int): Boolean = false
    open fun getInteger(id: Int): Int = 0
    open fun getColor(id: Int): Int = 0
    open fun getDimension(id: Int): Float = 0f
    open fun getDimensionPixelSize(id: Int): Int = 0

    open class Theme

    companion object {
        private val systemResources = Resources()
        @JvmStatic fun getSystem(): Resources = systemResources
    }
}

open class AssetManager {
    open fun open(fileName: String): InputStream = ByteArrayInputStream(ByteArray(0))
    open fun list(path: String): Array<String> = emptyArray()
}
