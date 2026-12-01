package dev.freenerf.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.freenerf.app.data.AppSettings
import java.io.IOException

object LauncherIconManager {
    private const val CUSTOM_SHORTCUT_ID = "freenerf-custom-icon"
    private const val ICON_SIZE = 512

    fun applyPreset(context: Context, accent: String) {
        require(accent in AppSettings.LAUNCHER_ICONS) { "Unknown app icon: $accent" }
        val packageManager = context.packageManager
        val components = AppSettings.LAUNCHER_ICONS.associateWith { iconAccent ->
            ComponentName(context, "${context.packageName}.Launcher${iconAccent.toTitleCase()}")
        }
        val selected = checkNotNull(components[accent])

        packageManager.setComponentEnabledSetting(
            selected,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        components.filterKeys { it != accent }.values.forEach { component ->
            packageManager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    fun createCustomShortcutIcon(context: Context, imageUri: Uri): Bitmap {
        val source = decodeImage(context, imageUri)
        return try {
            composeLightningIcon(source)
        } finally {
            source.recycle()
        }
    }

    fun requestCustomShortcut(context: Context, icon: Bitmap): Boolean {
        check(ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            "This launcher does not support pinned shortcuts."
        }
        val shortcut = ShortcutInfoCompat.Builder(context, CUSTOM_SHORTCUT_ID)
            .setShortLabel("FreeNerf")
            .setLongLabel("FreeNerf with custom icon")
            .setIcon(IconCompat.createWithBitmap(icon))
            .setIntent(
                Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN),
            )
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    private fun decodeImage(context: Context, uri: Uri): Bitmap {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri)
            ?: throw IOException("Could not read the selected image.")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("The selected file is not a supported image.")
        }

        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > ICON_SIZE * 2) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Could not decode the selected image.")
    }

    private fun composeLightningIcon(source: Bitmap): Bitmap {
        val icon = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        canvas.drawBitmap(
            source,
            Rect(left, top, left + side, top + side),
            Rect(0, 0, ICON_SIZE, ICON_SIZE),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )

        canvas.drawCircle(
            ICON_SIZE / 2f,
            ICON_SIZE / 2f,
            142f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 0, 0, 0) },
        )
        val lightning = Path().apply {
            moveTo(62f, 12f)
            lineTo(32f, 60f)
            lineTo(50f, 60f)
            lineTo(44f, 96f)
            lineTo(74f, 46f)
            lineTo(56f, 46f)
            close()
        }
        canvas.save()
        canvas.translate(ICON_SIZE / 2f, ICON_SIZE / 2f)
        canvas.scale(2.5f, 2.5f)
        canvas.translate(-53f, -54f)
        canvas.drawPath(
            lightning,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            },
        )
        canvas.restore()
        return icon
    }

    private fun String.toTitleCase(): String =
        replaceFirstChar { it.uppercase() }
}
