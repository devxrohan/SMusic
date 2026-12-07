package com.devxrohan.smusic.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.devxrohan.smusic.extensions.metadata
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Resolves the active video and the next item in playback order. */
internal class MusicOnlyQueueController(
    private val player: Player,
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val resolver: MusicOnlyResolver,
    private val canReplaceCurrent: () -> Boolean,
) : Player.Listener {
    private var job: Job? = null
    private var replacing = false

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (!replacing && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) refresh()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (!replacing) refresh()
    }
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
    override fun onRepeatModeChanged(repeatMode: Int) = refresh()

    fun refresh() {
        job?.cancel()
        if (!enabled()) return
        val timeline = player.currentTimeline
        val current = player.currentMediaItemIndex
        if (timeline.isEmpty || current !in 0 until player.mediaItemCount) return
        val next = timeline.getNextWindowIndex(current, player.repeatMode, player.shuffleModeEnabled)
        val slots = listOf(current, next).distinct().filter { it != C.INDEX_UNSET }
            .map { it to player.getMediaItemAt(it) }
        job = scope.launch {
            for ((index, original) in slots) {
                if (index == player.currentMediaItemIndex && !canReplaceCurrent()) continue
                if (!resolver.canResolve(original)) continue
                val answer = resolver.resolve(original)
                if (!enabled()) break
                val currentItem = index == player.currentMediaItemIndex
                if (index >= player.mediaItemCount || (currentItem && !canReplaceCurrent()) ||
                    player.getMediaItemAt(index) !== original || answer.mediaId == original.mediaId) continue
                replacing = true
                try {
                    val position = if (currentItem) player.currentPosition else 0
                    val duration = answer.metadata?.duration?.takeIf { it > 0 }?.times(1_000L)
                    player.replaceMediaItem(index, answer)
                    if (currentItem && position > 0) {
                        player.seekTo(index, position.coerceAtMost(duration?.minus(1) ?: position))
                    }
                } finally {
                    replacing = false
                }
            }
        }
    }

    fun close() {
        job?.cancel()
        player.removeListener(this)
    }
}
