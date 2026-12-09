package com.devxrohan.smusic.innertube

import com.devxrohan.smusic.innertube.utils.playbackPageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackAccountTest {
    @Test
    fun delegatedPageRequiresAnAuthenticatedBrandAccount() {
        val pageId = "123456789012345678901"
        assertEquals(pageId, playbackPageId("sample-sapisid", pageId))
        assertNull(playbackPageId(null, pageId))
        assertNull(playbackPageId("sample-sapisid", null))
        assertNull(playbackPageId("sample-sapisid", "123||456"))
        assertNull(playbackPageId("sample-sapisid", "123\r\nExample: invalid"))
    }
}
