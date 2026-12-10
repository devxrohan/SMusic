@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.playback

import android.content.Context
import android.content.Intent
import androidx.media3.session.MediaButtonReceiver
import java.io.File

/** Cold media-button starts need a saved session that the service can resume. */
class PlaybackResumeReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        if (MusicService.instance != null) return true
        val session = File(context.filesDir, PlaybackSessionStore.FILE_NAME)
        return session.isFile && session.length() in 1..PlaybackSessionCodec.MAX_BYTES
    }
}
