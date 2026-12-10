@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.playback

import androidx.media3.common.MediaItem
import com.devxrohan.smusic.extensions.metadata
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.devxrohan.smusic.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import com.devxrohan.smusic.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.models.toMediaMetadata
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal class MusicOnlyResolver(
    private val preferred: (String) -> Boolean = { false },
    private val downloaded: (String) -> Boolean,
) {
    private data class Answer(val track: MediaMetadata?, val expires: Long)
    private val answers = LinkedHashMap<String, Answer>()
    private val gate = Mutex()

    fun canResolve(item: MediaItem): Boolean {
        val track = item.metadata ?: return false
        val scheme = item.localConfiguration?.uri?.scheme
        return track.musicVideoType in setOf(MUSIC_VIDEO_TYPE_OMV, MUSIC_VIDEO_TYPE_UGC) &&
            youtubeId.matches(track.id) && scheme != "file" && scheme != "content" &&
            !downloaded(track.id) && !preferred(track.id)
    }

    suspend fun resolve(item: MediaItem): MediaItem {
        val track = item.metadata ?: return item
        if (!canResolve(item)) return item
        return withTimeoutOrNull(6_000) {
            gate.withLock {
                answers[track.id]?.takeIf { it.expires > System.currentTimeMillis() }?.let {
                    return@withLock it.track?.toMediaItem()?.retainQueueExtras(item) ?: item
                }
                val official = if (!YouTube.cookie.isNullOrBlank()) {
                    withTimeoutOrNull(1_700) {
                        YouTube.musicVersionPairResponse(track.id).getOrNull()?.let { officialAudioVersion(it, track) }
                    }
                } else null
                val answer = official?.let { Answer(it, System.currentTimeMillis() + 21_600_000) }
                    ?: search(track)
                if (answer != null) {
                    if (answers.size >= 128) answers.remove(answers.keys.first())
                    answers[track.id] = answer
                }
                answer?.track?.toMediaItem()?.retainQueueExtras(item) ?: item
            }
        } ?: item
    }

    private suspend fun search(track: MediaMetadata): Answer? {
        val artists = track.artists.map { it.name }
        if (artists.all(String::isBlank)) return null
        val queries = listOf(
            "${MusicVersionMatch.normalized(track.title)} ${artists.first()}",
            "${track.title.substringBefore(" | ")} ${artists.joinToString(" ")}",
        ).distinct()
        var allAnswered = true
        for (query in queries) {
            val result = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
            if (result == null) {
                allAnswered = false
                continue
            }
            val match = result.items.filterIsInstance<SongItem>().firstOrNull { candidate ->
                val type = candidate.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType
                val candidateDuration = candidate.duration ?: -1
                val mayHaveVideoIntro = type in audioTypes && track.musicVideoType == MUSIC_VIDEO_TYPE_OMV &&
                    candidateDuration > 0 && track.duration - candidateDuration in 0..maxOf(18, track.duration / 7)
                candidate.id != track.id && (type == null || type in audioTypes) &&
                    MusicVersionMatch.matches(
                        track.title, artists, if (mayHaveVideoIntro) -1 else track.duration,
                        candidate.title, candidate.artists.map { it.name }, candidateDuration,
                    )
            }
            if (match != null) {
                return Answer(match.toMediaMetadata().copy(musicVideoType = MUSIC_VIDEO_TYPE_ATV),
                    System.currentTimeMillis() + 21_600_000)
            }
        }
        return if (allAnswered) Answer(null, System.currentTimeMillis() + 90_000) else null
    }

    private companion object {
        val audioTypes = setOf(MUSIC_VIDEO_TYPE_ATV, "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")
        val youtubeId = Regex("[A-Za-z0-9_-]{11}")

        fun officialAudioVersion(body: String, track: MediaMetadata): MediaMetadata? {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val row = renderers(root).firstNotNullOfOrNull { wrapper ->
                val primary = wrapper.optJSONObject("primaryRenderer")?.optJSONObject("playlistPanelVideoRenderer")
                    ?: return@firstNotNullOfOrNull null
                val others = wrapper.optJSONArray("counterpart") ?: return@firstNotNullOfOrNull null
                val counterparts = (0 until others.length()).mapNotNull {
                    others.optJSONObject(it)?.optJSONObject("counterpartRenderer")?.optJSONObject("playlistPanelVideoRenderer")
                }
                val candidates = when {
                    primary.optString("videoId") == track.id -> counterparts
                    counterparts.any { it.optString("videoId") == track.id } -> listOf(primary)
                    else -> emptyList()
                }
                candidates.firstOrNull { candidate ->
                    val id = candidate.optString("videoId")
                    val type = candidate.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")
                        ?.optJSONObject("watchEndpointMusicSupportedConfigs")
                        ?.optJSONObject("watchEndpointMusicConfig")?.optString("musicVideoType").orEmpty()
                    val title = candidate.optJSONObject("title")?.let { value ->
                        value.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: value.optString("simpleText")
                    }.orEmpty()
                    id != track.id && youtubeId.matches(id) && type in audioTypes &&
                        MusicVersionMatch.losslessTitle(title) == MusicVersionMatch.losslessTitle(track.title)
                }
            } ?: return null
            val thumbnails = row.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val cover = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url")?.takeIf(String::isNotBlank)
            val length = row.optJSONObject("lengthText")?.let { text ->
                text.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: text.optString("simpleText")
            }?.split(':')?.mapNotNull(String::toIntOrNull)?.takeIf { it.size in 2..3 }
                ?.fold(0) { seconds, part -> seconds * 60 + part }
            if (length != null && track.duration > 0 &&
                (length - track.duration !in -maxOf(18, track.duration / 7)..2)
            ) return null
            return track.copy(id = row.optString("videoId"), thumbnailUrl = cover ?: track.thumbnailUrl,
                duration = length ?: track.duration, setVideoId = null, musicVideoType = MUSIC_VIDEO_TYPE_ATV)
        }

        fun renderers(value: Any?): Sequence<JSONObject> = sequence {
            when (value) {
                is JSONObject -> {
                    value.optJSONObject("playlistPanelVideoWrapperRenderer")?.let { yield(it) }
                    for (key in value.keys()) yieldAll(renderers(value.opt(key)))
                }
                is JSONArray -> for (index in 0 until value.length()) yieldAll(renderers(value.opt(index)))
            }
        }
    }
}
