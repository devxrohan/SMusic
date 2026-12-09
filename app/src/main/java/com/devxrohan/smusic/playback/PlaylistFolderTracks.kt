package com.devxrohan.smusic.playback

import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.db.entities.Playlist
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.models.MediaMetadata
import com.devxrohan.smusic.models.toMediaMetadata
import com.devxrohan.smusic.spotify.SpotifyLibraryRepository
import com.devxrohan.smusic.spotify.SpotifyPlaybackResolver
import com.devxrohan.smusic.spotify.SpotifySyncPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal data class PlaylistFolderTracks(val tracks: List<MediaMetadata>, val incomplete: Boolean)

internal suspend fun completePlaylistTracks(initial: List<SongItem>, continuation: String?): List<MediaMetadata> {
    val songs = initial.toMutableList()
    val seen = hashSetOf<String>()
    var token = continuation
    while (token != null) {
        check(seen.size < 100 && seen.add(token)) { "Playlist pagination did not finish." }
        val page = YouTube.playlistContinuation(token).getOrThrow()
        songs += page.songs
        token = page.continuation
    }
    return songs.map { it.toMediaMetadata() }
}

internal suspend fun loadPlaylistFolderTracks(
    members: List<Playlist>,
    database: MusicDatabase,
    spotify: SpotifyLibraryRepository,
    allowNetwork: Boolean = true,
): PlaylistFolderTracks = withContext(Dispatchers.IO) {
    val allTracks = linkedMapOf<String, MediaMetadata>()
    var incomplete = false
    for (playlist in members) {
        val cached = database.playlistSongs(playlist.id).first()
        val connectedId = playlist.playlist.browseId
        val expected = playlist.playlist.remoteSongCount
        val spotifyId = playlist.id.takeIf { it.startsWith("SP:") }?.removePrefix("SP:")
        val fromCache = cached.map { it.song.toMediaMetadata() }
        val needsRemote = (spotifyId != null || connectedId != null) &&
            (cached.isEmpty() || expected != null && cached.size < expected)
        if (!allowNetwork && needsRemote) {
            incomplete = true
            fromCache.forEach { allTracks.putIfAbsent(it.id, it) }
            continue
        }
        val songs = try {
            when {
                spotifyId != null && needsRemote -> {
                    val blocked = spotify.blockedItems()
                    val remote = spotify.playlistTracks(spotifyId).filterNot {
                        SpotifySyncPolicy.playlistTrackBlockKey(playlist.id, it.id) in blocked
                    }
                    val matched = cached.mapNotNull { row ->
                        SpotifySyncPolicy.spotifyTrackId(row.map.setVideoId)?.let { it to row.song.toMediaMetadata() }
                    }.toMap()
                    val resolved = remote.chunked(4).flatMap { batch ->
                        coroutineScope {
                            batch.map { track ->
                                async { matched[track.id] ?: SpotifyPlaybackResolver.resolveToMetadata(track) }
                            }.awaitAll()
                        }
                    }
                    if (resolved.any { it == null }) incomplete = true
                    resolved.filterNotNull()
                }
                connectedId != null && needsRemote -> {
                    val page = YouTube.playlist(connectedId).getOrThrow()
                    completePlaylistTracks(page.songs, page.songsContinuation)
                }
                else -> fromCache
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            incomplete = true
            fromCache
        }
        songs.forEach { allTracks.putIfAbsent(it.id, it) }
    }
    PlaylistFolderTracks(allTracks.values.toList(), incomplete)
}
