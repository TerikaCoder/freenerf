package dev.freenerf.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freenerf.app.R
import dev.freenerf.app.net.FreeLlmKeepAliveService
import dev.freenerf.app.ui.LaunchIntro
import dev.freenerf.app.ui.RootScreen
import dev.freenerf.app.ui.theme.FreeNerfTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FreeNerfApp
        val container = app.container
        app.updateManager.checkForUpdatesOnLaunch(container.settings.value.autoCheckForUpdates)
        setContent {
            val settings by container.settings.collectAsStateWithLifecycle()
            FreeNerfTheme(settings = settings) {
                Surface(Modifier.fillMaxSize()) {
                    var showIntro by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) {
                        delay(1_750)
                        showIntro = false
                    }
                    val iconResource = when (settings.launcherIcon) {
                        "violet" -> R.drawable.ic_launcher_violet
                        "ocean" -> R.drawable.ic_launcher_ocean
                        "amber" -> R.drawable.ic_launcher_amber
                        "rose" -> R.drawable.ic_launcher_rose
                        "graphite" -> R.drawable.ic_launcher_graphite
                        else -> R.drawable.ic_launcher
                    }
                    Box(Modifier.fillMaxSize()) {
                        RootScreen(container, app.updateManager)
                        if (showIntro) {
                            LaunchIntro(iconResource) { showIntro = false }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as FreeNerfApp
        app.updateManager.onAppResumed()
        val settings = app.container.settings.value
        if (settings.keepFreeLlmServerWarm) {
            FreeLlmKeepAliveService.setEnabled(
                this,
                true,
                settings.effectiveBaseUrl("freellmapi"),
                settings.keepAliveIntervalMinutes,
            )
        }
    }
}
