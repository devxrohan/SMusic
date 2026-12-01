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
import com.devxrohan.smusic.models.toMediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Resolves metadata only; audio is fetched once through the normal playback cache. */
internal class MusicOnlyResolver(private val downloaded: (String) -> Boolean) {
    private data class Answer(val item: MediaItem, val expires: Long)
    private val answers = LinkedHashMap<String, Answer>()
    private val gate = Mutex()

    private val youtubeId = Regex("[A-Za-z0-9_-]{11}")

    fun canResolve(item: MediaItem): Boolean {
        val track = item.metadata ?: return false
        val type = track.musicVideoType
        if (type != MUSIC_VIDEO_TYPE_OMV && type != MUSIC_VIDEO_TYPE_UGC) return false
        val scheme = item.localConfiguration?.uri?.scheme
        return youtubeId.matches(track.id) && scheme != "file" && scheme != "content" && !downloaded(track.id)
    }

    suspend fun resolve(item: MediaItem): MediaItem {
        if (!canResolve(item)) return item
        return gate.withLock { resolveVideo(item) }
    }

    private suspend fun resolveVideo(item: MediaItem): MediaItem {
        val track = item.metadata ?: return item
        answers[track.id]?.takeIf { it.expires > System.currentTimeMillis() }?.let { return it.item }
        val resolved = try {
            withTimeoutOrNull(6_000) {
                val artistNames = track.artists.map { it.name }
                val query = "${MusicVersionMatch.normalized(track.title)} ${artistNames.firstOrNull().orEmpty()}"
                val candidates = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()?.items.orEmpty().filterIsInstance<SongItem>()
                val match = candidates.firstOrNull { candidate ->
                    val type = candidate.endpoint?.watchEndpointMusicSupportedConfigs
                        ?.watchEndpointMusicConfig?.musicVideoType
                    if (candidate.id == track.id || (type != null && type != MUSIC_VIDEO_TYPE_ATV &&
                            type != "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")) return@firstOrNull false
                    val duration = if (type == MUSIC_VIDEO_TYPE_ATV && track.musicVideoType == MUSIC_VIDEO_TYPE_OMV) {
                        -1
                    } else track.duration
                    MusicVersionMatch.matches(
                        track.title, artistNames, duration,
                        candidate.title, candidate.artists.map { it.name }, candidate.duration ?: -1,
                    )
                }
                match?.toMediaMetadata()?.let { metadata ->
                    metadata.copy(musicVideoType = metadata.musicVideoType ?: MUSIC_VIDEO_TYPE_ATV).toMediaItem()
                } ?: item
            } ?: item
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { item }
        if (answers.size >= 128) answers.remove(answers.keys.first())
        answers[track.id] = Answer(resolved, System.currentTimeMillis() + if (resolved.mediaId != track.id) 6 * 60 * 60_000L else 5 * 60_000L)
        return resolved
    }
}
