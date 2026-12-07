package com.devxrohan.smusic.ui.player

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.devxrohan.smusic.constants.SpotifyCanvasKey
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.BestPart
import com.devxrohan.smusic.playback.PlayerConnection
import com.devxrohan.smusic.spotify.SpotifyArtworkMotion
import com.devxrohan.smusic.ui.component.rememberUiResumed
import com.devxrohan.smusic.utils.rememberLowDataModeActive
import com.devxrohan.smusic.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal data class PreparedBestPart(val trackId: String, val start: BestPart.Start)

internal val LocalBestPartAccent = compositionLocalOf<Color?> { null }

internal val LocalPreparedBestPart = compositionLocalOf<PreparedBestPart?> { null }

@Composable
internal fun rememberPreparedBestPart(
    track: MediaMetadata?,
    duration: Long,
    lyrics: String?,
    enabled: Boolean,
): PreparedBestPart? {
    val lowData = rememberLowDataModeActive()
    val trackDuration = track?.duration?.takeIf { it > 0 }?.times(1_000L) ?: duration
    val prepared by produceState<PreparedBestPart?>(null, track?.id, trackDuration, lyrics, enabled, lowData) {
        if (!enabled || track == null) {
            value = null
            return@produceState
        }
        value = BestPart.find(track.id, trackDuration, lyrics, allowNetwork = !lowData)
            ?.let { PreparedBestPart(track.id, it) }
    }
    return prepared?.takeIf { it.trackId == track?.id }
}

@Composable
internal fun rememberSpotifyCanvas(
    track: MediaMetadata?,
    connection: PlayerConnection,
    expanded: Boolean,
    sheetVisible: Boolean,
    playing: Boolean,
    disabledId: String?,
): String? {
    val context = LocalContext.current
    val enabled by rememberPreference(SpotifyCanvasKey, true)
    val videoId by connection.artworkVideoId.collectAsState()
    val resumed = rememberUiResumed()
    val lowData = rememberLowDataModeActive()
    val allowed = track != null && enabled && resumed && !lowData && (expanded || sheetVisible) &&
        videoId != track.id && disabledId != track.id
    val file by key(track?.id) {
        produceState<String?>(null, allowed, expanded, playing) {
            if (!allowed) {
                value = null
            } else if (expanded && playing && value == null) {
                delay(280)
                value = try {
                    SpotifyArtworkMotion.load(
                        context, track, connection.service.spotifyArtworkAccount, connection.service.spotifyArtworkWebSession,
                    )?.toURI()?.toString()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    return file.takeIf { allowed }
}
