/*
 * SMusic Project Original (2026)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.devxrohan.smusic.viewmodels

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devxrohan.smusic.R
import com.devxrohan.smusic.constants.MusicProviderKey
import com.devxrohan.smusic.jiosaavn.JioSaavnApi
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SongItem
import com.devxrohan.smusic.innertube.models.YTItem
import com.devxrohan.smusic.innertube.models.filterVideo
import com.devxrohan.smusic.innertube.pages.SearchSummary
import com.devxrohan.smusic.innertube.pages.SearchSummaryPage
import com.devxrohan.smusic.models.ItemsPage
import com.devxrohan.smusic.playback.MusicVersionMatch
import com.devxrohan.smusic.search.RecordingSearch
import com.devxrohan.smusic.search.visibleSearchItems
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.getSuspend
import com.devxrohan.smusic.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ResponseException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @param:ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query = savedStateHandle.get<String>("query")!!
    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()
    val firstPageErrors = mutableStateMapOf<String, Boolean>()
    val continuationErrors = mutableStateMapOf<String, Boolean>()
    private val loadingFilters = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val musicProvider = context.dataStore.getSuspend(MusicProviderKey, "YT")
            filter.collectLatest { selectedFilter ->
                if (query.isBlank()) return@collectLatest
                val key = selectedFilter?.value.orEmpty()
                if (selectedFilter == null && summaryPage != null || viewStateMap[key] != null) {
                    return@collectLatest
                }
                firstPageErrors.remove(key)
                val loaded = requestWithinTimeout {
                    if (selectedFilter == null) {
                        summaryPage = if (musicProvider == "JIOSAAVN") {
                            val songs = rankSongs(JioSaavnApi.searchSongs(query).getOrThrow().visibleSearchItems(context))
                            SearchSummaryPage(
                                if (songs.isEmpty()) emptyList()
                                else listOf(SearchSummary(context.getString(R.string.songs), songs)),
                            )
                        } else {
                            prepareSummary(YouTube.searchSummary(query).getOrThrow())
                        }
                    } else if (musicProvider == "JIOSAAVN" && selectedFilter == YouTube.SearchFilter.FILTER_SONG) {
                        val songs = rankSongs(JioSaavnApi.searchSongs(query).getOrThrow().visibleSearchItems(context))
                        viewStateMap[key] = ItemsPage(songs, null)
                    } else {
                        loadFirstPage(selectedFilter)
                    }
                    true
                }
                if (loaded == null) firstPageErrors[key] = true
            }
        }
    }

    private suspend fun <T> requestWithinTimeout(
        timeoutMillis: Long = 8_000,
        retryTransient: Boolean = true,
        request: suspend () -> T,
    ): T? {
        val attempts = if (retryTransient) 2 else 1
        repeat(attempts) { attempt ->
            try {
                val result = withTimeoutOrNull(timeoutMillis) { request() }
                if (result != null) return result
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val isTransient = when (failure) {
                    is ResponseException -> failure.response.status.value in setOf(408, 500, 502, 503, 504)
                    is IOException -> true
                    else -> false
                }
                if (!isTransient || attempt == attempts - 1) {
                    reportException(failure)
                    return null
                }
            }
            if (attempt + 1 < attempts) delay(750)
        }
        return null
    }

    private suspend fun loadFirstPage(filter: YouTube.SearchFilter): ItemsPage {
        viewStateMap[filter.value]?.let { return it }
        val result = YouTube.search(query, filter).getOrThrow()
        val visible = result.items.distinctBy { it.id }.visibleSearchItems(context)
        currentCoroutineContext().ensureActive()
        return ItemsPage(
            if (filter == YouTube.SearchFilter.FILTER_SONG) rankSongs(visible) else visible,
            result.continuation,
        ).also { viewStateMap[filter.value] = it }
    }

    private suspend fun prepareSummary(page: SearchSummaryPage): SearchSummaryPage {
        val songFilter = YouTube.SearchFilter.FILTER_SONG
        val sections = page.summaries.mapNotNull { section ->
            val items = section.items.filterVideo().visibleSearchItems(context)
            section.copy(items = items).takeIf { items.isNotEmpty() }
        }
        val items = sections.flatMap { it.items }
        val matches = RecordingSearch.rankMatches(query, items.filterIsInstance<SongItem>())
        val normalizedQuery = MusicVersionMatch.normalized(query)
        val exactBrowseResult = items.any {
            it !is SongItem && MusicVersionMatch.normalized(it.title) == normalizedQuery
        }
        if (matches.isNotEmpty() || exactBrowseResult || normalizedQuery.isEmpty()) {
            return page.copy(summaries = sections)
        }

        val songs = requestWithinTimeout(timeoutMillis = 4_000, retryTransient = false) { loadFirstPage(songFilter) }
            ?.items.orEmpty().filterIsInstance<SongItem>()
        val exactSongs = RecordingSearch.rankMatches(query, songs.filterVideo())
        val fallback = exactSongs.ifEmpty {
            if (sections.isEmpty()) songs.filterVideo() else emptyList()
        }
        return page.copy(summaries = if (fallback.isEmpty()) sections else {
            listOf(SearchSummary(title = context.getString(R.string.songs), items = fallback)) + sections
        })
    }

    private fun rankSongs(items: List<YTItem>): List<YTItem> {
        val songs = items.filterIsInstance<SongItem>().filterVideo()
        val matches = RecordingSearch.rankMatches(query, songs)
        return (matches + songs).distinctBy { it.id }
    }

    fun loadMore() {
        val selectedFilter = filter.value ?: return
        val filter = selectedFilter.value
        val viewState = viewStateMap[filter] ?: return
        val continuation = viewState.continuation ?: return
        if (!loadingFilters.add(filter)) return
        continuationErrors.remove(filter)
        viewModelScope.launch {
            try {
                val page = requestWithinTimeout {
                    val result = YouTube.searchContinuation(continuation, selectedFilter).getOrThrow()
                    val visible = result.items.visibleSearchItems(context)
                    val next = if (filter == YouTube.SearchFilter.FILTER_SONG.value) rankSongs(visible) else visible
                    ItemsPage(
                        (viewState.items + next).distinctBy { it.id },
                        result.continuation?.takeUnless { it == continuation },
                    )
                }
                if (page == null) {
                    continuationErrors[filter] = true
                } else {
                    viewStateMap[filter] = page
                }
            } finally {
                loadingFilters.remove(filter)
            }
        }
    }
}

