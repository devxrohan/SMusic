package com.devxrohan.smusic.share.nearby

import android.content.Context
import android.net.Uri
import com.devxrohan.smusic.models.MediaMetadata
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class NearbyPlaylistAudio(private val context: Context, private val audio: NearbyAudio) {
    suspend fun prepare(title: String, tracks: List<NearbyTrack>): PreparedNearbyAudio = withContext(Dispatchers.IO) {
        require(tracks.size in 1..MAX_TRACKS)
        val archive = File.createTempFile("nearby-playlist-", ".zip", context.cacheDir)
        try {
            var total = 0L
            ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION)
                tracks.forEachIndexed { index, track ->
                    val saved = audio.prepare(track.id, track.title)
                        ?: error("Download every song before sending this playlist.")
                    try {
                        total += saved.info.size
                        require(total < MAX_NEARBY_PLAYLIST_BYTES) { "This playlist is too large to send." }
                        val metadata = track.toJson().apply {
                            remove("id")
                            put("size", saved.info.size)
                        }
                        zip.putNextEntry(ZipEntry("track-$index.json"))
                        zip.write(metadata.toString().encodeToByteArray())
                        zip.closeEntry()
                        zip.putNextEntry(ZipEntry("track-$index.audio"))
                        checkNotNull(saved.file).inputStream().use { audio.boundedCopy(it, zip) }
                        zip.closeEntry()
                    } finally {
                        saved.file?.delete()
                    }
                }
            }
            val bytes = archive.length()
            require(bytes in 1..MAX_NEARBY_PLAYLIST_BYTES) { "This playlist is too large to send." }
            PreparedNearbyAudio(archive, NearbyAudioInfo(title, bytes, tracks.size))
        } catch (failure: Throwable) {
            archive.delete()
            throw failure
        }
    }

    suspend fun receive(uri: Uri, info: NearbyAudioInfo): List<MediaMetadata> = withContext(Dispatchers.IO) {
        val published = mutableListOf<Uri>()
        val staging = File.createTempFile("nearby-received-track-", ".tmp", context.cacheDir)
        try {
            var unpacked = 0L
            val source = checkNotNull(context.contentResolver.openInputStream(uri))
            ZipInputStream(source.buffered()).use { zip ->
                val tracks = List(info.trackCount) { index ->
                    check(zip.nextEntry?.name == "track-$index.json")
                    val metadata = ByteArrayOutputStream().let { bytes ->
                        audio.boundedCopy(zip, bytes, 8_192)
                        JSONObject(bytes.toString(Charsets.UTF_8.name()))
                    }
                    val size = metadata.getLong("size")
                    require(size in 1..MAX_NEARBY_AUDIO_BYTES)
                    unpacked += size
                    require(unpacked <= MAX_NEARBY_PLAYLIST_BYTES)
                    check(zip.nextEntry?.name == "track-$index.audio")
                    check(staging.outputStream().use { audio.boundedCopy(zip, it, size) } == size)
                    val title = metadata.optString("title").take(160).ifBlank { "Received song" }
                    val artist = metadata.optString("artist").take(100)
                    val saved = audio.saveStaged(staging, "$title.audio", title, requireAudio = true)
                    published += saved.uri
                    MediaMetadata(
                        id = saved.uri.toString(),
                        title = title,
                        artists = artist.takeIf(String::isNotBlank)?.let { listOf(MediaMetadata.Artist(null, it)) }.orEmpty(),
                        duration = metadata.optInt("duration", -1),
                        thumbnailUrl = shareArtwork(metadata.optString("artwork")),
                    )
                }
                check(zip.nextEntry == null)
                tracks
            }
        } catch (failure: Throwable) {
            withContext(NonCancellable) { published.forEach { runCatching { context.contentResolver.delete(it, null, null) } } }
            throw failure
        } finally {
            staging.delete()
        }
    }
}
