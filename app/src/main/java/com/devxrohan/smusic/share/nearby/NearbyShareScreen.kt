package com.devxrohan.smusic.share.nearby

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import com.devxrohan.smusic.ui.component.appButtonShapes

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NearbyShareScreen(
    item: NearbyItem?,
    state: NearbyState,
    active: Boolean,
    preparing: Boolean,
    creatingLink: Boolean,
    prepared: NearbyAudioInfo?,
    downloadUnavailable: Boolean,
    notice: String?,
    canStart: Boolean,
    savedPlaylists: Set<String>,
    onBack: () -> Unit,
    onShareLink: () -> Unit,
    onFindDownload: () -> Unit,
    canIncludePlaylistAudio: Boolean,
    onIncludePlaylistAudio: () -> Unit,
    onPickAudio: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onConnect: (String) -> Unit,
    onVerify: (String) -> Unit,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    onOpen: (NearbyReceipt) -> Unit,
) {
    val context = LocalContext.current
    val canShareLink = item != null && item.kind != NearbyKind.FILE &&
        (item.link != null || (item.kind == NearbyKind.PLAYLIST && item.tracks.isNotEmpty()))
    val canSendNearby = item == null || prepared != null || item.link != null || item.tracks.isNotEmpty()
    val available = state.peers.values.count { it.stage == NearbyStage.AVAILABLE }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (item == null) "Receive" else "Share") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = "Back")
                }
            },
        )
    }) { insets ->
        Box(Modifier.fillMaxWidth().padding(insets), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            ) {
                item {
                    ShareItemCard(
                        icon = item?.let { iconFor(it.kind) } ?: R.drawable.ic_bluetooth,
                        artwork = item?.artwork,
                        title = item?.title ?: "Receive nearby",
                        kind = item?.kind?.label,
                        creator = item?.creator,
                        metadata = when {
                            item == null && state.scanning -> "Visible to nearby devices"
                            item == null -> "Get music from another phone running SMusic."
                            item.kind == NearbyKind.FILE -> prepared?.let { Formatter.formatFileSize(context, it.size) } ?: "Choose a file to send nearby."
                            else -> listOfNotNull(
                                item.album?.takeIf { it.isNotBlank() },
                                item.countLabel ?: item.tracks.size.takeIf { it > 0 }?.let { if (it == 1) "1 song" else "$it songs" },
                                item.durationSeconds?.let(DateUtils::formatElapsedTime),
                            ).joinToString(" · ")
                        },
                        action = if (!active && canShareLink) {
                            { ShareOnlineAction(creatingLink, onShareLink) }
                        } else null,
                    )
                }
                val previewTracks = item?.tracks.orEmpty().take(3)
                if (previewTracks.isNotEmpty()) {
                    item {
                        ShareTrackPreview(previewTracks)
                    }
                }
                if (item != null && !active && item.omittedTracks > 0) {
                    item {
                        Text(
                            "${item.omittedTracks} tracks are outside this share. Links include up to $MAX_TRACKS online songs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (item != null) Text("Nearby", style = MaterialTheme.typography.titleLarge)
                        if (active) {
                            Text(
                                when {
                                    item == null && state.scanning -> "Waiting for a sender"
                                    item != null -> "$available available ${if (available == 1) "receiver" else "receivers"}"
                                    else -> "Discovery ended"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (state.scanning && state.peers.isEmpty()) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(onClick = onStop) { Text("End session") }
                        } else {
                            if (item?.kind == NearbyKind.SONG) {
                                val detail = when {
                                    preparing -> "Preparing the audio…"
                                    prepared != null -> "Ready · " + Formatter.formatFileSize(context, prepared.size)
                                    downloadUnavailable -> "No complete download found."
                                    else -> "Send the full audio for offline listening."
                                }
                                ShareAction(
                                    icon = R.drawable.download,
                                    title = "Use saved audio",
                                    detail = detail,
                                    enabled = !preparing,
                                    onClick = onFindDownload,
                                )
                                if (preparing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                                TextButton(onClick = onPickAudio, enabled = !preparing) { Text("Choose a file") }
                            } else if (item?.kind == NearbyKind.PLAYLIST && canIncludePlaylistAudio) {
                                val detail = when {
                                    preparing -> "Checking and packing saved songs…"
                                    prepared != null -> "Offline audio ready · " + Formatter.formatFileSize(context, prepared.size)
                                    else -> "Send every song as offline audio when the full playlist is downloaded."
                                }
                                ShareAction(
                                    icon = R.drawable.download,
                                    title = if (prepared == null) "Include downloaded audio" else "Remove downloaded audio",
                                    detail = detail,
                                    enabled = !preparing,
                                    onClick = onIncludePlaylistAudio,
                                )
                                if (preparing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                            } else if (item?.kind == NearbyKind.FILE) {
                                ShareAction(
                                    icon = R.drawable.download,
                                    title = if (prepared == null) "Choose a file" else "Change file",
                                    detail = "Non-music files are saved in Downloads on the receiving phone.",
                                    enabled = !preparing,
                                    onClick = onPickAudio,
                                )
                                if (preparing) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                            } else if (item != null) {
                                Text("Send to another phone with SMusic open.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text("Keep this screen open so the sender can find you.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Button(
                                onClick = onStart,
                                enabled = canStart && canSendNearby && !preparing,
                                shapes = appButtonShapes(height = 56.dp),
                                colors = if (canShareLink) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            ) {
                                Text(when {
                                    item == null -> "Start receiving"
                                    item.kind == NearbyKind.FILE -> "Send file nearby"
                                    item.kind == NearbyKind.PLAYLIST && prepared != null -> "Send offline playlist"
                                    prepared != null -> "Send audio nearby"
                                    item.kind == NearbyKind.PLAYLIST -> "Send playlist nearby"
                                    else -> "Send link nearby"
                                })
                            }
                        }
                        (notice ?: state.message)?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                items(state.peers.entries.toList(), key = { "peer-${it.key}" }) { (id, peer) ->
                    NearbyPeerRow(peer, { onConnect(id) }, { onVerify(id) }, { onAccept(id) }, { onDecline(id) })
                }
                if (state.received.isNotEmpty()) item {
                    Text("Received", style = MaterialTheme.typography.titleLarge)
                }
                items(state.received, key = { "received-${it.endpoint}" }) { receipt ->
                    val saved = receipt.endpoint in savedPlaylists
                    ShareAction(
                        icon = iconFor(receipt.offer.item.kind),
                        artwork = receipt.offer.item.artwork,
                        title = receipt.offer.item.title,
                        detail = when {
                            receipt.file?.playableAudio == true -> "Saved to Local songs · Play offline"
                            receipt.file != null -> "Saved to Downloads/SMusic/Nearby"
                            receipt.offlineTracks.isNotEmpty() -> "Save offline playlist · ${receipt.offlineTracks.size} songs"
                            receipt.offer.item.link != null -> "Open in SMusic"
                            saved -> "Saved to library"
                            else -> "Save playlist"
                        },
                        enabled = !saved && receipt.file?.playableAudio != false,
                        onClick = { onOpen(receipt) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShareTrackPreview(tracks: List<NearbyTrack>) {
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Track preview", style = MaterialTheme.typography.titleSmall)
        tracks.forEach { track ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ShareCover(R.drawable.music_note, track.artwork, Modifier.size(38.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (track.artist.isNotBlank()) {
                        Text(
                            track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareAction(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    artwork: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShareCover(icon, artwork, Modifier.size(46.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (enabled) Icon(painterResource(R.drawable.arrow_forward), null, Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NearbyPeerRow(
    peer: NearbyPeer,
    onConnect: () -> Unit,
    onVerify: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val context = LocalContext.current
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_bluetooth), null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(peer.name.ifBlank { "Nearby device" }, style = MaterialTheme.typography.titleMedium)
                    Text(peer.stage.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (peer.stage == NearbyStage.AVAILABLE) TextButton(onClick = onConnect) { Text("Send") }
            }
            when (peer.stage) {
                NearbyStage.CONNECTING -> peer.digits?.let {
                    Text(it, style = MaterialTheme.typography.headlineMedium)
                    Text("The receiving phone confirms this code.")
                }
                NearbyStage.VERIFY -> {
                    HorizontalDivider()
                    Text(peer.digits.orEmpty(), style = MaterialTheme.typography.headlineMedium)
                    Text("Check that both devices show this code.")
                    PeerActions("Codes match", onVerify, onDecline)
                }
                NearbyStage.OFFERED -> {
                    HorizontalDivider()
                    peer.offer?.let { offer ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ShareCover(iconFor(offer.item.kind), offer.item.artwork, Modifier.size(48.dp))
                            Column {
                                Text(offer.item.title, style = MaterialTheme.typography.titleMedium)
                            offer.audio?.let {
                                val size = Formatter.formatFileSize(context, it.size)
                                Text(if (it.trackCount > 0) "${it.trackCount} offline songs · $size" else size)
                            }
                            }
                        }
                    }
                    PeerActions("Accept", onAccept, onDecline)
                }
                NearbyStage.TRANSFERRING -> {
                    val progress = peer.progress
                    if (progress == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    else {
                        LinearWavyProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("$progress%", style = MaterialTheme.typography.labelMedium)
                    }
                }
                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PeerActions(label: String, onConfirm: () -> Unit, onDecline: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onConfirm, shapes = appButtonShapes()) { Text(label) }
        TextButton(onClick = onDecline) { Text("Decline") }
    }
}

private fun iconFor(kind: NearbyKind) = when (kind) {
    NearbyKind.SONG -> R.drawable.music_note
    NearbyKind.ALBUM -> R.drawable.album
    NearbyKind.PLAYLIST -> R.drawable.queue_music
    NearbyKind.ARTIST -> R.drawable.artist
    NearbyKind.FILE -> R.drawable.download
}
