package com.fengbro.player.ui

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.fengbro.player.FengBroApp
import com.fengbro.player.core.gesture.DragKind
import com.fengbro.player.core.gesture.PlayerGestureMath
import com.fengbro.player.core.gesture.TapZone
import com.fengbro.player.core.lyrics.LrcParser
import com.fengbro.player.core.media.MediaMetadata
import com.fengbro.player.core.media.StreamUris
import com.fengbro.player.core.model.ChromeMode
import com.fengbro.player.core.model.LrcLine
import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.core.model.MediaKind
import com.fengbro.player.core.model.RecentPlayEntry
import com.fengbro.player.core.model.SideDockPane
import com.fengbro.player.core.playlist.PlaylistManager
import com.fengbro.player.core.store.VideoProgress
import com.fengbro.player.data.VideoProgressStore
import com.fengbro.player.data.PlayerPreferences
import com.fengbro.player.playback.LocalMetadataReader
import com.fengbro.player.playback.PageStreamExtractor
import com.fengbro.player.playback.PlaybackConnection
import com.fengbro.player.playback.SidecarFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val playlist = PlaylistManager()
    private val mediaLibrary = FengBroApp.instance.mediaLibrary
    private val preferences = FengBroApp.instance.playerPreferences
    private var recentEntries: List<RecentPlayEntry> = emptyList()
    private var streamEntries: List<RecentPlayEntry> = emptyList()
    private var libraryReady = false
    private val progressStore = VideoProgressStore(application)
    private val engine = PlaybackConnection(application)
    val playbackPlayer: StateFlow<Player?> = engine.player

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    private val _clock = MutableStateFlow(PlaybackClock())
    val clock: StateFlow<PlaybackClock> = _clock.asStateFlow()

    private var startupCheck: Job? = null
    private var selectGeneration = 0
    private var isSeeking = false
    private var seekTarget = 0f
    private var playlistVisibleBeforeFs = true
    private var suppressChrome = false
    private var hideBarJob: Job? = null
    private var extractJob: Job? = null
    private var subtitleUri: String? = null
    private var subtitleOwner: String? = null
    private var subtitleSuppressedFor: String? = null
    private var flashJob: Job? = null
    private var hudClearJob: Job? = null
    private var stackResetJob: Job? = null
    private var stackedSeekSeconds = 0
    private var lastDoubleTapZone: TapZone? = null
    private var savedRateBeforeBoost = 1f
    private var activeDrag: DragKind? = null
    private var dragStartLevel = 0f
    private var dragStartVolume = 1f
    private var dragStartMs = 0L
    private var dragDurationMs = 0L
    var requestEnterPip: (() -> Unit)? = null

    private val playerListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            // File providers can return generic names and MIME types, even for MP4.
            val item = _ui.value.current ?: return
            if (!item.isLocalFile || item.kind == MediaKind.Video) return
            if (engine.player.value?.currentMediaItem?.mediaId != item.id) return
            if (!tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) return

            item.kind = MediaKind.Video
            item.subtitle = "本機影片"
            _ui.update { it.copy(activeKind = MediaKind.Video, statusDetail = item.subtitle) }
            persistPlaylist()
            recordRecent(item)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _ui.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                scheduleHideChrome()
            } else if (!_ui.value.isControlsLocked && engine.player.value?.playWhenReady != true) {
                // Buffering after a swipe should not bring back hidden controls.
                showChrome(autoHide = false)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            // A seek from the notification can happen while the clock ticker is paused.
            if (!isSeeking && reason == Player.DISCONTINUITY_REASON_SEEK) publishClockFromEngine()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onEndReached()
            if (playbackState == Player.STATE_READY) {
                val duration = engine.length
                if (duration > 0) {
                    _clock.update {
                        it.copy(durationText = MediaMetadata.formatDuration(duration))
                    }
                    _ui.update { state ->
                        val current = state.current ?: return@update state
                        if (current.duration == "--:--" || current.duration == "—:—") {
                            current.duration = MediaMetadata.formatDuration(duration)
                            persistPlaylist()
                        }
                        publishLists(state)
                    }
                }
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            if (_ui.value.current?.isLocalFile == true) {
                val message = when (error.errorCode) {
                    in 2000..2999 -> "無法讀取檔案，可能已移動或讀取權限已失效。請重新選取原始檔案。"
                    else -> "手機無法播放此檔案。請確認影片格式或選擇其他檔案。"
                }
                _ui.update { it.copy(isPlaying = false, localPlaybackError = message, flashMessage = "") }
                return
            }
            val message = "無法播放此媒體：${error.message ?: error.errorCodeName}"
            _ui.update {
                it.copy(
                    isPlaying = false,
                    statusMessage = message,
                    flashMessage = message,
                )
            }
        }
    }

    init {
        // Media session commands can arrive while the screen is locked.
        engine.onPlayNext = { skip(1, askToResume = false) }
        engine.onPlayPrevious = { skip(-1, askToResume = false) }
        engine.addListener(playerListener)
        refreshStores()
        viewModelScope.launch {
            mediaLibrary.migrateLegacy(
                File(application.filesDir, "recent.json"),
                File(application.filesDir, "recent-streams.json"),
                preferences,
            )
            val restored = mediaLibrary.loadPlaylist()
            if (restored.isNotEmpty()) playlist.importPrepared(restored, selectFirst = false)
            libraryReady = true
            mediaLibrary.replacePlaylist(playlist.snapshot)
            refreshStores()
        }
        viewModelScope.launch {
            mediaLibrary.recents.collect { entries ->
                recentEntries = entries
                refreshStores()
            }
        }
        viewModelScope.launch {
            mediaLibrary.streams.collect { entries ->
                streamEntries = entries
                refreshStores()
            }
        }
        viewModelScope.launch {
            preferences.favorites.collect { keys -> _ui.update { it.copy(favorites = keys) } }
        }
        viewModelScope.launch {
            // Subsequent writes originate here. Replaying them can rewind a newer gesture.
            val value = preferences.preferences.first()
            engine.volume = if (value.muted) 0f else value.volume
            engine.setRate(value.playbackRate)
            _ui.update {
                it.copy(
                    autoPlay = value.autoPlay,
                    volume = value.volume,
                    isMuted = value.muted,
                    playbackRate = value.playbackRate,
                    videoFill = value.videoFill,
                    screenBrightness = value.screenBrightness,
                )
            }
        }
        viewModelScope.launch {
            while (isActive) {
                tickClock()
                delay(200)
            }
        }
    }

    override fun onCleared() {
        engine.removeListener(playerListener)
        engine.release()
        requestEnterPip = null
        super.onCleared()
    }

    fun importUris(uris: List<Uri>, selectFirst: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val named = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    uri to LocalMetadataReader.displayName(
                        getApplication<Application>().contentResolver,
                        uri,
                    )
                }
            }
            if (named.size == 1 && MediaMetadata.isLyric(named.first().second) && _ui.value.current != null) {
                attachLyric(named.first().first)
                return@launch
            }
            val prepared = withContext(Dispatchers.IO) {
                val subtitleByStem = SidecarFiles.pairSubtitles(named)
                val lyricByStem = SidecarFiles.pairLyrics(named)
                named.mapNotNull { (uri, name) ->
                    if (MediaMetadata.isSubtitle(name) || MediaMetadata.isLyric(name)) {
                        persistRead(uri)
                        null
                    } else {
                        val stem = MediaMetadata.displayStem(name).lowercase()
                        buildLocalItem(uri, name, subtitleByStem[stem], lyricByStem[stem])
                    }
                }
            }
            val result = playlist.importPrepared(prepared, selectFirst)
            persistPlaylist()
            publishLists(_ui.value.copy(statusMessage = result.statusMessage))
            result.shouldSelect?.let { selectMedia(it) }
        }
    }

    fun importFolder(treeUri: Uri) {
        persistRead(treeUri)
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                val root = DocumentFile.fromTreeUri(getApplication(), treeUri)
                val (media, extras) = collectFolderEntries(root)
                val namedExtras = extras.map { it.uri to it.name.orEmpty() }
                val subtitleByStem = SidecarFiles.pairSubtitles(namedExtras)
                val lyricByStem = SidecarFiles.pairLyrics(namedExtras)
                (subtitleByStem.values + lyricByStem.values).forEach(::persistRead)
                media.mapNotNull { file ->
                    val name = file.name.orEmpty()
                    val stem = MediaMetadata.displayStem(name).lowercase()
                    buildLocalItem(file.uri, name, subtitleByStem[stem], lyricByStem[stem])
                }
            }
            if (files.isEmpty()) {
                _ui.update { it.copy(statusMessage = "此資料夾及子資料夾沒有支援的媒體檔") }
                return@launch
            }
            val result = playlist.importPrepared(files, selectFirst = true)
            persistPlaylist()
            publishLists(_ui.value.copy(statusMessage = result.statusMessage))
            result.shouldSelect?.let { selectMedia(it) }
        }
    }

    fun openNetworkDialog(playImmediately: Boolean = true) {
        _ui.update {
            it.copy(
                showNetworkDialog = true,
                networkPlayImmediately = playImmediately,
            )
        }
    }

    fun dismissNetworkDialog() {
        _ui.update { it.copy(showNetworkDialog = false, statusMessage = "已取消開啟網路串流") }
    }

    fun confirmNetworkUrl(raw: String) {
        _ui.update { it.copy(showNetworkDialog = false, networkUrlDraft = raw) }
        val playImmediately = _ui.value.networkPlayImmediately
        val result = playlist.addNetworkUrl(raw, playImmediately)
        val normalizedUrl = result.normalizedUrl
        if (normalizedUrl != null) {
            viewModelScope.launch {
                mediaLibrary.recordUrl(
                    normalizedUrl,
                    result.item?.title ?: normalizedUrl,
                    result.item?.kind ?: MediaKind.Video,
                    result.item?.format ?: "URL",
                )
            }
        }
        persistPlaylist()
        publishLists(_ui.value.copy(statusMessage = result.statusMessage))
        result.shouldSelect?.let { selectMedia(it) }
    }

    fun dismissLocalError() {
        _ui.update { it.copy(localPlaybackError = null) }
    }

    fun selectMedia(item: MediaItem) {
        playlist.endCollection()
        startItem(item)
    }

    fun videoProgress(item: MediaItem): VideoProgress? {
        val source = item.filePath ?: item.sourceUrl ?: return null
        return progressStore.read(progressStore.key(source))
    }

    fun clearVideoProgress(item: MediaItem) {
        val source = item.filePath ?: item.sourceUrl ?: return
        progressStore.save(progressStore.key(source), null)
    }

    private fun startItem(
        item: MediaItem,
        keepMini: Boolean = false,
        fullscreen: Boolean = false,
        askToResume: Boolean = true,
    ) {
        val state = _ui.value
        val current = engine.player.value
        val point = if (state.current?.identityKey == item.identityKey && state.isVideoStage &&
            current?.playbackState == Player.STATE_READY && current.isCurrentMediaItemSeekable &&
            !current.isCurrentMediaItemLive && current.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO) &&
            (current.currentMediaItem?.mediaId == item.id || item.isNetworkSource && StreamUris.needsExtraction(item.sourceUrl))) {
            VideoProgress.at(engine.time, engine.length)
        } else videoProgress(item)
        if (point != null && askToResume && !state.isInPictureInPicture) {
            // Keep the previous selection until the user chooses. Never start the new audio behind the dialog.
            startupCheck?.cancel()
            extractJob?.cancel()
            if (engine.hasMedia) engine.pause()
            _ui.update { it.copy(resumeRequest = ResumeRequest(item, point, fullscreen),
                isPlaying = false, isPlaylistVisible = false, isSettingsVisible = false) }
            return
        }
        playItem(item, keepMini, fullscreen, point?.positionMs ?: 0L)
    }

    fun chooseResume(request: ResumeRequest, fromStart: Boolean) {
        if (_ui.value.resumeRequest !== request) return
        if (fromStart) clearVideoProgress(request.item)
        playItem(request.item, fullscreen = request.fullscreen,
            startMs = if (fromStart) 0L else request.progress.positionMs)
    }

    fun dismissResume() {
        _ui.update { it.copy(resumeRequest = null) }
    }

    private fun playItem(item: MediaItem, keepMini: Boolean = false, fullscreen: Boolean = false, startMs: Long = 0) {
        startupCheck?.cancel()
        endPlayerDrag(cancelled = true)
        isSeeking = false
        extractJob?.cancel()
        val generation = ++selectGeneration
        markCurrent(item, keepMini && item.kind == MediaKind.Audio)
        if (fullscreen && _ui.value.chrome != ChromeMode.Fullscreen) applyChrome(ChromeMode.Fullscreen)
        _ui.update {
            it.copy(
                activeKind = item.kind,
                isPlaying = item.isPlayable,
            )
        }
        if (!item.isPlayable) {
            engine.stop()
            _ui.update { it.copy(statusMessage = "示範媒體（無檔案）：${item.title} — 請開啟本機檔案") }
            return
        }
        engine.volume = if (_ui.value.isMuted) 0f else _ui.value.volume
        engine.setRate(_ui.value.playbackRate)
        when {
            item.isLocalFile && item.filePath != null -> playLocal(item, generation, startMs)
            item.isNetworkSource && item.sourceUrl != null -> playNetwork(item, generation, startMs)
        }
        recordRecent(item)
    }

    fun toggleFavorite(item: MediaItem) {
        viewModelScope.launch { preferences.toggleFavorite(item.identityKey) }
    }

    fun markLoopPoint() {
        val state = _ui.value
        val position = engine.time
        if (state.loopEndMs != null) {
            _ui.update { it.copy(loopStartMs = null, loopEndMs = null) }
            flash("已取消 A–B 循環")
        } else if (engine.length <= 0) {
            flash("此媒體無法設定循環")
        } else if (state.loopStartMs == null) {
            _ui.update { it.copy(loopStartMs = position) }
            flash("起點 A · ${MediaMetadata.formatDuration(position)}，再按一次設定 B")
        } else if (position < state.loopStartMs + 500) {
            flash("終點 B 需在起點後至少半秒")
        } else {
            _ui.update { it.copy(loopEndMs = position) }
            flash("A–B 循環 · 再按一次取消")
        }
    }

    fun toggleShuffle() {
        _ui.update { it.copy(shuffle = !it.shuffle) }
    }

    fun toggleRepeatOne() {
        _ui.update { it.copy(repeatOne = !it.repeatOne, loopStartMs = null, loopEndMs = null) }
    }

    fun playLibraryItem(item: MediaItem) {
        val existing = playlist.findByIdentity(item.filePath, item.sourceUrl)
        when {
            existing != null -> selectMedia(existing)
            item.filePath != null -> importUris(listOf(Uri.parse(item.filePath)))
            else -> {
                playlist.add(item)
                persistPlaylist()
                selectMedia(item)
            }
        }
    }

    fun enqueue(item: MediaItem) {
        playlist.importPrepared(listOf(item), selectFirst = false)
        persistPlaylist()
        publishLists(_ui.value)
    }

    fun playCollection(items: List<MediaItem>, shuffle: Boolean, selected: MediaItem? = null) {
        if (items.isEmpty()) return
        playlist.prioritize(items)
        persistPlaylist()
        _ui.update { it.copy(shuffle = shuffle, repeatOne = false) }
        val first = selected ?: if (shuffle) items.random() else items.first()
        startItem(
            playlist.findByIdentity(first.filePath, first.sourceUrl) ?: first,
            fullscreen = first.kind == MediaKind.Video && first.videoWidth > first.videoHeight && first.videoHeight > 0,
        )
    }

    fun expandPlayer() {
        _ui.update { it.copy(minimized = false, isPlaylistVisible = false) }
        showChrome()
    }

    fun togglePlay() {
        if (_ui.value.resumeRequest != null) return
        val current = _ui.value.current
        if (current == null) {
            playlist.firstPlayable()?.let { selectMedia(it) }
            return
        }
        if (!current.isPlayable) {
            _ui.update { it.copy(isPlaying = !it.isPlaying) }
            return
        }
        if (engine.isPlaying) {
            startupCheck?.cancel()
            engine.pause()
            showChrome(autoHide = false)
            return
        }
        if (engine.hasMedia && engine.player.value?.playbackState != Player.STATE_IDLE &&
            engine.player.value?.playbackState != Player.STATE_ENDED) {
            engine.resume()
            engine.setRate(_ui.value.playbackRate)
            showChrome(autoHide = true)
        } else {
            startItem(current, keepMini = _ui.value.minimized)
        }
    }

    fun onAppBackgrounded() {
        if (_ui.value.current != null) engine.refreshNotification()
    }

    fun stopMedia() {
        startupCheck?.cancel()
        engine.stop()
        engine.stopService()
        _clock.update { PlaybackClock(durationText = _ui.value.current?.duration ?: "00:00") }
        _ui.update {
            it.copy(
                isPlaying = false,
                statusMessage = it.current?.let { media -> "已停止：${media.title}" } ?: "已停止",
            )
        }
    }

    fun playPrevious() = skip(-1, askToResume = true)

    fun playNext() = skip(1, askToResume = true)

    private fun skip(direction: Int, askToResume: Boolean) {
        if (playlist.isEmpty) return
        val state = _ui.value
        val index = playlist.indexOf(state.current)
        val from = if (direction < 0) index.coerceAtLeast(0) else index
        val next = playlist.findPlayable(from, direction, shuffle = direction > 0 && state.shuffle)
        if (next == null) {
            stopMedia()
            _ui.update { it.copy(statusMessage = "清單中沒有可播放的媒體") }
        } else {
            startItem(next, keepMini = state.minimized, askToResume = askToResume)
        }
    }

    fun playRecent(entry: RecentPlayEntry) {
        val existing = playlist.findByIdentity(entry.filePath, entry.sourceUrl)
        if (existing != null) {
            selectMedia(existing)
            return
        }
        val item = entry.toMediaItem(playlist.size + 1)
        playlist.insert(0, item)
        persistPlaylist()
        publishLists(_ui.value)
        selectMedia(item)
    }

    fun removeRecent(entry: RecentPlayEntry) {
        (entry.filePath ?: entry.sourceUrl)?.let { progressStore.save(progressStore.key(it), null) }
        viewModelScope.launch { mediaLibrary.removeRecent(entry) }
        _ui.update { it.copy(statusMessage = "已自最近播放移除：${entry.title}") }
    }

    fun removeStream(entry: RecentPlayEntry) {
        viewModelScope.launch { mediaLibrary.removeStream(entry) }
        _ui.update { it.copy(statusMessage = "已自最近串流移除：${entry.title}") }
    }

    fun showDock(pane: SideDockPane) {
        _ui.update {
            it.copy(
                dockPane = pane,
                isPlaylistVisible = true,
                statusMessage = when (pane) {
                    SideDockPane.Playlist -> it.statusMessage
                    SideDockPane.Recent ->
                        if (it.recent.isEmpty()) "尚無最近播放紀錄" else "最近播放：${it.recent.size} 筆"
                    SideDockPane.Streams ->
                        if (it.streams.isEmpty()) "尚無網路串流播放紀錄" else "最近網路串流：${it.streams.size} 筆"
                },
            )
        }
    }

    fun togglePlaylist() {
        val next = !_ui.value.isPlaylistVisible
        _ui.update { it.copy(isPlaylistVisible = next, isSettingsVisible = if (next) false else it.isSettingsVisible) }
    }

    fun closePlaylist() {
        _ui.update { it.copy(isPlaylistVisible = false) }
    }

    fun openSettings() {
        _ui.update { it.copy(isSettingsVisible = true, isPlaylistVisible = false) }
        onUserActivity()
    }

    fun closeSettings() {
        _ui.update { it.copy(isSettingsVisible = false) }
    }

    fun clearDock() {
        when (_ui.value.dockPane) {
            SideDockPane.Recent -> {
                progressStore.clear()
                viewModelScope.launch { mediaLibrary.clearRecents() }
                _ui.update { it.copy(statusMessage = "已清除最近播放紀錄") }
            }
            SideDockPane.Streams -> {
                viewModelScope.launch { mediaLibrary.clearStreams() }
                _ui.update { it.copy(statusMessage = "已清除最近網路串流紀錄") }
            }
            SideDockPane.Playlist -> {
                engine.stop()
                playlist.clear()
                persistPlaylist()
                _clock.value = PlaybackClock()
                _ui.update {
                    it.copy(
                        current = null,
                        chrome = ChromeMode.Normal,
                        screenRotation = ScreenRotation.System,
                        activeKind = MediaKind.None,
                        isPlaying = false,
                        coverBytes = null,
                        lyrics = emptyList(),
                        hasLyrics = false,
                        statusDetail = "",
                        windowTitle = appName(),
                        statusMessage = "已清除播放清單",
                        playlistPositionText = "0 / 0",
                    )
                }
                publishLists(_ui.value)
            }
        }
    }

    fun setAutoPlay(value: Boolean) {
        _ui.update { it.copy(autoPlay = value) }
        savePreferences()
    }

    fun toggleMute() {
        val state = _ui.value
        val muted = !state.isMuted
        val level = state.volume.takeIf { it > 0f } ?: 1f
        engine.volume = if (muted) 0f else level
        _ui.update { it.copy(isMuted = muted, volume = level,
            statusMessage = if (muted) "已靜音" else "已取消靜音") }
        savePreferences()
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.25f, 4f)
        engine.setRate(clamped)
        _ui.update { it.copy(playbackRate = clamped, statusMessage = "播放速度 ${"%.2f".format(clamped)}×") }
        savePreferences()
        flash("速度 ${trimRate(clamped)}×")
    }

    fun toggleVideoFill() {
        val next = !_ui.value.videoFill
        _ui.update { it.copy(videoFill = next) }
        savePreferences()
        flash(if (next) "畫面填滿" else "原始比例")
    }

    fun seekRelative(seconds: Double) {
        if (_ui.value.current?.isPlayable != true) return
        engine.seekBySeconds(seconds)
        publishClockFromEngine()
    }

    fun beginSeek() {
        isSeeking = true
    }

    fun scrubTo(progress: Float) {
        val ratio = progress.coerceIn(0f, 1f)
        seekTarget = ratio
        val duration = engine.length.coerceAtLeast(_clock.value.durationMs)
        val positionMs = if (duration > 0) (duration * ratio).toLong() else 0L
        _clock.update {
            it.copy(
                progress = ratio,
                positionMs = positionMs,
                durationMs = if (duration > 0) duration else it.durationMs,
                positionText = MediaMetadata.formatDuration(positionMs),
            )
        }
    }

    fun endSeek() {
        if (isSeeking && _ui.value.current?.isPlayable == true) {
            engine.seekRatio(seekTarget.toDouble())
            _clock.update { it.copy(progress = seekTarget) }
        }
        isSeeking = false
    }

    fun setScreenRotation(rotation: ScreenRotation) {
        val state = _ui.value
        if (!state.isVideoStage || state.isControlsLocked || state.isInPictureInPicture) return
        _ui.update { it.copy(screenRotation = rotation, isSettingsVisible = false) }
        onUserActivity()
    }

    fun toggleFullscreen() {
        if (suppressChrome) return
        val next = if (_ui.value.chrome == ChromeMode.Fullscreen) ChromeMode.Normal else ChromeMode.Fullscreen
        applyChrome(next)
    }

    fun notifyExitedFullscreen() {
        if (_ui.value.chrome != ChromeMode.Fullscreen) return
        suppressChrome = true
        applyChrome(ChromeMode.Normal)
        suppressChrome = false
    }

    fun onUserActivity() {
        if (_ui.value.current == null || _ui.value.isControlsLocked) return
        showChrome(autoHide = _ui.value.isPlaying)
    }

    fun toggleChrome() {
        if (_ui.value.current == null) return
        if (_ui.value.isControlsLocked) {
            flash("控制已鎖定，點解鎖即可")
            return
        }
        if (_ui.value.isChromeVisible) hideChrome() else showChrome(autoHide = _ui.value.isPlaying)
    }

    fun showChrome(autoHide: Boolean = true) {
        if (_ui.value.isControlsLocked) return
        hideBarJob?.cancel()
        _ui.update { it.copy(isChromeVisible = true, isControlBarVisible = true) }
        if (autoHide) scheduleHideChrome()
    }

    fun hideChrome() {
        hideBarJob?.cancel()
        _ui.update { it.copy(isChromeVisible = false, isControlBarVisible = false) }
    }

    fun toggleLock() {
        val locked = !_ui.value.isControlsLocked
        hideBarJob?.cancel()
        _ui.update {
            it.copy(
                isControlsLocked = locked,
                gestureHud = GestureHud.Hidden,
                isChromeVisible = !locked,
                isControlBarVisible = !locked,
                isPlaylistVisible = if (locked) false else it.isPlaylistVisible,
                isSettingsVisible = if (locked) false else it.isSettingsVisible,
            )
        }
        flash(if (locked) "控制已鎖定" else "控制已解鎖")
    }

    fun onDoubleTap(zone: TapZone) {
        if (_ui.value.current == null || _ui.value.isControlsLocked) return
        if (zone == TapZone.Center) {
            togglePlay()
            return
        }
        if (lastDoubleTapZone != zone) stackedSeekSeconds = 0
        lastDoubleTapZone = zone
        stackedSeekSeconds += PlayerGestureMath.DOUBLE_TAP_STEP_SECONDS
        val step = PlayerGestureMath.DOUBLE_TAP_STEP_SECONDS.toDouble()
        seekRelative(if (zone == TapZone.Left) -step else step)
        _ui.update { it.copy(gestureHud = GestureHud.DoubleTapSeek(zone, stackedSeekSeconds)) }
        stackResetJob?.cancel()
        stackResetJob = viewModelScope.launch {
            delay(800)
            stackedSeekSeconds = 0
            lastDoubleTapZone = null
            clearHudIf { it is GestureHud.DoubleTapSeek }
        }
    }

    fun startSpeedBoost() {
        val current = _ui.value.current
        if (current?.isPlayable != true || _ui.value.isControlsLocked || _ui.value.isBoosting) return
        savedRateBeforeBoost = _ui.value.playbackRate
        engine.setRate(2f)
        hideChrome()
        _ui.update { it.copy(isBoosting = true, gestureHud = GestureHud.SpeedBoost) }
    }

    fun endSpeedBoost() {
        if (!_ui.value.isBoosting) return
        engine.setRate(savedRateBeforeBoost)
        _ui.update { it.copy(isBoosting = false, gestureHud = GestureHud.Hidden) }
        if (_ui.value.isAudioStage) showChrome() else scheduleHideChrome()
    }

    fun beginPlayerDrag(kind: DragKind) {
        val state = _ui.value
        if (state.current?.isPlayable != true || state.isControlsLocked || state.isInPictureInPicture) return
        if (kind == DragKind.Seek) {
            dragDurationMs = engine.length
            if (dragDurationMs <= 0 || engine.player.value?.isCurrentMediaItemSeekable != true) {
                flash("目前無法跳轉播放進度")
                return
            }
            dragStartMs = engine.time.coerceIn(0L, dragDurationMs)
            beginSeek()
        } else {
            dragStartVolume = state.volume
            dragStartLevel = when {
                kind == DragKind.Brightness -> state.screenBrightness
                state.isMuted -> 0f
                else -> state.volume
            }
        }
        activeDrag = kind
        hudClearJob?.cancel()
        hideBarJob?.cancel()
    }

    fun updatePlayerDrag(distance: Float, extent: Float) {
        when (activeDrag) {
            DragKind.Seek -> {
                val target = PlayerGestureMath.seekPositionMs(dragStartMs, distance, extent, dragDurationMs)
                scrubTo(target.toFloat() / dragDurationMs)
                val preview = GestureHud.SeekPreview(target, (target - dragStartMs) / 1000.0, dragDurationMs)
                _ui.update { it.copy(gestureHud = preview) }
            }
            DragKind.Volume -> {
                val level = PlayerGestureMath.level(dragStartLevel, distance, extent)
                engine.volume = level
                // Unmute to the level before the swipe, not the last near-silent frame.
                _ui.update {
                    val restore = dragStartLevel.takeIf { start -> start > 0f } ?: it.volume
                    it.copy(
                        volume = if (level == 0f) restore else level,
                        isMuted = level == 0f,
                        gestureHud = GestureHud.Volume(level),
                    )
                }
            }
            DragKind.Brightness -> {
                val level = PlayerGestureMath.level(dragStartLevel, distance, extent, minimum = .01f)
                _ui.update { it.copy(screenBrightness = level, gestureHud = GestureHud.Brightness(level)) }
            }
            null -> Unit
        }
    }

    fun endPlayerDrag(cancelled: Boolean) {
        val kind = activeDrag ?: return
        activeDrag = null
        if (kind == DragKind.Seek) {
            if (cancelled) {
                isSeeking = false
                if (_ui.value.current != null) publishClockFromEngine()
            } else {
                endSeek()
            }
        } else if (cancelled) {
            // If a second finger starts a pinch, undo the provisional one-finger adjustment.
            if (kind == DragKind.Brightness) {
                _ui.update { it.copy(screenBrightness = dragStartLevel) }
            } else {
                engine.volume = dragStartLevel
                _ui.update { it.copy(volume = dragStartVolume, isMuted = dragStartLevel == 0f) }
            }
        } else {
            savePreferences()
        }
        scheduleClearHud(if (cancelled) 0 else 700) {
            it is GestureHud.SeekPreview || it is GestureHud.Volume || it is GestureHud.Brightness
        }
        scheduleHideChrome()
    }

    fun returnToLibrary() {
        if (_ui.value.chrome == ChromeMode.Fullscreen) notifyExitedFullscreen()
        _ui.update { it.copy(isMediaInfoVisible = false, isPlaylistVisible = false) }
        consumeBack()
    }

    fun consumeBack(): Boolean {
        val state = _ui.value
        return when {
            state.isControlsLocked -> {
                toggleLock()
                true
            }
            state.isSettingsVisible -> {
                closeSettings()
                true
            }
            state.isPlaylistVisible -> {
                closePlaylist()
                true
            }
            state.isMediaInfoVisible -> {
                _ui.update { it.copy(isMediaInfoVisible = false) }
                true
            }
            state.chrome == ChromeMode.Fullscreen -> {
                notifyExitedFullscreen()
                true
            }
            state.current != null && state.isAudioStage && !state.minimized -> {
                hideBarJob?.cancel()
                isSeeking = false
                _ui.update { it.copy(minimized = true, gestureHud = GestureHud.Hidden) }
                engine.refreshNotification()
                true
            }
            state.current != null && !state.minimized -> {
                ++selectGeneration
                extractJob?.cancel()
                hideBarJob?.cancel()
                stopMedia()
                isSeeking = false
                playlist.snapshot.forEach { it.isCurrent = false }
                _clock.value = PlaybackClock()
                publishLists(_ui.value.copy(
                    current = null, activeKind = MediaKind.None, coverBytes = null,
                    screenRotation = ScreenRotation.System,
                    lyrics = emptyList(), hasLyrics = false, localPlaybackError = null,
                    hasSubtitle = false, subtitleName = "", gestureHud = GestureHud.Hidden,
                    windowTitle = appName(), statusDetail = "", statusMessage = "就緒",
                    isChromeVisible = true, isControlBarVisible = true,
                ))
                true
            }
            else -> false
        }
    }

    fun toggleMediaInfo() {
        if (!_ui.value.isVideoStage) return
        _ui.update { it.copy(isMediaInfoVisible = !it.isMediaInfoVisible) }
    }

    fun attachSubtitle(uri: Uri) {
        if (!_ui.value.isVideoStage) {
            _ui.update { it.copy(statusMessage = "字幕僅適用於影片播放模式") }
            return
        }
        persistRead(uri)
        subtitleUri = uri.toString()
        subtitleOwner = _ui.value.current?.identityKey
        subtitleSuppressedFor = null
        _ui.value.current?.sidecarSubtitleUri = subtitleUri
        persistPlaylist()
        val name = LocalMetadataReader.displayName(getApplication<Application>().contentResolver, uri)
        _ui.update { it.copy(hasSubtitle = true, subtitleName = name, statusMessage = "已載入字幕：$name") }
        flash("已載入字幕")
        _ui.value.current?.let { playItem(it, startMs = engine.time) }
    }

    fun clearSubtitle() {
        subtitleUri = null
        subtitleOwner = null
        subtitleSuppressedFor = _ui.value.current?.identityKey
        _ui.value.current?.sidecarSubtitleUri = null
        persistPlaylist()
        _ui.update { it.copy(hasSubtitle = false, subtitleName = "", statusMessage = "已關閉字幕") }
        flash("已關閉字幕")
        _ui.value.current?.let { if (it.kind == MediaKind.Video) playItem(it, startMs = engine.time) }
    }

    fun attachLyric(uri: Uri) {
        val current = _ui.value.current
        if (current == null) {
            _ui.update { it.copy(statusMessage = "請先開啟音樂或影片") }
            return
        }
        persistRead(uri)
        val lines = readLrc(uri)
        if (lines.isEmpty()) {
            _ui.update { it.copy(statusMessage = "無法讀取此歌詞檔，請選擇 .lrc 檔案") }
            return
        }
        current.sidecarLrcUri = uri.toString()
        persistPlaylist()
        _ui.update {
            it.copy(
                lyrics = lines,
                hasLyrics = true,
                statusMessage = "已載入歌詞：${LocalMetadataReader.displayName(getApplication<Application>().contentResolver, uri)}",
            )
        }
        _clock.update {
            it.copy(currentLyric = LrcParser.currentLine(lines, engine.time)?.text.orEmpty())
        }
        flash("已載入歌詞")
    }

    fun clearLyric() {
        _ui.value.current?.sidecarLrcUri = null
        persistPlaylist()
        _ui.update {
            it.copy(
                lyrics = emptyList(),
                hasLyrics = false,
                statusMessage = "已關閉歌詞",
            )
        }
        _clock.update { it.copy(currentLyric = "") }
    }

    fun removeFromPlaylist(item: MediaItem) {
        val wasCurrent = _ui.value.current?.id == item.id
        playlist.remove(item)
        persistPlaylist()
        if (wasCurrent) {
            val next = playlist.firstPlayable()
            if (next != null) selectMedia(next) else stopMedia().also {
                _ui.update { it.copy(current = null, activeKind = MediaKind.None, windowTitle = appName(),
                    chrome = ChromeMode.Normal, screenRotation = ScreenRotation.System) }
            }
        }
        publishLists(_ui.value.copy(statusMessage = "已自清單移除：${item.title}"))
    }

    fun handleIncoming(uri: Uri?, extraText: String?) {
        when {
            uri != null && (uri.scheme == "content" || uri.scheme == "file") ->
                importUris(listOf(uri), selectFirst = true)
            uri != null && (uri.scheme == "http" || uri.scheme == "https") ->
                confirmNetworkUrl(uri.toString())
            !extraText.isNullOrBlank() && StreamUris.tryNormalize(extraText) != null ->
                confirmNetworkUrl(extraText)
        }
    }

    private fun applyChrome(mode: ChromeMode) {
        if (mode == ChromeMode.Fullscreen) {
            playlistVisibleBeforeFs = _ui.value.isPlaylistVisible
            _ui.update {
                it.copy(
                    chrome = mode,
                    screenRotation = if (it.screenRotation == ScreenRotation.System) {
                        ScreenRotation.Landscape
                    } else it.screenRotation,
                    isPlaylistVisible = false,
                    isSettingsVisible = false,
                    isChromeVisible = true,
                    isControlBarVisible = true,
                )
            }
            onUserActivity()
        } else {
            hideBarJob?.cancel()
            _ui.update {
                it.copy(
                    chrome = mode,
                    screenRotation = ScreenRotation.System,
                    isPlaylistVisible = playlistVisibleBeforeFs,
                    isChromeVisible = true,
                    isControlBarVisible = true,
                )
            }
            scheduleHideChrome()
        }
    }

    private fun scheduleHideChrome() {
        hideBarJob?.cancel()
        if (_ui.value.isAudioStage || !_ui.value.isPlaying || _ui.value.isControlsLocked || isSeeking || activeDrag != null || _ui.value.isBoosting) return
        if (_ui.value.current == null) return
        hideBarJob = viewModelScope.launch {
            delay(3_000)
            if (!isSeeking && _ui.value.isPlaying && !_ui.value.isBoosting && !_ui.value.isControlsLocked) {
                _ui.update { it.copy(isChromeVisible = false, isControlBarVisible = false) }
            }
        }
    }

    private fun flash(message: String) {
        _ui.update { it.copy(flashMessage = message) }
        flashJob?.cancel()
        flashJob = viewModelScope.launch {
            delay(2_400)
            _ui.update { state ->
                if (state.flashMessage == message) state.copy(flashMessage = "") else state
            }
        }
    }

    private fun scheduleClearHud(delayMs: Long, predicate: (GestureHud) -> Boolean) {
        hudClearJob?.cancel()
        hudClearJob = viewModelScope.launch {
            delay(delayMs)
            clearHudIf(predicate)
        }
    }

    private fun clearHudIf(predicate: (GestureHud) -> Boolean) {
        _ui.update { state ->
            if (predicate(state.gestureHud)) state.copy(gestureHud = GestureHud.Hidden) else state
        }
    }

    private fun trimRate(rate: Float): String {
        return if (rate == rate.toLong().toFloat()) {
            rate.toLong().toString()
        } else {
            "%.2f".format(rate).trimEnd('0').trimEnd('.')
        }
    }

    private fun playLocal(item: MediaItem, generation: Int, startMs: Long) {
        val resolvedSubtitle = resolveSubtitle(item)
        engine.playUri(
            uri = item.filePath!!,
            subtitleUri = resolvedSubtitle,
            title = item.title,
            artist = item.subtitle,
            artwork = item.coverArt,
            mediaId = item.id,
            startMs = startMs,
            isVideo = item.kind == MediaKind.Video,
        )
        _ui.update {
            it.copy(
                isPlaying = true,
                statusMessage = if (!resolvedSubtitle.isNullOrBlank()) {
                    "正在播放：${item.title} · 同名字幕"
                } else {
                    "正在播放：${item.title}"
                },
            )
        }
        startupCheck = viewModelScope.launch {
            delay(8000)
            if (generation != selectGeneration || engine.time > 0 || _ui.value.localPlaybackError != null) return@launch
            val player = engine.player.value
            if (player?.playbackState == Player.STATE_READY && !player.playWhenReady) return@launch
            _ui.update { it.copy(isPlaying = false, localPlaybackError = "播放 8 秒後進度仍為 0:00，可重新播放或查看播放診斷。") }
            showChrome(autoHide = false)
        }
    }

    private fun playNetwork(item: MediaItem, generation: Int, startMs: Long) {
        val url = item.sourceUrl ?: return
        if (StreamUris.needsExtraction(url)) {
            _ui.update { it.copy(statusMessage = "正在解析網路串流（${PageStreamExtractor.serviceLabel(url)}）…") }
            extractJob = viewModelScope.launch {
                val resolved = PageStreamExtractor.resolve(url)
                if (generation != selectGeneration) return@launch
                if (resolved == null) {
                    _ui.update {
                        it.copy(
                            isPlaying = false,
                            statusMessage = "無法解析此網頁影片。請改貼可直接播放的媒體網址，或稍後再試。",
                        )
                    }
                    return@launch
                }
                applyNetworkMetadata(url, resolved.title, resolved.duration, resolved.uploader)
                engine.playResolved(
                    resolved.copy(pageUrl = url),
                    startMs = startMs,
                    preferVideo = item.kind == MediaKind.Video,
                    title = resolved.title,
                    artist = resolved.uploader,
                )
                _ui.update { it.copy(isPlaying = true, statusMessage = "正在播放：${resolved.title}") }
            }
            return
        }
        engine.playUri(
            uri = url,
            title = item.title,
            artist = item.subtitle,
            mediaId = item.id,
            startMs = startMs,
            isVideo = item.kind == MediaKind.Video,
        )
        _ui.update { it.copy(isPlaying = true, statusMessage = "正在播放網路媒體：${item.title}") }
    }

    private fun applyNetworkMetadata(sourceUrl: String, title: String, duration: String?, uploader: String?) {
        playlist.snapshot.filter { it.sourceUrl.equals(sourceUrl, ignoreCase = true) }.forEach { item ->
            item.title = title
            if (!uploader.isNullOrBlank()) item.subtitle = uploader
            if (!duration.isNullOrBlank()) item.duration = duration
        }
        viewModelScope.launch { mediaLibrary.updateMetadata(sourceUrl, title, duration, uploader) }
        persistPlaylist()
        _ui.update { state ->
            val current = state.current
            val nextTitle = if (current?.sourceUrl.equals(sourceUrl, ignoreCase = true)) {
                "$title — ${appName()}"
            } else {
                state.windowTitle
            }
            publishLists(
                state.copy(
                    windowTitle = nextTitle,
                    statusDetail = listOf(current?.format, uploader, if (current?.kind == MediaKind.Video) "影片" else "音樂")
                        .filter { !it.isNullOrBlank() }
                        .joinToString(" · "),
                ),
            )
        }
    }

    private fun markCurrent(item: MediaItem, minimized: Boolean) {
        playlist.snapshot.forEach { it.isCurrent = it.id == item.id }
        val lyrics = loadLyrics(item)
        _ui.update {
            it.copy(
                current = item,
                resumeRequest = null,
                screenRotation = if (it.current != null && it.isVideoStage && item.kind == MediaKind.Video) {
                    it.screenRotation
                } else ScreenRotation.System,
                chrome = if (it.current != null && item.kind == MediaKind.Video) it.chrome else ChromeMode.Normal,
                minimized = minimized,
                gestureHud = GestureHud.Hidden,
                loopStartMs = null,
                loopEndMs = null,
                localPlaybackError = null,
                flashMessage = "",
                windowTitle = "${item.title} — ${appName()}",
                statusDetail = listOf(item.format, item.bitrate, if (item.kind == MediaKind.Video) "影片" else "音樂")
                    .filter { part -> part.isNotBlank() }
                    .joinToString(" · "),
                coverBytes = item.coverArt,
                lyrics = lyrics,
                hasLyrics = lyrics.isNotEmpty(),
                activeKind = item.kind,
            )
        }
        _clock.update {
            PlaybackClock(durationText = item.duration.ifBlank { "00:00" })
        }
        showChrome(autoHide = true)
        publishLists(_ui.value)
    }

    private fun recordRecent(item: MediaItem) {
        viewModelScope.launch { mediaLibrary.record(item) }
    }

    private fun onEndReached() {
        _ui.update { it.copy(isPlaying = false) }
        if (_ui.value.resumeRequest != null) return
        if (_ui.value.repeatOne) {
            _ui.value.current?.let { playItem(it, keepMini = _ui.value.minimized) }
        } else if (_ui.value.autoPlay) skip(1, askToResume = false)
    }

    private fun tickClock() {
        if (isSeeking || !engine.isPlaying) return
        val state = _ui.value
        val end = state.loopEndMs
        val start = state.loopStartMs
        if (start != null && end != null && engine.time >= end && engine.length > 0) {
            engine.seekRatio(start.toDouble() / engine.length)
        }
        publishClockFromEngine()
    }

    private fun publishClockFromEngine() {
        val duration = engine.length
        val time = engine.time
        val lyric = LrcParser.currentLine(_ui.value.lyrics, time)?.text.orEmpty()
        _clock.update {
            it.copy(
                progress = engine.progressRatio(),
                positionText = MediaMetadata.formatDuration(time),
                durationText = if (duration > 0) MediaMetadata.formatDuration(duration) else it.durationText,
                currentLyric = lyric,
                positionMs = time,
                durationMs = if (duration > 0) duration else it.durationMs,
            )
        }
    }

    private fun publishLists(base: PlayerUiState): PlayerUiState {
        val current = base.current
        val index = playlist.indexOf(current)
        val next = base.copy(
            playlist = playlist.snapshot,
            recent = recentEntries,
            streams = streamEntries,
            playlistPositionText = if (playlist.isEmpty) {
                "0 / 0"
            } else {
                "${if (index >= 0) index + 1 else 0} / ${playlist.size}"
            },
        )
        _ui.value = next
        return next
    }

    private fun refreshStores() {
        _ui.update {
            it.copy(
                recent = recentEntries,
                streams = streamEntries,
                playlist = playlist.snapshot,
            )
        }
    }

    private fun persistPlaylist() {
        if (!libraryReady) return
        val snapshot = playlist.snapshot
        viewModelScope.launch { mediaLibrary.replacePlaylist(snapshot) }
    }

    private fun savePreferences() {
        val state = _ui.value
        val value = PlayerPreferences(
            autoPlay = state.autoPlay,
            volume = state.volume,
            muted = state.isMuted,
            playbackRate = state.playbackRate,
            videoFill = state.videoFill,
            screenBrightness = state.screenBrightness,
        )
        viewModelScope.launch { preferences.save(value) }
    }

    fun enterPictureInPicture() {
        if (!canEnterPip()) {
            flash("子母畫面僅適用於影片")
            return
        }
        requestEnterPip?.invoke()
    }

    fun canEnterPip(): Boolean = _ui.value.resumeRequest == null && !_ui.value.browsing && _ui.value.isVideoStage && _ui.value.current != null

    fun setInPictureInPicture(value: Boolean) {
        _ui.update {
            it.copy(
                isInPictureInPicture = value,
                isChromeVisible = if (value) false else it.isChromeVisible,
                isControlBarVisible = if (value) false else it.isControlBarVisible,
                isPlaylistVisible = if (value) false else it.isPlaylistVisible,
                isSettingsVisible = if (value) false else it.isSettingsVisible,
            )
        }
        if (!value && !_ui.value.isControlsLocked) {
            showChrome(autoHide = _ui.value.isPlaying)
        }
    }

    fun pipAspect(): Pair<Int, Int> {
        val item = _ui.value.current
        val width = item?.videoWidth ?: 0
        val height = item?.videoHeight ?: 0
        if (width <= 0 || height <= 0) return 16 to 9
        val max = 2.39
        var w = width.toDouble()
        var h = height.toDouble()
        if (w / h > max) w = h * max
        if (h / w > max) h = w * max
        return w.toInt().coerceAtLeast(1) to h.toInt().coerceAtLeast(1)
    }

    private fun appName(): String = getApplication<Application>().getString(com.fengbro.player.R.string.app_name)

    private fun resolveSubtitle(item: MediaItem): String? {
        if (item.kind != MediaKind.Video) return null
        if (subtitleSuppressedFor == item.identityKey) {
            subtitleUri = null
            subtitleOwner = null
            _ui.update { it.copy(hasSubtitle = false, subtitleName = "") }
            return null
        }
        if (subtitleOwner == item.identityKey && !subtitleUri.isNullOrBlank()) {
            return subtitleUri
        }
        val found = item.sidecarSubtitleUri
            ?: item.filePath?.let { path ->
                val uri = Uri.parse(path)
                SidecarFiles.findSubtitle(
                    getApplication(),
                    uri,
                    item.displayName,
                )?.also(::persistRead)?.toString()
            }
        if (found.isNullOrBlank()) {
            subtitleUri = null
            subtitleOwner = null
            _ui.update { it.copy(hasSubtitle = false, subtitleName = "") }
            return null
        }
        item.sidecarSubtitleUri = found
        subtitleUri = found
        subtitleOwner = item.identityKey
        val label = LocalMetadataReader.displayName(
            getApplication<Application>().contentResolver,
            Uri.parse(found),
        )
        _ui.update {
            it.copy(
                hasSubtitle = true,
                subtitleName = label,
                statusMessage = "已載入同名字幕：$label",
            )
        }
        flash("已載入同名字幕")
        return found
    }

    private fun loadLyrics(item: MediaItem): List<LrcLine> {
        val found = item.sidecarLrcUri
            ?: item.filePath?.let { path ->
                SidecarFiles.findLyric(
                    getApplication(),
                    Uri.parse(path),
                    item.displayName,
                )?.also(::persistRead)?.toString()
            }
        if (found.isNullOrBlank()) return emptyList()
        item.sidecarLrcUri = found
        val lines = readLrc(Uri.parse(found))
        if (lines.isNotEmpty()) {
            flash("已載入同名歌詞")
        }
        return lines
    }

    private fun readLrc(uri: Uri): List<LrcLine> {
        val bytes = runCatching {
            when (uri.scheme) {
                "file" -> uri.path?.let { File(it).takeIf { file -> file.isFile }?.readBytes() }
                else -> getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
        }.getOrNull()
        return if (bytes == null || bytes.isEmpty()) emptyList() else LrcParser.parseBytes(bytes)
    }

    private fun buildLocalItem(
        uri: Uri,
        nameHint: String? = null,
        pairedSubtitle: Uri? = null,
        pairedLyric: Uri? = null,
    ): MediaItem? {
        val resolver = getApplication<Application>().contentResolver
        val name = nameHint ?: LocalMetadataReader.displayName(resolver, uri)
        val path = uri.toString()
        persistRead(uri)
        val sidecar = pairedSubtitle?.also(::persistRead)?.toString()
            ?: SidecarFiles.findSubtitle(getApplication(), uri, name)?.also(::persistRead)?.toString()
        val lyric = pairedLyric?.also(::persistRead)?.toString()
            ?: SidecarFiles.findLyric(getApplication(), uri, name)?.also(::persistRead)?.toString()
        return when {
            MediaMetadata.isVideo(name) || resolver.getType(uri)?.startsWith("video/") == true -> {
                val info = LocalMetadataReader.readVideo(getApplication(), uri, name)
                MediaItem(
                    index = 0,
                    title = info.title,
                    subtitle = "本機影片 · ${info.format}",
                    duration = info.duration,
                    kind = MediaKind.Video,
                    filePath = path,
                    coverHue = MediaMetadata.hueFromPath(name),
                    format = info.format,
                    videoWidth = info.width,
                    videoHeight = info.height,
                    videoCodec = info.videoCodec,
                    persistableUri = path,
                    displayName = name,
                    sidecarSubtitleUri = sidecar,
                    sidecarLrcUri = lyric,
                )
            }
            MediaMetadata.isAudio(name) || resolver.getType(uri)?.startsWith("audio/") == true -> {
                val info = LocalMetadataReader.readAudio(getApplication(), uri, name)
                MediaItem(
                    index = 0,
                    title = info.title,
                    subtitle = info.artist,
                    duration = info.duration,
                    kind = MediaKind.Audio,
                    filePath = path,
                    coverHue = MediaMetadata.hueFromPath(name),
                    format = info.format,
                    bitrate = info.bitrate,
                    coverArt = info.coverArt,
                    persistableUri = path,
                    displayName = name,
                    sidecarLrcUri = lyric,
                )
            }
            else -> MediaItem(
                index = 0,
                title = MediaMetadata.displayStem(name),
                subtitle = "本機媒體",
                duration = "—:—",
                kind = MediaKind.Audio,
                filePath = path,
                coverHue = MediaMetadata.hueFromPath(name),
                format = MediaMetadata.extensionLabel(name),
                persistableUri = path,
                displayName = name,
                sidecarLrcUri = lyric,
            )
        }
    }

    private fun persistRead(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun collectFolderEntries(root: DocumentFile?): Pair<List<DocumentFile>, List<DocumentFile>> {
        if (root == null) return emptyList<DocumentFile>() to emptyList()
        val media = mutableListOf<DocumentFile>()
        val extras = mutableListOf<DocumentFile>()
        fun walk(dir: DocumentFile) {
            dir.listFiles().forEach { child ->
                val name = child.name.orEmpty()
                when {
                    child.isDirectory -> walk(child)
                    child.isFile && MediaMetadata.isSupportedMedia(name) -> media += child
                    child.isFile && (MediaMetadata.isSubtitle(name) || MediaMetadata.isLyric(name)) -> extras += child
                }
            }
        }
        if (root.isDirectory) walk(root) else if (root.isFile) {
            val name = root.name.orEmpty()
            if (MediaMetadata.isSupportedMedia(name)) media += root
            if (MediaMetadata.isSubtitle(name) || MediaMetadata.isLyric(name)) extras += root
        }
        return media.sortedBy { it.name.orEmpty().lowercase() } to extras
    }
}
