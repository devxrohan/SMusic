package com.devxrohan.smusic.playback

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.devxrohan.smusic.models.MediaMetadata

internal fun MediaMetadata.isReadyOffline(downloads: Map<String, Download>): Boolean =
    id.startsWith("content://") || id.startsWith("file://") || downloads[id]?.state == Download.STATE_COMPLETED

internal fun missingPlaylistDownloads(tracks: List<MediaMetadata>, downloads: Map<String, Download>) =
    tracks.distinctBy { it.id }.filter {
        !it.isReadyOffline(downloads) &&
            downloads[it.id]?.state in setOf(null, Download.STATE_FAILED, Download.STATE_STOPPED)
    }

internal fun queuePlaylistDownloads(context: Context, tracks: List<MediaMetadata>) {
    tracks.forEach { track ->
        val request = DownloadRequest.Builder(track.id, track.id.toUri())
            .setCustomCacheKey(track.id).setData(track.title.encodeToByteArray()).build()
        DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
    }
}

private const val PlaylistPaused = 917

internal val Download.isPlaylistPaused: Boolean
    get() = state == Download.STATE_STOPPED && stopReason == PlaylistPaused

internal val Download.isPlaylistDownloadActive: Boolean
    get() = state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING

internal suspend fun togglePlaylistDownloads(
    context: Context,
    tracks: List<MediaMetadata>,
    downloads: Map<String, Download>,
    beforeDownload: suspend (List<MediaMetadata>) -> Unit,
    allowRemove: Boolean = true,
) {
    val entries = tracks.mapNotNull { downloads[it.id] }.distinctBy { it.request.id }
    val active = entries.filter { it.isPlaylistDownloadActive }
    val paused = entries.filter { it.isPlaylistPaused }
    val missing = missingPlaylistDownloads(tracks, downloads)
    when {
        active.isNotEmpty() -> active.forEach {
            DownloadService.sendSetStopReason(context, ExoDownloadService::class.java, it.request.id, PlaylistPaused, false)
        }
        paused.isNotEmpty() -> paused.forEach {
            DownloadService.sendSetStopReason(
                context, ExoDownloadService::class.java, it.request.id, Download.STOP_REASON_NONE, false,
            )
        }
        missing.isNotEmpty() -> {
            beforeDownload(missing)
            queuePlaylistDownloads(context, missing)
        }
        allowRemove && tracks.isNotEmpty() && tracks.all { it.isReadyOffline(downloads) } -> entries
            .filter { it.state == Download.STATE_COMPLETED }
            .forEach { DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, it.request.id, false) }
    }
}
