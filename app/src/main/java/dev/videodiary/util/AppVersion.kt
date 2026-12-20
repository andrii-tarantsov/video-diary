package dev.videodiary.util

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

/** Version of the installed app. The build number is the GitHub Actions run number. */
data class AppVersion(val name: String, val build: Long) {
    val label: String get() = "Version $name, build $build"
}

fun Context.appVersion(): AppVersion {
    val info = packageManager.getPackageInfo(packageName, 0)
    return AppVersion(info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info))
}
