package com.fengbro.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import com.fengbro.player.core.gesture.PlayerGestureMath
import com.fengbro.player.core.gesture.TapZone
import com.fengbro.player.core.layout.PlayerWindowSpec
import com.fengbro.player.core.media.MediaMetadata
import com.fengbro.player.core.model.ChromeMode
import com.fengbro.player.core.model.SideDockPane
import com.fengbro.player.ui.GestureHud
import com.fengbro.player.ui.PlaybackClock
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.PlayerViewModel
import com.fengbro.player.ui.ScreenRotation
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.AccentGlow
import com.fengbro.player.ui.theme.TextOnAccent
import com.fengbro.player.ui.theme.TextPrimary
import com.fengbro.player.ui.theme.TextSecondary
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun PlayerOverlay(
    state: PlayerUiState,
    clock: PlaybackClock,
    spec: PlayerWindowSpec,
    zoom: VideoZoomState,
    viewModel: PlayerViewModel,
    onTracks: (Int) -> Unit,
    onLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = state.current ?: return
    val video = state.isVideoStage
    val context = LocalContext.current
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = state.isChromeVisible && !state.isControlsLocked,
            enter = fadeIn(tween(140)), exit = fadeOut(tween(180)), modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = if (video) .78f else 0f),
                        Color.Black.copy(alpha = if (video) .43f else 0f), Color.Transparent)))
                    .padding(bottom = if (video) 28.dp else 0.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OverlayIcon(if (video) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.KeyboardArrowDown,
                            if (video) "返回媒體庫" else "收合播放器", viewModel::returnToLibrary)
                        Column(Modifier.weight(1f), horizontalAlignment = if (video) Alignment.Start else Alignment.CenterHorizontally) {
                            Text(item.title, color = TextPrimary, fontSize = if (video) 16.sp else 18.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!video) Text(item.subtitle, color = TextSecondary, fontSize = 13.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (video) {
                            OverlayIcon(Icons.Default.Audiotrack, "音軌") { onTracks(C.TRACK_TYPE_AUDIO) }
                            OverlayIcon(Icons.Default.Subtitles, "字幕") { onTracks(C.TRACK_TYPE_TEXT) }
                            OverlayIcon(Icons.Default.MoreVert, "更多", viewModel::openSettings)
                        } else {
                            OverlayIcon(Icons.Default.Share, "分享") { shareMedia(context, item) }
                        }
                    }
                    if (video) {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            val showFavorite = maxWidth >= 336.dp
                            val showPip = maxWidth >= 288.dp
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                RateButton(state, viewModel)
                                OverlayIcon(Icons.AutoMirrored.Filled.PlaylistPlay, "播放清單") {
                                    viewModel.showDock(SideDockPane.Playlist)
                                }
                                OverlayIcon(if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    if (state.isMuted) "取消靜音" else "靜音", viewModel::toggleMute)
                                if (showFavorite) FavoriteButton(state, viewModel)
                                Spacer(Modifier.weight(1f))
                                val next = if (spec.widthDp > spec.heightDp) ScreenRotation.Portrait else ScreenRotation.Landscape
                                OverlayIcon(Icons.Default.ScreenRotation, "旋轉螢幕至${next.label}") {
                                    viewModel.setScreenRotation(next)
                                }
                                OverlayIcon(Icons.Default.AspectRatio, if (state.videoFill) "符合螢幕" else "填滿螢幕",
                                    viewModel::toggleVideoFill)
                                if (showPip) OverlayIcon(Icons.Default.PictureInPictureAlt, "子母畫面", viewModel::enterPictureInPicture)
                            }
                        }
                    }
                }
                val compactAudio = !video && spec.isCompactHeight
                Column(
                    Modifier.align(if (compactAudio) Alignment.CenterEnd else Alignment.BottomCenter)
                        .fillMaxWidth(if (compactAudio) .59f else 1f)
                        .background(Brush.verticalGradient(listOf(Color.Transparent,
                            Color.Black.copy(alpha = if (video) .48f else 0f),
                            Color.Black.copy(alpha = if (video) .80f else 0f))))
                        .padding(horizontal = if (video || compactAudio) 10.dp else 24.dp)
                        .padding(top = if (compactAudio) 52.dp else if (video) 28.dp else 8.dp,
                            bottom = if (spec.isCompactHeight) 0.dp else 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (video && clock.currentLyric.isNotBlank()) Text(clock.currentLyric, color = Accent,
                        fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!video) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            OverlayIcon(if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (state.isMuted) "取消靜音" else "靜音", viewModel::toggleMute)
                            IconButton(onClick = viewModel::markLoopPoint) {
                                Text(when {
                                    state.loopEndMs != null -> "A↔B"
                                    state.loopStartMs != null -> "A→?"
                                    else -> "A–B"
                                }, color = if (state.loopStartMs != null) Accent else TextPrimary,
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            RateButton(state, viewModel)
                            FavoriteButton(state, viewModel)
                            OverlayIcon(Icons.Default.MoreVert, "更多", viewModel::openSettings)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TimeLabel(clock.positionText)
                        ScrubBar(clock.progress, { viewModel.beginSeek(); viewModel.onUserActivity() },
                            viewModel::scrubTo, viewModel::endSeek, Modifier.weight(1f))
                        TimeLabel(clock.durationText)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        if (video) {
                            OverlayIcon(Icons.Default.LockOpen, "鎖定控制", viewModel::toggleLock)
                        } else {
                            IconButton(onClick = viewModel::toggleShuffle) {
                                Icon(Icons.Default.Shuffle, if (state.shuffle) "關閉隨機" else "隨機播放",
                                    tint = if (state.shuffle) Accent else Color.White)
                            }
                        }
                        OverlayIcon(Icons.Default.SkipPrevious, "上一首", viewModel::playPrevious)
                        CenterPlay(state.isPlaying, if (video || compactAudio) 50 else 66, viewModel::togglePlay)
                        OverlayIcon(Icons.Default.SkipNext, "下一首", viewModel::playNext)
                        if (video) {
                            OverlayIcon(if (state.chrome == ChromeMode.Fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                if (state.chrome == ChromeMode.Fullscreen) "離開全螢幕" else "全螢幕", viewModel::toggleFullscreen)
                        } else {
                            IconButton(onClick = viewModel::toggleRepeatOne) {
                                Icon(if (state.repeatOne) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                    if (state.repeatOne) "關閉單曲循環" else "單曲循環",
                                    tint = if (state.repeatOne) Accent else Color.White)
                            }
                        }
                    }
                    if (!video) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = onLyrics) {
                                Icon(Icons.Default.Lyrics, null, tint = TextPrimary)
                                Text("  歌詞", color = TextPrimary)
                            }
                            TextButton(onClick = { viewModel.showDock(SideDockPane.Playlist) }) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = TextPrimary)
                                Text("  播放佇列", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
        if (!state.isChromeVisible && !state.isControlsLocked && video) {
            ThinProgress(clock.progress, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
        }
        if (state.isControlsLocked) {
            IconButton(onClick = viewModel::toggleLock,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
                    .size(48.dp).clip(CircleShape).background(Color(0x99000000))) {
                Icon(Icons.Default.Lock, "解鎖控制", tint = TextPrimary)
            }
        }
        if (video && !state.isControlsLocked) {
            ZoomIndicator(zoom, state.isChromeVisible, viewModel::onUserActivity)
        }
        GestureHudLayer(state)
        FlashBanner(state.flashMessage, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ZoomIndicator(zoom: VideoZoomState, controlsVisible: Boolean, onActivity: () -> Unit) {
    var recentlyMoved by remember(zoom) { mutableStateOf(false) }
    LaunchedEffect(zoom.manipulating) {
        if (zoom.manipulating) {
            recentlyMoved = true
        } else if (recentlyMoved) {
            delay(700)
            recentlyMoved = false
        }
    }
    val percent = "${(zoom.scale * 100).roundToInt()}%"
    val reset = controlsVisible && zoom.scale > 1f && !zoom.manipulating
    if (!reset && !recentlyMoved) return
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 110.dp),
        contentAlignment = Alignment.BottomCenter) {
        if (reset) {
            TextButton(
                onClick = { zoom.setScale(1f); onActivity() },
                modifier = Modifier.background(Color(0xDF09141F), CircleShape),
            ) {
                Icon(Icons.Default.ZoomOutMap, null, tint = Accent, modifier = Modifier.size(20.dp))
                Text("  $percent  ·  還原大小 ", color = TextPrimary, fontSize = 14.sp)
            }
        } else {
            Text(percent, color = AccentGlow, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.background(Color(0xDF09141F), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun RateButton(state: PlayerUiState, viewModel: PlayerViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true; viewModel.showChrome(autoHide = false) }) {
            Text("${trimRate(state.playbackRate)}×", color = AccentGlow, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false; viewModel.onUserActivity() }) {
            listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                DropdownMenuItem(text = { Text("${trimRate(rate)}×", color = if (state.playbackRate == rate) Accent else TextPrimary) },
                    onClick = { expanded = false; viewModel.setPlaybackRate(rate); viewModel.onUserActivity() })
            }
        }
    }
}

@Composable
private fun FavoriteButton(state: PlayerUiState, viewModel: PlayerViewModel) {
    val item = state.current ?: return
    val liked = item.identityKey in state.favorites
    IconButton(onClick = { viewModel.toggleFavorite(item); viewModel.onUserActivity() }) {
        Icon(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            if (liked) "取消收藏" else "加入收藏", tint = if (liked) Accent else Color.White)
    }
}

@Composable
private fun CenterPlay(
    playing: Boolean,
    sizeDp: Int,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onTogglePlay,
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (playing) Color(0x66000000) else Accent)
            .border(1.5.dp, if (playing) TextPrimary else Accent, CircleShape),
    ) {
        Icon(
            imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (playing) "暫停" else "播放",
            tint = if (playing) Color.White else TextOnAccent,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun TimeLabel(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.widthIn(min = 40.dp),
    )
}

@Composable
private fun ScrubBar(
    progress: Float,
    onBegin: () -> Unit,
    onScrub: (Float) -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    if (!dragging) local = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(40.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onBegin()
                    onScrub(ratio)
                    onEnd()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        onBegin()
                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        local = ratio
                        onScrub(ratio)
                    },
                    onDragEnd = {
                        dragging = false
                        onEnd()
                    },
                    onDragCancel = {
                        dragging = false
                        onEnd()
                    },
                    onHorizontalDrag = { change, _ ->
                        val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        local = ratio
                        onScrub(ratio)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(3.dp)) {
            val trackH = size.height
            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                cornerRadius = CornerRadius(trackH, trackH),
                size = size,
            )
            val played = size.width * local.coerceIn(0f, 1f)
            if (played > 0f) {
                drawRoundRect(
                    color = Accent,
                    cornerRadius = CornerRadius(trackH, trackH),
                    size = Size(played, trackH),
                )
            }
            drawCircle(
                color = Color.White,
                radius = 6.dp.toPx(),
                center = Offset(played.coerceIn(0f, size.width), trackH / 2f),
            )
        }
    }
}

@Composable
private fun ThinProgress(progress: Float, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp),
    ) {
        drawRect(Color.White.copy(alpha = 0.22f))
        drawRect(
            color = Accent,
            size = Size(size.width * progress.coerceIn(0f, 1f), size.height),
        )
    }
}

