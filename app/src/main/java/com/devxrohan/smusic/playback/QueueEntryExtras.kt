package com.devxrohan.smusic.playback

import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline

private const val ManualQueueKey = "smusic.manual_queue"
private const val ShuffleTrackKey = "smusic.shuffle_track"

internal fun Timeline.playbackOrder(shuffle: Boolean): List<Int> =
    generateSequence(getFirstWindowIndex(shuffle)) { index ->
        getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle).takeIf { it != C.INDEX_UNSET }
    }.takeWhile { it != C.INDEX_UNSET }.toList()

internal val MediaItem.isManualQueueEntry: Boolean
    get() = requestMetadata.extras?.getBoolean(ManualQueueKey) == true

internal val MediaItem.shuffleTrackId: String?
    get() = requestMetadata.extras?.getString(ShuffleTrackKey)

internal fun MediaItem.asManualQueueEntry() = withQueueExtras { putBoolean(ManualQueueKey, true) }

internal fun MediaItem.asShuffleTrack() = withQueueExtras { putString(ShuffleTrackKey, mediaId) }

internal fun MediaItem.restoreQueueFlags(manual: Boolean, originalTrack: String?): MediaItem {
    if (!manual && originalTrack == null) return this
    return withQueueExtras {
        if (manual) putBoolean(ManualQueueKey, true)
        originalTrack?.let { putString(ShuffleTrackKey, it) }
    }
}

internal fun MediaItem.retainQueueExtras(source: MediaItem): MediaItem {
    return restoreQueueFlags(source.isManualQueueEntry, source.shuffleTrackId)
}

private fun MediaItem.withQueueExtras(update: Bundle.() -> Unit): MediaItem {
    val extras = Bundle(requestMetadata.extras ?: Bundle()).apply(update)
    return buildUpon().setRequestMetadata(requestMetadata.buildUpon().setExtras(extras).build()).build()
}
