package com.devxrohan.smusic.share.nearby

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.devxrohan.smusic.models.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_NEARBY_FILE_BYTES = 8L * 1024 * 1024 * 1024
internal const val MAX_NEARBY_AUDIO_BYTES = MAX_NEARBY_FILE_BYTES
internal const val MAX_NEARBY_PLAYLIST_BYTES = MAX_NEARBY_FILE_BYTES
internal const val MAX_TRACKS = 250
private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
private val browseIdPattern = Regex("[A-Za-z0-9_-]{1,160}")

internal enum class NearbyKind(val label: String) {
    SONG("Song"), PLAYLIST("Playlist"), ARTIST("Artist"), ALBUM("Album"), FILE("File"),
}

internal data class NearbyTrack(val id: String, val title: String, val artist: String, val duration: Int, val artwork: String? = null) {
    fun metadata() = MediaMetadata(id, title, artist.takeIf { it.isNotBlank() }
        ?.let { listOf(MediaMetadata.Artist(null, it)) }.orEmpty(), duration, thumbnailUrl = artwork)

    fun toJson() = JSONObject().put("id", id).put("title", title).put("artist", artist)
        .put("duration", duration).put("artwork", artwork)

    companion object {
        fun from(track: MediaMetadata) = track.id.takeIf(videoIdPattern::matches)?.let {
            NearbyTrack(it, track.title.ifBlank { "Song" }.take(160), track.artists.joinToString { artist -> artist.name }.take(100),
                track.duration, shareArtwork(track.thumbnailUrl))
        }

        fun parse(json: JSONObject): NearbyTrack {
            val id = json.getString("id").also { require(videoIdPattern.matches(it)) }
            val title = json.optString("title").take(160).ifBlank { "Song" }
            return NearbyTrack(id, title, json.optString("artist").take(100), json.optInt("duration", -1).coerceAtLeast(-1),
                shareArtwork(json.optString("artwork")))
        }
    }
}

internal data class NearbyItem(
    val kind: NearbyKind,
    val title: String,
    val id: String? = null,
    val tracks: List<NearbyTrack> = emptyList(),
    val omittedTracks: Int = 0,
    val artwork: String? = null,
    val creator: String? = null,
    val album: String? = null,
    val durationSeconds: Long? = null,
    val countLabel: String? = null,
) {
    val link: Uri?
        get() = id?.let {
            when (kind) {
                NearbyKind.SONG -> Uri.Builder().scheme("https").authority("music.youtube.com")
                    .path("watch").appendQueryParameter("v", it).build()
                NearbyKind.PLAYLIST -> Uri.Builder().scheme("https").authority("music.youtube.com")
                    .path("playlist").appendQueryParameter("list", it).build()
                NearbyKind.ARTIST -> Uri.Builder().scheme("https").authority("music.youtube.com")
                    .path("channel/$it").build()
                NearbyKind.ALBUM -> Uri.Builder().scheme("https").authority("music.youtube.com")
                    .path("browse/$it").build()
                NearbyKind.FILE -> null
            }
        }

    fun toJson() = JSONObject().put("kind", kind.name).put("title", title).put("id", id)
        .put("tracks", JSONArray().also { list -> tracks.forEach { list.put(it.toJson()) } })
        .put("omitted", omittedTracks).put("artwork", artwork).put("creator", creator)
        .put("album", album).put("durationSeconds", durationSeconds).put("countLabel", countLabel)

    companion object {
        fun song(track: MediaMetadata) =
            NearbyItem(NearbyKind.SONG, track.title.take(160), track.id.takeIf(videoIdPattern::matches),
                artwork = shareArtwork(track.thumbnailUrl),
                creator = track.artists.joinToString { it.name }.take(160).takeIf(String::isNotBlank),
                album = track.album?.title?.take(160),
                durationSeconds = track.duration.toLong().takeIf { it > 0 })

        fun artist(id: String, name: String, artwork: String? = null) =
            NearbyItem(NearbyKind.ARTIST, name.take(160), id.takeIf(browseIdPattern::matches), artwork = shareArtwork(artwork))

        fun album(id: String, title: String, artwork: String?, creator: String? = null) =
            NearbyItem(NearbyKind.ALBUM, title.take(160), id.takeIf(browseIdPattern::matches),
                artwork = shareArtwork(artwork), creator = creator?.take(160))

        fun playlist(
            id: String?,
            title: String,
            tracks: List<MediaMetadata> = emptyList(),
            artwork: String? = null,
            creator: String? = null,
            countLabel: String? = null,
        ): NearbyItem {
            val remoteId = id?.takeIf(browseIdPattern::matches)
            val cover = shareArtwork(artwork) ?: tracks.firstNotNullOfOrNull { shareArtwork(it.thumbnailUrl) }
            val included = if (remoteId == null) boundedPlaylist(tracks) else emptyList()
            val duration = tracks.takeIf { it.isNotEmpty() && it.all { track -> track.duration > 0 } }
                ?.sumOf { it.duration.toLong() }
            val count = countLabel?.take(80) ?: when (tracks.size) {
                0 -> null
                1 -> "1 song"
                else -> "${tracks.size} songs"
            }
            return NearbyItem(
                NearbyKind.PLAYLIST, title.take(160), remoteId, included,
                omittedTracks = if (remoteId == null) tracks.size - included.size else 0,
                artwork = cover, creator = creator?.take(160), durationSeconds = duration, countLabel = count,
            )
        }

        private fun boundedPlaylist(tracks: List<MediaMetadata>): List<NearbyTrack> {
            // Leave room for the item title and the connection protocol envelope.
            var remaining = com.google.android.gms.nearby.connection.ConnectionsClient.MAX_BYTES_DATA_SIZE - 2_048
            return tracks.asSequence().mapNotNull(NearbyTrack::from).take(MAX_TRACKS).takeWhile {
                remaining -= it.toJson().toString().encodeToByteArray().size + 1
                remaining >= 0
            }.toList()
        }

        fun parse(json: JSONObject): NearbyItem {
            val kind = NearbyKind.valueOf(json.getString("kind"))
            val id = json.optString("id").takeIf(String::isNotBlank)
            require(kind != NearbyKind.FILE || id == null)
            require(id == null || (if (kind == NearbyKind.SONG) videoIdPattern else browseIdPattern).matches(id))
            val list = json.optJSONArray("tracks")
            require((list?.length() ?: 0) <= MAX_TRACKS)
            require(kind == NearbyKind.PLAYLIST || (list?.length() ?: 0) == 0)
            val tracks = if (list == null) emptyList() else List(list.length()) { NearbyTrack.parse(list.getJSONObject(it)) }
            return NearbyItem(kind, json.optString("title").take(160).ifBlank { kind.label }, id, tracks,
                json.optInt("omitted", 0).coerceAtLeast(0), shareArtwork(json.optString("artwork")),
                creator = json.optString("creator").take(160).takeIf(String::isNotBlank),
                album = json.optString("album").take(160).takeIf(String::isNotBlank),
                durationSeconds = json.optLong("durationSeconds", -1).takeIf { it > 0 },
                countLabel = json.optString("countLabel").take(80).takeIf(String::isNotBlank))
        }
    }
}

