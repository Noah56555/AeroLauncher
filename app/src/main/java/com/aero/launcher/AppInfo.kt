package com.aero.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.UserHandle
import android.provider.MediaStore
import android.util.LruCache
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val user: UserHandle
) {
    val key: String get() = "$packageName/$activityName@${user.identifier}"
    val componentName: ComponentName get() = ComponentName(packageName, activityName)
}

object AppRepository {

    private const val ICON_PX = 160
    private const val MEMORY_ICON_BUDGET = 16 * 1024 * 1024
    private const val DISK_ICON_BUDGET = 32L * 1024 * 1024

    private val iconMemoryCache = object : LruCache<String, Bitmap>(MEMORY_ICON_BUDGET) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val iconLocks = ConcurrentHashMap<String, Any>()

    fun loadApps(context: Context): List<AppInfo> {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        return launcherApps.profiles
            .flatMap { user -> loadAppsForUser(launcherApps, user) }
            .filterNot { app -> app.packageName == context.packageName }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun loadAppsForPackage(context: Context, packageName: String, user: UserHandle): List<AppInfo> {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        return launcherApps.getActivityList(packageName, user)
            .map { activity ->
                AppInfo(
                    label = activity.label.toString(),
                    packageName = activity.componentName.packageName,
                    activityName = activity.componentName.className,
                    user = user
                )
            }
            .filterNot { app -> app.packageName == context.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    private fun loadAppsForUser(launcherApps: LauncherApps, user: UserHandle): List<AppInfo> =
        launcherApps.getActivityList(null, user).map { activity ->
            AppInfo(
                label = activity.label.toString(),
                packageName = activity.componentName.packageName,
                activityName = activity.componentName.className,
                user = user
            )
        }

    fun loadIcon(context: Context, app: AppInfo): ImageBitmap =
        synchronized(iconLocks.computeIfAbsent(app.key) { Any() }) {
            loadIconLocked(context, app)
        }

    private fun loadIconLocked(context: Context, app: AppInfo): ImageBitmap {
        synchronized(iconMemoryCache) {
            iconMemoryCache.get(app.key)?.let { return it.asImageBitmap() }
        }

        val cacheDirectory = File(context.cacheDir, "app-icons")
        val canUseDiskCache = cacheDirectory.isDirectory || cacheDirectory.mkdirs()
        val iconFile = if (canUseDiskCache) File(cacheDirectory, iconFileName(app)) else null
        val cachedBitmap = iconFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
        if (cachedBitmap == null) iconFile?.delete()
        val bitmap = cachedBitmap ?: run {
                val launcherApps = context.getSystemService(LauncherApps::class.java)
                val activity = launcherApps.getActivityList(app.packageName, app.user)
                    .firstOrNull { it.componentName == app.componentName }
                    ?: throw ActivityNotFoundException("App is no longer available")
                activity.getBadgedIcon(ICON_PX).toBitmap(ICON_PX, ICON_PX)
            }

        synchronized(iconMemoryCache) { iconMemoryCache.put(app.key, bitmap) }
        if (cachedBitmap != null) iconFile?.setLastModified(System.currentTimeMillis())
        if (iconFile != null && !iconFile.exists()) {
            val temporaryFile = File(cacheDirectory, "${iconFile.name}.tmp")
            try {
                FileOutputStream(temporaryFile).use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                        throw IOException("Unable to encode app icon")
                    }
                }
                if (!temporaryFile.renameTo(iconFile)) {
                    throw IOException("Unable to store app icon")
                }
                trimDiskCache(cacheDirectory)
            } catch (error: IOException) {
                temporaryFile.delete()
                Log.w("AppRepository", "Unable to persist icon cache for ${app.packageName}", error)
            }
        } else if (!canUseDiskCache) {
            Log.w("AppRepository", "Unable to create app icon cache directory")
        }
        return bitmap.asImageBitmap()
    }

    fun invalidatePackage(packageName: String) {
        synchronized(iconMemoryCache) {
            iconMemoryCache.snapshot().keys
                .filter { it.startsWith("$packageName/") }
                .forEach(iconMemoryCache::remove)
        }
        val context = appContext ?: return
        val cacheDirectory = File(context.cacheDir, "app-icons")
        cacheDirectory.listFiles()
            ?.filter { it.name.startsWith("${packageName}_") }
            ?.forEach(File::delete)
    }

    @Volatile
    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    fun dockPackages(context: Context): List<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        return intents.mapNotNull { intent ->
            @Suppress("DEPRECATION")
            val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName?.takeIf { it != "android" }
        }.distinct()
    }

    fun launch(context: Context, app: AppInfo) {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        launcherApps.startMainActivity(app.componentName, app.user, null, null)
    }

    private fun iconFileName(app: AppInfo): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(app.key.toByteArray())
            .take(12)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "${app.packageName}_$digest.png"
    }

    private fun trimDiskCache(directory: File) {
        val files = directory.listFiles()?.filter { it.isFile && it.extension == "png" } ?: return
        var bytes = files.sumOf { it.length() }
        for (file in files.sortedBy { it.lastModified() }) {
            if (bytes <= DISK_ICON_BUDGET) break
            val length = file.length()
            if (file.delete()) bytes -= length
        }
    }
}