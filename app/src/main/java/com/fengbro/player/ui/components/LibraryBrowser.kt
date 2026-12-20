package com.fengbro.player.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.fengbro.player.core.media.MediaMetadata
import com.fengbro.player.core.store.VideoProgress
import com.fengbro.player.core.model.MediaItem
import com.fengbro.player.core.model.MediaKind
import com.fengbro.player.core.model.SideDockPane
import com.fengbro.player.data.DeviceLibrary
import com.fengbro.player.data.LibraryEntry
import com.fengbro.player.ui.PlayerUiState
import com.fengbro.player.ui.PlayerViewModel
import com.fengbro.player.ui.theme.Accent

private val Blue = Color(0xFF146BD9)
private val Ink = Color(0xFF152339)
private val Muted = Color(0xFF627187)
private val Mist = Color(0xFFF1F5FA)
private val libraryColors = lightColorScheme(primary = Blue, onSurface = Ink, surface = Color.White,
    background = Color.White, onSurfaceVariant = Muted, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, secondaryContainer = Color(0xFFDBEBFF), onSecondaryContainer = Blue)

private enum class LibraryTab(val title: String, val icon: ImageVector) {
    Local("本機", Icons.Default.Folder),
    Music("音樂", Icons.Default.MusicNote),
    Transfer("傳輸", Icons.Default.SwapHoriz),
    Mine("我的", Icons.Default.AccountCircle),
}

private enum class SortMode(val title: String) {
    Name("名稱"), Date("修改時間"), Duration("長度"), Size("大小"),
}

private fun ordered(entries: List<LibraryEntry>, sort: SortMode, descending: Boolean): List<LibraryEntry> {
    val sorted = when (sort) {
        SortMode.Name -> entries.sortedBy { it.item.title.lowercase() }
        SortMode.Date -> entries.sortedBy { it.modified }
        SortMode.Duration -> entries.sortedBy { it.durationMs }
        SortMode.Size -> entries.sortedBy { it.size }
    }
    return if (descending) sorted.asReversed() else sorted
}