@Composable
private fun GestureHudLayer(state: PlayerUiState) {
    when (val hud = state.gestureHud) {
        GestureHud.Hidden -> Unit
        is GestureHud.DoubleTapSeek -> DoubleTapBurst(hud)
        is GestureHud.SeekPreview -> SeekPreviewChip(hud)
        is GestureHud.Volume -> LevelHud(hud.value, brightness = false)
        is GestureHud.Brightness -> LevelHud(hud.value, brightness = true)
        GestureHud.SpeedBoost -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Text(
                    "2.0× 加速",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun DoubleTapBurst(hud: GestureHud.DoubleTapSeek) {
    val align = if (hud.zone == TapZone.Left) Alignment.CenterStart else Alignment.CenterEnd
    val icon = if (hud.zone == TapZone.Left) Icons.Filled.FastRewind else Icons.Filled.FastForward
    Box(Modifier.fillMaxSize(), contentAlignment = align) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.42f)
                .background(
                    Brush.horizontalGradient(
                        if (hud.zone == TapZone.Left) {
                            listOf(Color(0x66FFFFFF), Color.Transparent)
                        } else {
                            listOf(Color.Transparent, Color(0x66FFFFFF))
                        },
                    ),
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            Text("${hud.totalSeconds} 秒", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SeekPreviewChip(hud: GestureHud.SeekPreview) {
    val forward = hud.deltaSeconds >= 0
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.width(218.dp).background(Color(0xE509141F), RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(if (forward) Icons.Filled.FastForward else Icons.Filled.FastRewind, null, tint = Accent)
                Text(if (forward) "快轉" else "倒轉", color = AccentGlow, fontSize = 14.sp)
                Text(PlayerGestureMath.formatSignedSeconds(hud.deltaSeconds), color = Accent,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(MediaMetadata.formatDuration(hud.positionMs), color = Color.White,
                    fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("/ ${MediaMetadata.formatDuration(hud.durationMs)}", color = TextSecondary, fontSize = 14.sp)
            }
            val progress = hud.positionMs.toFloat() / hud.durationMs.coerceAtLeast(1)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .24f))) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Accent))
            }
        }
    }
}

