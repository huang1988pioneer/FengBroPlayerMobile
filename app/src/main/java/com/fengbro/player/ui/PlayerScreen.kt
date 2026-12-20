package com.fengbro.player.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fengbro.player.core.model.ChromeMode
import com.fengbro.player.core.model.SideDockPane
import com.fengbro.player.ui.components.LibraryBrowser
import com.fengbro.player.ui.components.PlayerOverlay
import com.fengbro.player.ui.components.PlayerSettingsSheet
import com.fengbro.player.ui.components.PlayerStage
import com.fengbro.player.ui.components.PlaylistDock
import com.fengbro.player.ui.components.TrackMenu
import com.fengbro.player.ui.components.ResumeDialog
import com.fengbro.player.ui.components.VideoZoomState
import com.fengbro.player.ui.theme.Accent
import com.fengbro.player.ui.theme.BgApp
import com.fengbro.player.ui.theme.BgPanel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(viewModel: PlayerViewModel) {
    var trackMenu by remember { mutableStateOf<Int?>(null) }
    var lyricsOpen by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    val player by viewModel.playbackPlayer.collectAsStateWithLifecycle()
    val spec = rememberPlayerWindowSpec()
    val zoom = remember(state.current?.id, state.videoFill) { VideoZoomState() }
    val sidePlaylist = spec.useSidePlaylist && state.isPlaylistVisible && !state.isInPictureInPicture
    val sheetPlaylist = !spec.useSidePlaylist && state.isPlaylistVisible && !state.isInPictureInPicture
    val afterPick: () -> Unit = {
        if (!spec.keepPlaylistOpenOnSelect) viewModel.closePlaylist()
    }

    val openMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.importUris(uris, selectFirst = true) }

    val queueMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> viewModel.importUris(uris, selectFirst = false) }

    val openFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let(viewModel::importFolder) }

    val openSubtitle = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::attachSubtitle) }

    val openLyric = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::attachLyric) }

    val mediaAndSidecarTypes = arrayOf("audio/*", "video/*", "text/plain", "application/octet-stream")
    fun launchOpenMedia() = openMedia.launch(mediaAndSidecarTypes)
    fun launchQueueMedia() = queueMedia.launch(mediaAndSidecarTypes)
    fun launchOpenFolder() = openFolder.launch(null)
    fun launchSubtitle() = openSubtitle.launch(arrayOf("application/*", "text/*", "*/*"))
    fun launchLyric() = openLyric.launch(arrayOf("text/*", "application/octet-stream", "*/*"))

    if (diagnostics && !state.isInPictureInPicture) {
        PlaybackReportDialog(state.current, player) { diagnostics = false }
    }
    if (!state.isInPictureInPicture && !diagnostics) state.localPlaybackError?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::dismissLocalError,
            title = { Text("無法播放本機檔案") },
            text = {
                Column {
                    Text(message)
                    TextButton(onClick = { diagnostics = true }) { Text("播放診斷") }
                    TextButton(onClick = {
                        viewModel.dismissLocalError()
                        state.current?.let(viewModel::selectMedia)
                    }) { Text("重新播放") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissLocalError()
                    launchOpenMedia()
                }) { Text("重新選取檔案") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissLocalError) { Text("關閉") }
            },
        )
    }

    BackHandler(enabled = shouldHandleBack(state)) {
        viewModel.consumeBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgApp),
    ) {
        val browserState = rememberSaveableStateHolder()
        if (state.browsing) {
            browserState.SaveableStateProvider("library") {
                LibraryBrowser(
                    state, viewModel, { launchOpenMedia() }, { launchOpenFolder() },
                    { viewModel.openNetworkDialog(true) },
                    Modifier.padding(end = if (sidePlaylist) spec.sidePaneWidthDp.dp else 0.dp),
                )
            }
        } else PlayerStage(
            state = state,
            clock = clock,
            player = player,
            zoom = zoom,
            onToggleChrome = viewModel::toggleChrome,
            onDoubleTap = viewModel::onDoubleTap,
            onLongPressStart = viewModel::startSpeedBoost,
            onLongPressEnd = viewModel::endSpeedBoost,
            onDragStart = viewModel::beginPlayerDrag,
            onDrag = viewModel::updatePlayerDrag,
            onDragEnd = viewModel::endPlayerDrag,
            gesturesEnabled = !state.isInPictureInPicture && !state.isControlsLocked,
            contentEndInsetDp = if (sidePlaylist) spec.sidePaneWidthDp else 0,
            modifier = Modifier.fillMaxSize(),
        )

        if (!state.browsing && !state.isInPictureInPicture) PlayerOverlay(
            state = state,
            clock = clock,
            spec = spec,
            zoom = zoom,
            viewModel = viewModel,
            onTracks = { trackMenu = it; viewModel.showChrome(autoHide = false) },
            onLyrics = { if (state.hasLyrics) lyricsOpen = true else launchLyric() },
            modifier = Modifier
                .fillMaxSize()
                .padding(end = if (sidePlaylist) spec.sidePaneWidthDp.dp else 0.dp),
        )

        if (sidePlaylist) {
            PlaylistDock(
                state = state,
                onShowPane = viewModel::showDock,
                onSelect = {
                    viewModel.selectMedia(it)
                    afterPick()
                },
                onPlayRecent = {
                    viewModel.playRecent(it)
                    afterPick()
                },
                onRemoveItem = viewModel::removeFromPlaylist,
                onRemoveRecent = viewModel::removeRecent,
                onRemoveStream = viewModel::removeStream,
                onClear = viewModel::clearDock,
                onAutoPlay = viewModel::setAutoPlay,
                sidePane = true,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(spec.sidePaneWidthDp.dp)
                    .fillMaxHeight(),
            )
        }
    }

    if (!state.isInPictureInPicture) {
        trackMenu?.let { type ->
            TrackMenu(player, type, { launchSubtitle() }) {
                trackMenu = null
                viewModel.onUserActivity()
            }
        }
        if (lyricsOpen) {
            ModalBottomSheet(onDismissRequest = { lyricsOpen = false }, containerColor = BgPanel) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = spec.sheetMaxHeightDp.dp),
                ) {
                    item { TextButton(onClick = { lyricsOpen = false; launchLyric() }) { Text("載入其他歌詞") } }
                    items(state.lyrics.size) { index ->
                        val line = state.lyrics[index]
                        TextButton(onClick = {
                            if (clock.durationMs > 0) {
                                viewModel.beginSeek()
                                viewModel.scrubTo(line.timeMs.toFloat() / clock.durationMs)
                                viewModel.endSeek()
                            }
                            lyricsOpen = false
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(line.text, color = if (line.text == clock.currentLyric) Accent else Color.White)
                        }
                    }
                }
            }
        }
    }
    if (sheetPlaylist) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closePlaylist,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = !spec.isCompactHeight),
            containerColor = BgPanel,
        ) {
            PlaylistDock(
                state = state,
                onShowPane = viewModel::showDock,
                onSelect = {
                    viewModel.selectMedia(it)
                    afterPick()
                },
                onPlayRecent = {
                    viewModel.playRecent(it)
                    afterPick()
                },
                onRemoveItem = viewModel::removeFromPlaylist,
                onRemoveRecent = viewModel::removeRecent,
                onRemoveStream = viewModel::removeStream,
                onClear = viewModel::clearDock,
                onAutoPlay = viewModel::setAutoPlay,
                sidePane = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = spec.sheetMaxHeightDp.dp),
            )
        }
    }

    if (state.isSettingsVisible && !state.isInPictureInPicture) {
        PlayerSettingsSheet(
            state = state,
            onDismiss = viewModel::closeSettings,
            onRate = viewModel::setPlaybackRate,
            onToggleFill = viewModel::toggleVideoFill,
            zoom = zoom,
            onRotation = viewModel::setScreenRotation,
            onTracks = { type ->
                viewModel.closeSettings()
                trackMenu = type
                viewModel.showChrome(autoHide = false)
            },
            onLock = viewModel::toggleLock,
            onClearSubtitle = {
                viewModel.clearSubtitle()
                viewModel.closeSettings()
            },
            onOpenLyric = {
                viewModel.closeSettings()
                launchLyric()
            },
            onClearLyric = {
                viewModel.clearLyric()
                viewModel.closeSettings()
            },
            onDiagnostics = {
                viewModel.closeSettings()
                diagnostics = true
            },
            onToggleInfo = {
                viewModel.toggleMediaInfo()
                viewModel.closeSettings()
            },
            onEnterPip = {
                viewModel.closeSettings()
                viewModel.enterPictureInPicture()
            },
            onQueue = {
                viewModel.closeSettings()
                viewModel.showDock(SideDockPane.Playlist)
            },
            onFavorite = { state.current?.let(viewModel::toggleFavorite) },
            onStop = {
                viewModel.stopMedia()
                viewModel.closeSettings()
            },
            onOpenFile = {
                viewModel.closeSettings()
                launchOpenMedia()
            },
            onQueueFile = {
                viewModel.closeSettings()
                launchQueueMedia()
            },
            onOpenFolder = {
                viewModel.closeSettings()
                launchOpenFolder()
            },
            onOpenStream = {
                viewModel.closeSettings()
                viewModel.openNetworkDialog(true)
            },
        )
    }

    if (!state.isInPictureInPicture) state.resumeRequest?.let { request ->
        ResumeDialog(
            request,
            onContinue = { viewModel.chooseResume(request, fromStart = false) },
            onRestart = { viewModel.chooseResume(request, fromStart = true) },
            onCancel = viewModel::dismissResume,
        )
    }

    if (state.showNetworkDialog) {
        NetworkUrlDialog(
            initial = state.networkUrlDraft,
            onDismiss = viewModel::dismissNetworkDialog,
            onConfirm = viewModel::confirmNetworkUrl,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetworkUrlDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("開啟網路串流") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("https:// 或 YouTube / Bilibili 網址") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Accent,
                    cursorColor = Accent,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) {
                Text("播放", color = Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun shouldHandleBack(state: PlayerUiState): Boolean {
    if (state.isInPictureInPicture) return false
    return !state.browsing || state.isMediaInfoVisible || state.isControlsLocked ||
        state.isSettingsVisible ||
        state.isPlaylistVisible ||
        state.chrome == ChromeMode.Fullscreen
}
