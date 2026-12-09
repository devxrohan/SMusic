@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.playback

import androidx.media3.common.Player
import android.os.SystemClock
import com.devxrohan.smusic.utils.MetadataHttp
import com.devxrohan.smusic.utils.RequestCoalescer
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray

internal class SponsorSegmentSkipper(private val scope: CoroutineScope) {
    private data class Segment(val start: Long, val end: Long, val duration: Long)

    private val responses = RequestCoalescer<String, List<Segment>>(maxEntries = 128, ttlMillis = 6 * 60 * 60_000L)
    private val retryAfter = android.util.LruCache<String, Long>(32)
    private var scheduled: Job? = null
    private var activePlayer: Player? = null
    private var activeItemId: String? = null
    private val _timeline = MutableStateFlow(SponsorTimeline.Empty)
    val timeline = _timeline.asStateFlow()

    fun update(player: Player, enabled: Boolean, reschedule: Boolean = false) {
        val id = player.currentMediaItem?.mediaId
        if (!enabled || id == null || !videoId.matches(id)) {
            stop()
            return
        }
        if (_timeline.value.trackId != id) _timeline.value = SponsorTimeline.Empty
        if (!player.playWhenReady) {
            cancelSchedule()
            return
        }
        if (!reschedule && activePlayer === player && activeItemId == id &&
            (scheduled?.isActive == true || !player.isPlaying)
        ) return
        cancelSchedule()
        activePlayer = player
        activeItemId = id
        scheduled = scope.launch {
            if ((retryAfter.get(id) ?: 0L) > SystemClock.elapsedRealtime()) return@launch
            val segments = responses.load(id) {
                try {
                    Result.success(loadSegments(id))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    retryAfter.put(id, SystemClock.elapsedRealtime() + 60_000L)
                    Result.failure(failure)
                }
            }.getOrNull().orEmpty()
            val duration = player.duration
            if (duration <= 0) return@launch
            val valid = segments.filter { segment ->
                segment.start < duration && segment.end <= duration + 500 &&
                    (segment.duration == 0L || abs(segment.duration - duration) <= 2_000L)
            }
            if (!isActive || player.currentMediaItem?.mediaId != id) return@launch
            val currentTimeline = SponsorTimeline.create(id, duration, valid.map { SponsorSpan(it.start, it.end) })
            _timeline.value = currentTimeline
            while (isActive && player.isPlaying && player.currentMediaItem?.mediaId == id) {
                val position = player.currentPosition
                val next = currentTimeline.spans.firstOrNull { it.endMs > position + 75 } ?: return@launch
                if (next.startMs <= position) {
                    player.seekTo(next.endMs)
                    return@launch
                }
                delay(((next.startMs - position) / player.playbackParameters.speed).toLong().coerceAtLeast(25))
            }
        }
    }

    fun stop() {
        cancelSchedule()
        _timeline.value = SponsorTimeline.Empty
    }

    private fun cancelSchedule() {
        scheduled?.cancel()
        scheduled = null
        activePlayer = null
        activeItemId = null
    }

    private suspend fun loadSegments(id: String): List<Segment> {
        val prefix = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
            .take(2).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        val response = MetadataHttp.get(
            "https://sponsor.ajay.app/api/skipSegments/$prefix?category=sponsor&category=music_offtopic&actionType=skip&trimUUIDs=true",
            maxBytes = 256 * 1024,
        )
        if (response.status == 404) return emptyList()
        if (response.status !in 200..299) throw IOException("Sponsor segment lookup failed")
        val rows = JSONArray(response.body)
        return (0 until rows.length()).asSequence().mapNotNull(rows::optJSONObject)
            .filter { it.optString("videoID") == id }
            .flatMap { row ->
                val segments = row.optJSONArray("segments") ?: return@flatMap emptySequence()
                (0 until segments.length()).asSequence().mapNotNull(segments::optJSONObject)
            }.mapNotNull { row ->
                if (row.optString("category") !in skipCategories ||
                    row.optString("actionType", "skip") != "skip"
                ) {
                    return@mapNotNull null
                }
                val time = row.optJSONArray("segment") ?: return@mapNotNull null
                val start = time.optDouble(0)
                val end = time.optDouble(1)
                val duration = row.optDouble("videoDuration", 0.0)
                if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start ||
                    end > 24 * 60 * 60 || !duration.isFinite() || duration < 0) return@mapNotNull null
                Segment((start * 1_000).toLong(), (end * 1_000).toLong(), (duration * 1_000).toLong())
            }.sortedBy { it.start }.take(40).toList()
    }

    private companion object {
        val videoId = Regex("[A-Za-z0-9_-]{11}")
        val skipCategories = setOf("sponsor", "music_offtopic")
    }
}
