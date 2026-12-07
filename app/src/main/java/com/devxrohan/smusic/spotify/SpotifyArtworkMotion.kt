package com.devxrohan.smusic.spotify

import android.content.Context
import android.util.Log
import android.util.LruCache
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.MusicVersionMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal object SpotifyArtworkMotion {
    private const val maxBytes = 3_000_000L
    private val client = OkHttpClient.Builder()
        .callTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
    private val videoUrl = Regex("""https://[^"'\s\x00-\x20]+?\.mp4(?:\?[^"'\s\x00-\x20]*)?""")
    private val noCanvas = LruCache<String, Long>(128)
    private const val tag = "ArtworkMotion"

    suspend fun load(
        context: Context,
        track: MediaMetadata,
        repository: SpotifyLibraryRepository,
        webSession: SpotifyWebSession,
    ): File? = withContext(Dispatchers.IO) {
            val artist = track.artists.firstOrNull()?.name?.takeIf(String::isNotBlank) ?: return@withContext null
            val title = track.title.substringBefore(" | ").takeIf(String::isNotBlank) ?: return@withContext null
            val key = MessageDigest.getInstance("SHA-256")
                .digest("${track.id}\n$title\n$artist".encodeToByteArray())
                .take(16).joinToString("") { "%02x".format(it) }
            val directory = File(context.cacheDir, "artwork-motion")
            val file = File(directory, "$key.mp4")
            if (file.isFile && file.length() > 0) return@withContext file
            if ((noCanvas.get(key) ?: 0) > System.currentTimeMillis()) return@withContext null

            repository.accountRequest {
                val token = Spotify.accessToken ?: return@accountRequest null
                val query = "${MusicVersionMatch.normalized(title)} $artist"
                val hit = Spotify.search(query, limit = 12).getOrThrow()
                    .tracks?.items?.firstOrNull { candidate ->
                        MusicVersionMatch.matches(
                            title, track.artists.map { it.name }, track.duration,
                            candidate.name, candidate.artists.map { it.name }, candidate.durationMs / 1_000,
                        )
                    }
                if (hit == null || !hit.id.matches(Regex("[A-Za-z0-9]{22}"))) {
                    noCanvas.put(key, System.currentTimeMillis() + 300_000)
                    Log.d(tag, "No matching catalog recording")
                    return@accountRequest null
                }
                val trackUri = "spotify:track:${hit.id}"
                val headers = try {
                    webSession.headers()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                val web = if (headers != null) {
                    var result = fetchWebCanvas(trackUri, token, headers)
                    if (result.staleHash && webSession.refreshMutationHashes()) {
                        result = fetchWebCanvas(trackUri, token, headers)
                    }
                    result
                } else CanvasResponse()
                val url = web.url ?: fetchCanvasFileUrl(trackUri, token, headers)
                if (url == null) {
                    noCanvas.put(key, System.currentTimeMillis() + 120_000)
                    return@accountRequest null
                }
                directory.mkdirs()
                val temporary = File.createTempFile("canvas-", ".tmp", directory)
                try {
                    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                        if (!response.isSuccessful) return@accountRequest null
                        val media = response.body
                        if (media.contentLength() > maxBytes) return@accountRequest null
                        media.byteStream().use { input ->
                            temporary.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    if (total > maxBytes) throw IOException("Artwork clip exceeds size limit")
                                    output.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                    if (temporary.length() == 0L || !temporary.renameTo(file)) return@accountRequest null
                    directory.listFiles { entry -> entry.extension == "mp4" }
                        ?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
                    file
                } finally {
                    temporary.delete()
                }
            }
        }

    private data class CanvasResponse(val url: HttpUrl? = null, val staleHash: Boolean = false)

    private fun fetchWebCanvas(trackUri: String, token: String, headers: SpotifyWebSession.Headers): CanvasResponse {
        val query = JSONObject().put("operationName", "canvas")
            .put("variables", JSONObject().put("trackUri", trackUri))
            .put("extensions", JSONObject().put("persistedQuery", JSONObject()
                .put("version", 1).put("sha256Hash", SpotifyHashProvider.getHash("canvas"))))
        val request = Request.Builder().url("https://api-partner.spotify.com/pathfinder/v2/query")
            .header("Authorization", "Bearer $token")
            .header("Client-Token", headers.token)
            .header("Spotify-App-Version", headers.version)
            .header("App-Platform", "WebPlayer")
            .header("User-Agent", SpotifyWebSession.USER_AGENT)
            .header("Origin", "https://open.spotify.com")
            .post(query.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401) throw Spotify.SpotifyException(401, "Spotify Canvas session expired")
                    Log.d(tag, "Web canvas HTTP ${response.code}")
                    return CanvasResponse()
                }
                val body = response.peekBody(64_000).string()
                val link = runCatching { JSONObject(body).optJSONObject("data")
                    ?.optJSONObject("trackUnion")?.optJSONObject("canvas")?.optString("url") }.getOrNull()
                CanvasResponse(
                    url = link?.takeIf { it.substringBefore('?').endsWith(".mp4", true) }?.let(::trustedVideo),
                    staleHash = body.contains("PersistedQueryNotFound", ignoreCase = true),
                )
            }
        } catch (_: IOException) {
            CanvasResponse()
        }
    }

    private fun fetchCanvasFileUrl(trackUri: String, token: String, headers: SpotifyWebSession.Headers?): HttpUrl? {
        val bytes = trackUri.encodeToByteArray()
        val body = byteArrayOf(10, (bytes.size + 2).toByte(), 10, bytes.size.toByte()) + bytes
        val request = Request.Builder().url("https://spclient.wg.spotify.com/canvaz-cache/v0/canvases")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/protobuf")
            .header("User-Agent", "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)")
            .apply { headers?.let { header("Client-Token", it.token) } }
            .post(body.toRequestBody("application/protobuf".toMediaType()))
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 401) throw Spotify.SpotifyException(401, "Spotify Canvas session expired")
                Log.d(tag, "Canvas file HTTP ${response.code}")
                return@use null
            }
            val payload = response.peekBody(64_000).bytes().toString(Charsets.ISO_8859_1)
            videoUrl.findAll(payload).firstNotNullOfOrNull { trustedVideo(it.value) }
        }
    }

    private fun trustedVideo(url: String): HttpUrl? = url.toHttpUrlOrNull()?.takeIf {
        it.isHttps && listOf("scdn.co", "spotifycdn.com").any { suffix ->
            it.host == suffix || it.host.endsWith(".$suffix")
        }
    }
}