@Composable
fun LibraryBrowser(
    state: PlayerUiState,
    viewModel: PlayerViewModel,
    onFile: () -> Unit,
    onFolder: () -> Unit,
    onStream: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(LibraryTab.Local) }
    var musicPage by rememberSaveable { mutableIntStateOf(0) }
    var minePage by rememberSaveable { mutableIntStateOf(0) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var folders by rememberSaveable { mutableStateOf(true) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(SortMode.Name) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var layoutDialog by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var denied by remember { mutableStateOf(false) }
    val local = tab == LibraryTab.Local
    val music = tab == LibraryTab.Music
    val scan = local || (music && musicPage != 1) || (tab == LibraryTab.Mine && minePage == 1)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    val send = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val audio = context.contentResolver.getType(uri)?.startsWith("audio/") == true
            shareMedia(context, MediaItem(index = 0, title = "媒體", filePath = uri.toString(),
                kind = if (audio) MediaKind.Audio else MediaKind.Video))
        }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        denied = !DeviceLibrary.allowed(context, local)
        revision++
    }
    val limited = remember(revision, local) {
        local && android.os.Build.VERSION.SDK_INT >= 34 && DeviceLibrary.allowed(context, true) &&
            context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_VIDEO) != android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val allowed = remember(revision, local) { DeviceLibrary.allowed(context, local) }
    val indexed by produceState(emptyList<LibraryEntry>(), revision, tab, scan) {
        if (!scan) {
            value = emptyList()
            return@produceState
        }
        value = try {
            when (tab) {
                LibraryTab.Mine -> DeviceLibrary.read(context, true) + DeviceLibrary.read(context, false)
                else -> DeviceLibrary.read(context, local)
            }
        } catch (_: SecurityException) {
            denied = true
            emptyList()
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, "媒體庫無法讀取，請改用開啟檔案", Toast.LENGTH_SHORT).show()
            emptyList()
        }
    }
    val recent = remember(state.recent) { state.recent.map { LibraryEntry(it.toMediaItem(0)) } }
    val streams = remember(state.streams) { state.streams.map { LibraryEntry(it.toMediaItem(0)) } }
    val queue = remember(state.playlist) {
        state.playlist.map { item ->
            val path = item.filePath?.let(Uri::parse)?.lastPathSegment.orEmpty()
            val parent = path.substringBeforeLast('/', "").substringAfter(':')
            LibraryEntry(item, parent.ifBlank { "已開啟的檔案" })
        }
    }
    val source = remember(tab, musicPage, minePage, indexed, queue, recent, streams, state.favorites) {
        when {
            tab == LibraryTab.Transfer -> streams
            tab == LibraryTab.Mine -> when (minePage) {
                0 -> recent
                1 -> (indexed + queue + recent).distinctBy { it.item.identityKey }
                    .filter { it.item.identityKey in state.favorites }
                else -> queue
            }
            music && musicPage == 1 -> queue.filter { it.item.kind == MediaKind.Audio }
            else -> {
                val kind = if (local) MediaKind.Video else MediaKind.Audio
                (indexed + queue).filter { it.item.isLocalFile && it.item.kind == kind }
                    .distinctBy { it.item.identityKey }
            }
        }
    }
    val grouped = local && folders || music && musicPage >= 2
    fun groupKey(entry: LibraryEntry) = when {
        music && musicPage == 2 -> entry.album
        music && musicPage == 3 -> entry.item.subtitle.ifBlank { "未知演出者" }
        else -> entry.folder
    }
    val filtered = remember(source, query, group, sort, descending, tab, musicPage) {
        val results = source.filter { entry ->
            (group == null || groupKey(entry) == group) &&
                (query.isBlank() || entry.item.title.contains(query, true) ||
                    entry.item.subtitle.contains(query, true) || groupKey(entry).contains(query, true))
        }
        when {
            music && musicPage == 1 -> if (descending) results.asReversed() else results
            local || music -> ordered(results, sort, descending)
            else -> results
        }
    }
    val showGroups = grouped && group == null && query.isBlank()
    val groups = remember(showGroups, filtered, tab, musicPage, sort, descending) {
        if (!showGroups) emptyList() else {
            val pairs = filtered.groupBy(::groupKey).toList()
            if (sort != SortMode.Name) pairs else pairs.sortedBy { it.first.lowercase() }
                .let { if (descending) it.asReversed() else it }
        }
    }
    val title = group?.substringAfterLast('/') ?: when {
        local -> if (folders) "資料夾" else "影片"
        else -> tab.title
    }
    fun closeSearch() { search = false; query = "" }
    fun tabTo(next: LibraryTab) {
        closeSearch()
        group = null
        tab = next
    }
    fun goBack() {
        when {
            search -> closeSearch()
            group != null -> group = null
            else -> tabTo(LibraryTab.Local)
        }
    }
    BackHandler(!state.isPlaylistVisible && !state.isSettingsVisible &&
        (search || group != null || !local)) { goBack() }

    MaterialTheme(colorScheme = libraryColors, typography = Typography()) {
        if (layoutDialog) {
            LayoutOptions(folders, grid, sort, descending, local, { layoutDialog = false }) { f, g, s, d ->
                if (folders != f) group = null
                folders = f
                grid = g
                sort = s
                descending = d
                layoutDialog = false
            }
        }
        if (denied && !allowed) {
            AlertDialog(
                onDismissRequest = { denied = false },
                title = { Text("選擇媒體來源") },
                text = { Text("可以單獨開啟檔案，或到系統設定允許瀏覽手機媒體。") },
                confirmButton = {
                    TextButton(onClick = { denied = false; onFile() }) { Text("開啟檔案") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        denied = false
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + context.packageName)))
                    }) { Text("系統設定") }
                },
            )
        }
        Column(modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color(0xFFE5F2FF), Color.White), endY = with(androidx.compose.ui.platform.LocalDensity.current) { 160.dp.toPx() },
        )).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (search || group != null) LibraryButton(Icons.AutoMirrored.Filled.ArrowBack, "返回", ::goBack)
                if (search) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus),
                        singleLine = true, cursorBrush = SolidColor(Blue), textStyle = TextStyle(color = Ink, fontSize = 17.sp),
                        decorationBox = { field ->
                            if (query.isEmpty()) Text("搜尋媒體檔案", color = Muted)
                            field()
                        })
                    LibraryButton(Icons.Default.Close, "清除搜尋") { if (query.isEmpty()) closeSearch() else query = "" }
                } else {
                    Text(title, Modifier.weight(1f).padding(start = 12.dp), color = Ink, fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (local && group == null) LibraryButton(
                        if (folders) Icons.Default.VideoLibrary else Icons.Default.Folder,
                        if (folders) "所有影片" else "依資料夾瀏覽",
                    ) { folders = !folders }
                    LibraryButton(Icons.Default.Search, "搜尋") { search = true }
                    if (local || music && musicPage != 1) LibraryButton(Icons.Default.DashboardCustomize, "檢視與排序") { layoutDialog = true }
                    else LibraryButton(Icons.Default.MoreVert, "更多", viewModel::openSettings)
                }
            }
            if (group == null && (music || tab == LibraryTab.Mine) && !search) {
                val tabs = if (music) listOf("曲目", "播放清單", "專輯", "演出者", "資料夾")
                    else listOf("最近播放", "我的收藏", "播放清單")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                    tabs.forEachIndexed { i, name ->
                        val active = i == if (music) musicPage else minePage
                        Column(Modifier.clickable { if (music) musicPage = i else minePage = i }.padding(horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(name, Modifier.padding(vertical = 12.dp), fontSize = 15.sp,
                                color = if (active) Blue else Muted, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            Box(Modifier.size(32.dp, 3.dp).background(if (active) Blue else Color.Transparent, CircleShape))
                        }
                    }
                }
            }
            val cells = if (grid && (local || music)) GridCells.Adaptive(148.dp) else GridCells.Fixed(1)
            val tile = grid && (local || music)
            val list = key(tab, musicPage, minePage, group, query, folders) { rememberLazyGridState() }
            val section = when {
                music && musicPage == 2 -> "專輯"
                music && musicPage == 3 -> "演出者"
                else -> "資料夾"
            }
            LazyVerticalGrid(cells, state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                if (local && group == null && !search) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Shortcut("開啟檔案", Icons.Default.VideoFile, Blue, Modifier.weight(1f), onFile)
                        Shortcut("資料夾", Icons.Default.CreateNewFolder, Color(0xFFDA8714), Modifier.weight(1f), onFolder)
                        Shortcut("串流", Icons.Default.Language, Color(0xFF009883), Modifier.weight(1f), onStream)
                        Shortcut("播放清單", Icons.AutoMirrored.Filled.PlaylistPlay, Color(0xFF8057D5), Modifier.weight(1f)) {
                            viewModel.showDock(SideDockPane.Playlist)
                        }
                        Shortcut("最近播放", Icons.Default.History, Color(0xFFDC5978), Modifier.weight(1f)) {
                            minePage = 0
                            tabTo(LibraryTab.Mine)
                        }
                    }
                }
                if (tab == LibraryTab.Transfer && !search) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(8.dp)) {
                        ActionRow(Icons.Default.Language, "開啟網路串流", "貼上影片或音樂網址", onStream)
                        ActionRow(Icons.Default.Share, "傳送檔案", "透過 Android 分享給其他裝置或 App") {
                            send.launch(arrayOf("video/*", "audio/*"))
                        }
                        Text("串流紀錄", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp))
                    }
                }
                if ((local || music && musicPage != 1) && (!allowed || limited) && group == null && !search) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        val kind = if (local) "影片" else "音樂"
                        ActionRow(if (local) Icons.Default.VideoLibrary else Icons.Default.LibraryMusic,
                            if (limited) "選取更多影片" else "瀏覽手機$kind",
                            if (limited) "目前僅能瀏覽已授權的影片" else "允許讀取$kind，或只開啟指定檔案") {
                            request.launch(DeviceLibrary.permissions(local))
                        }
                    }
                }
                if (filtered.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (showGroups) "${groups.size} 個$section" else "${filtered.size} 個項目", color = Muted, fontSize = 13.sp,
                            modifier = Modifier.weight(1f))
                        if (!showGroups && (music || local)) {
                            TextButton(onClick = { viewModel.playCollection(filtered.map { it.item }, music) }) {
                                Icon(if (music) Icons.Default.Shuffle else Icons.Default.PlayArrow, null, Modifier.size(19.dp))
                                Text(if (music) " 全部隨機" else " 全部播放")
                            }
                            LibraryButton(Icons.Default.SwapVert, "反轉排序") { descending = !descending }
                        }
                    }
                }
                if (showGroups) items(groups, key = { "group:" + it.first }) { (name, entries) ->
                    val symbol = when {
                        music && musicPage == 2 -> Icons.Default.Album
                        music && musicPage == 3 -> Icons.Default.Person
                        else -> Icons.Default.Folder
                    }
                    CollectionRow(name.substringAfterLast('/'), entries.size, symbol, tile) { group = name }
                } else items(filtered, key = { it.item.identityKey }) { entry ->
                    val media = entry.item
                    var progress by remember(media.identityKey, state.recent, revision) {
                        mutableStateOf(if (media.kind == MediaKind.Video) viewModel.videoProgress(media) else null)
                    }
                    MediaRow(media, tile, state.current?.identityKey == media.identityKey,
                        media.identityKey in state.favorites, progress, {
                            viewModel.clearVideoProgress(media)
                            progress = null
                        }, {
                            if (music || local) {
                                viewModel.playCollection(filtered.map { it.item }, shuffle = false, selected = media)
                            } else viewModel.playLibraryItem(media)
                        },
                        { viewModel.toggleFavorite(media) }, {
                            viewModel.enqueue(media)
                            Toast.makeText(context, "已在播放清單中", Toast.LENGTH_SHORT).show()
                        })
                }
                if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 42.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (search) Icons.Default.Search else tab.icon, null, Modifier.size(72.dp), Color(0xFFB3CDEA))
                        Text(when {
                            search -> "沒有符合的項目"
                            tab == LibraryTab.Mine && minePage == 1 -> "點選愛心即可收藏"
                            tab == LibraryTab.Transfer -> "尚無串流紀錄"
                            music && musicPage == 1 || tab == LibraryTab.Mine && minePage == 2 -> "播放清單是空的"
                            tab == LibraryTab.Mine -> "尚無播放紀錄"
                            local -> "尚未加入影片"
                            else -> "尚未加入音樂"
                        }, color = Muted, modifier = Modifier.padding(12.dp))
                        if (!search && tab != LibraryTab.Transfer) Button(onClick = onFile) { Text("開啟檔案") }
                    }
                }
            }
            if (state.current != null) MiniPlayer(state, viewModel)
            if (!search) {
                HorizontalDivider(color = Mist)
                Row(Modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically) {
                    LibraryTab.entries.forEach { dest ->
                        val tint = if (dest == tab) Blue else Muted
                        Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { tabTo(dest) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(dest.icon, null, Modifier.size(25.dp), tint)
                            Text(dest.title, fontSize = 12.sp, color = tint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryButton(icon: ImageVector, label: String, action: () -> Unit) {
    IconButton(onClick = action) { Icon(icon, label, tint = Ink) }
}

@Composable
private fun Shortcut(title: String, icon: ImageVector, tint: Color, modifier: Modifier, action: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = action).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).background(tint.copy(alpha = .11f), RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(25.dp), tint) }
        Text(title, Modifier.padding(top = 6.dp), color = Ink, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(16.dp))
        .background(Color(0xFFEDF5FF)).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(30.dp), Blue)
        Column(Modifier.weight(1f)) {
            Text(title, color = Blue, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 13.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Blue)
    }
}

@Composable
private fun EntryLabel(title: String, detail: String, modifier: Modifier, active: Boolean = false) {
    Column(modifier) {
        Text(title, color = if (active) Blue else Ink, fontSize = 16.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
        Text(detail, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CollectionRow(name: String, count: Int, icon: ImageVector, tile: Boolean, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(14.dp))
        .background(if (tile) Mist else Color.Transparent).clickable(onClick = onClick)
    val tint = Color(0xFF75B2F5)
    if (tile) {
        Column(modifier.padding(14.dp)) {
            Icon(icon, null, Modifier.size(58.dp), tint)
            EntryLabel(name, "$count 個項目", Modifier.fillMaxWidth())
        }
    } else {
        Row(modifier.padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(54.dp), tint)
            EntryLabel(name, "$count 個項目", Modifier.weight(1f).padding(horizontal = 12.dp))
            Icon(Icons.Default.ChevronRight, null, tint = Muted)
        }
    }
}

@Composable
private fun MediaRow(
    item: MediaItem, tile: Boolean, active: Boolean, favorite: Boolean,
    progress: VideoProgress?, clearProgress: () -> Unit,
    play: () -> Unit, toggleFavorite: () -> Unit, enqueue: () -> Unit,
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val video = item.kind == MediaKind.Video
    val art: @Composable () -> Unit = {
        Box((if (tile) Modifier.fillMaxWidth().aspectRatio(1.65f) else if (video) Modifier.size(98.dp, 60.dp)
            else Modifier.size(48.dp)).clip(RoundedCornerShape(8.dp))) {
            MediaArtwork(item, Modifier.fillMaxSize())
            if (progress != null) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = .6f))) {
                    Box(Modifier.fillMaxWidth(progress.fraction).fillMaxHeight().background(Accent))
                }
            }
            if (video) Text(item.duration, Modifier.align(Alignment.BottomEnd).padding(4.dp)
                .background(Color(0xB8000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
                color = Color.White, fontSize = 11.sp)
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = play)
        .padding(start = 7.dp, end = if (tile) 7.dp else 0.dp, top = 7.dp, bottom = 7.dp)) {
        if (tile) art()
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!tile) art()
            val detail = when {
                progress != null -> "上次播放至 ${MediaMetadata.formatDuration(progress.positionMs)}"
                video -> item.subtitle
                else -> listOf(item.subtitle, item.duration).filter(String::isNotBlank).joinToString(" · ")
            }
            EntryLabel(item.title, detail, Modifier.weight(1f).padding(start = if (tile) 0.dp else 12.dp), active)
            Box {
                LibraryButton(Icons.Default.MoreVert, "項目選單") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("播放") }, onClick = { menu = false; play() })
                    if (progress != null) DropdownMenuItem(text = { Text("清除播放進度") },
                        onClick = { menu = false; clearProgress() })
                    DropdownMenuItem(text = { Text("加入播放清單") }, onClick = { menu = false; enqueue() })
                    DropdownMenuItem(text = { Text(if (favorite) "取消收藏" else "加入收藏") },
                        onClick = { menu = false; toggleFavorite() })
                    DropdownMenuItem(text = { Text("分享") }, onClick = { menu = false; shareMedia(context, item) })
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(state: PlayerUiState, viewModel: PlayerViewModel) {
    val current = state.current ?: return
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val compact = maxWidth < 350.dp
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Ink)
                .padding(start = 7.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = viewModel::expandPlayer)
                    .semantics { contentDescription = "展開播放器" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MediaArtwork(current, Modifier.size(40.dp).clip(CircleShape))
                    CircularProgressIndicator(
                        progress = { clock.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(48.dp),
                        color = Accent,
                        strokeWidth = 2.dp,
                        trackColor = Color.White.copy(alpha = .24f),
                    )
                }
                Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp)) {
                    Text(current.title, color = Color.White, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
                    Text(
                        if (compact || clock.durationMs <= 0) clock.positionText
                        else "${clock.positionText} / ${clock.durationText}",
                        color = Color(0xFFC2D2E6), fontSize = 12.sp, maxLines = 1,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
            if (!compact) {
                IconButton(onClick = viewModel::playPrevious) {
                    Icon(Icons.Default.SkipPrevious, "上一首", tint = Color.White)
                }
            }
            IconButton(onClick = viewModel::togglePlay) {
                Icon(if (state.isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                    if (state.isPlaying) "暫停" else "播放", Modifier.size(40.dp), Accent)
            }
            IconButton(onClick = viewModel::playNext) {
                Icon(Icons.Default.SkipNext, "下一首", tint = Color.White)
            }
            IconButton(onClick = { viewModel.showDock(SideDockPane.Playlist) }) {
                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "播放佇列", tint = Color.White)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutOptions(
    folders: Boolean, grid: Boolean, sort: SortMode, descending: Boolean, local: Boolean,
    dismiss: () -> Unit, apply: (Boolean, Boolean, SortMode, Boolean) -> Unit,
) {
    var byFolder by remember { mutableStateOf(folders) }
    var tiles by remember { mutableStateOf(grid) }
    var mode by remember { mutableStateOf(sort) }
    var reverse by remember { mutableStateOf(descending) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("檢視與排序") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (local) {
                Text("檢視模式")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(byFolder, { byFolder = true }, { Text("資料夾") })
                    FilterChip(!byFolder, { byFolder = false }, { Text("所有影片") })
                }
            }
            Text("版面配置")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!tiles, { tiles = false }, { Text("清單") })
                FilterChip(tiles, { tiles = true }, { Text("網格") })
            }
            Text("排序")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SortMode.entries.forEach { entry ->
                    FilterChip(mode == entry, { mode = entry }, { Text(entry.title) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!reverse, { reverse = false }, { Text("遞增") })
                FilterChip(reverse, { reverse = true }, { Text("遞減") })
            }
        }
    }, confirmButton = {
        TextButton(onClick = { apply(byFolder, tiles, mode, reverse) }) { Text("完成") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}
