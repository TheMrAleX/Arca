package com.themralex.arca

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.themralex.arca.ui.App
import com.themralex.arca.ui.theme.AppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val c = container
        splash.setKeepOnScreenCondition { !c.prefs.settings.value.loaded }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                // Arranque: la lista sale de la caché al instante y el escaneo va detrás.
                val s = c.prefs.awaitLoaded()
                if (s.onboarded && s.scanOnOpen) c.scanner.start()
            }
        }
        setContent { AppTheme { App() } }
    }
}
