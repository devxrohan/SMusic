package com.devxrohan.smusic.ui.screens.library

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import com.devxrohan.smusic.ui.utils.isScrollingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.devxrohan.smusic.innertube.utils.parseCookieString
import com.devxrohan.smusic.LocalPlayerAwareWindowInsets
import com.devxrohan.smusic.LocalDownloadUtil
import com.devxrohan.smusic.LocalPlayerConnection
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.CONTENT_TYPE_HEADER
import com.devxrohan.smusic.constants.CONTENT_TYPE_PLAYLIST
import com.devxrohan.smusic.constants.GridItemSize
import com.devxrohan.smusic.constants.GridItemsSizeKey
import com.devxrohan.smusic.constants.GridThumbnailHeight
import com.devxrohan.smusic.constants.InnerTubeCookieKey
import com.devxrohan.smusic.constants.LibraryViewType
import com.devxrohan.smusic.constants.PlaylistSortDescendingKey
import com.devxrohan.smusic.constants.PlaylistSortType
import com.devxrohan.smusic.constants.PlaylistSortTypeKey
import com.devxrohan.smusic.constants.PlaylistViewTypeKey
import com.devxrohan.smusic.constants.YtmSyncKey
import com.devxrohan.smusic.db.entities.Playlist
import com.devxrohan.smusic.db.entities.PlaylistEntity
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.playback.PlaylistFolderTracks
import com.devxrohan.smusic.playback.queues.ListQueue
import com.devxrohan.smusic.playback.isReadyOffline
import com.devxrohan.smusic.playback.isPlaylistDownloadActive
import com.devxrohan.smusic.playback.isPlaylistPaused
import com.devxrohan.smusic.playback.togglePlaylistDownloads
import com.devxrohan.smusic.ui.component.CreatePlaylistDialog
import com.devxrohan.smusic.ui.component.GridMenuItem
import com.devxrohan.smusic.ui.component.LibraryPage
import com.devxrohan.smusic.ui.screens.playlist.PlaylistActions
import com.devxrohan.smusic.ui.screens.playlist.PlaylistDownloadButton
import com.devxrohan.smusic.ui.component.LibraryHeroFavoriteTile
import com.devxrohan.smusic.ui.component.LibraryPlaylistGridItem
import com.devxrohan.smusic.ui.component.LibraryPlaylistListItem
import com.devxrohan.smusic.ui.component.LocalMenuState
import com.devxrohan.smusic.ui.component.PlaylistGridItem
import com.devxrohan.smusic.ui.component.PlaylistListItem
import com.devxrohan.smusic.ui.component.SortHeader
import com.devxrohan.smusic.utils.rememberEnumPreference
import com.devxrohan.smusic.utils.rememberPreference
import com.devxrohan.smusic.viewmodels.LibraryPlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryPlaylistsScreen(
    navController: NavController,
    filterContent: @Composable () -> Unit,
    onLocalClick: () -> Unit = {},
    viewModel: LibraryPlaylistsViewModel = hiltViewModel(),
    initialTextFieldValue: String? = null,
    allowSyncing: Boolean = true,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    folderId: String? = null,

    ) {
    val spotifyViewModel: com.devxrohan.smusic.spotify.SpotifyLibraryViewModel = hiltViewModel()
    val spotifyPlaylists by spotifyViewModel.playlists.collectAsState()
    val spotifyRefreshing by spotifyViewModel.isRefreshing.collectAsState()
    val showSpotify by rememberPreference(com.devxrohan.smusic.spotify.ShowSpotifyPlaylistsKey, false)
    val menuState = LocalMenuState.current
    LocalHapticFeedback.current

    val coroutineScope = rememberCoroutineScope()

    var viewType by rememberEnumPreference(PlaylistViewTypeKey, LibraryViewType.GRID)
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        PlaylistSortTypeKey,
        PlaylistSortType.LAST_UPDATED
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        PlaylistSortDescendingKey,
        true
    )
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)

    val playlists by viewModel.allPlaylists.collectAsState()

    val importYouTubePlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = "Import from YouTube"
            ),
            songCount = 0,
            thumbnails = emptyList(),
        )

    var showYouTubeImportDialog by remember { mutableStateOf(false) }
    var showSpotifyImportDialog by remember { mutableStateOf(false) }
    // AI playlist generation: reuses SMusic's listening history (most
    // played / liked / recent) to prompt a user-configured AI provider, then resolves and saves
    // the suggestions as a real local playlist via AiRecommendationHelper.

    val lazyListState = rememberLazyListState()
    val playlistRowsState = rememberLazyListState()
    val folderRowsState = rememberLazyListState()
    val lazyGridState = rememberLazyGridState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }

    val (ytmSync) = rememberPreference(YtmSyncKey, true)
    val useYouTubeAccount = isLoggedIn

    LaunchedEffect(isLoggedIn, ytmSync) {
        if (ytmSync && useYouTubeAccount) {
            withContext(Dispatchers.IO) {
                viewModel.sync()
            }
        }
    }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            when (viewType) {
                LibraryViewType.LIST -> lazyListState.animateScrollToItem(0)
                LibraryViewType.GRID -> lazyGridState.animateScrollToItem(0)
            }
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing
        )
    }

    val shortcuts = listOf(
        Triple("Import YouTube playlist", R.drawable.youtube_logo, "import_yt"),
        Triple("Import Spotify playlist", R.drawable.spotify, "import_spotify"),
    )
    val visiblePlaylists = remember(playlists, spotifyPlaylists, showSpotify, sortType, sortDescending) {
        val local = playlists.filterNot { it.id.startsWith("SP:") }
        val connected = if (showSpotify) spotifyPlaylists.map { remote ->
            val saved = playlists.firstOrNull { it.id == "SP:${remote.id}" }
            Playlist(
                playlist = saved?.playlist?.copy(name = remote.name, remoteSongCount = remote.tracks?.total)
                    ?: PlaylistEntity(id = "SP:${remote.id}", name = remote.name, remoteSongCount = remote.tracks?.total),
                songCount = saved?.songCount ?: 0,
                thumbnails = remote.images.firstOrNull()?.url?.let(::listOf).orEmpty(),
            )
        } else emptyList()
        val merged = local + connected
        when (sortType) {
            PlaylistSortType.NAME -> merged.sortedBy { it.title.lowercase() }.let { if (sortDescending) it.reversed() else it }
            PlaylistSortType.SONG_COUNT -> merged.sortedBy { it.playlist.remoteSongCount ?: it.songCount }.let { if (sortDescending) it.reversed() else it }
            PlaylistSortType.LAST_UPDATED -> merged.sortedBy { it.playlist.lastUpdateTime }.let { if (sortDescending) it.reversed() else it }
        }
    }
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current
    var folderData by rememberPreference(PlaylistFoldersKey, "[]")
    val folders = remember(folderData) { readPlaylistFolders(folderData) }
    val selectedFolder = folders.firstOrNull { it.id == folderId }
    val rowHeight = (88 * LocalConfiguration.current.fontScale.coerceIn(1f, 2f)).dp
    val sectionHeight = rowHeight * 4 + 36.dp
    val displayedPlaylists = remember(folderId, folders, selectedFolder, visiblePlaylists) {
        if (folderId == null) {
            val groupedIds = folders.flatMapTo(hashSetOf()) { it.members }
            visiblePlaylists.filterNot { it.id in groupedIds }
        } else visiblePlaylists.filter { it.id in selectedFolder?.members.orEmpty() }
    }
    val summary = pluralStringResource(R.plurals.n_playlist, displayedPlaylists.size, displayedPlaylists.size)
    var folderJob by remember { mutableStateOf<Job?>(null) }
    var folderBusy by remember { mutableStateOf(false) }
    var showCreationMenu by remember { mutableStateOf(false) }
    var folderEditorId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = folders.firstOrNull { it.id == folderEditorId }
    var folderToDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistToAssign by rememberSaveable { mutableStateOf<String?>(null) }
    var preselectedPlaylist by rememberSaveable { mutableStateOf<String?>(null) }
    var folderTracks by remember(selectedFolder?.id, selectedFolder?.members, displayedPlaylists) {
        mutableStateOf<PlaylistFolderTracks?>(null)
    }
    val downloadUtil = LocalDownloadUtil.current
    val folderDownloads = if (selectedFolder == null) emptyMap() else downloadUtil.downloads.collectAsState().value

    LaunchedEffect(selectedFolder?.id, displayedPlaylists) {
        if (selectedFolder != null) {
            val cached = viewModel.loadFolderTracks(displayedPlaylists, allowNetwork = false)
            if (folderTracks == null) folderTracks = cached
        }
    }

    fun selectFolder(id: String) {
        navController.navigate("library/playlists/folder/$id")
    }

    fun removeFolder(id: String) {
        folderData = writePlaylistFolders(folders.filterNot { it.id == id })
        folderEditorId = null
        folderToDelete = null
        if (folderId == id) navController.navigateUp()
    }

    fun folderItems(playlistId: String): androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit = {
        GridMenuItem(icon = R.drawable.playlist_folder, title = R.string.playlist_add_to_folder) {
            menuState.dismiss()
            playlistToAssign = playlistId
        }
        if (selectedFolder != null && playlistId in selectedFolder.members) {
            GridMenuItem(icon = R.drawable.remove, title = R.string.playlist_remove_from_folder) {
                menuState.dismiss()
                folderData = writePlaylistFolders(folders.map { folder ->
                    if (folder.id == selectedFolder.id) folder.copy(members = folder.members - playlistId) else folder
                })
            }
        }
    }

    fun useFolder(folder: PlaylistFolder, download: Boolean) {
        if (folderJob?.isActive == true) return
        folderJob = coroutineScope.launch {
            folderBusy = true
            try {
                val result = folderTracks?.takeUnless { it.incomplete }
                    ?: viewModel.loadFolderTracks(displayedPlaylists)
                folderTracks = result
                if (download) {
                    togglePlaylistDownloads(
                        context, result.tracks, downloadUtil.downloads.value,
                        beforeDownload = viewModel::saveFolderTracksForDownload,
                        allowRemove = !result.incomplete,
                    )
                } else if (connection != null) {
                    val items = connection.service.filterPlaylistShuffleItems(result.tracks.map { it.toMediaItem() })
                    if (items.isEmpty()) {
                        Toast.makeText(context, "No playable tracks in this folder.", Toast.LENGTH_SHORT).show()
                    } else connection.playQueue(ListQueue(folder.name, items.shuffled()))
                }
                if (result.incomplete) {
                    Toast.makeText(context, "Some tracks could not be loaded.", Toast.LENGTH_SHORT).show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, "Could not load the folder.", Toast.LENGTH_SHORT).show()
            } finally {
                folderBusy = false
            }
        }
    }

    playlistToAssign?.let { playlistId ->
        PlaylistFolderPicker(
            folders = folders,
            playlistId = playlistId,
            onDismiss = { playlistToAssign = null },
            onPick = { selected ->
                folderData = writePlaylistFolders(folders.map { folder ->
                    if (folder.id == selected.id) folder.copy(members = folder.members + playlistId) else folder
                })
                playlistToAssign = null
            },
            onNewFolder = {
                preselectedPlaylist = playlistId
                playlistToAssign = null
                folderEditorId = ""
            },
        )
    }
    folderToDelete?.let { id ->
        folders.firstOrNull { it.id == id }?.let { folder ->
            AlertDialog(
                onDismissRequest = { folderToDelete = null },
                title = { Text("Delete folder?") },
                text = { Text("Playlists in ${folder.name} will stay in your library.") },
                dismissButton = { TextButton(onClick = { folderToDelete = null }) { Text("Cancel") } },
                confirmButton = { TextButton(onClick = { removeFolder(id) }) { Text("Delete") } },
            )
        }
    }
    if (folderEditorId != null) {
        PlaylistFolderEditor(
            folder = editing,
            playlists = visiblePlaylists,
            onDismiss = { folderEditorId = null; preselectedPlaylist = null },
            onSave = { updated ->
                val next = if (editing == null) folders + updated else folders.map { if (it.id == updated.id) updated else it }
                folderData = writePlaylistFolders(next)
                folderEditorId = null
                preselectedPlaylist = null
            },
            onDelete = editing?.let { folder -> { folderEditorId = null; folderToDelete = folder.id } },
            preselected = preselectedPlaylist,
        )
    }

    val pullRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }

    LibraryPage(
        title = selectedFolder?.name ?: stringResource(R.string.playlists),
        navController = navController,
        scrollBehavior = scrollBehavior,
        actions = {
            if (selectedFolder != null) {
                val tracks = folderTracks?.tracks.orEmpty()
                IconButton(onClick = { useFolder(selectedFolder, false) },
                    enabled = connection != null && displayedPlaylists.isNotEmpty() && !folderBusy) {
                    Icon(painterResource(R.drawable.shuffle), "Shuffle folder")
                }
                PlaylistDownloadButton(
                    PlaylistActions(
                        shuffle = {},
                        downloads = { useFolder(selectedFolder, true) },
                        ready = tracks.count { it.isReadyOffline(folderDownloads) },
                        total = tracks.size.takeIf { folderTracks?.incomplete == false },
                        hasCompletedDownload = tracks.any { folderDownloads[it.id]?.state == androidx.media3.exoplayer.offline.Download.STATE_COMPLETED },
                        downloading = tracks.any { folderDownloads[it.id]?.isPlaylistDownloadActive == true },
                        paused = tracks.any { folderDownloads[it.id]?.isPlaylistPaused == true },
                        working = folderBusy,
                    ),
                    enabled = displayedPlaylists.isNotEmpty(),
                    showRipple = false,
                )
                IconButton(onClick = { folderEditorId = selectedFolder.id }) {
                    Icon(painterResource(R.drawable.edit), "Edit folder")
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .pullToRefresh(
                        state = pullRefreshState,
                        isRefreshing = isRefreshing || spotifyRefreshing,
                        onRefresh = {
                            if (showSpotify) spotifyViewModel.refreshPlaylists()
                            if (ytmSync && allowSyncing && useYouTubeAccount) {
                                isRefreshing = true
                                coroutineScope.launch {
                                    viewModel.sync()
                                    isRefreshing = false
                                }
                            }
                        },
                    ),
            ) {
                LazyColumn(
                    state = lazyListState,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                ) {
                    item(key = "filter", contentType = CONTENT_TYPE_HEADER) {
                        filterContent()
                    }

                    if (folderId == null) item(key = "controls", contentType = CONTENT_TYPE_HEADER) {
                        PlaylistControlCard(
                            summary = summary,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            SortHeader(
                                sortType = sortType,
                                sortDescending = sortDescending,
                                onSortTypeChange = onSortTypeChange,
                                onSortDescendingChange = onSortDescendingChange,
                                sortTypeText = { sortType ->
                                    when (sortType) {
                                        PlaylistSortType.NAME -> R.string.sort_by_name
                                        PlaylistSortType.SONG_COUNT -> R.string.sort_by_song_count
                                        PlaylistSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (folderId == null) item(key = "shortcuts", contentType = CONTENT_TYPE_HEADER) {
                        PlaylistShortcutGrid(
                            entries = shortcuts,
                            onClick = { route ->
                                when (route) {
                                    "local" -> onLocalClick()
                                    "import_yt" -> showYouTubeImportDialog = true
                                    "import_spotify" -> showSpotifyImportDialog = true
                                    else -> navController.navigate(route)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    if (displayedPlaylists.isNotEmpty() || folderId != null || folders.isEmpty()) item(
                        key = "playlist_section_header", contentType = CONTENT_TYPE_HEADER,
                    ) {
                        PlaylistSectionHeaderCard(
                            title = if (folderId == null) stringResource(R.string.playlists) else "Playlists in this folder",
                            supportingText = if (selectedFolder == null) summary else
                                pluralStringResource(R.plurals.n_playlist, displayedPlaylists.size, displayedPlaylists.size),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    if (folderId != null && displayedPlaylists.isEmpty()) {
                        item(key = "empty_folder") {
                            Text(
                                if (selectedFolder == null) "This folder is unavailable." else "Edit the folder to add playlists.",
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    if (folders.isNotEmpty() && displayedPlaylists.size > 4) {
                        item(key = "scrollable_playlists") {
                            LazyColumn(
                                state = playlistRowsState,
                                modifier = Modifier.fillMaxWidth().height(sectionHeight),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(displayedPlaylists, key = { it.id }, contentType = { CONTENT_TYPE_PLAYLIST }) { playlist ->
                                    LibraryPlaylistListItem(
                                        navController, menuState, coroutineScope, playlist,
                                        modifier = Modifier.padding(horizontal = 16.dp).height(rowHeight),
                                        extraMenuItems = folderItems(playlist.id),
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedPlaylists, key = { it.id }, contentType = { CONTENT_TYPE_PLAYLIST }) { playlist ->
                            LibraryPlaylistListItem(
                                navController, menuState, coroutineScope, playlist,
                                modifier = Modifier.padding(horizontal = 16.dp).animateItem(),
                                extraMenuItems = folderItems(playlist.id),
                            )
                        }
                    }
                    if (folderId == null && folders.isNotEmpty()) {
                        item(key = "folder_section_header", contentType = CONTENT_TYPE_HEADER) {
                            PlaylistSectionHeaderCard(
                                title = "Folders",
                                supportingText = if (folders.size == 1) "1 folder" else "${folders.size} folders",
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                        val membersById = visiblePlaylists.associateBy { it.id }
                        if (folders.size > 4) {
                            item(key = "scrollable_folders") {
                                LazyColumn(
                                    state = folderRowsState,
                                    modifier = Modifier.fillMaxWidth().height(sectionHeight),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(folders, key = { it.id }, contentType = { "playlist_folder" }) { folder ->
                                        PlaylistFolderRow(folder, folder.members.mapNotNull(membersById::get),
                                            modifier = Modifier.height(rowHeight), onEdit = { folderEditorId = folder.id },
                                            onDelete = { folderToDelete = folder.id }) { selectFolder(folder.id) }
                                    }
                                }
                            }
                        } else {
                            items(folders, key = { "folder:${it.id}" }, contentType = { "playlist_folder" }) { folder ->
                                PlaylistFolderRow(folder, folder.members.mapNotNull(membersById::get),
                                    onEdit = { folderEditorId = folder.id }, onDelete = { folderToDelete = folder.id }) { selectFolder(folder.id) }
                            }
                        }
                    }
                    if (folderId == null) {
                        item(key = "playlist_action_spacing") { Spacer(Modifier.height(132.dp)) }
                    }
                }

                PullToRefreshDefaults.Indicator(
                    isRefreshing = isRefreshing || spotifyRefreshing,
                    state = pullRefreshState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()),
                )

                // Stacked actions: AI is a small secondary action above
                // the familiar primary add/create-playlist FAB. The plus opens the original
                // create-playlist flow directly rather than an extra options box.
                androidx.compose.animation.AnimatedVisibility(
                    visible = folderId == null && !playlistRowsState.isScrollInProgress && !folderRowsState.isScrollInProgress &&
                        lazyListState.isScrollingUp() &&
                        (lazyListState.canScrollForward || !lazyListState.canScrollBackward),
                    enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(
                            LocalPlayerAwareWindowInsets.current.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            )
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FloatingActionButton(
                            onClick = { navController.navigate("generator") },
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.custom_ai_sparkle),
                                contentDescription = stringResource(R.string.ui_create_ai_playlist),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Box {
                            FloatingActionButton(
                                onClick = { showCreationMenu = true },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Icon(painterResource(R.drawable.add), contentDescription = "Create playlist or folder")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "shortcuts", contentType = CONTENT_TYPE_HEADER) {
                PlaylistShortcutGrid(
                    entries = shortcuts,
                    onClick = { route ->
                        when (route) {
                            "local" -> onLocalClick()
                            "import_yt" -> showYouTubeImportDialog = true
                            "import_spotify" -> showSpotifyImportDialog = true
                            else -> navController.navigate(route)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            item(key = "playlist_section_header", contentType = CONTENT_TYPE_HEADER) {
                PlaylistSectionHeaderCard(
                    title = stringResource(R.string.playlists),
                    supportingText = summary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            items(
                items = visiblePlaylists,
                key = { it.id },
                contentType = { CONTENT_TYPE_PLAYLIST },
            ) { playlist ->
                LibraryPlaylistListItem(
                    navController = navController,
                    menuState = menuState,
                    coroutineScope = coroutineScope,
                    playlist = playlist,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .animateItem(),
                )
            }
        }

        PullToRefreshDefaults.Indicator(
            isRefreshing = isRefreshing || spotifyRefreshing,
            state = pullRefreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()),
        )

        // Stacked actions: AI is a small secondary action above
        // the familiar primary add/create-playlist FAB. The plus opens the original
        // create-playlist flow directly rather than an extra options box.
        androidx.compose.animation.AnimatedVisibility(
            visible = lazyListState.isScrollingUp(),
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FloatingActionButton(
                    onClick = { navController.navigate("generator") },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.custom_ai_sparkle),
                        contentDescription = stringResource(R.string.ui_create_ai_playlist),
                        modifier = Modifier.size(24.dp),
                    )
                }
                FloatingActionButton(
                    onClick = { showCreatePlaylistDialog = true },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(painter = painterResource(R.drawable.add), contentDescription = stringResource(R.string.create_playlist))
                }
            }
        }
    }
    if (showYouTubeImportDialog) {
        YouTubeImportDialog(onDismiss = { showYouTubeImportDialog = false })
    }
    if (showSpotifyImportDialog) {
        SpotifyImportDialog(onDismiss = { showSpotifyImportDialog = false })
    }
}

@Composable
private fun PlaylistControlCard(
    summary: String,
    modifier: Modifier = Modifier,
    controls: @Composable RowScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            controls()
            Text(
                text = summary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistShortcutGrid(
    entries: List<Triple<String, Int, String>>,
    onClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        entries.forEach { entry ->
            LibraryHeroFavoriteTile(
                title = entry.first,
                iconRes = entry.second,
                badgeText = "SMusic",
                accentColor = shortcutAccentColor(entry.third),
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(onClick = { onClick(entry.third) })
            )
        }
    }
}

@Composable
private fun shortcutAccentColor(route: String): Color =
    when {
        route.contains("downloaded") -> MaterialTheme.colorScheme.primary
        route.contains("cached") -> MaterialTheme.colorScheme.tertiary
        route.contains("top_playlist") -> MaterialTheme.colorScheme.secondary
        route == "local" -> MaterialTheme.colorScheme.primary
        route == "import" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

@Composable
private fun PlaylistSectionHeaderCard(
    title: String,
    supportingText: String,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
