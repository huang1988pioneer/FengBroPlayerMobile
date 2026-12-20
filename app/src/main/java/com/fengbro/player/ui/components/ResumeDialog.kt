package com.fengbro.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.fengbro.player.core.media.MediaMetadata
import com.fengbro.player.ui.ResumeRequest
import com.fengbro.player.ui.theme.*

@Composable
fun ResumeDialog(
    request: ResumeRequest,
    onContinue: () -> Unit,
    onRestart: () -> Unit,
    onCancel: () -> Unit,
) {
    val point = request.progress
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = RoundedCornerShape(24.dp), color = BgPanel) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, null, tint = Accent, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("繼續觀看？", Modifier.weight(1f), color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, "取消開啟", tint = TextSecondary)
                    }
                }
                Text(request.item.title, color = TextSecondary, fontSize = 15.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("上次播放至 ${MediaMetadata.formatDuration(point.positionMs)}",
                        color = AccentGlow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(MediaMetadata.formatDuration(point.durationMs), color = TextSecondary, fontSize = 14.sp)
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(BorderSubtle)) {
                    Box(Modifier.fillMaxWidth(point.fraction).fillMaxHeight().background(Accent))
                }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val button = Modifier.weight(1f).heightIn(min = 48.dp)
                    val padding = PaddingValues(horizontal = 6.dp, vertical = 10.dp)
                    TextButton(onClick = onRestart, modifier = button.background(BgElevated, CircleShape),
                        contentPadding = padding) {
                        Icon(Icons.Default.Replay, null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                        Text("從頭播放", color = TextPrimary, modifier = Modifier.padding(start = 4.dp))
                    }
                    Button(onClick = onContinue, modifier = button, contentPadding = padding,
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = TextOnAccent)) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Text("繼續播放", color = TextOnAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
