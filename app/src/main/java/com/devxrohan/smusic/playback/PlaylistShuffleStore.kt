package com.devxrohan.smusic.playback

import android.content.Context
import androidx.media3.common.MediaItem
import com.devxrohan.smusic.playback.queues.ListQueue
import com.devxrohan.smusic.playback.queues.Queue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

internal class PlaylistShuffleQueue(
    val playlistId: String,
    queue: ListQueue,
) : Queue by queue

internal data class ShuffleRound(val order: List<String>, val played: Set<String>) {
    val complete get() = order.isNotEmpty() && played.size == order.size

    fun forTracks(ids: Set<String>): ShuffleRound {
        if (complete) return ShuffleRound(ids.shuffled(), emptySet())
        val retained = order.filterTo(mutableListOf()) { it in ids }
        retained += (ids - retained.toSet()).shuffled()
        val heard = played.intersect(ids)
        return if (retained.isNotEmpty() && heard.size == retained.size) {
            ShuffleRound(retained.shuffled(), emptySet())
        } else ShuffleRound(retained, heard)
    }
}

internal class PlaylistShuffleStore(context: Context) {
    private val preferences = context.getSharedPreferences("playlist_shuffle_rounds", Context.MODE_PRIVATE)
    private val cache = mutableMapOf<String, ShuffleRound>()
    private val _revision = MutableStateFlow(0)
    val revision = _revision.asStateFlow()

    fun round(playlistId: String): ShuffleRound = cache.getOrPut(playlistId) {
        runCatching {
            val raw = preferences.getString(playlistId, null) ?: return@getOrPut ShuffleRound(emptyList(), emptySet())
            val json = JSONObject(raw)
            fun ids(key: String) = json.getJSONArray(key).let { rows -> List(rows.length(), rows::getString) }
            val order = ids("order").distinct()
            ShuffleRound(order, ids("played").toSet().intersect(order.toSet()))
        }.getOrDefault(ShuffleRound(emptyList(), emptySet()))
    }

    fun start(playlistId: String, title: String, tracks: List<MediaItem>): PlaylistShuffleQueue? {
        val byId = tracks.associateBy(MediaItem::mediaId)
        if (byId.isEmpty()) return null
        val round = round(playlistId).forTracks(byId.keys)
        save(playlistId, round)
        val upcoming = round.order.filterNot { it in round.played }.mapNotNull { byId[it]?.asShuffleTrack() }
        return PlaylistShuffleQueue(playlistId, ListQueue(title, upcoming))
    }

    fun markPlayed(playlistId: String, trackId: String) {
        val round = round(playlistId)
        if (trackId in round.order && trackId !in round.played) {
            save(playlistId, round.copy(played = round.played + trackId))
        }
    }

    private fun save(playlistId: String, value: ShuffleRound) {
        if (cache[playlistId] == value) return
        cache[playlistId] = value
        val json = JSONObject().put("order", JSONArray(value.order)).put("played", JSONArray(value.played.toList()))
        preferences.edit().putString(playlistId, json.toString()).apply()
        _revision.update { it + 1 }
    }
}
