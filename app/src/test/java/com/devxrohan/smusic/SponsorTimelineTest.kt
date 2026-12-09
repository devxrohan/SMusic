package com.devxrohan.smusic

import com.devxrohan.smusic.playback.SponsorSpan
import com.devxrohan.smusic.playback.SponsorTimeline
import org.junit.Assert.assertEquals
import org.junit.Test

class SponsorTimelineTest {
    private val timeline = SponsorTimeline.create(
        "track",
        30_000L,
        listOf(SponsorSpan(12_000, 14_000), SponsorSpan(2_000, 5_000), SponsorSpan(4_000, 7_000)),
    )

    @Test
    fun overlappingSkipsAreCountedOnce() {
        assertEquals(23_000L, timeline.musicDurationMs)
        assertEquals(2_000L, timeline.lyricPosition(7_000))
        assertEquals(9_000L, timeline.lyricPosition(16_000))
    }

    @Test
    fun lyricSeeksAtCutBoundariesResumeAfterTheSkip() {
        assertEquals(7_000L, timeline.mediaPosition(2_000))
        assertEquals(14_000L, timeline.mediaPosition(7_000))
        assertEquals(16_000L, timeline.mediaPosition(9_000))
    }

    @Test
    fun highlightInsideASkipSeeksToFirstPlayablePosition() {
        assertEquals(7_000L, timeline.nextPlayablePosition(4_000))
        assertEquals(8_000L, timeline.nextPlayablePosition(8_000))
    }
}