@Composable
private fun LevelHud(value: Float, brightness: Boolean) {
    val icon = when {
        brightness -> Icons.Filled.BrightnessHigh
        value == 0f -> Icons.AutoMirrored.Filled.VolumeOff
        value < .5f -> Icons.AutoMirrored.Filled.VolumeDown
        else -> Icons.AutoMirrored.Filled.VolumeUp
    }
    val level = value.coerceIn(0f, 1f)
    val tint = if (brightness) Color(0xFFFFD579) else Accent
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
        contentAlignment = if (brightness) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        val trackHeight = (maxHeight * .43f - 80.dp).coerceIn(40.dp, 132.dp)
        Column(
            Modifier.width(60.dp).background(Color(0xE509141F), RoundedCornerShape(30.dp)).padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(icon, if (brightness) "亮度" else "音量", tint = tint, modifier = Modifier.size(22.dp))
            Box(Modifier.width(7.dp).height(trackHeight).clip(CircleShape).background(Color.White.copy(alpha = .22f)),
                contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(level).background(tint))
            }
            Text("${(level * 100).roundToInt()}%", color = Color.White,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun FlashBanner(message: String, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = message.isNotBlank(),
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        Text(
            text = message,
            color = Color.White,
            fontSize = 13.sp,
            modifier = Modifier
                .statusBarsPadding()
                .padding(top = 56.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xCC111111))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun OverlayIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

private fun trimRate(rate: Float): String {
    return if (rate == rate.toLong().toFloat()) rate.toLong().toString()
    else "%.2f".format(rate).trimEnd('0').trimEnd('.')
}
