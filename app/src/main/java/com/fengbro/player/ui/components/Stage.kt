package com.fengbro.player.ui.components

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
import com.fengbro.player.core.model.RecentPlayEntry
import com.fengbro.player.ui.PlaybackClock
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.rememberPlayerWindowSpec
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.AccentGlow
import com.fengbro.player.ui.theme.AccentSoft
import com.fengbro.player.ui.theme.BgApp
import com.fengbro.player.ui.theme.BgCard
import com.fengbro.player.ui.theme.BgHover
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
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenStream: () -> Unit,
    onPlayRecent: (RecentPlayEntry) -> Unit,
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
            state.current == null -> {
                Landing(
                    recents = state.recent,
                    spec = spec,
                    onOpenFile = onOpenFile,
                    onOpenFolder = onOpenFolder,
                    onOpenStream = onOpenStream,
                    onPlayRecent = onPlayRecent,
                )
            }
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
private fun Landing(
    recents: List<RecentPlayEntry>,
    spec: PlayerWindowSpec,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenStream: () -> Unit,
    onPlayRecent: (RecentPlayEntry) -> Unit,
) {
    val compact = spec.isCompactHeight
    val spacing = Arrangement.spacedBy(12.dp)
    Box(
        Modifier.fillMaxSize().background(BgApp)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = if (spec.isCompactWidth) 20.dp else 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        val sources: LazyListScope.() -> Unit = {
            item {
                Text(stringResource(R.string.app_name), color = TextPrimary,
                    fontWeight = FontWeight.Bold, fontSize = if (compact) 22.sp else 28.sp)
            }
            item {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(Brush.horizontalGradient(listOf(Accent, AccentGlow)))
                        .clickable(role = Role.Button, onClick = onOpenFile),
                ) {
                    Record(Modifier.matchParentSize(), atEdge = true)
                    Column(
                        Modifier.fillMaxWidth(0.64f).padding(if (compact) 14.dp else 22.dp),
                    ) {
                        Icon(Icons.Filled.VideoLibrary, null, tint = TextOnAccent, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.height(if (compact) 8.dp else 32.dp))
                        Text(stringResource(R.string.open_file), color = TextOnAccent,
                            fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        if (!compact) Text("本機影片與音樂", color = TextOnAccent, fontSize = 14.sp)
                    }
                }
            }
            item {
                Row(horizontalArrangement = spacing) {
                    SourceButton("資料夾", Icons.Filled.FolderOpen, onOpenFolder, Modifier.weight(1f))
                    SourceButton("網路串流", Icons.Filled.Link, onOpenStream, Modifier.weight(1f))
                }
            }
        }
        val library: LazyListScope.() -> Unit = {
            item {
                Text(if (recents.isEmpty()) "播放手勢" else "最近播放",
                    color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = if (spec.landingTwoPane) 0.dp else 16.dp))
            }
            if (recents.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BgCard)) {
                        GestureTip(Icons.Filled.TouchApp, "雙擊左側或右側", "快退或快轉 10 秒")
                        GestureTip(Icons.Filled.Swipe, "左右滑動", "調整進度")
                        GestureTip(Icons.Filled.Brightness6, "左側上下滑動", "調整亮度")
                        GestureTip(Icons.Filled.VolumeUp, "右側上下滑動", "調整音量")
                    }
                }
            } else {
                items(recents.take(12), key = { it.key }) { entry ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BgCard)
                            .clickable { onPlayRecent(entry) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = spacing,
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Accent,
                            modifier = Modifier.size(40.dp).background(BgSelected, CircleShape).padding(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, color = TextPrimary, fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(entry.kindLabel, entry.playedAtText, entry.duration)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                                color = TextSecondary, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        val inset = PaddingValues(vertical = if (compact) 12.dp else 24.dp)
        if (spec.landingTwoPane) {
            Row(Modifier.widthIn(max = 1000.dp).fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                LazyColumn(Modifier.weight(1f), contentPadding = inset, verticalArrangement = spacing, content = sources)
                LazyColumn(Modifier.weight(1f), contentPadding = inset, verticalArrangement = spacing, content = library)
            }
        } else {
            LazyColumn(Modifier.widthIn(max = spec.landingMaxWidthDp.dp).fillMaxSize(),
                contentPadding = inset, verticalArrangement = spacing) {
                sources()
                library()
            }
        }
    }
}

@Composable
private fun SourceButton(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(BgCard)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(22.dp))
        Text(label, color = TextPrimary, fontSize = 15.sp)
    }
}

