package com.fengbro.player

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengbro.player.core.model.ChromeMode
import com.fengbro.player.playback.PlaybackService
import com.fengbro.player.ui.PlayerIntro
import com.fengbro.player.ui.PlayerScreen
import com.fengbro.player.ui.PlayerViewModel
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.ScreenRotation
import com.fengbro.player.ui.theme.FengBroTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PlayerViewModel by viewModels()
    private var introFinished by mutableStateOf(false)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                PlaybackService.ACTION_PIP_TOGGLE -> viewModel.togglePlay()
                PlaybackService.ACTION_PIP_NEXT -> viewModel.playNext()
                PlaybackService.ACTION_PIP_PREV -> viewModel.playPrevious()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 31) {
            // Remove the system icon as soon as the branded screen is drawn.
            splashScreen.setOnExitAnimationListener { it.remove() }
        }
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        viewModel.requestEnterPip = { enterPip() }
        setContent {
            val state by viewModel.ui.collectAsStateWithLifecycle()
            LaunchedEffect(introFinished, state.browsing) {
                val light = introFinished && state.browsing
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
            LaunchedEffect(state.chrome, state.screenRotation, state.isControlsLocked,
                state.isVideoStage, state.browsing, state.isInPictureInPicture) {
                if (!state.isInPictureInPicture) applyChrome(state)
            }
            val brightness = if (introFinished && !state.browsing && !state.isInPictureInPicture) {
                state.screenBrightness
            } else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            LaunchedEffect(brightness) {
                if (window.attributes.screenBrightness != brightness) {
                    window.attributes = window.attributes.apply { screenBrightness = brightness }
                }
            }
            LaunchedEffect(
                state.isVideoStage,
                state.current?.id,
                state.isPlaying,
                state.current?.videoWidth,
                state.current?.videoHeight,
            ) {
                updatePipParams()
            }
            DisposableEffect(Unit) {
                registerPipReceiver()
                onDispose { runCatching { unregisterReceiver(pipReceiver) } }
            }
            FengBroTheme {
                if (introFinished) {
                    // ACTION_VIEW tasks otherwise finish on Back and lose the queue controller.
                    // Register first so nested library routes and panels still handle Back first.
                    BackHandler(enabled = state.minimized && state.hasMedia && state.isAudioStage) {
                        moveTaskToBack(true)
                    }
                    PlayerScreen(viewModel)
                } else {
                    PlayerIntro {
                        introFinished = true
                        handleIncoming(intent)
                        requestNotificationPermission()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // During the intro the latest launch intent is handled once, when it ends.
        if (introFinished) handleIncoming(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && viewModel.canEnterPip() && viewModel.ui.value.isPlaying) {
            enterPip()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setInPictureInPicture(isInPictureInPictureMode)
        if (!isInPictureInPictureMode) {
            applyChrome(viewModel.ui.value)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onAppBackgrounded()
    }

    override fun onDestroy() {
        viewModel.requestEnterPip = null
        val attrs = window.attributes
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attrs
        super.onDestroy()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < 26 || !viewModel.canEnterPip()) return
        runCatching {
            enterPictureInPictureMode(buildPipParams())
        }
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching { setPictureInPictureParams(buildPipParams()) }
    }

    private fun buildPipParams(): PictureInPictureParams {
        val (width, height) = viewModel.pipAspect()
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(width, height))
            .setActions(pipActions())
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setAutoEnterEnabled(viewModel.canEnterPip() && viewModel.ui.value.isPlaying)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            builder.setTitle(viewModel.ui.value.current?.title ?: getString(R.string.app_name))
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun pipActions(): List<RemoteAction> {
        val playing = viewModel.ui.value.isPlaying
        return listOf(
            remoteAction(
                PlaybackService.ACTION_PIP_PREV,
                R.drawable.ic_pip_prev,
                getString(R.string.previous),
                11,
            ),
            remoteAction(
                PlaybackService.ACTION_PIP_TOGGLE,
                if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play,
                getString(R.string.play_pause),
                12,
            ),
            remoteAction(
                PlaybackService.ACTION_PIP_NEXT,
                R.drawable.ic_pip_next,
                getString(R.string.next),
                13,
            ),
        )
    }

    private fun remoteAction(action: String, icon: Int, title: String, requestCode: Int): RemoteAction {
        val intent = Intent(action).setPackage(packageName)
        val pending = PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return RemoteAction(Icon.createWithResource(this, icon), title, title, pending)
    }

    private fun registerPipReceiver() {
        val filter = IntentFilter().apply {
            addAction(PlaybackService.ACTION_PIP_TOGGLE)
            addAction(PlaybackService.ACTION_PIP_NEXT)
            addAction(PlaybackService.ACTION_PIP_PREV)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pipReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pipReceiver, filter)
        }
    }

    private fun handleIncoming(intent: Intent?) {
        if (intent == null) return
        if (intent.action == PlaybackService.ACTION_SHOW_PLAYER) {
            // The session is already playing. Do not import its URI again.
            if (viewModel.ui.value.minimized) viewModel.expandPlayer()
            return
        }
        val uris = buildList {
            intent.data?.let(::add)
            intent.clipData?.let { clip ->
                repeat(clip.itemCount) { index -> clip.getItemAt(index).uri?.let(::add) }
            }
            addAll(streamUris(intent))
        }.distinct()
        val localUris = uris.filter { it.scheme == "content" || it.scheme == "file" }
        if (localUris.size > 1) {
            viewModel.importUris(localUris, selectFirst = true)
            return
        }
        val uri: Uri? = uris.firstOrNull()
        val extra = intent.getStringExtra(Intent.EXTRA_TEXT)
        viewModel.handleIncoming(uri, extra)
    }

    private fun streamUris(intent: Intent): List<Uri> {
        val multiple = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        if (!multiple.isNullOrEmpty()) return multiple
        val single = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        return listOfNotNull(single)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
    }

    private fun applyChrome(state: PlayerUiState) {
        if (isInPictureInPictureMode) return
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        val video = state.isVideoStage && !state.browsing
        if (video && state.chrome == ChromeMode.Fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        val orientation = when {
            !video -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            state.isControlsLocked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            state.screenRotation == ScreenRotation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            state.screenRotation == ScreenRotation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (requestedOrientation != orientation) requestedOrientation = orientation
    }
}
