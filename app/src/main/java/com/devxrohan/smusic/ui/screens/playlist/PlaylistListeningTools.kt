package com.devxrohan.smusic.ui.screens.playlist

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.offline.Download
import com.devxrohan.smusic.LocalPlayerConnection
import com.devxrohan.smusic.R
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.isPlaylistDownloadActive
import com.devxrohan.smusic.playback.isPlaylistPaused
import com.devxrohan.smusic.playback.isReadyOffline
import com.devxrohan.smusic.playback.togglePlaylistDownloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class PlaylistActions(
    val shuffle: () -> Unit,
    val downloads: () -> Unit,
    val ready: Int,
    val total: Int?,
    val hasCompletedDownload: Boolean,
    val downloading: Boolean,
    val paused: Boolean,
    val working: Boolean,
)

@Composable
internal fun rememberPlaylistActions(
    playlistId: String,
    title: String,
    tracks: List<MediaMetadata>,
    downloads: Map<String, Download>,
    onShuffleNormally: () -> Unit,
    loadAll: (suspend () -> List<MediaMetadata>)? = null,
    beforeDownload: suspend (List<MediaMetadata>) -> Unit = {},
): PlaylistActions {
    val connection = LocalPlayerConnection.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentDownloads by rememberUpdatedState(downloads)
    val store = connection?.service?.playlistShuffle
    val revision = store?.revision?.collectAsState()?.value
    val round = remember(store, playlistId, revision) { store?.round(playlistId) }
    var fullTracks by remember(playlistId, tracks) { mutableStateOf<List<MediaMetadata>?>(null) }
    val knownTracks = fullTracks ?: tracks
    var loading by remember(playlistId) { mutableStateOf(false) }
    var showShuffle by remember(playlistId) { mutableStateOf(false) }

    fun withTracks(run: suspend (List<MediaMetadata>) -> Unit) {
        if (loading) return
        loading = true
        scope.launch {
            try {
                val complete = fullTracks ?: if (loadAll == null) tracks else loadAll().also { fullTracks = it }
                run(complete)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, "Could not complete the playlist action.", Toast.LENGTH_SHORT).show()
            } finally {
                loading = false
            }
        }
    }

    if (showShuffle) {
        AlertDialog(
            onDismissRequest = { showShuffle = false },
            title = { Text("Shuffle playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShuffleChoice("Fresh shuffle", "Start a new, shuffled queue.") {
                        showShuffle = false
                        onShuffleNormally()
                    }
                    ShuffleChoice(
                        "Play once",
                        if (round != null && !round.complete && round.played.isNotEmpty()) {
                            "Resume at ${round.played.size}/${round.order.size} played."
                        } else "Play every song once. Progress is saved.",
                    ) {
                        showShuffle = false
                        withTracks { complete ->
                            val player = connection ?: return@withTracks
                            val items = player.service.filterPlaylistShuffleItems(complete.map { it.toMediaItem() })
                            val queue = store?.start(playlistId, title, items)
                            if (queue == null) {
                                Toast.makeText(context, "No playable tracks in this playlist.", Toast.LENGTH_SHORT).show()
                            } else player.playQueue(queue)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showShuffle = false }) { Text("Cancel") } },
        )
    }
    return PlaylistActions(
        shuffle = { if (!loading) showShuffle = true },
        downloads = { withTracks { complete -> togglePlaylistDownloads(context, complete, currentDownloads, beforeDownload) } },
        ready = remember(knownTracks, downloads) { knownTracks.count { it.isReadyOffline(downloads) } },
        total = knownTracks.size.takeIf { loadAll == null || fullTracks != null },
        hasCompletedDownload = remember(knownTracks, downloads) {
            knownTracks.any { downloads[it.id]?.state == Download.STATE_COMPLETED }
        },
        downloading = remember(knownTracks, downloads) {
            knownTracks.any { downloads[it.id]?.isPlaylistDownloadActive == true }
        },
        paused = remember(knownTracks, downloads) { knownTracks.any { downloads[it.id]?.isPlaylistPaused == true } },
        working = loading,
    )
}

@Composable
private fun ShuffleChoice(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.shuffle), contentDescription = null, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun PlaylistDownloadButton(actions: PlaylistActions, enabled: Boolean = true, showRipple: Boolean = true) {
    val total = actions.total
    val caption = if (total == null) "${compactCount(actions.ready)}/–" else "${compactCount(actions.ready)}/${compactCount(total)}"
    val complete = total != null && total > 0 && total == actions.ready && actions.hasCompletedDownload
    val action = when {
        actions.working -> "Preparing downloads"
        actions.downloading -> "Pause playlist downloads"
        actions.paused -> "Resume playlist downloads"
        complete -> "Remove playlist downloads"
        else -> "Download playlist"
    }
    val description = if (!actions.hasCompletedDownload) action else if (total == null) {
        "$action. ${actions.ready} ready offline in loaded tracks."
    } else "$action. ${actions.ready} of $total tracks ready offline."
    val style = if (showRipple) {
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
    } else Modifier
    Column(
        modifier = Modifier.size(48.dp)
            .then(style)
            .clickable(
                interactionSource = null,
                indication = if (showRipple) ripple() else null,
                enabled = enabled && !actions.working,
                role = Role.Button,
                onClick = actions.downloads,
            ).semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
            if (actions.working) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                val icon = when {
                    actions.downloading -> R.drawable.pause
                    actions.paused -> R.drawable.play
                    complete -> R.drawable.delete
                    else -> R.drawable.download
                }
                Icon(painterResource(icon), null, Modifier.size(18.dp))
            }
            if (actions.hasCompletedDownload) {
                Text(caption, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 9.sp),
                    maxLines = 1, modifier = Modifier.height(12.dp))
            }
    }
}

private fun compactCount(count: Int): String = when {
    count >= 1_000_000 -> "${count / 1_000_000}M"
    count >= 1_000 -> "${count / 1_000}K"
    else -> count.toString()
}
