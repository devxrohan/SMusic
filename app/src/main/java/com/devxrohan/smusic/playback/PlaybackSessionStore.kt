package com.devxrohan.smusic.playback

import android.util.AtomicFile
import com.devxrohan.smusic.models.PersistPlayerState
import com.devxrohan.smusic.models.PersistQueue
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** One durable generation of queue, suggestions and player preferences; legacy files stay readable. */
internal class PlaybackSessionStore(filesDir: File) {
    data class Entry(val manual: Boolean, val shuffleTrack: String?)

    data class Session(
        val queue: PersistQueue,
        val automix: PersistQueue,
        val state: PersistPlayerState,
        val shufflePlaylistId: String? = null,
        val entries: List<Entry> = emptyList(),
        val shuffleOrder: List<Int> = emptyList(),
    )
    private val atomic = AtomicFile(File(filesDir, FILE_NAME))
    private var lastWritten: Session? = null

    fun enqueue(session: Session?, onError: (Exception) -> Unit) {
        pendingWrites.trySend {
            try {
                if (session == null) clear() else write(session)
            } catch (failure: Exception) {
                onError(failure)
            }
        }
    }
    @Synchronized fun read(): Session? {
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return null
        return atomic.openRead().use { stream ->
            require(stream.channel.size() <= PlaybackSessionCodec.MAX_BYTES) { "Saved playback session is too large" }
            PlaybackSessionCodec.read(stream)
        }
    }
    @Synchronized fun write(session: Session) {
        if (session == lastWritten && atomic.baseFile.exists()) return
        PlaybackSessionCodec.validate(session)
        val stream = atomic.startWrite()
        try {
            PlaybackSessionCodec.write(stream, session)
            atomic.finishWrite(stream)
            lastWritten = session
        } catch (failure: Throwable) { atomic.failWrite(stream); throw failure }
    }
    @Synchronized fun clear() {
        lastWritten = null
        atomic.delete()
    }
    companion object {
        const val FILE_NAME = "persistent_session.data"
        private val pendingWrites = Channel<() -> Unit>(Channel.CONFLATED).also { pending ->
            CoroutineScope(Dispatchers.IO).launch {
                for (write in pending) write()
            }
        }
    }
}
