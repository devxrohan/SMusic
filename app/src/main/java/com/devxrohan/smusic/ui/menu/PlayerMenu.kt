@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.ui.menu

import com.devxrohan.smusic.share.nearby.NearbyItem
import com.devxrohan.smusic.share.nearby.NearbyShare

import com.devxrohan.smusic.utils.writeBackWithRetry
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.devxrohan.smusic.ui.component.AppIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.devxrohan.smusic.ui.component.DottedSlider as Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.WatchEndpoint
import com.devxrohan.smusic.LocalDatabase
import com.devxrohan.smusic.LocalDownloadUtil
import com.devxrohan.smusic.LocalPlayerConnection
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.DownloadQuality
import com.devxrohan.smusic.constants.DownloadQualityKey
import com.devxrohan.smusic.constants.ListItemHeight
import com.devxrohan.smusic.constants.ListThumbnailSize
import com.devxrohan.smusic.constants.ThumbnailCornerRadius
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.ExoDownloadService
import com.devxrohan.smusic.playback.queues.YouTubeQueue
import com.devxrohan.smusic.ui.component.BottomSheetState
import com.devxrohan.smusic.ui.component.ListDialog
import com.devxrohan.smusic.ui.component.ListItem
import com.devxrohan.smusic.utils.joinByBullet
import com.devxrohan.smusic.utils.makeTimeString
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.rememberEnumPreference
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round

