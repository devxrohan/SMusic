/*
 * SMusic Project Original (2026)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.devxrohan.smusic.viewmodels

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.devxrohan.smusic.innertube.YouTube
import com.devxrohan.smusic.innertube.models.SearchSuggestions
import com.devxrohan.smusic.innertube.models.YTItem
import com.devxrohan.smusic.db.MusicDatabase
import com.devxrohan.smusic.db.entities.SearchHistory
import com.devxrohan.smusic.db.migrateSearchHistoryToLocalOnly
import com.devxrohan.smusic.utils.dataStore
import com.devxrohan.smusic.utils.get
import com.devxrohan.smusic.search.visibleSearchItems
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @param:ApplicationContext val context: Context,
    private val database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()
    private val suggestionCache = LinkedHashMap<String, Pair<Long, SearchSuggestions>>(32, 0.75f, true)

    init {
        // Recent searches are local only (Room), the same in guest and account mode.
        // First run after the update: merge what older builds kept in their separate stores.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { migrateSearchHistoryToLocalOnly(context, database) }
        }

        viewModelScope.launch {
            query
                .flatMapLatest { queryText ->
                    database.searchHistory(queryText).map { rows ->
                        // Typing shows a few matches, an empty box shows the whole recent list.
                        if (queryText.isBlank()) rows.take(MAX_RECENT) else rows.take(3)
                    }
                }
                .distinctUntilChanged()
                .collect { history ->
                    _viewState.update { it.copy(history = history) }
                }
        }

        // Suggestions flow: fetches from network independently
        viewModelScope.launch {
            query
                .map(String::trim)
                .distinctUntilChanged()
                .collectLatest { text ->
                    val result = if (text.isEmpty()) null else suggestionsFor(text)
                    val items = result?.recommendedItems?.visibleSearchItems(context, allowAiLookup = false).orEmpty()
                    if (query.value.trim() != text) return@collectLatest
                    _viewState.update { state ->
                        state.copy(
                            suggestions = result?.queries.orEmpty().filter { suggestion ->
                                state.history.none { it.query.equals(suggestion, ignoreCase = true) }
                            },
                            items = items,
                        )
                    }
                }
        }
    }

    private suspend fun suggestionsFor(query: String): SearchSuggestions? {
        suggestionCache[query]?.takeIf { SystemClock.elapsedRealtime() - it.first < 120_000 }
            ?.let { return it.second }
        delay(300)
        val suggestions = YouTube.searchSuggestions(query).getOrNull() ?: return null
        suggestionCache[query] = SystemClock.elapsedRealtime() to suggestions
        if (suggestionCache.size > 32) suggestionCache.remove(suggestionCache.keys.first())
        return suggestions
    }

    /** The list is a live Room flow, so there is nothing to refresh when the screen comes back. */
    fun refreshHistoryOnReturn() {}

    fun removeHistory(queryText: String) {
        val target = queryText.trim()
        // Drop it from the visible list immediately, then delete the row(s) from Room.
        _viewState.value = _viewState.value.copy(
            history = _viewState.value.history.filterNot { it.query.trim().equals(target, ignoreCase = true) }
        )
        viewModelScope.launch(Dispatchers.IO) {
            database.searchHistory().first()
                .filter { it.query.trim().equals(target, ignoreCase = true) }
                .forEach { database.delete(it) }
        }
    }

    fun recordSearch(queryText: String) {
        if (context.dataStore.get(com.devxrohan.smusic.constants.PauseSearchHistoryKey, false)) return
        val clean = queryText.trim()
        if (clean.isBlank()) return
        database.query { insert(SearchHistory(query = clean)) }
    }

    private companion object {
        const val MAX_RECENT = 20
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
)
