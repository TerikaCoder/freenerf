package dev.freenerf.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.freenerf.app.data.AppSettings

object LauncherIconManager {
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

    private fun String.toTitleCase(): String =
        replaceFirstChar { it.uppercase() }
}
