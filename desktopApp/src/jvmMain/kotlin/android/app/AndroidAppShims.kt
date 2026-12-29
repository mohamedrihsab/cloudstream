@file:Suppress("unused", "UNUSED_PARAMETER")

package android.app

import android.content.Context
import android.content.Intent

open class Application : Context() {
    interface ActivityLifecycleCallbacks {
        fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
        fun onActivityStarted(activity: Activity) = Unit
        fun onActivityResumed(activity: Activity) = Unit
        fun onActivityPaused(activity: Activity) = Unit
        fun onActivityStopped(activity: Activity) = Unit
        fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
        fun onActivityDestroyed(activity: Activity) = Unit
    }

    open fun onCreate() = Unit
    open fun onTerminate() = Unit
    open fun registerActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks?) = Unit
    open fun unregisterActivityLifecycleCallbacks(callback: ActivityLifecycleCallbacks?) = Unit
}

open class Service : Context()

open class Activity : Context() {
    private var currentIntent: Intent = Intent()
    private val appInstance = Application()

    open fun runOnUiThread(action: Runnable?) {
        action?.run()
    }

    open fun getApplication(): Application = appInstance
    open fun getIntent(): Intent = currentIntent
    open fun setIntent(newIntent: Intent?) {
        currentIntent = newIntent ?: Intent()
    }
    open fun isFinishing(): Boolean = false
    open fun isDestroyed(): Boolean = false
    open fun finish() = Unit
    override fun getString(resId: Int): String = ""
}

open class Dialog(context: Context? = null) {
    open fun show() {}
    open fun dismiss() {}
    open fun cancel() {}
    open fun setCancelable(flag: Boolean) {}
    open fun setCanceledOnTouchOutside(cancel: Boolean) {}
    open fun isShowing(): Boolean = false
}

open class AlertDialog(context: Context? = null) : Dialog(context) {
    open class Builder(context: Context? = null) {
        open fun setTitle(title: CharSequence?): Builder = this
        open fun setTitle(titleId: Int): Builder = this
        open fun setMessage(message: CharSequence?): Builder = this
        open fun setMessage(messageId: Int): Builder = this
        open fun setCancelable(cancelable: Boolean): Builder = this
        open fun setPositiveButton(text: CharSequence?, listener: Any?): Builder = this
        open fun setPositiveButton(textId: Int, listener: Any?): Builder = this
        open fun setNegativeButton(text: CharSequence?, listener: Any?): Builder = this
        open fun setNegativeButton(textId: Int, listener: Any?): Builder = this
        open fun setNeutralButton(text: CharSequence?, listener: Any?): Builder = this
        open fun setNeutralButton(textId: Int, listener: Any?): Builder = this
        open fun setItems(items: Array<CharSequence>?, listener: Any?): Builder = this
        open fun create(): AlertDialog = AlertDialog()
        open fun show(): AlertDialog = AlertDialog()
    }
}

open class Notification {
    open class Builder(context: Context? = null, channelId: String? = null) {
        open fun setContentTitle(title: CharSequence?): Builder = this
        open fun setContentText(text: CharSequence?): Builder = this
        open fun setSmallIcon(icon: Int): Builder = this
        open fun setAutoCancel(autoCancel: Boolean): Builder = this
        open fun build(): Notification = Notification()
    }
}

open class NotificationChannel(val id: String, val name: CharSequence, val importance: Int) {
    var description: String? = null
}

open class NotificationManager {
    open fun notify(id: Int, notification: Notification?) = Unit
    open fun notify(tag: String?, id: Int, notification: Notification?) = Unit
    open fun cancel(id: Int) = Unit
    open fun cancelAll() = Unit
    open fun createNotificationChannel(channel: NotificationChannel?) = Unit

    companion object {
        const val IMPORTANCE_LOW = 2
        const val IMPORTANCE_DEFAULT = 3
        const val IMPORTANCE_HIGH = 4
    }
}

open class PendingIntent {
    companion object {
        const val FLAG_UPDATE_CURRENT = 1 shl 27
        const val FLAG_IMMUTABLE = 1 shl 26
        @JvmStatic fun getActivity(context: Context?, requestCode: Int, intent: Intent?, flags: Int): PendingIntent = PendingIntent()
    }
}

open class UiModeManager {
    open fun getCurrentModeType(): Int = 1 // Configuration.UI_MODE_TYPE_NORMAL
}

open class DownloadManager {
    open class Request(uri: android.net.Uri?) {
        open fun addRequestHeader(header: String?, value: String?): Request = this
        open fun setTitle(title: CharSequence?): Request = this
        open fun setDescription(description: CharSequence?): Request = this
    }
    open fun enqueue(request: Request?): Long = -1L
}

open class ActivityManager {
    open class MemoryInfo {
        @JvmField var availMem: Long = 0L
        @JvmField var totalMem: Long = 0L
        @JvmField var threshold: Long = 0L
        @JvmField var lowMemory: Boolean = false
    }

    open fun getMemoryInfo(outInfo: MemoryInfo) {
        val rt = Runtime.getRuntime()
        val max = rt.maxMemory()
        val used = rt.totalMemory() - rt.freeMemory()
        outInfo.totalMem = max
        outInfo.availMem = (max - used).coerceAtLeast(0L)
        outInfo.threshold = (max / 10L).coerceAtLeast(0L)
        outInfo.lowMemory = outInfo.availMem < outInfo.threshold
    }
}
