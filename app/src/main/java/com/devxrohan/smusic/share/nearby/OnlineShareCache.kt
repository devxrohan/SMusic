package com.devxrohan.smusic.share.nearby

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal object OnlineShareCache {
    private const val MAX_ENTRIES = 64

    @Synchronized
    fun read(context: Context, key: String): JSONObject? {
        val file = File(directory(context), "$key.json")
        if (!file.exists()) return null
        val entry = runCatching { JSONObject(AtomicFile(file).readFully().decodeToString()) }.getOrNull()
        if (entry != null && entry.optLong("expiresAt") > System.currentTimeMillis() / 1000) return entry
        AtomicFile(file).delete()
        return null
    }

    @Synchronized
    fun write(context: Context, key: String, entry: JSONObject) {
        val now = System.currentTimeMillis()
        val expiresAt = entry.optLong("expiresAt")
        if (expiresAt <= now / 1000) return
        val directory = directory(context)
        val file = File(directory, "$key.json")
        val atomic = AtomicFile(file)
        val stream = try {
            atomic.startWrite()
        } catch (_: IOException) {
            return
        }
        try {
            stream.write(entry.toString().encodeToByteArray())
            atomic.finishWrite(stream)
        } catch (_: IOException) {
            atomic.failWrite(stream)
            return
        }
        file.setLastModified(expiresAt * 1000)
        val entries = directory.listFiles { _, name -> name.endsWith(".json") }.orEmpty()
        val valid = entries.filter {
            if (it.lastModified() > now) true else {
                AtomicFile(it).delete()
                false
            }
        }
        valid.sortedByDescending(File::lastModified).drop(MAX_ENTRIES).forEach { AtomicFile(it).delete() }
    }

    private fun directory(context: Context) = File(context.cacheDir, "online_shares")
}
