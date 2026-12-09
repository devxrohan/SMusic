package com.devxrohan.smusic.lyrics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.devxrohan.smusic.playback.PlayerConnection
import com.devxrohan.smusic.playback.SponsorTimeline
import kotlin.math.abs

private val lrcLength = Regex("""(?im)^\s*\[length:\s*(\d+):(\d+(?:\.\d+)?)\s*]""")

@Composable
internal fun rememberSponsorLyricsTiming(
    connection: PlayerConnection,
    trackId: String?,
    lyrics: String?,
): SponsorTimeline {
    val timeline by connection.service.sponsorTimeline.collectAsState()
    return remember(timeline, trackId, lyrics) {
        if (trackId == null || timeline.trackId != trackId || timeline.spans.isEmpty()) {
            return@remember SponsorTimeline.Empty
        }
        val durationTag = lyrics?.let(lrcLength::find)?.groupValues?.let { groups ->
            val minutes = groups[1].toLongOrNull() ?: return@let null
            val seconds = groups[2].toDoubleOrNull() ?: return@let null
            minutes * 60_000 + (seconds * 1_000).toLong()
        }
        val lastLine = if (durationTag == null && !lyrics.isNullOrBlank()) {
            SMusicLyricsUtils.parseAnyLyrics(lyrics).lastOrNull()?.time ?: 0L
        } else 0L
        val usesSourceTime = if (durationTag != null) {
            abs(durationTag - timeline.durationMs) < abs(durationTag - timeline.musicDurationMs)
        } else lastLine > timeline.musicDurationMs + 1_000
        if (usesSourceTime) SponsorTimeline.Empty else timeline
    }
}
