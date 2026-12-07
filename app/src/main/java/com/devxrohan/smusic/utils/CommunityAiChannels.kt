package com.devxrohan.smusic.utils

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import android.util.AtomicFile
import androidx.core.content.getSystemService
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

internal object CommunityAiChannels {
    data class Video(val id: String, val channelHints: List<String>)

    private const val dayMs = 24 * 60 * 60_000L
    private const val listUrl = "https://raw.githubusercontent.com/Override92/AiSList/main/AiSList/aislist_blocklist.txt"
    private val validId = Regex("[A-Za-z0-9_-]{11}")
    private val validChannel = Regex("UC[A-Za-z0-9_-]{22}")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val queries = RequestCoalescer<String, String>(maxEntries = 80, ttlMillis = 60 * 60_000L)
    private val uploaderCache = LinkedHashMap<String, String>()
    @Volatile private var channels: Set<String>? = null
    private var listJobRunning = false
    private var lastRefreshAttempt: Long? = null
    private var lookupWindow = 0L
    private var lookupCount = 0

    suspend fun matches(context: Context, videos: List<Video>, allowLookup: Boolean = true): Set<String> {
        if (videos.isEmpty()) return emptySet()
        val app = context.applicationContext
        val manager = app.getSystemService<ConnectivityManager>()
        val useNetwork = manager != null && manager.activeNetwork != null && !manager.usesMobileAudioProfile()
        warm(app, useNetwork)
        val list = channels ?: return emptySet()
        if (list.isEmpty()) return emptySet()
        val distinct = videos.distinctBy { it.id }
        val flagged = distinct.filterTo(ArrayList()) { video ->
            video.channelHints.any { hint -> normalize(hint) in list } ||
                synchronized(lock) { uploaderCache[video.id] } in list
        }.mapTo(HashSet()) { it.id }

        if (!useNetwork || !allowLookup) return flagged
        val unknown = distinct.asSequence().filter { video ->
            validId.matches(video.id) && video.id !in flagged && synchronized(lock) {
                video.id !in uploaderCache
            }
        }.take(2).map { it.id }.toList()
        val allowed = synchronized(lock) {
            val now = SystemClock.elapsedRealtime()
            if (now - lookupWindow >= TimeUnit.HOURS.toMillis(1)) {
                lookupWindow = now
                lookupCount = 0
            }
            unknown.take((12 - lookupCount).coerceAtLeast(0)).also { lookupCount += it.size }
        }
        if (allowed.isEmpty()) return flagged
        val found = withTimeoutOrNull(750) {
            coroutineScope {
                allowed.map { id -> async {
                    queries.load(id) { loadUploader(id) }.getOrNull()?.let { id to it }
                } }.awaitAll().filterNotNull()
            }
        }.orEmpty()
        if (found.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                synchronized(lock) {
                    found.forEach { (id, uploader) -> uploaderCache[id] = uploader }
                    while (uploaderCache.size > 1_000) uploaderCache.remove(uploaderCache.keys.first())
                    runCatching {
                        writeAtomic(File(app.cacheDir, "music-uploader-cache.json"), JSONObject(uploaderCache).toString())
                    }
                }
            }
            found.filter { (_, uploader) -> uploader in list }.forEach { (id, _) -> flagged.add(id) }
        }
        return flagged
    }

    private fun warm(context: Context, useNetwork: Boolean) {
        synchronized(lock) {
            val last = lastRefreshAttempt
            val recentlyTried = last != null && SystemClock.elapsedRealtime() - last < 30 * 60_000L
            if (listJobRunning || (channels != null && (!useNetwork || recentlyTried))) return
            listJobRunning = true
            if (useNetwork) lastRefreshAttempt = SystemClock.elapsedRealtime()
        }
        scope.launch {
            try {
                refresh(context, useNetwork)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (channels == null) channels = emptySet()
            } finally {
                synchronized(lock) { listJobRunning = false }
            }
        }
    }

    private suspend fun refresh(context: Context, useNetwork: Boolean) {
        val file = File(context.cacheDir, "music-channel-filter.txt")
        if (channels == null) {
            val uploaderFile = File(context.cacheDir, "music-uploader-cache.json")
            val saved = runCatching { JSONObject(AtomicFile(uploaderFile).openRead().bufferedReader().use { it.readText() }) }
                .getOrNull()
            synchronized(lock) {
                saved?.let { entries ->
                    entries.keys().asSequence().take(1_000).forEach { id -> uploaderCache[id] = entries.optString(id) }
                }
            }
            channels = runCatching { AtomicFile(file).openRead().bufferedReader().use { parse(it.readText()) } }
                .getOrDefault(emptySet())
        }
        val prefs = context.getSharedPreferences("music_channel_filter_cache", Context.MODE_PRIVATE)
        val checked = prefs.getLong("checked", 0L)
        if (!useNetwork || (file.isFile && System.currentTimeMillis() - checked < dayMs)) return
        val result = MetadataHttp.get(listUrl, maxBytes = 2_000_000,
            etag = prefs.getString("etag", null).takeIf { file.isFile })
        when (result.status) {
            304 -> prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
            200 -> {
                val latest = parse(result.body)
                if (latest.isEmpty()) return
                writeAtomic(file, result.body)
                channels = latest
                prefs.edit().putString("etag", result.etag)
                    .putLong("checked", System.currentTimeMillis()).apply()
            }
        }
    }

    private suspend fun loadUploader(id: String): Result<String> = try {
        val url = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json").addQueryParameter("url", "https://www.youtube.com/watch?v=$id")
            .build()
        val response = MetadataHttp.get(url.toString(), maxBytes = 8_192)
        when (response.status) {
            200 -> {
                val author = JSONObject(response.body).optString("author_url").trimEnd('/')
                Result.success(normalize(author.substringAfterLast('/')))
            }
            400, 401, 403, 404 -> Result.success("")
            else -> Result.failure(IllegalStateException("Uploader lookup failed"))
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    private fun normalize(text: String): String = when {
        text.startsWith("@") && text.length in 3..100 -> text.lowercase(Locale.ROOT)
        validChannel.matches(text) -> text
        else -> ""
    }

    private fun parse(text: String): Set<String> =
        text.lineSequence().map { normalize(it.trim()) }.filter(String::isNotEmpty).take(100_000).toSet()

    private fun writeAtomic(file: File, text: String) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
    }
}
