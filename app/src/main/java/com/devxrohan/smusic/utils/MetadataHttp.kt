package com.devxrohan.smusic.utils

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object MetadataHttp {
    data class Payload(val status: Int, val body: String, val etag: String?)

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
    private val sameOriginClient = client.newBuilder().followRedirects(false).build()

    suspend fun get(
        url: String,
        maxBytes: Long = 256 * 1024,
        etag: String? = null,
    ): Payload = execute(
        Request.Builder().url(url).apply { if (etag != null) header("If-None-Match", etag) }.build(),
        maxBytes,
    )

    suspend fun execute(
        request: Request,
        maxBytes: Long = 256 * 1024,
        followRedirects: Boolean = true,
    ): Payload =
        suspendCancellableCoroutine { continuation ->
        val call = (if (followRedirects) client else sameOriginClient).newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use {
                        val source = if (it.isSuccessful) it.body?.source() else null
                        if (source?.request(maxBytes + 1) == true) {
                            throw IOException("Metadata response exceeds size limit")
                        }
                        Payload(it.code, source?.readUtf8().orEmpty(), it.header("ETag"))
                    }
                    if (continuation.isActive) continuation.resume(result)
                } catch (failure: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }
        })
    }
}
