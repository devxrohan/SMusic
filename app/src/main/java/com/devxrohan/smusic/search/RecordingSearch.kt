package com.devxrohan.smusic.search

import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.MusicVersionMatch

internal object RecordingSearch {
    private val versionWords = Regex(
        """\b(live|slowed|speed up|sped up|nightcore|remix|remastered|remaster|cover|karaoke|instrumental|acoustic|demo|edit)\b""",
    )
    private val versionSuffix = Regex("""\s+(?:\([^)]*\)|\[[^\]]*\]|[-–—|]\s+.+)\s*$""")
    private val plainSuffix = Regex(
        """\s+(live(?: at .+)?|slowed(?: and reverb| reverb)?|sped up|speed up|karaoke|instrumental|acoustic|remix|cover|remaster(?:ed)?(?: \d{4})?)$""",
    )

    private fun versionFlags(value: String): Set<String> =
        versionWords.findAll(value).map { match ->
            when (match.value) {
                "speed up" -> "sped up"
                "remastered" -> "remaster"
                else -> match.value
            }
        }.toSet()

    private fun baseTitle(title: String): String {
        val suffix = versionSuffix.find(title)
        if (suffix != null && versionFlags(MusicVersionMatch.normalized(suffix.value)).isNotEmpty()) {
            return MusicVersionMatch.losslessTitle(title.take(suffix.range.first))
        }
        return MusicVersionMatch.losslessTitle(title).replace(plainSuffix, "")
    }

    private fun artistKey(name: String) = MusicVersionMatch.normalized(name.removeSuffix(" - Topic"))

    fun groupKey(song: SongItem): Pair<String, String>? =
        groupKey(song.title, song.artists.firstOrNull()?.name)

    private fun groupKey(title: String, artist: String?): Pair<String, String>? {
        val base = baseTitle(title).takeIf(String::isNotBlank) ?: return null
        val primaryArtist = artist?.let(::artistKey)?.takeIf(String::isNotBlank) ?: return null
        return base to primaryArtist
    }

    fun related(first: SongItem, second: SongItem): Boolean {
        return groupKey(first)?.let { it == groupKey(second) } == true
    }

    fun related(track: MediaMetadata, candidate: SongItem): Boolean =
        groupKey(track.title, track.artists.firstOrNull()?.name)?.let { it == groupKey(candidate) } == true

    fun sameTitle(track: MediaMetadata, candidate: SongItem): Boolean =
        baseTitle(track.title).takeIf(String::isNotBlank) == baseTitle(candidate.title)

    fun bestMatch(query: String, tracks: List<SongItem>): SongItem? {
        val normalizedQuery = MusicVersionMatch.normalized(query)
        return tracks.distinctBy { it.id }.mapNotNull { track ->
            val title = MusicVersionMatch.losslessTitle(track.title)
            val base = baseTitle(track.title)
            if (base.isBlank()) return@mapNotNull null
            val artist = track.artists.firstOrNull()?.name?.let(::artistKey).orEmpty()
            val withoutArtist = if (artist.isBlank()) normalizedQuery
                else " $normalizedQuery ".replace(" $artist ", " ").trim()
            val hasArtist = withoutArtist != normalizedQuery
            val requested = versionFlags(withoutArtist.removePrefix(base))
            val actual = versionFlags(title.removePrefix(base))
            val score = when {
                withoutArtist == title -> 120
                !withoutArtist.startsWith("$base ") && withoutArtist != base -> return@mapNotNull null
                requested.isNotEmpty() && actual != requested -> return@mapNotNull null
                withoutArtist == base && actual.isEmpty() -> 115
                requested.isNotEmpty() && (hasArtist || versionWords.replace(
                    withoutArtist.removePrefix(base), "").trim().isBlank()) -> 105
                else -> return@mapNotNull null
            }
            track to (score + (if (hasArtist) 25 else 0) + (if (track.album != null) 4 else 0))
        }.maxByOrNull { it.second }?.first
    }

    fun versionTitle(track: MediaMetadata): String =
        baseTitle(track.title).ifBlank { track.title }

    fun versionQuery(track: MediaMetadata): String =
        listOfNotNull(versionTitle(track).takeIf(String::isNotBlank),
            track.artists.firstOrNull()?.name?.takeIf(String::isNotBlank)).joinToString(" ")
}
