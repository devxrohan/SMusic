@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.viewmodels

import android.content.ContentUris
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.devxrohan.smusic.extensions.metadata
import com.devxrohan.smusic.models.LocalSong
import com.devxrohan.smusic.share.nearby.NEARBY_MEDIA_FOLDER
import com.devxrohan.smusic.utils.ExternalPlayerUtil
import com.devxrohan.smusic.utils.reportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Reads audio that the platform filed under Downloads instead of Audio. */
internal class NearbyLocalSongs(private val context: Context) {
    private data class FileKey(val uri: Uri, val size: Long, val modified: Long)

    private var cached = emptyMap<FileKey, LocalSong?>()

    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun load(indexedAudioIds: Set<Long>): List<LocalSong> {
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val folder = "${Environment.DIRECTORY_DOWNLOADS}/$NEARBY_MEDIA_FOLDER"
        val entries = mutableMapOf<FileKey, LocalSong?>()
        try {
            context.contentResolver.query(
                collection,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.DATE_ADDED,
                    MediaStore.MediaColumns.MIME_TYPE,
                ),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND " +
                    "${MediaStore.MediaColumns.IS_PENDING} = 0 AND " +
                    "(${MediaStore.MediaColumns.MIME_TYPE} LIKE ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?)",
                arrayOf("$folder/", "audio/%", "%.webm"),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val id = cursor.getLong(0)
                    if (id in indexedAudioIds) continue
                    val uri = ContentUris.withAppendedId(collection, id)
                    val key = FileKey(uri, cursor.getLong(1), cursor.getLong(2))
                    val dateAdded = cursor.getLong(3)
                    val mime = cursor.getString(4)
                    entries[key] = if (cached.containsKey(key)) {
                        cached[key]
                    } else if (mime == "audio/webm" || mime?.startsWith("audio/") != true) {
                        if (containsOnlyAudio(uri)) readSong(id, key, dateAdded, folder) else null
                    } else {
                        readSong(id, key, dateAdded, folder)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            reportException(failure)
        }
        cached = entries
        return entries.values.filterNotNull()
    }

    private fun readSong(id: Long, key: FileKey, dateAdded: Long, folder: String): LocalSong {
        val mediaItem = ExternalPlayerUtil.extractMediaItem(context, key.uri)
        val metadata = mediaItem.mediaMetadata
        return LocalSong(
            id = id,
            title = metadata.title?.toString().orEmpty().ifBlank { "Unknown title" },
            artist = metadata.artist?.toString().orEmpty().ifBlank { "Unknown artist" },
            album = metadata.albumTitle?.toString().orEmpty().ifBlank { "Unknown album" },
            duration = (mediaItem.metadata?.duration ?: 0) * 1_000L,
            uri = key.uri,
            albumArtUri = metadata.artworkUri,
            size = key.size,
            dateAdded = dateAdded,
            folder = folder,
        )
    }

    private fun containsOnlyAudio(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val formats = (0 until extractor.trackCount).mapNotNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
            }
            formats.any { it.startsWith("audio/") } && formats.none { it.startsWith("video/") }
        } catch (_: Exception) {
            false
        } finally {
            extractor.release()
        }
    }
}
