package com.fengbro.player.ui.components

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.fengbro.player.R
import com.fengbro.player.core.gesture.VideoFrame
import com.fengbro.player.core.gesture.VideoTransform

class VideoZoomState {
    var frame: VideoFrame? = null
    var transform by mutableStateOf(VideoTransform())
        private set
    val scale get() = transform.scale
    var manipulating by mutableStateOf(false)

    fun finishGesture() {
        // Match the rounded percentage. A tiny residual scale must not steal the next swipe.
        if (scale < 1.005f) transform = VideoTransform()
        manipulating = false
    }

    fun move(factor: Float, focus: Offset, pan: Offset) {
        val bounds = frame ?: return
        transform = transform.transform(bounds, factor, focus.x, focus.y, pan.x, pan.y)
    }

    fun setScale(scale: Float) {
        val bounds = frame ?: return
        transform = VideoTransform().transform(bounds, scale, bounds.width / 2f, bounds.height / 2f, 0f, 0f)
    }
}

@UnstableApi
@Composable
fun ZoomableVideo(player: Player?, fill: Boolean, zoom: VideoZoomState?, modifier: Modifier = Modifier) {
    var frame by remember { mutableStateOf<VideoFrame?>(null) }
    AndroidView(
        factory = { context ->
            val view = LayoutInflater.from(context).inflate(R.layout.player_view, null) as PlayerView
            val surface = checkNotNull(view.videoSurfaceView)
            // Allow a zoomed TextureView to extend into letterboxing. Clip only at the viewport.
            (surface.parent as ViewGroup).clipChildren = false
            view.clipChildren = false
            val measure = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                frame = VideoFrame(view.width, view.height, surface.width, surface.height)
            }
            view.addOnLayoutChangeListener(measure)
            surface.addOnLayoutChangeListener(measure)
            view
        },
        update = { view ->
            if (view.player !== player) view.player = player
            view.resizeMode = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            // Only transform video pixels. Subtitles and the player controls keep their native size.
            zoom?.frame = frame
            val transform = zoom?.transform ?: VideoTransform()
            view.videoSurfaceView?.apply {
                scaleX = transform.scale
                scaleY = transform.scale
                translationX = frame?.let(transform::translationX) ?: 0f
                translationY = frame?.let(transform::translationY) ?: 0f
            }
        },
        onRelease = { it.player = null },
        modifier = modifier.fillMaxSize().clipToBounds(),
    )
}
