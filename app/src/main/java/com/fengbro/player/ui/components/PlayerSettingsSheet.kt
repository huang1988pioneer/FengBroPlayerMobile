package com.fengbro.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import com.fengbro.player.core.gesture.PlayerGestureMath
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.ScreenRotation
import com.fengbro.player.ui.rememberPlayerWindowSpec
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.BgPanel
import com.fengbro.player.ui.theme.BorderSubtle
import com.fengbro.player.ui.theme.TextMuted
import com.fengbro.player.ui.theme.TextOnAccent
import com.fengbro.player.ui.theme.TextPrimary
import com.fengbro.player.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerSettingsSheet(
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onRate: (Float) -> Unit,
    onToggleFill: () -> Unit,
    zoom: VideoZoomState,
    onRotation: (ScreenRotation) -> Unit,
    onTracks: (Int) -> Unit,
    onLock: () -> Unit,
    onClearSubtitle: () -> Unit,
    onOpenLyric: () -> Unit,
    onClearLyric: () -> Unit,
    onDiagnostics: () -> Unit,
    onToggleInfo: () -> Unit,
    onEnterPip: () -> Unit,
    onStop: () -> Unit,
    onQueue: () -> Unit,
    onFavorite: () -> Unit,
    onOpenFile: () -> Unit,
    onQueueFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenStream: () -> Unit,
) {
    val spec = rememberPlayerWindowSpec()
    val context = LocalContext.current
    var page by remember(state.current?.id) { mutableStateOf(SettingsPage.Tools) }
    val body: @Composable () -> Unit = {
        if (page != SettingsPage.Tools) {
            val guide = page == SettingsPage.Guide
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { page = SettingsPage.Tools }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回更多選單", tint = TextPrimary)
                    }
                    Text(if (guide) "手勢操作" else "畫面設定", Modifier.weight(1f), color = TextPrimary, fontSize = 19.sp)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "關閉", tint = TextPrimary)
                    }
                }
                if (guide) GestureGuide() else {
                    Text("螢幕旋轉", color = TextSecondary, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ScreenRotation.entries.forEach { rotation ->
                            OptionChip(rotation.label, rotation == state.screenRotation) { onRotation(rotation) }
                        }
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Text("影片縮放", color = TextSecondary, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1f, 1.5f, 2f, 3f, 4f).forEach { scale ->
                            OptionChip(if (scale == 1f) "還原" else "${trimRate(scale)}×", scale == zoom.scale) {
                                zoom.setScale(scale)
                                onDismiss()
                            }
                        }
                    }
                    Text("雙指開合縮放影片，放大後用單指拖曳。", color = TextSecondary, fontSize = 14.sp)
                }
            }
        } else Column(Modifier.fillMaxWidth()) {
            val current = state.current
            if (current != null) {
                FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 4,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolButton(Icons.AutoMirrored.Filled.PlaylistPlay, "播放清單", onQueue)
                    if (state.isVideoStage) {
                        ToolButton(Icons.Default.AspectRatio, if (state.videoFill) "符合螢幕" else "填滿畫面", onToggleFill)
                        ToolButton(Icons.Default.Audiotrack, "音軌") { onTracks(C.TRACK_TYPE_AUDIO) }
                        ToolButton(Icons.Default.Subtitles, "字幕") { onTracks(C.TRACK_TYPE_TEXT) }
                        ToolButton(Icons.Default.TouchApp, "手勢操作") { page = SettingsPage.Guide }
                        ToolButton(Icons.Default.Lock, "鎖定控制", onLock)
                        ToolButton(Icons.Default.PictureInPictureAlt, "子母畫面", onEnterPip)
                        ToolButton(Icons.Default.Info, "影片資訊", onToggleInfo)
                    }
                    val liked = current.identityKey in state.favorites
                    ToolButton(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        if (liked) "取消收藏" else "加入收藏", onFavorite)
                    ToolButton(Icons.Default.AddCircleOutline, "加入檔案", onQueueFile)
                    ToolButton(Icons.Default.Share, "分享") { onDismiss(); shareMedia(context, current) }
                    if (state.isVideoStage) ToolButton(Icons.Default.ScreenRotation, "畫面設定") { page = SettingsPage.Display }
                }
                HorizontalDivider(Modifier.padding(vertical = 14.dp), color = BorderSubtle)
            }
            Text("播放速度", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                    OptionChip("${trimRate(rate)}×", state.playbackRate == rate) {
                        onRate(rate)
                        onDismiss()
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = BorderSubtle)
            if (state.isVideoStage && state.hasSubtitle) SheetRow("關閉字幕", onClearSubtitle)
            if (state.current != null) {
                SheetRow("載入歌詞…", onOpenLyric)
                if (state.hasLyrics) {
                    SheetRow("關閉歌詞", onClearLyric)
                }
            }
            SheetRow("播放診斷", onDiagnostics)
            if (current != null) SheetRow("停止播放並關閉背景服務", onStop)

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = BorderSubtle)
            Text("開啟", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
            SheetRow("開啟檔案…", onOpenFile)
            SheetRow("加入檔案到清單…", onQueueFile)
            SheetRow("開啟資料夾…", onOpenFolder)
            SheetRow("開啟網路串流…", onOpenStream)
        }
    }
    if (spec.useDialogSettings || spec.isCompactHeight) {
        PlayerPanel(onDismiss) { body() }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BgPanel,
            contentColor = TextPrimary,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 22.dp)) {
                body()
            }
        }
    }
}

private enum class SettingsPage { Tools, Guide, Display }

@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        shape = RoundedCornerShape(999.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Accent, selectedLabelColor = TextOnAccent,
            containerColor = BorderSubtle, labelColor = TextPrimary,
        ),
    )
}

@Composable
private fun GestureGuide() {
    GestureRow(Icons.Default.ZoomIn, "雙指縮放影片", "張開放大，捏合縮小，最多放大 4 倍")
    GestureRow(Icons.Default.OpenWith, "放大後拖曳", "單指移動畫面，點「還原大小」重設")
    GestureRow(Icons.Default.ScreenRotation, "旋轉螢幕", "點旋轉鍵切換直向與橫向")
    GestureRow(Icons.Default.SwapHoriz, "向左倒轉，向右快轉", "滑動預覽時間，放開後跳轉")
    GestureRow(Icons.Default.BrightnessHigh, "左側上下滑動", "上滑調亮，下滑調暗")
    GestureRow(Icons.AutoMirrored.Filled.VolumeUp, "右側上下滑動", "上滑提高音量，下滑降低音量")
    HorizontalDivider(color = BorderSubtle)
    val seconds = PlayerGestureMath.DOUBLE_TAP_STEP_SECONDS
    Text("雙擊左右兩側可倒轉或快轉 ${seconds} 秒。雙擊中央播放或暫停，長按以 2 倍速播放。",
        color = TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
}

@Composable
private fun GestureRow(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).background(Accent.copy(alpha = .12f), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Accent)
        }
        Column {
            Text(title, color = TextPrimary, fontSize = 16.sp)
            Text(detail, color = TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SheetRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = TextPrimary,
        fontSize = 16.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
    )
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(70.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).background(BorderSubtle, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = TextPrimary)
        }
        Text(label, Modifier.padding(top = 4.dp), fontSize = 13.sp, color = TextPrimary)
    }
}

private fun trimRate(rate: Float): String {
    return if (rate == rate.toLong().toFloat()) rate.toLong().toString()
    else "%.2f".format(rate).trimEnd('0').trimEnd('.')
}
