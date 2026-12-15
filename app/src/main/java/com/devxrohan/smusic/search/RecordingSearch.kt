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
        return rankMatches(query, tracks).firstOrNull()
    }

    fun rankMatches(query: String, tracks: List<SongItem>): List<SongItem> {
        val normalizedQuery = MusicVersionMatch.losslessTitle(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        return tracks.mapNotNull { track ->
            val title = MusicVersionMatch.losslessTitle(track.title)
            val base = baseTitle(track.title)
            if (base.isBlank()) return@mapNotNull null
            val actual = versionFlags(title.removePrefix(base))
            val artists = track.artists.map { artistKey(it.name) }.filter(String::isNotBlank)
            val credits = (artists + artists.joinToString(" ")).distinct().filter(String::isNotBlank)
            val titleScore = scoreTitle(normalizedQuery, title, base, actual)
            val artistScore = credits.mapNotNull { artist ->
                val withoutArtist = when {
                    normalizedQuery.startsWith("$artist ") -> normalizedQuery.removePrefix("$artist ")
                    normalizedQuery.endsWith(" $artist") -> normalizedQuery.removeSuffix(" $artist")
                    // Accept "title artist slowed" while keeping the version words in the query.
                    normalizedQuery.startsWith("$base $artist ") ->
                        base + normalizedQuery.removePrefix("$base $artist")
                    else -> return@mapNotNull null
                }
                scoreTitle(withoutArtist, title, base, actual)?.plus(40)
            }.maxOrNull()
            val score = maxOf(titleScore ?: 0, artistScore ?: 0)
            if (score == 0) null else track to (score + if (track.album != null) 4 else 0)
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.id }
    }

    private fun scoreTitle(query: String, title: String, base: String, actual: Set<String>): Int? {
        if (query == title) return 120
        if (!query.startsWith("$base ")) return null
        val qualifier = query.removePrefix("$base ")
        val requested = versionFlags(qualifier)
        return 105.takeIf {
            requested.isNotEmpty() && requested == actual &&
                versionWords.replace(qualifier, "").trim().isEmpty()
        }
    }

    fun versionTitle(track: MediaMetadata): String =
        baseTitle(track.title).ifBlank { track.title }

    fun versionQuery(track: MediaMetadata): String =
        listOfNotNull(versionTitle(track).takeIf(String::isNotBlank),
            track.artists.firstOrNull()?.name?.takeIf(String::isNotBlank)).joinToString(" ")
}
