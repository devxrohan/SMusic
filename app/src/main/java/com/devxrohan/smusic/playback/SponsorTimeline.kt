package com.devxrohan.smusic.playback

internal data class SponsorSpan(val startMs: Long, val endMs: Long)

@ConsistentCopyVisibility
internal data class SponsorTimeline private constructor(
    val trackId: String?,
    val durationMs: Long,
    val spans: List<SponsorSpan>,
) {
    val musicDurationMs = durationMs - spans.sumOf { it.endMs - it.startMs }

    fun lyricPosition(mediaPosition: Long): Long =
        mediaPosition - spans.sumOf { (mediaPosition - it.startMs).coerceIn(0, it.endMs - it.startMs) }

    fun mediaPosition(lyricPosition: Long): Long {
        var position = lyricPosition
        for (span in spans) {
            if (position < span.startMs) break
            position += span.endMs - span.startMs
        }
        return position
    }

    fun nextPlayablePosition(mediaPosition: Long): Long =
        spans.firstOrNull { mediaPosition >= it.startMs && mediaPosition < it.endMs }?.endMs ?: mediaPosition

    companion object {
        val Empty = SponsorTimeline(null, 0L, emptyList())

        fun create(trackId: String, durationMs: Long, spans: List<SponsorSpan>): SponsorTimeline {
            val merged = mutableListOf<SponsorSpan>()
            for (span in spans.sortedBy(SponsorSpan::startMs)) {
                val end = span.endMs.coerceAtMost(durationMs)
                if (span.startMs >= end) continue
                val last = merged.lastOrNull()
                if (last != null && span.startMs <= last.endMs) {
                    merged[merged.lastIndex] = last.copy(endMs = maxOf(last.endMs, end))
                } else {
                    merged += span.copy(endMs = end)
                }
            }
            return SponsorTimeline(trackId, durationMs, merged)
        }
    }
}
