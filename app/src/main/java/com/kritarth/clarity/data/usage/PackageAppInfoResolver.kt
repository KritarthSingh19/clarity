package com.kritarth.clarity.data.usage

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import com.kritarth.clarity.domain.model.AppInfo
import com.kritarth.clarity.domain.repository.AppInfoResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Names and icons from the [PackageManager], asked only for the packages the caller passes (those that appear
 * in the stored usage). It never lists installed apps and needs no QUERY_ALL_PACKAGES: the manifest's narrow
 * `<queries>` makes launchable apps visible, and anything else resolves to its package name.
 *
 * Icons are rendered to square bitmaps on [Dispatchers.IO] and kept in an [LruCache] of about 4 MB.
 */
class PackageAppInfoResolver(context: Context) : AppInfoResolver {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager

    private val labels = LruCache<String, AppInfo>(MAX_LABELS)
    private val icons = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    override suspend fun resolve(packageNames: Collection<String>): Map<String, AppInfo> =
        withContext(Dispatchers.IO) {
            packageNames.distinct().associateWith { name ->
                labels.get(name) ?: lookUp(name).also { if (it.isInstalled) labels.put(name, it) }
            }
        }

    override suspend fun loadIcon(packageName: String, sizePx: Int): Bitmap? {
        require(sizePx > 0) { "sizePx must be positive" }
        val key = "$packageName@$sizePx"
        icons.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val drawable = try {
                packageManager.getApplicationIcon(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                return@withContext null // not installed or not visible: the UI shows its placeholder
            }
            val bitmap = drawable.toBitmap(sizePx, sizePx)
            icons.put(key, bitmap)
            bitmap
        }
    }

    private fun lookUp(packageName: String): AppInfo = try {
        val info = applicationInfo(packageName)
        AppInfo(packageName, info.loadLabel(packageManager).toString().ifBlank { packageName }, isInstalled = true)
    } catch (_: PackageManager.NameNotFoundException) {
        AppInfo(packageName, packageName, isInstalled = false)
    }

    private fun applicationInfo(packageName: String): ApplicationInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION") // the typed-flags overload only exists from API 33; minSdk is 31
            packageManager.getApplicationInfo(packageName, 0)
        }

    private companion object {
        const val MAX_LABELS = 256
        const val CACHE_BYTES = 4 * 1024 * 1024
    }
}