@Composable
fun DownloadQualityDialog(
    selectedQuality: DownloadQuality,
    onQualitySelected: (DownloadQuality) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.download) + " quality") },
        text = {
            Column {
                listOf(
                    DownloadQuality.LOW to "Low · saves the most space",
                    DownloadQuality.MEDIUM to "Medium · balanced quality and size",
                    DownloadQuality.HIGH to "High · best available audio",
                ).forEach { (quality, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onQualitySelected(quality) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedQuality == quality,
                            onClick = { onQualitySelected(quality) },
                        )
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.download)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    isQueueTrigger: Boolean? = false,
    onShowDetailsDialog: () -> Unit,
    onDismiss: () -> Unit,
) {
    mediaMetadata ?: return
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val artworkVideoId by playerConnection.artworkVideoId.collectAsState()
    var refetching by remember(mediaMetadata.id) { mutableStateOf(false) }
    var choosingVersion by remember(mediaMetadata.id) { mutableStateOf(false) }
    if (choosingVersion) {
        RecordingVersionDialog(
            track = mediaMetadata,
            onChoose = {
                playerConnection.service.chooseCurrentRecording(mediaMetadata.id, it).also { changed ->
                    if (changed) onDismiss()
                }
            },
            onDismiss = { choosingVersion = false },
        )
    }
    val sleepTimer = playerConnection.service.sleepTimer
    var showSleepTimerDialog by rememberSaveable { mutableStateOf(false) }
    if (showSleepTimerDialog) {
        com.devxrohan.smusic.ui.player.SleepTimerDialog(
            timer = sleepTimer,
            onDismiss = { showSleepTimerDialog = false },
        )
    }
    val playerVolume = playerConnection.service.playerVolume.collectAsState()
    val coroutineScope = rememberCoroutineScope()



    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id)
        .collectAsState(initial = null)

    val artists =
        remember(mediaMetadata.artists) {
            mediaMetadata.artists.filter { it.id != null }
        }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showErrorPlaylistAddDialog by rememberSaveable {
        mutableStateOf(false)
    }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            database.transaction {
                insert(mediaMetadata)
            }
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { writeBackWithRetry { YouTube.addToPlaylist(it, mediaMetadata.id) } }
            }
            listOf(mediaMetadata.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        }
    )

    if (showErrorPlaylistAddDialog) {
        ListDialog(
            onDismiss = {
                showErrorPlaylistAddDialog = false
                onDismiss()
            },
        ) {
            item {
                ListItem(
                    title = stringResource(R.string.already_in_playlist),
                    thumbnailContent = {
                        Image(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier.size(ListThumbnailSize),
                        )
                    },
                    modifier =
                        Modifier
                            .clickable { showErrorPlaylistAddDialog = false },
                )
            }

            item {
                ListItem(
                    title = mediaMetadata.title,
                    thumbnailContent = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(ListThumbnailSize),
                        ) {
                            AsyncImage(
                                placeholder = painterResource(R.drawable.music_note),
                                error = painterResource(R.drawable.music_note),
                                model = mediaMetadata.thumbnailUrl,
                                contentDescription = null,
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(ThumbnailCornerRadius)),
                            )
                        }
                    },
                    subtitle =
                        joinByBullet(
                            mediaMetadata.artists.joinToString { it.name },
                            makeTimeString(mediaMetadata.duration * 1000L),
                        ),
                )
            }
        }
    }

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
        ) {
            items(artists, key = { it.id ?: it.name }) { artist ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier =
                        Modifier
                            .fillParentMaxWidth()
                            .height(ListItemHeight)
                            .clickable {
                                navController.navigate("artist/${artist.id}")
                                showSelectArtistDialog = false
                                playerBottomSheetState.collapseSoft()
                                onDismiss()
                            }
                            .padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    var showPitchTempoDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showPitchTempoDialog) {
        TempoPitchDialog(
            onDismiss = { showPitchTempoDialog = false },
        )
    }

    var isMuted by remember { mutableStateOf(false) }
    var previousVolume by remember { mutableFloatStateOf(playerVolume.value) }
    var showEqualizerSheet by rememberSaveable { mutableStateOf(false) }
    var showAudioStudioSheet by rememberSaveable { mutableStateOf(false) }
    var showQualityDialog by rememberSaveable { mutableStateOf(false) }
    var downloadQuality by rememberEnumPreference(DownloadQualityKey, DownloadQuality.HIGH)

    if (showQualityDialog) {
        DownloadQualityDialog(
            selectedQuality = downloadQuality,
            onQualitySelected = { downloadQuality = it },
            onDismiss = { showQualityDialog = false },
            onConfirm = {
                showQualityDialog = false
                coroutineScope.launch {
                    context.dataStore.edit { it[DownloadQualityKey] = downloadQuality.name }
                    database.transaction { insert(mediaMetadata) }
                    val request = DownloadRequest
                        .Builder(mediaMetadata.id, mediaMetadata.id.toUri())
                        .setCustomCacheKey(mediaMetadata.id)
                        .setData(mediaMetadata.title.toByteArray())
                        .build()
                    DownloadService.sendAddDownload(
                        context,
                        ExoDownloadService::class.java,
                        request,
                        false,
                    )
                    onDismiss()
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
    ) {
        item {
                PlayerMenuHeader(mediaMetadata = mediaMetadata)

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.volume),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isMuted) "0%" else "${(playerVolume.value * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                                ),
                                contentDescription = stringResource(
                                    if (isMuted) R.string.unmute else R.string.mute
                                ),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        isMuted = !isMuted
                                        if (isMuted) {
                                            previousVolume = playerVolume.value
                                            playerConnection.setVolume(0f)
                                            playerConnection.service.playerVolume.value = 0f
                                        } else {
                                            playerConnection.setVolume(previousVolume)
                                            playerConnection.service.playerVolume.value = previousVolume
                                        }
                                    }
                                    .padding(8.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )

                            Slider(
                                value = if (isMuted) 0f else playerVolume.value,
                                onValueChange = { newVolume ->
                                    if (!isMuted) {
                                        playerConnection.setVolume(newVolume)
                                        playerConnection.service.playerVolume.value = newVolume
                                        previousVolume = newVolume
                                    }
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                                steps = 19,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        }
                    }
                }

        }
        item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            PlayerMenuActionTile(
                                icon = R.drawable.radio,
                                title = R.string.start_radio,
                                modifier = Modifier.weight(1f).height(76.dp),
                            ) {
                                playerConnection.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = mediaMetadata.id),
                                        mediaMetadata
                                    )
                                )
                                onDismiss()
                            }

                            PlayerMenuActionTile(
                                icon = R.drawable.playlist_add,
                                title = R.string.add_to_playlist,
                                modifier = Modifier.weight(1f).height(76.dp),
                            ) {
                                showChoosePlaylistDialog = true
                            }

                            PlayerMenuActionTile(
                                icon = if (download?.state == Download.STATE_COMPLETED) R.drawable.offline else R.drawable.download,
                                title = if (download?.state == Download.STATE_COMPLETED) R.string.remove_download else R.string.download,
                                modifier = Modifier.weight(1f).height(76.dp),
                            ) {
                                if (download?.state == Download.STATE_COMPLETED) {
                                    DownloadService.sendRemoveDownload(
                                        context,
                                        ExoDownloadService::class.java,
                                        mediaMetadata.id,
                                        false,
                                    )
                                    onDismiss()
                                } else {
                                    showQualityDialog = true
                                }
                            }
                        }
                    }

        item {
            com.devxrohan.smusic.ui.component.SpeedDialSongPin(mediaMetadata.id, onDismiss = onDismiss) {
                database.transaction { insert(mediaMetadata) }
            }
        }
                    if (mediaMetadata.musicVideoType in setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC")) {
                        item {
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text(if (artworkVideoId == mediaMetadata.id) "Show artwork" else "Show music video") },
                                leadingContent = { Icon(painterResource(R.drawable.slow_motion_video), null) },
                                modifier = Modifier.clickable {
                                    playerConnection.artworkVideoId.value =
                                        if (artworkVideoId == mediaMetadata.id) null else mediaMetadata.id
                                    onDismiss()
                                },
                            )
                        }
                    }
                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.sleep_timer)) },
                            supportingContent = {
                                if (sleepTimer.tracksRemaining > 0) Text("${sleepTimer.tracksRemaining} tracks remaining")
                                else if (sleepTimer.pauseWhenSongEnd) Text(stringResource(R.string.end_of_song))
                                else if (sleepTimer.isActive) Text(stringResource(R.string.sleep_timer_active))
                            },
                            leadingContent = { Icon(painterResource(R.drawable.bedtime), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { showSleepTimerDialog = true },
                        )
                    }

                    item {
                        com.devxrohan.smusic.ui.component.PulseFeedbackActions(
                            listOf(com.devxrohan.smusic.pulse.PulseFeedbackTrack(
                                mediaMetadata.id, mediaMetadata.artists.mapNotNull { it.id },
                                mediaMetadata.artists.filter { it.id != null }.map { it.name }, mediaMetadata.title, mediaMetadata.thumbnailUrl,
                            )), onDismiss,
                        )
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.save_to_local)) },
                            leadingContent = { Icon(painterResource(R.drawable.save_to_storage), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                com.devxrohan.smusic.utils.SaveToStorageUtil.saveToMusicFolderInBackground(
                                    context,
                                    mediaMetadata,
                                ) { result ->
                                    result.onSuccess {
                                        Toast.makeText(
                                            context.applicationContext,
                                            R.string.song_saved_successfully,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }.onFailure { error ->
                                        Toast.makeText(
                                            context.applicationContext,
                                            "${context.applicationContext.getString(R.string.song_save_failed)}: ${error.message}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                                onDismiss()
                            }
                        )
                    }

                    if (mediaMetadata.id.matches(Regex("[A-Za-z0-9_-]{11}"))) {
                        item {
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text("Find another version") },
                                leadingContent = { Icon(painterResource(R.drawable.search), null) },
                                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { choosingVersion = true },
                            )
                        }
                        item {
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text(if (refetching) "Refetching…" else stringResource(R.string.refetch)) },
                                leadingContent = { Icon(painterResource(R.drawable.sync), null) },
                                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable(enabled = !refetching) {
                                    refetching = true
                                    coroutineScope.launch {
                                        try {
                                            val updated = playerConnection.service.refetchCurrentTrack(mediaMetadata.id)
                                            Toast.makeText(context,
                                                if (updated) "Reloading track" else "Could not reload track",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        } finally {
                                            refetching = false
                                        }
                                    }
                                },
                            )
                        }
                    }

                    if (artists.isNotEmpty()) {
                        item {
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text(stringResource(R.string.view_artist)) },
                                leadingContent = { Icon(painterResource(R.drawable.artist), contentDescription = null) },
                                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable {
                                    if (mediaMetadata.artists.size == 1) {
                                        navController.navigate("artist/${mediaMetadata.artists[0].id}")
                                        playerBottomSheetState.collapseSoft()
                                        onDismiss()
                                    } else {
                                        showSelectArtistDialog = true
                                    }
                                }
                            )
                        }
                    }

                    if (mediaMetadata.album != null) {
                        item {
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text(stringResource(R.string.view_album)) },
                                leadingContent = { Icon(painterResource(R.drawable.album), contentDescription = null) },
                                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable {
                                    navController.navigate("album/${mediaMetadata.album.id}")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        }
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.share)) },
                            leadingContent = { Icon(painterResource(R.drawable.share), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                onDismiss()
                                NearbyShare.send(context, NearbyItem.song(mediaMetadata), mediaMetadata.id)
                            }
                        )
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.details)) },
                            leadingContent = { Icon(painterResource(R.drawable.info), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                onShowDetailsDialog()
                                onDismiss()
                            }
                        )
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.equalizer)) },
                            leadingContent = { Icon(painterResource(R.drawable.equalizer), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                showEqualizerSheet = true
                            }
                        )
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.ui_audio_fx_studio)) },
                            supportingContent = { Text(stringResource(R.string.ui_bass_spatial_widening_room_ambience_and)) },
                            leadingContent = { Icon(painterResource(R.drawable.equalizer), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { showAudioStudioSheet = true }
                        )
                    }

                    item {
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(stringResource(R.string.ui_dj_studio_tempo_amp_pitch)) },
                            leadingContent = { Icon(painterResource(R.drawable.tune), contentDescription = null) },
                            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                showPitchTempoDialog = true
                            }
                        )
                    }
            }

        if (showEqualizerSheet) {
            InAppEqualizerSheet(onDismiss = { showEqualizerSheet = false })
        }
        if (showAudioStudioSheet) {
            InAppAudioFxSheet(onDismiss = { showAudioStudioSheet = false })
        }
}

