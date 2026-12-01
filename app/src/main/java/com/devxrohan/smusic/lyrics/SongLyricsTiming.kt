package com.devxrohan.smusic.lyrics

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import com.devxrohan.smusic.constants.LyricsOffsetMsKey
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.dataStoreCache
import com.devxrohan.smusic.utils.rememberPreference

internal const val MAX_SONG_OFFSET_MS = 5_000f

private fun songOffsetKey(songId: String) = floatPreferencesKey("lyrics_song_offset_$songId")

@Composable
internal fun songLyricsAdjustment(songId: String): Float = key(songId) {
    rememberPreference(remember { songOffsetKey(songId) }, 0f).value
}

internal suspend fun saveSongLyricsAdjustment(context: Context, songId: String, value: Float) {
    val key = songOffsetKey(songId)
    val offset = value.coerceIn(-MAX_SONG_OFFSET_MS, MAX_SONG_OFFSET_MS)
    context.dataStore.edit { it[key] = offset }
    dataStoreCache[key.name] = offset
}

@Composable
internal fun rememberEffectiveLyricsOffset(songId: String?): Long {
    val global = rememberPreference(LyricsOffsetMsKey, 0f).value
    val local = if (songId == null) 0f else songLyricsAdjustment(songId)
    return LyricsUtils.syncOffsetMillis(global + local)
}
