package com.devxrohan.smusic.utils

import android.content.Context
import android.util.AtomicFile
import com.devxrohan.smusic.BuildConfig
import java.io.File
import java.time.Instant

internal object CrashReportSnapshot {
    private const val MaxReportLength = 1_300

    private fun file(context: Context) =
        AtomicFile(File(context.noBackupFilesDir, "latest-crash.txt"))

    fun capture(context: Context, failure: Throwable) {
        val report = buildString {
            appendLine("SMusic ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine(Instant.now())
            var cause: Throwable? = failure
            repeat(3) {
                val current = cause ?: return@repeat
                appendLine(current.javaClass.name)
                val frames = current.stackTrace
                frames.take(3).forEach { appendLine("  at $it") }
                frames.asSequence().drop(3)
                    .filter { it.className.startsWith("com.devxrohan.smusic.") }
                    .take(3)
                    .forEach { appendLine("  at $it") }
                cause = current.cause
            }
        }.lineSequence()
            .map(DiagnosticLogRedactor::redact)
            .joinToString("\n")
            .take(MaxReportLength)
            .trimEnd()

        val snapshot = file(context)
        val stream = snapshot.startWrite()
        try {
            stream.write(report.encodeToByteArray())
            snapshot.finishWrite(stream)
        } catch (error: Exception) {
            snapshot.failWrite(stream)
            throw error
        }
    }

    fun read(context: Context): String = runCatching {
        file(context).openRead().bufferedReader().use { reader ->
            val buffer = CharArray(MaxReportLength)
            val count = reader.read(buffer)
            if (count > 0) String(buffer, 0, count) else ""
        }
    }.getOrDefault("")
}
