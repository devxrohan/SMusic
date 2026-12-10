package com.devxrohan.smusic.ui.menu

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.filterVideo
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.search.RecordingSearch
import com.devxrohan.smusic.search.visibleSearchItems

@Composable
internal fun RecordingVersionDialog(
    track: MediaMetadata,
    onChoose: (MediaMetadata) -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var candidates by remember(track.id) { mutableStateOf<List<SongItem>?>(null) }
    var error by remember(track.id) { mutableStateOf<String?>(null) }
    var attempt by remember(track.id) { mutableStateOf(0) }
    LaunchedEffect(track.id, attempt) {
        error = null
        val title = RecordingSearch.versionTitle(track)
        val query = RecordingSearch.versionQuery(track)
        val summary = YouTube.searchSummary(query).getOrNull()
        val matches = summary?.summaries.orEmpty().flatMap { it.items }.filterIsInstance<SongItem>()
            .filter { it.id != track.id && RecordingSearch.sameTitle(track, it) }
            .visibleSearchItems(context, allowAiLookup = false)
        val titleMatches = if (query != title && matches.count { RecordingSearch.related(track, it) } >= 4) null
            else YouTube.search(title, YouTube.SearchFilter.FILTER_SONG).getOrNull()
        if (summary == null && titleMatches == null) {
            error = "Couldn’t find versions. Check your connection and retry."
        } else {
            candidates = (matches + titleMatches?.items.orEmpty().filterIsInstance<SongItem>())
                .filter { it.id != track.id && RecordingSearch.sameTitle(track, it) }
                .distinctBy { it.id }
                .visibleSearchItems(context, allowAiLookup = false)
                .sortedByDescending { RecordingSearch.related(track, it) }
                .take(8)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find another version") },
        text = {
            val results = candidates
            when {
                error != null && results == null -> Text(error.orEmpty())
                results == null -> Text("Looking for recordings of this song…")
                results.isEmpty() -> Text("No other recordings found for this title.")
                else -> LazyColumn(
                    Modifier.heightIn(max = 242.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
                    items(results, key = { it.id }, contentType = { "recording" }) { candidate ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable {
                                if (onChoose(candidate.toMediaMetadata())) onDismiss()
                                else error = "The queue is still loading. Try again in a moment."
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(candidate.thumbnail, null,
                                    Modifier.size(44.dp).clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Crop)
                                Column(Modifier.weight(1f)) {
                                    Text(candidate.title, style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(
                                    candidate.artists.joinToString { it.name }.takeIf(String::isNotBlank),
                                    candidate.album?.name,
                                    "Video".takeIf { listOf(candidate).filterVideo().isEmpty() },
                                    candidate.duration?.takeIf { it > 0 }?.let { DateUtils.formatElapsedTime(it.toLong()) },
                                    ).joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (error != null && candidates == null) {
                TextButton(onClick = { attempt++ }) { Text("Retry") }
            }
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
