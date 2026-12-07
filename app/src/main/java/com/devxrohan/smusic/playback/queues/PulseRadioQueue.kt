package com.devxrohan.smusic.playback.queues

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import com.devxrohan.smusic.constants.SimilarContent
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.extensions.metadata
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.WatchEndpoint
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.pulse.PulseEngine
import com.devxrohan.smusic.utils.get
import com.devxrohan.smusic.utils.getSuspend
import com.devxrohan.smusic.utils.isLabeledAiGenerated
import com.devxrohan.smusic.constants.HideAiGeneratedSongsKey

/** Preserve provider pagination and expand seed-aware radio only when Similar Content is enabled. */
class PulseRadioQueue(
    private val seed: MediaMetadata,
    private val pulse: PulseEngine,
    private val database: MusicDatabase,
    private val settings: DataStore<Preferences>? = null,
) : Queue {
    private val inner = YouTubeQueue.radio(seed)
    private val seedArtists = seed.artists.mapNotNull { it.id }
    private val expandedIds = linkedSetOf(seed.id)
    private var authenticated = false
    private var seedExpansionComplete = false
    override val preloadItem: MediaMetadata? = seed

    private fun similarContentEnabled(): Boolean = settings?.get(SimilarContent, true) ?: pulse.similarContentEnabled()

    override suspend fun getInitialStatus(): Queue.Status {
        authenticated = pulse.hasConnectedYouTubeAccount()
        val raw = inner.getInitialStatus()
        val status = if (raw.items.any { it.mediaId == seed.id }) raw
            else raw.copy(items = listOf(seed.toMediaItem()) + raw.items, mediaItemIndex = 0)
        status.items.forEach { expandedIds.add(it.mediaId) }
        val ranked = smart(status.items)
        val items = if (pulse.avoidQueueRepeats()) {
            val seedEntry = ranked.firstOrNull { it.mediaId == seed.id } ?: seed.toMediaItem()
            val continuation = QueueContinuationPolicy.unseen(
                ranked,
                occupied = setOf(seed.id),
                recordingKeys = setOfNotNull(QueueContinuationPolicy.recordingKey(seed)),
                recordingKeyOf = { it.metadata?.let(QueueContinuationPolicy::recordingKey) },
                idOf = { it.mediaId },
            )
            listOf(seedEntry) + continuation
        } else ranked
        val index = items.indexOfFirst { it.mediaId == seed.id }.coerceAtLeast(0)
        return status.copy(items = items, mediaItemIndex = index)
    }

    override fun hasNextPage(): Boolean = inner.hasNextPage() ||
        (similarContentEnabled() && !seedExpansionComplete)

    override suspend fun nextPage(): List<MediaItem> {
        val provider = if (inner.hasNextPage()) {
            runCatching { inner.nextPage() }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else emptyList() }
        } else emptyList()
        provider.forEach { expandedIds.add(it.mediaId) }
        return smart(provider)
    }

    private suspend fun smart(
        items: List<MediaItem>,
    ): List<MediaItem> {
        val hideAi = settings?.getSuspend(HideAiGeneratedSongsKey, true) ?: pulse.hideAiGeneratedSongs()
        fun MediaItem.isAllowed(): Boolean {
            val track = metadata ?: return true
            return mediaId == seed.id || !hideAi || !isLabeledAiGenerated(track.title, track.artists.map { it.name })
        }
        val visibleItems = items.filter { it.isAllowed() }
        return runCatching {
            val music = visibleItems.filter { mi ->
                mi.mediaId == seed.id || (mi.metadata?.duration ?: -1).let { it <= 0 || it in 30..900 }
            }

            val candidatePool = ArrayList<MediaItem>(music)
            // Exhaust the seed's radio before using its related shelf; never walk recommendations of recommendations.
            if (music.isEmpty() && !inner.hasNextPage() && similarContentEnabled() && !seedExpansionComplete) {
                seedExpansionComplete = true
                val endpoint = inner.initialRelatedEndpoint
                    ?: YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                val related = endpoint?.let { YouTube.related(it, authenticated = authenticated).getOrNull()?.songs.orEmpty() }.orEmpty()
                related.take(20).map { it.toMediaItem() }.forEach { item ->
                    if (item.isAllowed() && expandedIds.add(item.mediaId)) {
                        candidatePool.add(item)
                    }
                }
            }

            if (candidatePool.isEmpty()) return@runCatching emptyList<MediaItem>()
            val flagged = if (hideAi) pulse.communityAiTracks(
                candidatePool.asSequence().filter { it.mediaId != seed.id }.mapNotNull { it.metadata }.toList(),
            ) else emptySet()
            val candidates = candidatePool.distinctBy { it.mediaId }.filterNot { it.mediaId in flagged }
            val languageMatched = pulse.filterRadioLanguages(seed, candidates) { it.metadata }
            val ranked = pulse.rankForRadio(
                items = languageMatched,
                idOf = { it.mediaId },
                artistIdsOf = { mi -> mi.metadata?.artists?.mapNotNull { it.id }.orEmpty() },
                seedId = seed.id,
                seedArtistIds = seedArtists,
                preserveSeedProximity = true,
            )
            ranked
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            visibleItems
        }
    }
}
