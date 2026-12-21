package com.logcatviewer.mobile.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppPackage(
    val packageName: String,
    val label: String,
)

class PackageRepository(private val context: Context) {
    suspend fun listPackages(includeSystem: Boolean): List<AppPackage> =
        withContext(Dispatchers.IO) {
            val manager = context.packageManager
            val installed = try {
                manager.getInstalledApplications(PackageManager.GET_META_DATA)
            } catch (_: Exception) {
                emptyList()
            }
            installed.asSequence()
                .filter { includeSystem || it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
                .map {
                    val label = try {
                        manager.getApplicationLabel(it).toString()
                    } catch (_: Exception) {
                        it.packageName
                    }
                    AppPackage(it.packageName, label)
                }
                .sortedWith(
                    compareBy<AppPackage> { it.label.lowercase() }
                        .thenBy { it.packageName.lowercase() },
                )
                .toList()
        }

    suspend fun appInfo(packageName: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            try {
                val info = context.packageManager.getPackageInfo(packageName, 0)
                val versionCode = if (Build.VERSION.SDK_INT >= 28) {
                    info.longVersionCode.toString()
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toString()
                }
                mapOf(
                    "versionName" to (info.versionName ?: ""),
                    "versionCode" to versionCode,
                )
            } catch (_: Exception) {
                emptyMap()
            }
        }
}
