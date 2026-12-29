@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.core.content

import android.content.Context
import java.util.concurrent.Executor

object ContextCompat {
    @JvmStatic fun getMainExecutor(context: Context): Executor = context.getMainExecutor()
    @JvmStatic fun getColor(context: Context, id: Int): Int = context.getColor(id)
    @JvmStatic fun checkSelfPermission(context: Context, permission: String): Int = 0
    @JvmStatic fun startActivity(context: Context, intent: android.content.Intent, options: android.os.Bundle?) {
        context.startActivity(intent)
    }
}
