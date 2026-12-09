package com.devxrohan.smusic.share.nearby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.room.withTransaction
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.db.entities.PlaylistEntity
import com.devxrohan.smusic.db.entities.PlaylistSongMap
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.ui.component.appButtonShapes
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SharedPlaylistDialog(
    playlist: SharedPlaylist,
    database: MusicDatabase,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importing by remember(playlist) { mutableStateOf(false) }
    var error by remember(playlist) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!importing) onDismiss() },
        title = {
            ShareItemCard(
                icon = R.drawable.playlist_play,
                artwork = playlist.cover,
                title = playlist.title,
                kind = "Shared playlist",
                creator = null,
                metadata = if (playlist.trackIds.size == 1) "1 song" else "${playlist.trackIds.size} songs",
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Save a copy to your library.")
                if (playlist.expiresAt != null) {
                    Text("Online playlist links are valid for 24 hours after sharing.", style = MaterialTheme.typography.bodySmall)
                }
                if (importing) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                enabled = !importing,
                shapes = appButtonShapes(),
                onClick = {
                    importing = true
                    error = null
                    scope.launch {
                        try {
                            val tracks = playlist.trackIds.map { id ->
                                MediaMetadata(
                                    id = id,
                                    title = SharedTrackPlaceholder,
                                    artists = emptyList(),
                                    duration = -1,
                                    thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                )
                            }
                            val playlistId = database.saveSharedPlaylist(playlist.title, tracks, playlist.linkKey)
                            scheduleSharedPlaylistExport(context, database, playlistId, playlist.trackIds)
                            onSaved(playlistId)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            error = "Could not save the playlist. Try again."
                        } finally {
                            importing = false
                        }
                    }
                },
            ) { Text(if (importing) "Saving…" else "Save playlist") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !importing) { Text("Cancel") } },
    )
}

internal suspend fun MusicDatabase.saveSharedPlaylist(
    title: String,
    tracks: List<MediaMetadata>,
    shareKey: String? = null,
): String =
    withTransaction {
        val now = LocalDateTime.now()
        val trackIds = tracks.map { it.id }
        val sharedId = shareKey?.let { "LP_SHARE_$it" }
        val existing = if (sharedId != null) playlist(sharedId).first()?.playlist
            else unbookmarkedLocalPlaylists(title).firstOrNull { playlistTrackIds(it.id) == trackIds }
        if (existing != null) {
            if (existing.bookmarkedAt == null) update(existing.copy(bookmarkedAt = now))
            return@withTransaction existing.id
        }
        val playlist = PlaylistEntity(id = sharedId ?: PlaylistEntity.generatePlaylistId(), name = title, bookmarkedAt = now)
        insert(playlist)
        tracks.forEachIndexed { index, track ->
            insert(track)
            insert(PlaylistSongMap(playlistId = playlist.id, songId = track.id, position = index))
        }
        playlist.id
    }
