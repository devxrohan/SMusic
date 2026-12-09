@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.devxrohan.smusic.ui.player

import android.graphics.Matrix
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.devxrohan.smusic.ui.component.touchHaptic
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.YouTubeClient
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.playback.PlayerConnection
import com.devxrohan.smusic.ui.component.rememberUiResumed
import com.devxrohan.smusic.utils.rememberLowDataModeActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import kotlin.math.abs

@Composable
internal fun BoxScope.ArtworkPlayback(track: MediaMetadata, connection: PlayerConnection) {
    val context = LocalContext.current
    val resumed = rememberUiResumed()
    val lowData = rememberLowDataModeActive()
    val playing by connection.isPlaying.collectAsState()
    val videoId by connection.artworkVideoId.collectAsState()
    val videoRequested = videoId == track.id
    var mediaFailed by remember(track.id, videoRequested) { mutableStateOf(false) }
    val videoUrl by produceState<String?>(null, track.id, videoRequested, resumed, lowData) {
        value = null
        if (videoRequested && resumed && !lowData) {
            value = withTimeoutOrNull(6_000) { resolveVideo(track.id) }
            if (value == null) Toast.makeText(context, "Video unavailable for this track", Toast.LENGTH_SHORT).show()
        }
    }
    val visual = videoUrl
    if (resumed && !lowData && visual != null && !mediaFailed && (videoRequested || playing)) {
        key(visual) {
            ArtworkVideoSurface(
                uri = visual,
                playback = connection,
                playing = playing,
                loop = !videoRequested,
                modifier = Modifier.matchParentSize(),
                onFailure = {
                    mediaFailed = true
                    if (videoRequested) Toast.makeText(context, "Video stream could not play", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    BestPartPill(track.id, connection, Modifier.align(Alignment.BottomCenter).padding(8.dp), track.thumbnailUrl)
}

@Composable
internal fun BestPartPill(
    trackId: String,
    connection: PlayerConnection,
    modifier: Modifier = Modifier,
    artworkUrl: String? = null,
) {
    val context = LocalContext.current
    val prepared = LocalPreparedBestPart.current?.takeIf { it.trackId == trackId }?.start ?: return
    val accent = LocalBestPartAccent.current
    val dismissedTrack by connection.dismissedBestPartTrack.collectAsState()
    if (dismissedTrack == trackId) return
    val timeline by connection.service.sponsorTimeline.collectAsState()
    val adjustedPosition = if (prepared.fromLyrics) {
        val lyrics by connection.currentLyrics.collectAsState(initial = null)
        com.devxrohan.smusic.lyrics.rememberSponsorLyricsTiming(connection, trackId, lyrics?.lyrics)
            .mediaPosition(prepared.positionMs)
    } else prepared.positionMs
    val target = if (timeline.trackId == trackId) timeline.nextPlayablePosition(adjustedPosition) else adjustedPosition
    LaunchedEffect(connection, trackId, target) {
        if (connection.player.currentMediaItem?.mediaId != trackId) return@LaunchedEffect
        withTimeoutOrNull(connection.bestPartVisibleTimeLeft()) {
            if (connection.player.currentPosition < target) {
                connection.currentPosition.first {
                    connection.player.currentMediaItem?.mediaId != trackId ||
                        connection.player.currentPosition >= target
                }
            }
        }
        connection.dismissBestPart(trackId)
    }
    Box(modifier.clip(CircleShape).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)) {
        if (artworkUrl != null) {
            AsyncImage(
                model = com.devxrohan.smusic.utils.cachedArtworkUrl(artworkUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(16.dp),
            )
        }
        Box(
            Modifier.matchParentSize()
                .background((accent?.let { lerp(Color.Black, it, 0.44f) } ?: Color.Black).copy(alpha = 0.78f)),
        )
        FilledTonalButton(
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 7.dp),
            onClick = {
                if (connection.jumpToBestPart(trackId, target)) {
                    context.touchHaptic()
                    if (prepared.estimated) Toast.makeText(context, "Jumped to an estimated highlight", Toast.LENGTH_SHORT).show()
                }
            },
        ) {
            Text("Best Part", fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private suspend fun resolveVideo(id: String): String? {
    if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return null
    val response = YouTube.player(id, client = YouTubeClient.ANDROID_VR_NO_AUTH, setLogin = false).getOrNull()
    val data = response?.streamingData ?: return null
    return (data.formats.orEmpty() + data.adaptiveFormats).asSequence()
        .filter { !it.isAudio && it.mimeType.startsWith("video/mp4") && (it.height ?: 0) in 1..480 }
        .sortedWith(compareByDescending<com.devxrohan.smusic.innertube.models.response.PlayerResponse.StreamingData.Format> {
            (it.height ?: 0) <= 360
        }.thenByDescending { it.height })
        .mapNotNull { it.url }
        .firstOrNull { url ->
            val uri = runCatching { URI(url) }.getOrNull()
            uri?.scheme == "https" && uri.host?.endsWith(".googlevideo.com") == true
        }
}

@Composable
internal fun ArtworkVideoSurface(
    uri: String,
    playback: PlayerConnection,
    playing: Boolean,
    loop: Boolean,
    modifier: Modifier,
    onFailure: () -> Unit,
    onFirstFrame: () -> Unit = {},
) {
    val context = LocalContext.current
    val failure by rememberUpdatedState(onFailure)
    val firstFrame by rememberUpdatedState(onFirstFrame)
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    }
    var frameReady by remember(uri) { mutableStateOf(false) }
    val videoAlpha by animateFloatAsState(if (frameReady) 1f else 0f, tween(320), label = "artworkVideoFade")
    var videoSize by remember(uri) { mutableStateOf(VideoSize.UNKNOWN) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = failure()
            override fun onRenderedFirstFrame() {
                if (!frameReady) {
                    frameReady = true
                    firstFrame()
                }
            }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(uri))
        if (!loop) player.seekTo(playback.player.currentPosition)
        player.prepare()
        onDispose { player.release() }
    }
    LaunchedEffect(player, playing) {
        player.playWhenReady = playing
        if (!loop) {
            while (true) {
                val main = playback.player
                val position = main.currentPosition
                if (abs(player.currentPosition - position) > 750) player.seekTo(position)
                player.playWhenReady = main.isPlaying
                if (player.playbackParameters != main.playbackParameters) {
                    player.playbackParameters = main.playbackParameters
                }
                delay(if (main.isPlaying) 750 else 1_250)
            }
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { TextureView(it).apply { isOpaque = false; player.setVideoTextureView(this) } },
        update = { texture ->
            texture.alpha = videoAlpha
            val adjust = { view: TextureView ->
                if (videoSize.width > 0 && videoSize.height > 0 && view.width > 0 && view.height > 0) {
                    val sourceRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    val targetRatio = view.width.toFloat() / view.height
                    val scale = Matrix().apply {
                        setScale(
                            maxOf(1f, sourceRatio / targetRatio), maxOf(1f, targetRatio / sourceRatio),
                            view.width / 2f, view.height / 2f,
                        )
                    }
                    view.setTransform(scale)
                }
            }
            adjust(texture)
            if (texture.width == 0) texture.post { adjust(texture) }
        },
    )
}
