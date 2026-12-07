package com.devxrohan.smusic.utils

import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.models.MediaMetadata

internal suspend fun MusicDatabase.refetchTrackMetadata(id: String): MediaMetadata? {
    val fresh = YouTube.queue(listOf(id)).getOrNull()
        ?.firstOrNull { it.id == id }?.toMediaMetadata() ?: return null
    return try {
        withTransaction {
            val saved = getSongById(id)
            if (saved == null) insert(fresh) else update(saved, fresh)
        }
        fresh
    } catch (error: android.database.SQLException) {
        timber.log.Timber.w(error, "Unable to refresh track metadata")
        fresh
    }
}