@Composable
private fun GestureTip(icon: ImageVector, gesture: String, result: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(20.dp))
        Text(gesture, Modifier.weight(1f), color = TextPrimary, fontSize = 14.sp)
        Text(result, Modifier.weight(1f), color = TextSecondary, textAlign = TextAlign.End, fontSize = 13.sp)
    }
}

@Composable
private fun Record(modifier: Modifier, atEdge: Boolean = false) {
    Canvas(modifier) {
        val radius = if (atEdge) minOf(size.width * .32f, size.height * .78f) else size.minDimension * .44f
        val origin = if (atEdge) Offset(size.width * .91f, size.height * .55f) else center
        drawCircle(Brush.sweepGradient(listOf(BgApp, BgCard, BgApp, BgHover, BgApp, BgCard, BgApp), origin),
            radius, origin)
        repeat(18) {
            drawCircle(Color.White.copy(alpha = .13f), radius * (.37f + it * .034f), origin,
                style = Stroke(width = radius * .006f))
        }
        drawCircle(Accent, radius * .31f, origin)
        drawCircle(TextOnAccent, radius * .065f, origin)
    }
}

@Composable
private fun AudioStage(
    state: PlayerUiState,
    clock: PlaybackClock,
    spec: PlayerWindowSpec,
    modifier: Modifier = Modifier,
) {
    val pulse = rememberInfiniteTransition(label = "wave")
    val phase = pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "phase",
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgSelected, BgApp, Color.Black)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = if (spec.isCompactWidth) 24.dp else 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(state, spec.coverSizeDp)
        if (state.hasLyrics && clock.currentLyric.isNotBlank()) {
            Text(
                text = clock.currentLyric,
                color = Accent,
                fontSize = if (spec.isCompactHeight) 16.sp else 18.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = if (spec.isCompactHeight) 12.dp else 20.dp)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(0.9f),
            )
        }
        Waveform(
            bars = state.waveform,
            playing = state.isPlaying,
            phase = phase.value,
            compact = spec.isCompactHeight,
        )
    }
}

@Composable
private fun CoverArt(state: PlayerUiState, sizeDp: Int) {
    val bytes = state.coverBytes
    val bitmap = remember(bytes) {
        if (bytes != null && bytes.size > 64) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } else {
            null
        }
    }
    val hue = (state.current?.coverHue ?: 200).toFloat()
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .shadow(16.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Color.hsv(hue, 0.42f, 0.38f)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Record(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Waveform(bars: List<Float>, playing: Boolean, phase: Float, compact: Boolean) {
    val scale = if (playing) phase else 0.55f
    Canvas(
        modifier = Modifier
            .padding(top = if (compact) 12.dp else 20.dp)
            .fillMaxWidth(if (compact) 0.55f else 0.7f)
            .widthIn(max = 520.dp)
            .height(if (compact) 28.dp else 36.dp),
    ) {
        if (bars.isEmpty()) return@Canvas
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (bars.size - 1)) / bars.size).coerceAtLeast(2f)
        bars.forEachIndexed { index, value ->
            val h = size.height * value * scale
            val x = index * (barWidth + gap)
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(AccentSoft, AccentGlow)),
                topLeft = Offset(x, (size.height - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(2f, 2f),
                alpha = 0.85f,
            )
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
