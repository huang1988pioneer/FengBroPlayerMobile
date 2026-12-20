package com.fengbro.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.fengbro.player.ui.theme.BgPanel
import com.fengbro.player.ui.theme.TextPrimary

@Composable
fun PlayerPanel(dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = dismiss),
            contentAlignment = Alignment.CenterEnd) {
            val panelWidth = minOf(360.dp, maxWidth * .9f)
            Column(Modifier.width(panelWidth).fillMaxHeight().background(BgPanel.copy(alpha = .94f))
                .clickable(interactionSource = null, indication = null) {}
                .verticalScroll(rememberScrollState()).padding(18.dp), content = content)
        }
    }
}

@Composable
fun TrackMenu(player: Player?, type: Int, loadSubtitle: () -> Unit, dismiss: () -> Unit) {
    var tracks by remember(player) { mutableStateOf(player?.currentTracks ?: Tracks.EMPTY) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(newTracks: Tracks) { tracks = newTracks }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    val title = if (type == C.TRACK_TYPE_AUDIO) "音軌" else "字幕"
    val disabled = player?.trackSelectionParameters?.disabledTrackTypes?.contains(type) == true
    fun choose(override: TrackSelectionOverride? = null, off: Boolean = false) {
        if (player != null) {
            val selection = player.trackSelectionParameters.buildUpon().clearOverridesOfType(type)
                .setTrackTypeDisabled(type, off)
            if (override != null) selection.setOverrideForType(override)
            player.trackSelectionParameters = selection.build()
        }
        dismiss()
    }
    PlayerPanel(dismiss) {
        Text(title, color = TextPrimary, fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
        var count = 0
        tracks.groups.filter { it.type == type }.forEach { group ->
            repeat(group.length) { index ->
                val format = group.getTrackFormat(index)
                val number = ++count
                val label = listOfNotNull(format.label ?: "$title #$number", format.language, format.sampleMimeType?.substringAfter('/'))
                    .joinToString(" · ")
                val supported = group.isTrackSupported(index)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(enabled = supported) { choose(TrackSelectionOverride(group.mediaTrackGroup, index)) },
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(group.isTrackSelected(index), onClick = null, enabled = supported)
                    Text(label, Modifier.padding(start = 12.dp), color = if (supported) TextPrimary else Color.Gray)
                }
            }
        }
        if (count == 0) Text("沒有內嵌$title", color = TextPrimary)
        TextButton(onClick = { choose() }) { Text("自動選擇") }
        TextButton(onClick = { choose(off = !disabled) }) { Text(if (disabled) "啟用$title" else "停用$title") }
        if (type == C.TRACK_TYPE_TEXT) {
            TextButton(onClick = { choose(); loadSubtitle() }) { Text("開啟字幕檔案…") }
        }
        TextButton(onClick = dismiss) { Text("關閉") }
    }
}
