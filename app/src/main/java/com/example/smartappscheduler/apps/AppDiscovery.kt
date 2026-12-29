package com.example.smartappscheduler.apps

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache

class AppDiscovery(private val context: Context) {
    private val iconCache = LruCache<String, Bitmap>(64)

    @Suppress("DEPRECATION")
    fun launcherApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                if (packageName == context.packageName) return@mapNotNull null
                InstalledApp(
                    label = info.loadLabel(context.packageManager).toString(),
                    packageName = packageName,
                    icon = loadIcon(packageName, info.loadIcon(context.packageManager))
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun loadAppIcon(packageName: String): Bitmap? {
        iconCache.get(packageName)?.let { return it }
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            loadIcon(packageName, drawable)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadIcon(packageName: String, drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        iconCache.get(packageName)?.let { return it }
        val sizePx = 96
        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        } else {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp
        }
        iconCache.put(packageName, bitmap)
        return bitmap
    }
}
