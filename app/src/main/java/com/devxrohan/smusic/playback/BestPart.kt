package com.devxrohan.smusic.playback

import android.util.LruCache
import com.devxrohan.smusic.innertube.models.YouTubeClient
import com.devxrohan.smusic.lyrics.SMusicLyricsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object BestPart {
    data class Start(val positionMs: Long, val estimated: Boolean = false, val fromLyrics: Boolean = false)

    private val starts = LruCache<String, Start>(128)
    private val heatmapCheckedUntil = LruCache<String, Long>(128)
    private val client = OkHttpClient.Builder().callTimeout(4, TimeUnit.SECONDS).build()
    private val youtubeId = Regex("[A-Za-z0-9_-]{11}")

    suspend fun find(id: String, durationMs: Long, lyrics: String?, allowNetwork: Boolean): Start? =
        withContext(Dispatchers.IO) {
            if (durationMs < 15_000) return@withContext null
            starts.get(id)?.let { return@withContext it }
            val now = System.currentTimeMillis()
            val fromHeat = if (allowNetwork && youtubeId.matches(id) &&
                (heatmapCheckedUntil.get(id) ?: 0) <= now) {
                runCatching { peak(loadHeatmap(id), durationMs) }
                    .onSuccess { heatmapCheckedUntil.put(id, now + 30 * 60_000L) }
                    .onFailure { if (it !is IOException && it !is org.json.JSONException) throw it }
                    .getOrNull()
            } else null
            val known = fromHeat ?: chorus(lyrics, durationMs)
            if (known != null) {
                Start(known, fromLyrics = fromHeat == null).also { if (fromHeat != null) starts.put(id, it) }
            } else {
                Start(durationMs * 3 / 10, estimated = true)
            }
        }

    private fun loadHeatmap(id: String): JSONArray? {
        val version = YouTubeClient.WEB.clientVersion
        val clientContext = JSONObject().put("clientName", "WEB").put("clientVersion", version)
        val json = JSONObject().put("videoId", id)
            .put("context", JSONObject().put("client", clientContext))
        val request = Request.Builder().url("https://www.youtube.com/youtubei/v1/next")
            .header("Origin", "https://www.youtube.com")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", version)
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            findHeatmap(JSONObject(response.peekBody(3_000_000).string()))
        }
    }

    private fun findHeatmap(value: Any?): JSONArray? = when (value) {
        is JSONObject -> if (value.optString("markerType") == "MARKER_TYPE_HEATMAP") {
            value.optJSONArray("markers")
        } else {
            value.keys().asSequence().firstNotNullOfOrNull { findHeatmap(value.opt(it)) }
        }
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { findHeatmap(value.opt(it)) }
        else -> null
    }

    private fun peak(markers: JSONArray?, durationMs: Long): Long? {
        if (markers == null || markers.length() < 10) return null
        val points = (0 until markers.length()).mapNotNull { index ->
            val point = markers.optJSONObject(index) ?: return@mapNotNull null
            val start = point.optLong("startMillis", -1)
            val intensity = point.optDouble("intensityScoreNormalized")
            if (start < 0 || !intensity.isFinite()) null else start to intensity
        }.sortedBy { it.first }
        return points.indices.filter { index ->
            points[index].first in maxOf(10_000L, durationMs / 10)..(durationMs - 7_000) &&
                index >= 3 && index + 3 < points.size
        }.map { index ->
            val center = (index - 1..index + 1).map { points[it].second }.average()
            val baseline = (points[index - 3].second + points[index + 3].second) / 2
            points[index - 1].first to (center - baseline)
        }.maxByOrNull { it.second }?.takeIf { it.second > 0.015 }?.first
    }

    private fun chorus(raw: String?, durationMs: Long): Long? {
        if (raw.isNullOrBlank()) return null
        val lines = SMusicLyricsUtils.parseAnyLyrics(raw).filter { it.time in 5_000..durationMs }
        val seen = mutableMapOf<Pair<String, String>, Long>()
        for ((first, second) in lines.zipWithNext()) {
            val a = first.text.lowercase().replace(Regex("[\\p{P}\\s]+"), "")
            val b = second.text.lowercase().replace(Regex("[\\p{P}\\s]+"), "")
            if (a.length < 6 || b.length < 6 || a == b) continue
            val previous = seen.putIfAbsent(a to b, first.time)
            if (previous != null && first.time - previous >= 15_000 && previous < durationMs - 5_000) return previous
        }
        return null
    }
}
