package com.themralex.arca

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.themralex.arca.ui.App
import com.themralex.arca.ui.theme.AppTheme
import kotlinx.coroutines.launch

/** Lo que tarda ic_splash.xml en estirar y devolver las tres barras. */
private const val SPLASH_ANIM_MS = 460L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val c = container
        // La app está lista en unos 50 ms, así que sin retener el splash la animación del logo
        // no daría ni un fotograma. Solo se retiene donde de verdad se anima: core-splashscreen
        // no arranca el AVD por debajo de Android 12, y allí sería medio segundo de icono quieto.
        val animatedUntil = SystemClock.uptimeMillis() +
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SPLASH_ANIM_MS else 0L
        splash.setKeepOnScreenCondition {
            !c.prefs.settings.value.loaded || SystemClock.uptimeMillis() < animatedUntil
        }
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
