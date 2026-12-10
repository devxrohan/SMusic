package com.devxrohan.smusic

import com.devxrohan.smusic.innertube.models.Album
import com.devxrohan.smusic.innertube.models.Artist
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.search.RecordingSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingSearchTest {
    private val original = song("studio", "Beanie", album = Album("Album", "album"))
    private val live = song("live", "Beanie (Live)")
    private val slowed = song("slowed", "Beanie - Slowed")
    private val cover = song("cover", "Beanie (Cover)", artist = "Another Artist")

    @Test
    fun ranksOriginalAndExplicitVersions() {
        val candidates = listOf(cover, slowed, live, original)
        assertEquals(original, RecordingSearch.bestMatch("Beanie Chezile", candidates))
        assertEquals(slowed, RecordingSearch.bestMatch("Beanie Chezile slowed", candidates))
        assertEquals(live, RecordingSearch.bestMatch("Beanie live Chezile", candidates))
        assertNull(RecordingSearch.bestMatch("Beanie Unknown Artist", candidates))
        assertNull(RecordingSearch.bestMatch("Beanie Chezile remix", candidates))
    }

    @Test
    fun groupsVersionsOnlyForTheSameArtistAndTitle() {
        assertTrue(RecordingSearch.related(original, live))
        assertTrue(RecordingSearch.related(original, slowed))
        assertFalse(RecordingSearch.related(original, cover))
        assertFalse(RecordingSearch.related(original, song("other", "Another Song")))
    }

    private fun song(id: String, title: String, artist: String = "Chezile", album: Album? = null) =
        SongItem(id, title, listOf(Artist(artist, null)), album = album, thumbnail = "")
}
