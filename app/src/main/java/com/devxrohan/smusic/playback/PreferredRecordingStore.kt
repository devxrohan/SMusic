package com.devxrohan.smusic.playback

import android.content.Context
import androidx.media3.common.MediaItem
import com.devxrohan.smusic.extensions.toMediaItem
import com.devxrohan.smusic.models.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

internal class PreferredRecordingStore(context: Context) {
    private val prefs = context.getSharedPreferences("preferred_recordings", Context.MODE_PRIVATE)

    fun isExplicitChoice(id: String): Boolean = prefs.getBoolean("chosen:$id", false)
    fun hasPreference(id: String): Boolean = prefs.contains("source:$id")

    fun remember(original: String, track: MediaMetadata) {
        val artists = JSONArray()
        track.artists.forEach { artists.put(JSONObject().put("id", it.id).put("name", it.name)) }
        val data = JSONObject().put("id", track.id).put("title", track.title)
            .put("artists", artists).put("duration", track.duration).put("thumbnail", track.thumbnailUrl)
            .put("type", track.musicVideoType).put("explicit", track.explicit)
            .put("albumId", track.album?.id).put("albumTitle", track.album?.title)
        val linkedSources = prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith("source:") || value !is String) return@mapNotNull null
            val target = runCatching { JSONObject(value).getString("id") }.getOrNull()
            key.takeIf { target == original }
        }
        val edit = prefs.edit().putBoolean("chosen:${track.id}", true)
        for (key in linkedSources + "source:$original") {
            if (key == "source:${track.id}") edit.remove(key)
            else edit.putString(key, data.toString())
        }
        edit.apply()
    }

    fun resolve(item: MediaItem, hideExplicit: Boolean): MediaItem {
        val data = prefs.getString("source:${item.mediaId}", null) ?: return item
        val track = runCatching {
            val value = JSONObject(data)
            val artists = value.getJSONArray("artists")
            MediaMetadata(
                id = value.getString("id"),
                title = value.getString("title"),
                artists = List(artists.length()) { index ->
                    val artist = artists.getJSONObject(index)
                    MediaMetadata.Artist(artist.optional("id"), artist.getString("name"))
                },
                duration = value.getInt("duration"),
                thumbnailUrl = value.optional("thumbnail"),
                album = value.optional("albumId")?.let { MediaMetadata.Album(it, value.getString("albumTitle")) },
                explicit = value.optBoolean("explicit"),
                musicVideoType = value.optional("type"),
            )
        }.getOrNull() ?: return item
        if (track.explicit && hideExplicit) return item
        return track.toMediaItem().retainQueueExtras(item)
    }

    private fun JSONObject.optional(key: String) = optString(key).takeIf { it.isNotBlank() && it != "null" }
}
