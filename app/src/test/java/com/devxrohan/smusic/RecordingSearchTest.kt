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

    @Test
    fun ranksTheRequestedArtistAheadOfAnUnrelatedResultAndOtherRecordings() {
        val wrongArtist = song("unrelated", "Beanie", artist = "Another Artist")
        val differentTitle = song("different", "Beanie Baby")
        val candidates = listOf(differentTitle, wrongArtist, live, slowed, original)

        assertEquals(listOf(original), RecordingSearch.rankMatches("Chezile - Beanie", candidates))
        assertEquals(listOf(slowed), RecordingSearch.rankMatches("Beanie Chezile slowed", candidates))
        assertEquals(listOf(wrongArtist, original), RecordingSearch.rankMatches("Beanie", candidates))
        assertNull(RecordingSearch.bestMatch("Beanie Chezile live radio", candidates))
    }

    @Test
    fun matchesASongWhoseTitleContainsItsArtistName() {
        val exact = song("exact", "Talk Talk", artist = "Talk Talk")
        val different = song("different", "Talk", artist = "Someone Else")

        assertEquals(exact, RecordingSearch.bestMatch("Talk Talk", listOf(different, exact)))
    }

    @Test
    fun keepsProviderOrderWhenDifferentArtistsShareAnExactTitle() {
        val providerFirst = song("first", "Beanie", artist = "Another Artist")
        assertEquals(providerFirst, RecordingSearch.bestMatch("Beanie", listOf(providerFirst, original)))
        assertEquals(original, RecordingSearch.bestMatch("Beanie Chezile", listOf(providerFirst, original)))
    }

    private fun song(id: String, title: String, artist: String = "Chezile", album: Album? = null) =
        SongItem(id, title, listOf(Artist(artist, null)), album = album, thumbnail = "")
}
