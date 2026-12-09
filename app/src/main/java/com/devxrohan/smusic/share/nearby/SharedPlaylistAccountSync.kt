package com.devxrohan.smusic.share.nearby

import android.content.Context
import androidx.room.withTransaction
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.spotify.spotifyServices
import com.devxrohan.smusic.utils.isYouTubeAccountWriteBackAllowed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal const val SharedTrackPlaceholder = "Shared track"
private val youtubeExportMutex = Mutex()
private val exportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun scheduleSharedPlaylistExport(
    context: Context,
    database: MusicDatabase,
    playlistId: String,
    trackIds: List<String>,
) {
    val application = context.applicationContext
    exportScope.launch {
        try {
            val unresolved = database.withTransaction {
                trackIds.distinct().filter { database.getSongById(it)?.song?.title == SharedTrackPlaceholder }
            }
            unresolved.chunked(50).forEach { batch ->
                YouTube.queue(batch).fold(
                    onSuccess = { tracks ->
                        database.withTransaction {
                            tracks.forEach { database.fillSharedTrackDetails(it.toMediaMetadata(), SharedTrackPlaceholder) }
                        }
                    },
                    onFailure = { if (it is CancellationException) throw it },
                )
            }
            exportSharedPlaylistToAccounts(application, database, playlistId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            timber.log.Timber.w("Shared playlist sync failed: %s", failure.javaClass.simpleName)
        }
    }
}

private suspend fun exportSharedPlaylistToAccounts(
    context: Context,
    database: MusicDatabase,
    playlistId: String,
): Unit = withContext(Dispatchers.IO) {
    youtubeExportMutex.withLock {
        if (isYouTubeAccountWriteBackAllowed()) {
            try {
                val playlist = database.playlist(playlistId).first()?.playlist
                if (playlist != null && playlist.browseId == null) {
                    val trackIds = database.playlistTrackIds(playlistId)
                    if (trackIds.isNotEmpty() && isYouTubeAccountWriteBackAllowed()) {
                        val remoteId = YouTube.createPlaylistWithTracks(playlist.name, trackIds)
                        database.transaction {
                            update(playlist.copy(browseId = remoteId, remoteSongCount = trackIds.size))
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                timber.log.Timber.w("Shared playlist YouTube Music sync failed: %s", failure.javaClass.simpleName)
            }
        }
    }
    try {
        val result = spotifyServices(context).outboundSync().exportSharedPlaylist(playlistId)
        if (result != null && result.unmatchedSongs > 0) {
            timber.log.Timber.w("Shared playlist Spotify sync has %d unmatched tracks", result.unmatchedSongs)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        timber.log.Timber.w("Shared playlist Spotify sync failed: %s", failure.javaClass.simpleName)
    }
}
