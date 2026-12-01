package dev.freenerf.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freenerf.app.net.FreeLlmKeepAliveService
import dev.freenerf.app.ui.RootScreen
import dev.freenerf.app.ui.theme.FreeNerfTheme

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
                    RootScreen(container, app.updateManager)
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
