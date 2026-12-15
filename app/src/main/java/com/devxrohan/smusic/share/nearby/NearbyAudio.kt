@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.share.nearby

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.offline.Download
import com.devxrohan.smusic.playback.DownloadUtil
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

internal const val NEARBY_MEDIA_FOLDER = "SMusic/Nearby"

internal data class NearbyAudioInfo(val name: String, val size: Long, val trackCount: Int = 0)
internal data class PreparedNearbyAudio(val file: File?, val info: NearbyAudioInfo, val sourceUri: Uri? = null) {
    fun openDescriptor(context: Context): ParcelFileDescriptor =
        if (file != null) ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        else checkNotNull(context.contentResolver.openFileDescriptor(checkNotNull(sourceUri), "r"))
}
internal data class ReceivedNearbyFile(val uri: Uri, val playableAudio: Boolean)

internal class NearbyAudio(private val context: Context, private val downloads: DownloadUtil) {
    suspend fun prepare(id: String?, title: String): PreparedNearbyAudio? = withContext(Dispatchers.IO) {
        val local = id?.let(Uri::parse)?.takeIf { it.scheme == "content" || it.scheme == "file" }
        if (local != null) return@withContext prepareFile(local, title)
        val download = id?.let { downloads.downloads.value[it] ?: downloads.downloadManager.downloadIndex.getDownload(it) }
            ?.takeIf { it.state == Download.STATE_COMPLETED && it.request.keySetId == null }
            ?: return@withContext null
        val length = download.contentLength.takeIf { it > 0 } ?: download.bytesDownloaded
        require(length in 1..MAX_NEARBY_AUDIO_BYTES) { "Choose a song up to 8 GiB." }
        val key = download.request.customCacheKey ?: download.request.id
        check(downloads.downloadCache.isCached(key, 0, length)) { "This download is incomplete." }
        val source = CacheDataSource.Factory().setCache(downloads.downloadCache)
            .setUpstreamDataSourceFactory(null).createDataSource()
        val spec = DataSpec.Builder().setUri(download.request.uri).setKey(key).setLength(length).build()
        DataSourceInputStream(source, spec).use { copyForSend(it, title, length) }
    }

