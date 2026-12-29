@file:Suppress("unused", "UNUSED_PARAMETER")

package android.content.pm

open class ApplicationInfo {
    @JvmField var packageName: String = "com.lagradost.cloudstream3"
    @JvmField var sourceDir: String = ""
    @JvmField var dataDir: String = ""
    @JvmField var flags: Int = 0
    @JvmField var targetSdkVersion: Int = 34
}

open class PackageInfo {
    @JvmField var packageName: String = "com.lagradost.cloudstream3"
    @JvmField var versionName: String = "4.9.6"
    @JvmField var versionCode: Int = 1
    @JvmField var applicationInfo: ApplicationInfo? = ApplicationInfo()
}

open class PackageManager {
    open fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo =
        ApplicationInfo().apply { this.packageName = packageName }

    open fun getPackageInfo(packageName: String, flags: Int): PackageInfo =
        PackageInfo().apply { this.packageName = packageName }

    open fun checkPermission(permName: String, pkgName: String): Int = PERMISSION_GRANTED

    open fun hasSystemFeature(featureName: String): Boolean = false

    open fun hasSystemFeature(featureName: String, version: Int): Boolean = false

    companion object {
        const val PERMISSION_GRANTED = 0
        const val PERMISSION_DENIED = -1
        const val GET_META_DATA = 128
        const val FEATURE_LEANBACK = "android.software.leanback"
        const val FEATURE_TOUCHSCREEN = "android.hardware.touchscreen"
    }
}
