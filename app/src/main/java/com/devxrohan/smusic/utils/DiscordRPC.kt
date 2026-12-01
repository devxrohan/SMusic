package com.devxrohan.smusic.utils

import android.content.Context
import com.devxrohan.smusic.R
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.discordrpc.rpc.DiscordRpcClient
import com.devxrohan.smusic.discordrpc.rpc.RpcImage

/** Publish track metadata and progress through Discord Rich Presence with the configured app identity. */
class DiscordRPC(
    val context: Context,
    token: String,
) : DiscordRpcClient(token) {

    suspend fun updateSong(
        song: MediaMetadata,
        currentPlaybackTimeMillis: Long,
        playbackSpeed: Float = 1.0f,
        useDetails: Boolean = false,
    ) = runCatching {
        val currentTime = System.currentTimeMillis()
        val songUrl = "https://music.youtube.com/watch?v=${song.id}"

        val adjustedPlaybackTime = (currentPlaybackTimeMillis / playbackSpeed).toLong()
        val calculatedStartTime = currentTime - adjustedPlaybackTime

        val songTitleWithRate = if (playbackSpeed != 1.0f) {
            "${song.title} [${String.format("%.2fx", playbackSpeed)}]"
        } else {
            song.title
        }

        val remainingDuration = (song.duration * 1000L - currentPlaybackTimeMillis).coerceAtLeast(0L)
        val adjustedRemainingDuration = (remainingDuration / playbackSpeed).toLong()

        setActivity(
            name = context.getString(R.string.app_name).removeSuffix(" Debug"),
            details = songTitleWithRate,
            state = song.artists.joinToString { it.name },
            detailsUrl = songUrl,
            largeImage = DiscordCoverUrl.forSong(song.id, song.thumbnailUrl)?.let { RpcImage.ExternalImage(it) },
            smallImage = null,
            largeText = song.album?.title,
            smallText = null,
            buttons = listOf(
                "Listen on YouTube Music" to songUrl,
                "Visit SMusic" to WEBSITE_URL,
            ),
            type = Type.LISTENING,
            statusDisplayType = if (useDetails) StatusDisplayType.DETAILS else StatusDisplayType.STATE,
            since = currentTime,
            startTime = calculatedStartTime,
            endTime = if (song.duration > 0) currentTime + adjustedRemainingDuration else null,
            applicationId = APPLICATION_ID,
        )
    }

    companion object {
        // Your own Discord application ID (free, Discord Developer Portal). Set `discord.application.id`
        // in local.properties. Covers + buttons need it: Discord only resolves external images and
        // shows buttons for activities that carry an application id.
        private val APPLICATION_ID: String? = com.devxrohan.smusic.BuildConfig.DISCORD_APPLICATION_ID.ifBlank { null }
        private const val WEBSITE_URL = "https://github.com/devxrohan/SMusic"
    }
}
