package com.devxrohan.smusic.share.nearby

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class SharedPlaylist(
    val title: String,
    val trackIds: List<String>,
    val cover: String? = null,
    val expiresAt: Long? = null,
    val linkKey: String? = null,
)

internal class SharedPlaylistUnavailable : Exception()
internal class OnlineShareCoolingDown : Exception()

internal sealed interface OnlineShare {
    data class Playlist(val value: SharedPlaylist) : OnlineShare
    data class Catalogue(val uri: Uri) : OnlineShare
}

internal object SMusicShareLink {
    private const val HOST = "listen.smusic-links.workers.dev"
    private const val LEGACY_HOST = "smusic.simonymitw45.workers.dev"
    private const val SCHEME = "smusic"
    private const val SNAPSHOT = "mix"
    private const val CREATE_COOLDOWN_SECONDS = 15L
    private const val DEFAULT_RETRY_SECONDS = 60L
    private val nextCreation = MutableStateFlow(0L)
    val creationAvailableAt = nextCreation.asStateFlow()
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private val browseId = Regex("[A-Za-z0-9_-]{1,160}")
    private val shortId = Regex("[a-f0-9]{24}")

    fun handles(uri: Uri): Boolean =
        ((uri.scheme == "https" || uri.scheme == "http") && (uri.host == HOST || uri.host == LEGACY_HOST)) || uri.scheme == SCHEME

    fun resolve(uri: Uri): Uri? {
        if (uri.host == HOST && handles(uri) && uri.pathSegments.size == 2) {
            val kind = when (uri.pathSegments[0]) {
                "s" -> NearbyKind.SONG
                "p" -> NearbyKind.PLAYLIST
                "a" -> NearbyKind.ARTIST
                else -> return null
            }
            val id = uri.pathSegments[1].takeIf { matches(kind, it) } ?: return null
            return NearbyItem(kind, kind.label, id).link
        }
        if (!hasSharePath(uri) || SNAPSHOT in uri.queryParameterNames) return null
        val kind = NearbyKind.entries.singleOrNull { it.name.lowercase() in uri.queryParameterNames } ?: return null
        val id = uri.getQueryParameters(kind.name.lowercase()).singleOrNull()
            ?.takeIf { matches(kind, it) } ?: return null
        return NearbyItem(kind, kind.label, id).link
    }

    fun sharedPlaylistKey(uri: Uri): String? {
        if (uri.scheme != "https" || uri.encodedAuthority != HOST ||
            uri.pathSegments.size != 2 || uri.pathSegments[0] != "m") return null
        return uri.pathSegments[1].takeIf(shortId::matches)
    }

    fun isLegacyPlaylistSnapshot(uri: Uri): Boolean =
        hasSharePath(uri) && SNAPSHOT in uri.queryParameterNames

    suspend fun createShare(context: Context, item: NearbyItem): Uri = withContext(Dispatchers.IO) {
        require(item.kind != NearbyKind.FILE)
        val remoteId = item.id?.takeIf { matches(item.kind, it) }
        val payload = if (remoteId != null) {
            JSONObject().put("kind", item.kind.name.lowercase()).put("id", remoteId)
        } else {
            val tracks = item.tracks.map(NearbyTrack::id)
            require(item.kind == NearbyKind.PLAYLIST && tracks.size in 1..MAX_TRACKS && tracks.all(videoId::matches))
            JSONObject().put("title", item.title.take(160)).put("tracks", JSONArray(tracks))
        }.toString()
        val payloadDigest = PlaylistAttestation.payloadDigest(payload)
        val cacheKey = "sent-$payloadDigest"
        val cachedId = OnlineShareCache.read(context, cacheKey)?.optString("id")?.takeIf(shortId::matches)
        if (cachedId != null) return@withContext shareUri("m", cachedId)
        synchronized(nextCreation) {
            val now = SystemClock.elapsedRealtime()
            if (now < nextCreation.value) throw OnlineShareCoolingDown()
            nextCreation.value = now + CREATE_COOLDOWN_SECONDS * 1000
        }
        val challenge = JSONObject().put("digest", payloadDigest)
        val token = request("/api/playlists/challenge", challenge).getString("token")
        val result = request("/api/playlists", PlaylistAttestation.prove(payload, token))
        val id = result.getString("id")
        require(shortId.matches(id))
        OnlineShareCache.write(context, cacheKey, result)
        shareUri("m", id)
    }