    suspend fun prepareFile(uri: Uri, title: String): PreparedNearbyAudio = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { copyForSend(it, title) }
            ?: error("Could not open this audio file.")
    }

    suspend fun prepareDocument(uri: Uri): PreparedNearbyAudio = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        val sizeOnDisk = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        require(sizeOnDisk <= MAX_NEARBY_FILE_BYTES) { "Choose a file up to 8 GiB." }
        if (sizeOnDisk > 0L) {
            return@withContext PreparedNearbyAudio(null, NearbyAudioInfo(safeTitle(name ?: "Shared file"), sizeOnDisk), uri)
        }
        val file = File.createTempFile("nearby-send-", ".tmp", context.cacheDir)
        try {
            val size = resolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { boundedCopy(input, it) }
            } ?: error("Could not open this file.")
            require(size > 0)
            PreparedNearbyAudio(file, NearbyAudioInfo(safeTitle(name ?: "Shared file"), size))
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    private suspend fun copyForSend(input: InputStream, title: String, expected: Long? = null): PreparedNearbyAudio {
        val file = File.createTempFile("nearby-send-", ".tmp", context.cacheDir)
        try {
            val size = file.outputStream().use { boundedCopy(input, it) }
            check(size > 0 && (expected == null || expected == size)) { "This download is incomplete." }
            val format = identify(file) ?: error("This audio format can’t be shared.")
            return PreparedNearbyAudio(file, NearbyAudioInfo("${safeTitle(title)}.${format.extension}", size))
        } catch (error: Throwable) {
            file.delete()
            throw error
        }
    }

    suspend fun saveReceived(uri: Uri, info: NearbyAudioInfo, title: String, requireAudio: Boolean): ReceivedNearbyFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val directFormat = runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                if (descriptor.statSize != info.size) return@use null
                identify(
                    setSource = { it.setDataSource(descriptor.fileDescriptor) },
                    isWebm = { resolver.openInputStream(uri)?.use(::hasWebmHeader) == true },
                )
            }
        }.getOrNull()
        if (directFormat != null) {
            val name = safeTitle(info.name.substringBeforeLast('.').ifBlank { title })
            val saved = publish("$name.${directFormat.extension}", directFormat, info.size) {
                checkNotNull(resolver.openInputStream(uri))
            }
            return@withContext ReceivedNearbyFile(saved, true)
        }
        if (!requireAudio) {
            val saved = publish(
                fileName = safeTitle(info.name),
                format = null,
                length = info.size,
                openInput = { checkNotNull(context.contentResolver.openInputStream(uri)) },
            )
            return@withContext ReceivedNearbyFile(saved, false)
        }
        val directFile = uri.takeIf { it.scheme == "file" }?.path?.let(::File)
        if (directFile != null) {
            check(directFile.length() == info.size) { "The audio file was incomplete." }
            return@withContext saveStaged(directFile, info.name, title, requireAudio = true)
        }
        val temporary = File.createTempFile("nearby-receive-", ".tmp", context.cacheDir)
        try {
            val size = context.contentResolver.openInputStream(uri)?.use { input ->
                temporary.outputStream().use { boundedCopy(input, it, info.size) }
            } ?: error("Could not read the received audio.")
            check(size == info.size) { "The audio file was incomplete." }
            saveStaged(temporary, info.name, title, requireAudio)
        } finally {
            temporary.delete()
        }
    }

    suspend fun saveStaged(
        file: File, name: String, title: String, requireAudio: Boolean,
    ): ReceivedNearbyFile {
        val format = runCatching { identify(file) }.getOrNull()
        if (requireAudio) checkNotNull(format) { "The received file is not supported audio." }
        val fileName = if (format != null) "${safeTitle(name.substringBeforeLast('.').ifBlank { title })}.${format.extension}"
        else safeTitle(name)
        return ReceivedNearbyFile(publish(fileName, format, file.length(), file::inputStream), format != null)
    }

    private suspend fun publish(
        fileName: String,
        format: AudioFormat?,
        length: Long,
        openInput: () -> InputStream,
    ): Uri {
        val mime = format?.mime ?: "application/octet-stream"
        val directory = if (format != null) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_DOWNLOADS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val downloadsCollection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            fun insert(collection: Uri, target: String) = resolver.insert(collection, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$target/$NEARBY_MEDIA_FOLDER")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            })
            val audioUri = if (format != null) {
                try {
                    insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), directory)
                } catch (_: IllegalArgumentException) {
                    // Some media providers classify audio-only WebM as a video container.
                    null
                }
            } else null
            val uri = audioUri ?: insert(downloadsCollection, Environment.DIRECTORY_DOWNLOADS)
                ?: error("Could not create the destination file.")
            try {
                val savedBytes = checkNotNull(resolver.openOutputStream(uri, "w")).use { output ->
                    openInput().use { boundedCopy(it, output, length) }
                }
                check(savedBytes == length) { "The received file was incomplete." }
                currentCoroutineContext().ensureActive()
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null) > 0)
                return uri
            } catch (error: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
        }
        @Suppress("DEPRECATION")
        val folder = File(Environment.getExternalStoragePublicDirectory(directory), NEARBY_MEDIA_FOLDER)
        check(folder.isDirectory || folder.mkdirs())
        val staging = File.createTempFile("nearby-", ".part", folder)
        val destination = File(folder, fileName).takeUnless(File::exists)
            ?: File(folder, "${UUID.randomUUID().toString().take(8)}-$fileName")
        try {
            check(staging.outputStream().use { output -> openInput().use { boundedCopy(it, output, length) } } == length)
            currentCoroutineContext().ensureActive()
            check(staging.renameTo(destination))
        } finally {
            staging.delete()
        }
        if (format == null) return FileProvider.getUriForFile(context, "${context.packageName}.provider", destination)
        return suspendCancellableCoroutine { continuation ->
            MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), arrayOf(mime)) { _, indexed ->
                if (continuation.isActive) {
                    val uri = indexed ?: FileProvider.getUriForFile(context, "${context.packageName}.provider", destination)
                    continuation.resume(uri)
                }
            }
        }
    }

    internal suspend fun boundedCopy(input: InputStream, output: OutputStream, limit: Long = MAX_NEARBY_AUDIO_BYTES): Long {
        val buffer = ByteArray(64 * 1024)
        var bytes = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) return bytes
            bytes += count
            require(bytes <= limit) { "File exceeds the transfer limit." }
            output.write(buffer, 0, count)
        }
    }

    private data class AudioFormat(val extension: String, val mime: String)

    private fun identify(file: File): AudioFormat? = identify(
        setSource = { it.setDataSource(file.path) },
        isWebm = { file.inputStream().use(::hasWebmHeader) },
    )

    private fun hasWebmHeader(input: InputStream): Boolean =
        input.read() == 0x1A && input.read() == 0x45 && input.read() == 0xDF && input.read() == 0xA3

    private fun identify(setSource: (MediaExtractor) -> Unit, isWebm: () -> Boolean): AudioFormat? {
        val extractor = MediaExtractor()
        try {
            setSource(extractor)
            val types = (0 until extractor.trackCount).mapNotNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
            }
            if (types.any { it.startsWith("video/") }) return null
            return when (types.firstOrNull { it.startsWith("audio/") }) {
                "audio/mp4a-latm" -> AudioFormat("m4a", "audio/mp4")
                "audio/mpeg" -> AudioFormat("mp3", "audio/mpeg")
                "audio/flac" -> AudioFormat("flac", "audio/flac")
                "audio/raw" -> AudioFormat("wav", "audio/wav")
                "audio/opus", "audio/vorbis" ->
                    if (isWebm()) AudioFormat("webm", "audio/webm") else AudioFormat("ogg", "audio/ogg")
                else -> null
            }
        } finally {
            extractor.release()
        }
    }

    private fun safeTitle(value: String) = value.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim().trim('.').take(100).ifBlank { "Received song" }
}
