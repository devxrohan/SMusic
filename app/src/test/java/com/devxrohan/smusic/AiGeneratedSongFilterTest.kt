package com.devxrohan.smusic

import com.devxrohan.smusic.utils.isLabeledAiGenerated
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiGeneratedSongFilterTest {
    @Test fun hidesDisclosedAiTracks() {
        assertTrue(isLabeledAiGenerated("Track (AI Cover)", emptyList()))
        assertTrue(isLabeledAiGenerated("Track - Made with Suno", emptyList()))
        assertTrue(isLabeledAiGenerated("Track", listOf("AI Covers - Topic")))
    }

    @Test fun preservesOrdinaryTitlesAndHumanCovers() {
        assertFalse(isLabeledAiGenerated("AI", listOf("Aiko")))
        assertFalse(isLabeledAiGenerated("Track (Acoustic Cover)", listOf("Udio Quartet")))
        assertFalse(isLabeledAiGenerated("Made with Love", emptyList()))
    }
}
