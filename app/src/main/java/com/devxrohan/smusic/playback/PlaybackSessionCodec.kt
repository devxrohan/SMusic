package com.devxrohan.smusic.playback

import com.devxrohan.smusic.models.PersistPlayerState
import com.devxrohan.smusic.models.PersistQueue
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.OutputStream

/** Keeps the existing session format independent of Android's atomic-file lifecycle. */
internal object PlaybackSessionCodec {
    const val MAX_BYTES = 16L * 1024 * 1024
    private const val MAGIC = 0x534D5553
    private const val VERSION = 2

    fun validate(session: PlaybackSessionStore.Session) {
        require(session.queue.items.size <= 10_000 && session.automix.items.size <= 10_000) { "Saved playback queue is too large" }
        require(session.state.volume.isFinite() && session.state.volume in 0f..1f) { "Invalid saved playback volume" }
        require(session.queue.position >= 0 && session.state.currentPosition >= 0) { "Invalid saved playback position" }
        require(session.entries.isEmpty() || session.entries.size == session.queue.items.size) { "Invalid saved queue entries" }
        require(session.shuffleOrder.isEmpty() ||
            session.shuffleOrder.size == session.queue.items.size &&
            session.shuffleOrder.toSet() == session.queue.items.indices.toSet()) { "Invalid saved shuffle order" }
    }

    fun read(stream: InputStream, maxBytes: Long = MAX_BYTES): PlaybackSessionStore.Session {
        require(maxBytes > 0)
        val limited = object : FilterInputStream(stream) {
            var count = 0L
            override fun read(): Int = `in`.read().also { if (it >= 0) { count++; require(count <= maxBytes) { "Saved playback session is too large" } } }
            override fun read(bytes: ByteArray, offset: Int, length: Int): Int = `in`.read(bytes, offset, length).also {
                if (it > 0) { count += it; require(count <= maxBytes) { "Saved playback session is too large" } }
            }
        }
        return ObjectInputStream(limited).use { input ->
            require(input.readInt() == MAGIC) { "Unsupported playback session" }
            val version = input.readInt()
            require(version in 1..VERSION) { "Unsupported playback session" }
            val queue = input.readObject() as PersistQueue
            val automix = input.readObject() as PersistQueue
            val state = input.readObject() as PersistPlayerState
            if (version == 1) {
                PlaybackSessionStore.Session(queue, automix, state).also(::validate)
            } else {
                val playlistId = input.readUTF().ifEmpty { null }
                val count = input.readInt()
                require(count == 0 || (count in 1..10_000 && count == queue.items.size))
                val entries = List(count) {
                    PlaybackSessionStore.Entry(input.readBoolean(), input.readUTF().ifEmpty { null })
                }
                val orderCount = input.readInt()
                require(orderCount == 0 || (orderCount in 1..10_000 && orderCount == queue.items.size))
                val order = List(orderCount) { input.readInt() }
                PlaybackSessionStore.Session(queue, automix, state, playlistId, entries, order).also(::validate)
            }
        }
    }

    fun write(stream: OutputStream, session: PlaybackSessionStore.Session, maxBytes: Long = MAX_BYTES) {
        validate(session)
        require(maxBytes > 0)
        val limited = object : FilterOutputStream(stream) {
            var count = 0L
            override fun write(value: Int) {
                require(count + 1 <= maxBytes) { "Saved playback session is too large" }
                count++; out.write(value)
            }
            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                require(count + length <= maxBytes) { "Saved playback session is too large" }
                count += length; out.write(bytes, offset, length)
            }
        }
        // Do not close the caller-owned stream: AtomicFile.finishWrite still needs it open.
        ObjectOutputStream(limited).apply {
            writeInt(MAGIC); writeInt(VERSION)
            writeObject(session.queue); writeObject(session.automix); writeObject(session.state)
            writeUTF(session.shufflePlaylistId.orEmpty())
            writeInt(session.entries.size)
            session.entries.forEach { entry ->
                writeBoolean(entry.manual)
                writeUTF(entry.shuffleTrack.orEmpty())
            }
            writeInt(session.shuffleOrder.size)
            session.shuffleOrder.forEach(::writeInt)
            flush()
        }
    }
}