    suspend fun loadShare(context: Context, id: String): OnlineShare = withContext(Dispatchers.IO) {
        require(shortId.matches(id))
        val cacheKey = "received-$id"
        OnlineShareCache.read(context, cacheKey)?.let { cached ->
            runCatching { parseShare(id, cached) }.getOrNull()?.let { return@withContext it }
        }
        val data = request("/api/playlists/$id")
        val share = parseShare(id, data)
        OnlineShareCache.write(context, cacheKey, data)
        share
    }

    private fun parseShare(id: String, data: JSONObject): OnlineShare {
        val expiresAt = data.optLong("expiresAt").takeIf { it > 0 }
        if (expiresAt != null && expiresAt <= System.currentTimeMillis() / 1000) throw SharedPlaylistUnavailable()
        if (data.has("kind")) {
            val kind = NearbyKind.entries.firstOrNull { it.name.lowercase() == data.getString("kind") }
                ?.takeUnless { it == NearbyKind.FILE } ?: throw SharedPlaylistUnavailable()
            val remoteId = data.getString("id").takeIf { matches(kind, it) } ?: throw SharedPlaylistUnavailable()
            val target = NearbyItem(kind, kind.label, remoteId).link ?: throw SharedPlaylistUnavailable()
            return OnlineShare.Catalogue(target)
        }
        val tracks = data.getJSONArray("tracks")
        require(tracks.length() in 1..MAX_TRACKS)
        val ids = List(tracks.length()) { tracks.getString(it).also { id -> require(videoId.matches(id)) } }
        val title = data.getString("title").take(160).ifBlank { "Shared playlist" }
        val cover = "https://i.ytimg.com/vi/${ids.first()}/hqdefault.jpg"
        return OnlineShare.Playlist(SharedPlaylist(title, ids, cover, expiresAt, linkKey = id))
    }

    private fun shareUri(prefix: String, id: String) = Uri.Builder().scheme("https").authority(HOST)
        .appendPath(prefix).appendPath(id).build()

    private fun request(path: String, body: JSONObject? = null): JSONObject {
        val connection = URL("https://$HOST$path").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (body != null) {
                val data = body.toString().encodeToByteArray()
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val status = connection.responseCode
            if (body != null && status == 429) {
                val seconds = connection.getHeaderField("Retry-After")?.toLongOrNull()
                    ?.coerceIn(1, 300) ?: DEFAULT_RETRY_SECONDS
                synchronized(nextCreation) {
                    nextCreation.value = maxOf(nextCreation.value, SystemClock.elapsedRealtime() + seconds * 1000)
                }
                throw OnlineShareCoolingDown()
            }
            if (body == null && status == HttpURLConnection.HTTP_NOT_FOUND) throw SharedPlaylistUnavailable()
            if (body != null && status == HttpURLConnection.HTTP_FORBIDDEN) throw PlaylistVerificationUnavailable()
            check(status in 200..299)
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val chars = CharArray(8193)
                var offset = 0
                while (offset < chars.size) {
                    val count = reader.read(chars, offset, chars.size - offset)
                    if (count == -1) break
                    offset += count
                }
                require(offset < chars.size)
                String(chars, 0, offset)
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun hasSharePath(uri: Uri): Boolean {
        if (!handles(uri) || !uri.isHierarchical) return false
        return if (uri.scheme == SCHEME) uri.host == "open" && (uri.path.isNullOrEmpty() || uri.path == "/")
        else uri.path == "/open" || uri.path == "/open/"
    }

    private fun matches(kind: NearbyKind, id: String) =
        (if (kind == NearbyKind.SONG) videoId else browseId).matches(id)
}