@Composable
private fun PlayerMenuHeader(mediaMetadata: MediaMetadata) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            AsyncImage(
                placeholder = painterResource(R.drawable.music_note),
                error = painterResource(R.drawable.music_note),
                model = mediaMetadata.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(com.devxrohan.smusic.ui.component.rememberArtworkFlower())
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.now_playing),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Text(
                    text = mediaMetadata.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = joinByBullet(
                        mediaMetadata.artists.joinToString { it.name },
                        mediaMetadata.album?.title.orEmpty(),
                    ).ifBlank { makeTimeString(mediaMetadata.duration * 1000L) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PlayerMenuActionTile(
    @DrawableRes icon: Int,
    @StringRes title: Int,
    modifier: Modifier = Modifier.fillMaxWidth().height(76.dp),
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier

    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AudioFxStudioSheet(onDismiss: () -> Unit, onOpenEqualizer: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val service = connection.service
    val state by service.audioStudioState.collectAsState()
    val context = LocalContext.current
    val (crossfadeEnabled, setCrossfadeEnabled) = com.devxrohan.smusic.utils.rememberPreference(
        com.devxrohan.smusic.constants.CrossfadeEnabledKey, false
    )
    val (crossfade, onCrossfadeChange) = com.devxrohan.smusic.utils.rememberPreference(
        com.devxrohan.smusic.constants.CrossfadeDurationKey, 6
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val accent = Color(0xFFFF2A6D)
    val panel = Color(0xFF191A20)
    LaunchedEffect(Unit) { service.ensureAudioStudioEffects() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF101116),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 8.dp).width(36.dp).height(4.dp)
                .background(Color(0xFF41434C), RoundedCornerShape(50)))
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(44.dp).clip(com.devxrohan.smusic.ui.component.rememberArtworkFlower())
                    .background(Color(0xFF321522)).border(BorderStroke(1.dp, accent.copy(alpha = .38f)), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.equalizer), null, tint = accent, modifier = Modifier.size(25.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ui_audio_fx_studio), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.ui_sound_space_transitions), color = Color(0xFF858895), fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = {
                    service.setAudioStudioEnabled(false)
                    service.setAudioStudioBass(0)
                    service.setAudioStudioSpace(0)
                    service.setAudioStudioReverb(0)
                    setCrossfadeEnabled(false)
                }) { Text(stringResource(R.string.ui_reset), color = accent, fontWeight = FontWeight.Bold) }
            }
            Text(
                if (state.available) "Effects are applied to the active playback session. Availability depends on Android and your device." else "Start playback to initialize the audio effects supported by your device.",
                color = Color(0xFF9B9DA8), style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panel).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("MASTER", "SPACE", "TRANSITION").forEachIndexed { index, label ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (selectedTab == index) accent.copy(alpha = .18f) else Color.Transparent)
                            .clickable { selectedTab = index }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (selectedTab == index) accent else Color(0xFF9B9DA8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = .5.sp)
                    }
                }
            }
            when (selectedTab) {
                0 -> {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.ui_studio_effects), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.ui_enable_the_active_effect_chain), color = Color(0xFF9B9DA8), style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = state.enabled, enabled = state.available, onCheckedChange = service::setAudioStudioEnabled,
                            colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent))
                    }
                    AudioFxControlCard(title = stringResource(R.string.ui_bass_boost), value = state.bassStrength.toFloat(), valueLabel = "${state.bassStrength / 10}%", enabled = state.available && state.bassSupported && state.enabled, onValueChange = { service.setAudioStudioBass(it.toInt()) }, accent = accent)
                    Text(stringResource(R.string.ui_in_app_equalizer), color = Color(0xFF858895), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(stringResource(R.string.ui_open_the_multi_band_equalizer_to), color = Color(0xFF9B9DA8), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onOpenEqualizer, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, accent.copy(alpha = .45f))) {
                        Text(stringResource(R.string.ui_open_in_app_equalizer), color = Color.White)
                    }
                }
                1 -> {
                    AudioFxControlCard(title = stringResource(R.string.ui_spatial_widening), value = state.spaceStrength.toFloat(), valueLabel = "${state.spaceStrength / 10}%", enabled = state.available && state.spaceSupported && state.enabled, onValueChange = { service.setAudioStudioSpace(it.toInt()) }, accent = accent)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.ui_room_ambience), color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.ui_choose_the_size_and_character_of), color = Color(0xFF9B9DA8), style = MaterialTheme.typography.bodySmall)
                        val reverbNames = listOf("Off", "Small room", "Medium room", "Large room", "Medium hall", "Large hall", "Plate")
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(reverbNames.size) { index ->
                                androidx.compose.material3.FilterChip(
                                    selected = state.reverbPreset == index,
                                    onClick = { service.setAudioStudioReverb(index) },
                                    enabled = state.available && state.reverbSupported && state.enabled,
                                    label = { Text(reverbNames[index]) },
                                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(alpha = .22f), selectedLabelColor = Color.White),
                                )
                            }
                        }
                    }
                    OutlinedButton(onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, accent.copy(alpha = .45f))) {
                        Text(stringResource(R.string.ui_open_device_sound_atmos_settings), color = Color.White)
                    }
                }
                else -> {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.crossfade_title), color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.crossfade_description), color = Color(0xFF9B9DA8), style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 2, 4, 6, 9, 12).forEach { seconds ->
                                androidx.compose.material3.FilterChip(
                                    selected = if (seconds == 0) !crossfadeEnabled else crossfadeEnabled && crossfade == seconds,
                                    onClick = {
                                        if (seconds > 0) onCrossfadeChange(seconds)
                                        setCrossfadeEnabled(seconds > 0)
                                    },
                                    label = { Text(if (seconds == 0) "Off" else "${seconds}s") },
                                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(alpha = .22f), selectedLabelColor = Color.White),
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.crossfade_timer_note), color = Color(0xFF858895), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun AudioFxControlCard(
    title: String,
    value: Float,
    valueLabel: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    accent: Color,
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF191A20)).padding(horizontal = 16.dp, vertical = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(valueLabel, color = accent, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(0f, 1000f),
            onValueChange = onValueChange,
            valueRange = 0f..1000f,
            enabled = enabled,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color(0xFF3A3B44)),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InAppEqualizerSheet(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val equalizerState by playerConnection.service.equalizerState.collectAsState()

    LaunchedEffect(Unit) {
        playerConnection.service.ensureEqualizer()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(34.dp)
                    .height(4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                        shape = RoundedCornerShape(50)
                    )
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.equalizer),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (equalizerState.isAvailable) {
                            stringResource(R.string.equalizer_in_app_description)
                        } else {
                            stringResource(R.string.equalizer_unavailable)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = equalizerState.enabled,
                    enabled = equalizerState.isAvailable,
                    onCheckedChange = playerConnection.service::setEqualizerEnabled,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (equalizerState.isAvailable) {
                AudioEffectPresets(
                    onPresetSelected = { preset ->
                        playerConnection.service.setEqualizerEnabled(true)
                        preset.levels.forEachIndexed { index, level ->
                            if (index in equalizerState.bandLevels.indices) {
                                playerConnection.service.setEqualizerBandLevel(index, level.toShort())
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                equalizerState.bandLevels.forEachIndexed { index, level ->
                    EqualizerBandSlider(
                        label = formatEqualizerFrequency(equalizerState.centerFrequencies.getOrNull(index)),
                        level = level,
                        minLevel = equalizerState.minBandLevel,
                        maxLevel = equalizerState.maxBandLevel,
                        enabled = equalizerState.enabled,
                        onLevelChange = { newLevel ->
                            playerConnection.service.setEqualizerBandLevel(index, newLevel)
                        }
                    )
                }

                TextButton(
                    onClick = playerConnection.service::resetEqualizer,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.reset))
                }
            }
        }
    }
}

@Composable
private fun AudioEffectPresets(onPresetSelected: (AudioEffectPreset) -> Unit) {
    Text(
        text = stringResource(R.string.audio_effects),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.height(176.dp)
    ) {
        items(AudioEffectPreset.presets.size) { index ->
            val preset = AudioEffectPreset.presets[index]
            Surface(
                onClick = { onPresetSelected(preset) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                ),
                modifier = Modifier.height(50.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class AudioEffectPreset(
    val name: String,
    val levels: List<Int>,
) {
    companion object {
        val presets =
            listOf(
                AudioEffectPreset("Flat", listOf(0, 0, 0, 0, 0)),
                AudioEffectPreset("Bass+", listOf(850, 650, 150, -100, -200)),
                AudioEffectPreset("Treble+", listOf(-200, -100, 150, 650, 850)),
                AudioEffectPreset("8D Space", listOf(450, -250, 350, -150, 700)),
                AudioEffectPreset("Vocal", listOf(-300, 100, 850, 350, -150)),
                AudioEffectPreset("Rock", listOf(650, 250, -250, 350, 700)),
                AudioEffectPreset("Pop", listOf(-100, 350, 650, 300, -100)),
                AudioEffectPreset("Dance", listOf(750, 500, 0, 350, 600)),
                AudioEffectPreset("Electronic", listOf(700, 250, -150, 500, 850)),
                AudioEffectPreset("Jazz", listOf(350, 150, 250, 450, 300)),
                AudioEffectPreset("Classical", listOf(300, 200, 150, 350, 550)),
                AudioEffectPreset("Night", listOf(-350, -150, 150, 250, 100)),
            )
    }
}

@Composable
private fun EqualizerBandSlider(
    label: String,
    level: Short,
    minLevel: Short,
    maxLevel: Short,
    enabled: Boolean,
    onLevelChange: (Short) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${level / 100} dB",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = level.toFloat(),
            onValueChange = { onLevelChange(it.toInt().toShort()) },
            valueRange = minLevel.toFloat()..maxLevel.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }
}

private fun formatEqualizerFrequency(frequencyMilliHz: Int?): String {
    val hz = (frequencyMilliHz ?: 0) / 1000
    return if (hz >= 1000) {
        "${hz / 1000}kHz"
    } else {
        "${hz}Hz"
    }
}

@Composable
fun TempoPitchDialog(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    var tempo by remember {
        mutableFloatStateOf(playerConnection.player.playbackParameters.speed)
    }
    var transposeValue by remember {
        mutableIntStateOf(round(12 * log2(playerConnection.player.playbackParameters.pitch)).toInt())
    }
    val updatePlaybackParameters = {
        playerConnection.player.playbackParameters =
            PlaybackParameters(tempo, 2f.pow(transposeValue.toFloat() / 12))
    }

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.tempo_and_pitch))
        },
        dismissButton = {
            TextButton(
                onClick = {
                    tempo = 1f
                    transposeValue = 0
                    updatePlaybackParameters()
                },
            ) {
                Text(stringResource(R.string.reset))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        text = {
            Column {
                ValueAdjuster(
                    icon = R.drawable.speed,
                    currentValue = tempo,
                    values = (0..35).map { round((0.25f + it * 0.05f) * 100) / 100 },
                    onValueUpdate = {
                        tempo = it
                        updatePlaybackParameters()
                    },
                    valueText = { "x$it" },
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                ValueAdjuster(
                    icon = R.drawable.discover_tune,
                    currentValue = transposeValue,
                    values = (-12..12).toList(),
                    onValueUpdate = {
                        transposeValue = it
                        updatePlaybackParameters()
                    },
                    valueText = { "${if (it > 0) "+" else ""}$it" },
                )
            }
        },
    )
}

@Composable
fun <T> ValueAdjuster(
    @DrawableRes icon: Int,
    currentValue: T,
    values: List<T>,
    onValueUpdate: (T) -> Unit,
    valueText: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )

        IconButton(
            enabled = currentValue != values.first(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) - 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.remove),
                contentDescription = null,
            )
        }

        Text(
            text = valueText(currentValue),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(80.dp),
        )

        IconButton(
            enabled = currentValue != values.last(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) + 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
            )
        }
    }
}
