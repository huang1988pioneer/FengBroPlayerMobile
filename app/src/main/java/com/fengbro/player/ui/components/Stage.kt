package com.fengbro.player.ui.components

import android.view.LayoutInflater
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.fengbro.player.R
import com.fengbro.player.core.gesture.TapZone
import com.fengbro.player.core.layout.PlayerWindowSpec
import com.fengbro.player.ui.PlaybackClock
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.rememberPlayerWindowSpec
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.BgDeep
import com.fengbro.player.ui.theme.BgHover
import com.fengbro.player.ui.theme.BgPanel
import com.fengbro.player.ui.theme.BgSelected
import com.fengbro.player.ui.theme.BgStage
import com.fengbro.player.ui.theme.TextMuted
import com.fengbro.player.ui.theme.TextOnAccent
import com.fengbro.player.ui.theme.TextPrimary
import com.fengbro.player.ui.theme.TextSecondary

@UnstableApi
@Composable
fun PlayerStage(
    state: PlayerUiState,
    clock: PlaybackClock,
    player: Player?,
    onToggleChrome: () -> Unit,
    onDoubleTap: (TapZone) -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressEnd: () -> Unit,
    onSeekDragStart: () -> Unit,
    onSeekDrag: (dx: Float, width: Float, finished: Boolean) -> Unit,
    onVerticalDragStart: () -> Unit,
    onVerticalDrag: (com.fengbro.player.core.gesture.DragKind, Float, Float, Boolean) -> Unit,
    gesturesEnabled: Boolean = true,
    contentEndInsetDp: Int = 0,
    modifier: Modifier = Modifier,
) {
    val spec = rememberPlayerWindowSpec()
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgStage),
    ) {
        when {
            state.isVideoStage -> {
                AndroidView(
                    factory = { context ->
                        (LayoutInflater.from(context).inflate(R.layout.player_view, null) as PlayerView).apply {
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            this.player = player
                        }
                    },
                    update = { view ->
                        if (view.player !== player) {
                            view.player = player
                        }
                        view.resizeMode = if (state.videoFill) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                AudioStage(
                    state = state,
                    clock = clock,
                    spec = spec,
                    modifier = Modifier.padding(end = contentEndInsetDp.dp),
                )
            }
        }

        if (state.current != null && gesturesEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .playerGestures(
                        enabled = true,
                        onSingleTap = onToggleChrome,
                        onDoubleTap = onDoubleTap,
                        onLongPressStart = onLongPressStart,
                        onLongPressEnd = onLongPressEnd,
                        onSeekDrag = onSeekDrag,
                        onVerticalDrag = onVerticalDrag,
                        onVerticalDragStart = onVerticalDragStart,
                        onSeekDragStart = onSeekDragStart,
                    ),
            )
        }

        if (state.isMediaInfoVisible && state.current != null) {
            MediaInfoOverlay(state, clock)
        }
    }
}

@Composable
private fun AudioStage(
    state: PlayerUiState,
    clock: PlaybackClock,
    spec: PlayerWindowSpec,
    modifier: Modifier = Modifier,
) {
    val compact = spec.isCompactHeight
    val rotation = remember(state.current?.id) { Animatable(0f) }
    LaunchedEffect(state.isPlaying, state.current?.id) {
        if (state.isPlaying) {
            rotation.animateTo(rotation.value + 360f, infiniteRepeatable(tween(18_000, easing = LinearEasing)))
        }
    }
    BoxWithConstraints(
        modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BgSelected, BgPanel, BgDeep)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 64.dp, bottom = if (compact) 8.dp else 220.dp),
        contentAlignment = Alignment.Center,
    ) {
        val width = if (compact) maxWidth * .38f else maxWidth * .8f
        val discSize = minOf(width, maxHeight * .83f, 380.dp)
        Column(Modifier.fillMaxWidth(if (compact) .4f else 1f)
            .align(if (compact) Alignment.CenterStart else Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(discSize), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize(.91f).shadow(12.dp, CircleShape).clip(CircleShape)
                    .graphicsLayer { rotationZ = rotation.value }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val radius = size.minDimension / 2f
                        drawCircle(Brush.sweepGradient(listOf(Color.Black, BgHover, BgDeep, Color.Black,
                            BgHover, BgDeep, Color.Black)))
                        repeat(27) { i ->
                            drawCircle(Color.White.copy(alpha = .095f), radius * (.47f + i * .019f),
                                style = Stroke(radius * .004f))
                        }
                        drawCircle(Accent, radius * .44f)
                    }
                    val item = state.current
                    if (item != null && item.hasCoverArt) {
                        MediaArtwork(item, Modifier.fillMaxSize(.44f).clip(CircleShape))
                    } else {
                        Icon(Icons.Default.MusicNote, null, Modifier.fillMaxSize(.26f), TextOnAccent)
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val d = size.minDimension
                    val pivot = Offset(.82f * d, .07f * d)
                    val elbow = Offset(.91f * d, .22f * d)
                    val tip = if (state.isPlaying) Offset(.81f * d, .46f * d) else Offset(.96f * d, .46f * d)
                    drawCircle(BgHover, d * .048f, pivot)
                    drawCircle(TextSecondary, d * .031f, pivot)
                    drawLine(TextSecondary, pivot, elbow, d * .015f, StrokeCap.Round)
                    drawLine(TextSecondary, elbow, tip, d * .015f, StrokeCap.Round)
                    drawLine(Accent, tip + (elbow - tip) * .2f, tip, d * .036f, StrokeCap.Round)
                }
            }
            if (clock.currentLyric.isNotBlank()) {
                Text(clock.currentLyric, Modifier.padding(horizontal = 12.dp), color = Accent,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MediaInfoOverlay(state: PlayerUiState, clock: PlaybackClock) {
    val item = state.current ?: return
    val resolution = if (item.videoWidth > 0 && item.videoHeight > 0) {
        "${item.videoWidth}×${item.videoHeight} (${item.videoHeight}P)"
    } else {
        "—"
    }
    Column(
        modifier = Modifier
            .statusBarsPadding()
            .padding(18.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xE6171717))
            .padding(14.dp),
    ) {
        Text("影片資訊", color = Accent, fontSize = 12.sp)
        Text(item.title, color = TextPrimary, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) Text(item.subtitle, color = TextSecondary, fontSize = 12.sp)
        Text(state.statusDetail.ifBlank { resolution }, color = TextMuted, fontSize = 12.sp)
        Text("${clock.positionText} / ${clock.durationText}", color = TextMuted, fontSize = 12.sp)
        if (state.hasSubtitle) Text("字幕：${state.subtitleName}", color = TextMuted, fontSize = 12.sp)
    }
}
