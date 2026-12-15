package com.devxrohan.smusic.innertube.pages

import com.devxrohan.smusic.innertube.YouTube.SearchFilter
import com.devxrohan.smusic.innertube.models.AlbumItem
import com.devxrohan.smusic.innertube.models.Artist
import com.devxrohan.smusic.innertube.models.ArtistItem
import com.devxrohan.smusic.innertube.models.MusicCardShelfRenderer
import com.devxrohan.smusic.innertube.models.MusicResponsiveListItemRenderer
import com.devxrohan.smusic.innertube.models.PlaylistItem
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.devxrohan.smusic.innertube.models.YTItem
import com.devxrohan.smusic.innertube.models.oddElements
import com.devxrohan.smusic.innertube.models.splitBySeparator
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement

data class SearchResult(
    val items: List<YTItem>,
    val continuation: String? = null,
)

object SearchPage {
    @OptIn(ExperimentalSerializationApi::class)
    private val searchJson = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val audioTypes = setOf(MUSIC_VIDEO_TYPE_ATV, "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")

    internal fun parseFiltered(body: String, filter: SearchFilter): SearchResult {
        val root = searchJson.parseToJsonElement(body)
        val cards = if (filter == SearchFilter.FILTER_VIDEO || filter == SearchFilter.FILTER_SONG) emptySequence() else
            root.fields("musicCardShelfRenderer").mapNotNull { card ->
                runCatching { searchJson.decodeFromJsonElement<MusicCardShelfRenderer>(card) }.getOrNull()
                    ?.let { SearchSummaryPage.fromMusicCardShelfRenderer(it) }
            }
        val rows = root.fields("musicResponsiveListItemRenderer").mapNotNull { row ->
            val renderer = runCatching {
                searchJson.decodeFromJsonElement<MusicResponsiveListItemRenderer>(row)
            }.getOrNull() ?: return@mapNotNull null
            toYTItem(renderer)
        }
        val items = (cards + rows).filter { item ->
            when (filter) {
                SearchFilter.FILTER_SONG -> item is SongItem
                SearchFilter.FILTER_VIDEO -> item is SongItem &&
                    item.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType !in audioTypes
                SearchFilter.FILTER_ALBUM -> item is AlbumItem
                SearchFilter.FILTER_ARTIST -> item is ArtistItem
                else -> item is PlaylistItem
            }
        }.distinctBy { it.id }.toList()
        val continuation = root.fields("continuationItemRenderer").lastOrNull()?.let {
            it.fields("continuationCommand").firstOrNull()
                ?.let { command -> ((command as? JsonObject)?.get("token") as? JsonPrimitive)?.contentOrNull }
        } ?: root.fields("nextContinuationData").lastOrNull()?.let {
            ((it as? JsonObject)?.get("continuation") as? JsonPrimitive)?.contentOrNull
        }
        return SearchResult(items, continuation)
    }

    private fun JsonElement.fields(name: String): Sequence<JsonElement> = sequence {
        when (val node = this@fields) {
            is JsonObject -> {
                node[name]?.let { yield(it) }
                for ((key, value) in node) {
                    if (key != name && key != "menu" && key != "header") yieldAll(value.fields(name))
                }
            }
            is JsonArray -> for (element in node) yieldAll(element.fields(name))
            else -> Unit
        }
    }

    fun toYTItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        val secondaryLine =
            renderer.flexColumns
                .getOrNull(1)
                ?.musicResponsiveListItemFlexColumnRenderer
                ?.text
                ?.runs
                ?.splitBySeparator()
                .orEmpty()
        return when {
            renderer.isSong -> SearchSummaryPage.fromMusicResponsiveListItemRenderer(renderer)

            renderer.isArtist -> {
                ArtistItem(
                    id = renderer.navigationEndpoint?.browseEndpoint?.browseId ?: return null,
                    title =
                        renderer.flexColumns
                            .firstOrNull()
                            ?.musicResponsiveListItemFlexColumnRenderer
                            ?.text
                            ?.runs
                            ?.firstOrNull()
                            ?.text
                            ?: return null,
                    thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                    shuffleEndpoint =
                        renderer.menu
                            ?.menuRenderer
                            ?.items
                            ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE" }
                            ?.menuNavigationItemRenderer
                            ?.navigationEndpoint
                            ?.watchPlaylistEndpoint,
                    radioEndpoint =
                        renderer.menu?.menuRenderer?.items
                            ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }
                            ?.menuNavigationItemRenderer
                            ?.navigationEndpoint
                            ?.watchPlaylistEndpoint,
                )
            }
            renderer.isAlbum -> {
                AlbumItem(
                    browseId = renderer.navigationEndpoint?.browseEndpoint?.browseId ?: return null,
                    playlistId =
                        renderer.overlay
                            ?.musicItemThumbnailOverlayRenderer
                            ?.content
                            ?.musicPlayButtonRenderer
                            ?.playNavigationEndpoint
                            ?.anyWatchEndpoint
                            ?.playlistId
                            ?: renderer.navigationEndpoint?.browseEndpoint?.browseId?.let { "OLAK5uy_$it" }
                            ?: return null,
                    title =
                        renderer.flexColumns
                            .firstOrNull()
                            ?.musicResponsiveListItemFlexColumnRenderer
                            ?.text
                            ?.runs
                            ?.firstOrNull()
                            ?.text ?: return null,
                    artists =
                        secondaryLine.getOrNull(1)?.oddElements()?.map {
                            Artist(
                                name = it.text,
                                id = it.navigationEndpoint?.browseEndpoint?.browseId,
                            )
                        }.orEmpty(),
                    year =
                        secondaryLine
                            .getOrNull(2)
                            ?.firstOrNull()
                            ?.text
                            ?.toIntOrNull(),
                    thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                    explicit =
                        renderer.badges?.find {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } != null,
                )
            }
            renderer.isPlaylist -> {
                PlaylistItem(
                    id =
                        renderer.navigationEndpoint
                            ?.browseEndpoint
                            ?.browseId
                            ?.removePrefix("VL")
                            ?.removePrefix("MPSP") ?: return null,
                    title =
                        renderer.flexColumns
                            .firstOrNull()
                            ?.musicResponsiveListItemFlexColumnRenderer
                            ?.text
                            ?.runs
                            ?.firstOrNull()
                            ?.text ?: return null,
                    author =
                        secondaryLine.firstOrNull()?.firstOrNull()?.let {
                            Artist(
                                name = it.text,
                                id = it.navigationEndpoint?.browseEndpoint?.browseId,
                            )
                        } ?: Artist(name = "Unknown Author", id = null),
                    songCountText =
                        renderer.flexColumns
                            .getOrNull(1)
                            ?.musicResponsiveListItemFlexColumnRenderer
                            ?.text
                            ?.runs
                            ?.lastOrNull()
                            ?.text,
                    thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                    playEndpoint =
                        renderer.overlay
                            ?.musicItemThumbnailOverlayRenderer
                            ?.content
                            ?.musicPlayButtonRenderer
                            ?.playNavigationEndpoint
                            ?.watchPlaylistEndpoint,
                    shuffleEndpoint =
                        renderer.menu
                            ?.menuRenderer
                            ?.items
                            ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE" }
                            ?.menuNavigationItemRenderer
                            ?.navigationEndpoint
                            ?.watchPlaylistEndpoint,
                    radioEndpoint =
                        renderer.menu?.menuRenderer?.items
                            ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }
                            ?.menuNavigationItemRenderer
                            ?.navigationEndpoint
                            ?.watchPlaylistEndpoint,
                )
            }
            else -> null
        }
    }
}