internal object NearbyShare {
    const val ITEM = "nearby_item"
    const val LOCAL_AUDIO_ID = "nearby_local_audio"
    const val SEND_FILE = "nearby_send_file"
    const val PLAYLIST_TRACKS = "nearby_playlist_tracks"

    fun send(context: Context, item: NearbyItem, audioId: String? = null, playlistTracks: List<MediaMetadata> = emptyList()) {
        val intent = Intent(context, NearbyShareActivity::class.java)
            .putExtra(ITEM, item.toJson().toString()).putExtra(LOCAL_AUDIO_ID, audioId)
        if (playlistTracks.size in 1..MAX_TRACKS) {
            val tracks = JSONArray()
            playlistTracks.forEach {
                tracks.put(JSONObject().put("id", it.id.take(2048)).put("title", it.title.take(160))
                    .put("artist", it.artists.joinToString { artist -> artist.name }.take(100))
                    .put("duration", it.duration).put("artwork", shareArtwork(it.thumbnailUrl)))
            }
            val payload = tracks.toString()
            if (payload.length <= 150_000) intent.putExtra(PLAYLIST_TRACKS, payload)
        }
        context.startActivity(intent)
    }

    fun receive(context: Context) {
        context.startActivity(Intent(context, NearbyShareActivity::class.java))
    }

    fun sendFile(context: Context) {
        context.startActivity(Intent(context, NearbyShareActivity::class.java).putExtra(SEND_FILE, true))
    }
}

internal fun shareArtwork(value: String?): String? {
    val text = value?.takeIf { it.length in 1..1200 } ?: return null
    val uri = Uri.parse(text)
    val host = uri.host?.lowercase() ?: return null
    return text.takeIf {
        uri.scheme == "https" && uri.userInfo == null && uri.port == -1 &&
            (host == "i.ytimg.com" || host == "i.scdn.co" || host == "mosaic.scdn.co" ||
                host.endsWith(".googleusercontent.com") || host.endsWith(".ggpht.com") ||
                host.endsWith(".spotifycdn.com"))
    }
}
