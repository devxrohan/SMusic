package com.devxrohan.smusic.ui.player

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import com.devxrohan.smusic.extensions.togglePlayPause
import com.devxrohan.smusic.playback.PlayerConnection
import androidx.compose.ui.unit.Dp

@Composable
internal fun ClassicTransportButtons(
    playerConnection: PlayerConnection,
    isPlaying: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    tint: Color,
    playSize: Dp,
) {
    Icon(
        painter = painterResource(R.drawable.classic_skip_previous),
        contentDescription = null,
        tint = tint.copy(alpha = if (canSkipPrevious) 1f else 0.35f),
        modifier = Modifier
            .size(34.dp)
            .playerControlClickable(enabled = canSkipPrevious, interactionSource = remember { MutableInteractionSource() }, indication = null) { playerConnection.player.seekToPrevious() }
    )
    Box(
        modifier = Modifier
            .size(playSize)
            .playerControlClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { playerConnection.player.togglePlayPause() },
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(if (isPlaying) R.drawable.classic_pause else R.drawable.classic_play),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(42.dp)
        )
    }
    Icon(
        painter = painterResource(R.drawable.classic_skip_next),
        contentDescription = null,
        tint = tint.copy(alpha = if (canSkipNext) 1f else 0.35f),
        modifier = Modifier
            .size(34.dp)
            .playerControlClickable(enabled = canSkipNext, interactionSource = remember { MutableInteractionSource() }, indication = null) { playerConnection.player.seekToNext() }
    )
}
