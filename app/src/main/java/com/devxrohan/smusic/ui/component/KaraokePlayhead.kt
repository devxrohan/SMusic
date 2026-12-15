package com.devxrohan.smusic.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.media3.common.Player
import com.devxrohan.smusic.lyrics.LyricClock
import com.devxrohan.smusic.lyrics.LyricClockReading
import kotlinx.coroutines.isActive
import kotlin.math.abs

@Composable
internal fun rememberKaraokePlayhead(
    player: Player,
    track: String?,
    enabled: Boolean,
    seekPreview: () -> Long?,
): State<Long> {
    val position = remember(player, track) { mutableLongStateOf(player.currentPosition) }
    val clock = remember(player, track) { LyricClock(position.longValue) }
    val sampleVersion = remember(player, track) { mutableLongStateOf(0L) }
    val seekVersion = remember(player, track) { mutableLongStateOf(0L) }
    val latestPreview by rememberUpdatedState(seekPreview)
    val foreground = rememberUiResumed()

    DisposableEffect(player, enabled, foreground) {
        if (!enabled || !foreground) return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { sampleVersion.longValue++ }
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) { seekVersion.longValue++ }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val playing = remember(player, sampleVersion.longValue, track) { player.isPlaying }
    val seek = seekVersion.longValue
    val preview = latestPreview()
    LaunchedEffect(player, clock, enabled, foreground, playing, seek, preview != null) {
        if (!enabled || !foreground) return@LaunchedEffect
        fun read() = LyricClockReading(
            player.currentPosition,
            System.nanoTime() / 1_000_000.0,
            seek,
            player.isPlaying,
        )
        if (!playing && preview == null) {
            val reading = read()
            clock.observe(reading, reading.sampledAtMs)?.let { position.longValue = it }
            return@LaunchedEffect
        }

        var reading = read()
        clock.restart()
        while (isActive) {
            withFrameNanos { frameNanos ->
                val system = System.nanoTime()
                val now = if (abs(system - frameNanos) < 250_000_000L) frameNanos else system
                val previewPosition = latestPreview()
                if (previewPosition != null) {
                    position.longValue = previewPosition
                } else {
                    val nowMs = now / 1_000_000.0
                    if (nowMs - reading.sampledAtMs >= 400.0) reading = read()
                    position.longValue = clock.frame(nowMs, reading)
                }
            }
        }
    }
    return position
}
