package com.themralex.arca.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.themralex.arca.ui.theme.AppTheme
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val model: PlayerModel by viewModels()
    private var session: MediaSession? = null
    var inPip by mutableStateOf(false)
        private set
    var forcedLandscape by mutableStateOf(false)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        model.onFinished = { if (!isFinishing) finish() }
        if (savedInstanceState == null) handleIntent(intent)

        // La sesión multimedia da los controles de PiP y de los auriculares; sigue al reproductor si se rehace.
        lifecycleScope.launch {
            snapshotFlow { model.player }.collect { p ->
                if (p == null) return@collect
                val s = session
                if (s == null) {
                    // ID único: Media3 lanza si otra sesión (una actividad aún sin destruir) usa el mismo.
                    session = MediaSession.Builder(this@PlayerActivity, p).setId(UUID.randomUUID().toString()).build()
                } else {
                    s.player = p
                }
                updatePipParams()
            }
        }
        lifecycleScope.launch {
            snapshotFlow { model.isPlaying to model.videoAspect }.collect { updatePipParams() }
        }

        applySystemBars(resources.configuration)
        setContent {
            AppTheme {
                PlayerScreen(
                    model = model,
                    inPip = inPip,
                    onBack = { finish() },
                    onRotate = ::toggleRotation,
                    forcedLandscape = forcedLandscape,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent) {
        val id = i.getLongExtra(EXTRA_FILE_ID, -1)
        if (id >= 0) {
            model.load(id, i.getBooleanExtra(EXTRA_FROM_START, false))
        } else if (i.action == Intent.ACTION_VIEW && i.data != null) {
            val uri: Uri = i.data!!
            model.loadExternal(uri, displayName(uri))
        } else {
            finish()
        }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun toggleRotation() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        forcedLandscape = !landscape
        requestedOrientation = if (!landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applySystemBars(newConfig)
    }

    /** En horizontal, pantalla completa de verdad; en vertical se deja la barra de estado. */
    private fun applySystemBars(cfg: Configuration) {
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (cfg.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            ctl.show(WindowInsetsCompat.Type.statusBars())
            ctl.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    // ------------------------------------------------------------------ imagen en imagen

    private fun pipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < 26) return null
        val a = model.videoAspect.coerceIn(0.42f, 2.38f)
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((a * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(model.isPlaying)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT < 26) return
        pipParams()?.let { runCatching { setPictureInPictureParams(it) } }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in 26..30 && model.isPlaying) {
            pipParams()?.let { runCatching { enterPictureInPictureMode(it) } }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        // Salir de PiP estando ya detenida significa que se cerró la ventana, no que se amplió.
        if (!isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.CREATED) {
            model.pause()
            model.saveNow()
            finish()
        }
    }

    override fun onStop() {
        super.onStop()
        // Fuera de PiP, salir de la app pausa; en PiP la ventana sigue viva hasta que se cierra.
        if (!inPip) model.pause()
        model.saveNow()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_FILE_ID = "fileId"
        const val EXTRA_FROM_START = "fromStart"

        fun start(context: Context, fileId: Long, fromStart: Boolean = false) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java)
                    .putExtra(EXTRA_FILE_ID, fileId)
                    .putExtra(EXTRA_FROM_START, fromStart),
            )
        }
    }
}
