package com.devxrohan.smusic.ui.menu

import android.widget.Toast
import com.devxrohan.smusic.utils.writeBackWithRetry
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.utils.parseCookieString
import com.devxrohan.smusic.LocalDatabase
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.InnerTubeCookieKey
import com.devxrohan.smusic.constants.ListThumbnailSize
import com.devxrohan.smusic.db.entities.Playlist
import com.devxrohan.smusic.ui.component.CreatePlaylistDialog
import com.devxrohan.smusic.ui.component.DefaultDialog
import com.devxrohan.smusic.ui.component.ListDialog
import com.devxrohan.smusic.ui.component.ListItem
import com.devxrohan.smusic.ui.component.PlaylistListItem
import com.devxrohan.smusic.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AddToPlaylistDialog(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend (Playlist) -> List<String>, // list of song ids. Songs should be inserted to database in this function.
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    var playlists by remember {
        mutableStateOf(emptyList<Playlist>())
    }
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    var showCreatePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showDuplicateDialog by remember {
        mutableStateOf(false)
    }
    var selectedPlaylist by remember {
        mutableStateOf<Playlist?>(null)
    }
    var songIds by remember {
        mutableStateOf<List<String>?>(null) // list is not saveable
    }
    var duplicates by remember {
        mutableStateOf(emptyList<String>())
    }
    var adding by remember { mutableStateOf(false) }

    fun runPlaylistAction(action: suspend () -> Unit) {
        if (adding) return
        adding = true
        coroutineScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: android.database.SQLException) {
                timber.log.Timber.w(error, "Could not add tracks to playlist")
                Toast.makeText(context, R.string.error_unknown, Toast.LENGTH_SHORT).show()
            } finally {
                adding = false
            }
        }
    }

    LaunchedEffect(Unit) {
        database.editablePlaylistsByCreateDateAsc().collect {
            playlists = it.asReversed()
        }
    }

    if (isVisible) {
        ListDialog(
            onDismiss = onDismiss,
        ) {
            item {
                ListItem(
                    title = stringResource(R.string.create_playlist),
                    thumbnailContent = {
                        Image(
                            painter = painterResource(R.drawable.add),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier.size(ListThumbnailSize)
                        )
                    },
                    modifier = Modifier.clickable {
                        showCreatePlaylistDialog = true
                    }
                )
            }

            items(playlists) { playlist ->
                PlaylistListItem(
                    playlist = playlist,
                    modifier = Modifier.clickable(enabled = !adding) {
                        runPlaylistAction {
                            val (additions, existing) = withContext(Dispatchers.IO) {
                                val ids = onGetSong(playlist)
                                ids to ids.chunked(500).flatMap { database.playlistDuplicates(playlist.id, it) }
                            }
                            selectedPlaylist = playlist
                            songIds = additions
                            duplicates = existing
                            if (duplicates.isNotEmpty()) {
                                showDuplicateDialog = true
                            } else {
                                withContext(Dispatchers.IO) {
                                    database.addSongToPlaylist(playlist, additions)
                                    com.devxrohan.smusic.spotify.spotifyServices(context).playlistEdits().enqueue(playlist.id, additions)
                                    playlist.playlist.browseId?.let { plist ->
                                        additions.forEach { writeBackWithRetry { YouTube.addToPlaylist(plist, it) } }
                                    }
                                }
                                onDismiss()
                            }
                        }
                    }
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing
        )
    }

    // duplicate songs warning
    if (showDuplicateDialog) {
        DefaultDialog(
            title = { Text(stringResource(R.string.duplicates)) },
            buttons = {
                TextButton(
                    enabled = !adding,
                    onClick = {
                        val target = selectedPlaylist ?: return@TextButton
                        val additions = songIds ?: return@TextButton
                        runPlaylistAction {
                            withContext(Dispatchers.IO) {
                                database.addSongToPlaylist(target, additions)
                                com.devxrohan.smusic.spotify.spotifyServices(context).playlistEdits().enqueue(target.id, additions)
                            }
                            showDuplicateDialog = false
                            onDismiss()
                        }
                    }
                ) {
                    Text(stringResource(R.string.add_anyway))
                }

                TextButton(
                    onClick = {
                        showDuplicateDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            onDismiss = {
                showDuplicateDialog = false
            }
        ) {
            Text(
                text = if (duplicates.size == 1) {
                    stringResource(R.string.duplicates_description_single)
                } else {
                    stringResource(R.string.duplicates_description_multiple, duplicates.size)
                },
                textAlign = TextAlign.Start,
                modifier = Modifier.align(Alignment.Start)
            )
        }
    }
}
