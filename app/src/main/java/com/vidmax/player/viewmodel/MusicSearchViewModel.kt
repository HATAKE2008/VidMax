package com.vidmax.player.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.RemotePlaylistCard
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.data.repository.MusicRepository
import com.vidmax.player.utils.ErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val selectedFilter: OnlineSearchFilter = OnlineSearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val instantHits: List<SongItem> = emptyList(),
    val topSong: SongItem? = null,
    val topArtist: ArtistItem? = null,
    val searchResults: List<SongItem> = emptyList(),
    val videoResults: List<SongItem> = emptyList(),
    val artistResults: List<ArtistItem> = emptyList(),
    val playlistResults: List<RemotePlaylistCard> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class MusicSearchViewModel @Inject constructor(
    private val repository: MusicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null

    init {
        _uiState.value = _uiState.value.copy(recentSearches = repository.getRecentSearches())
    }

    fun onQueryChange(newQuery: String) {
        _uiState.value = _uiState.value.copy(query = newQuery)

        suggestionJob?.cancel()
        searchJob?.cancel()

        if (newQuery.isBlank()) {
            _uiState.value = _uiState.value.copy(
                suggestions = emptyList(),
                instantHits = emptyList(),
                topSong = null,
                topArtist = null,
                searchResults = emptyList(),
                videoResults = emptyList(),
                artistResults = emptyList(),
                playlistResults = emptyList(),
                isSearching = false,
                error = null,
                recentSearches = repository.getRecentSearches(),
            )
            return
        }

        // Fast autocomplete suggestions (160ms)
        suggestionJob = viewModelScope.launch {
            delay(160)
            val (queries, hits) = runCatching {
                repository.getSearchSuggestions(newQuery)
            }.getOrDefault(emptyList<String>() to emptyList())
            if (_uiState.value.query == newQuery) {
                _uiState.value = _uiState.value.copy(
                    suggestions = queries,
                    instantHits = hits,
                )
            }
        }

        // Debounced full search (380ms)
        searchJob = viewModelScope.launch {
            delay(380)
            performSearch(newQuery, _uiState.value.selectedFilter)
        }
    }

    fun onFilterChange(filter: OnlineSearchFilter) {
        if (_uiState.value.selectedFilter == filter) return
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
        val query = _uiState.value.query
        if (query.isNotBlank()) {
            searchJob?.cancel()
            performSearch(query, filter)
        }
    }

    fun submitSearch(query: String = _uiState.value.query) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        repository.addRecentSearch(trimmed)
        suggestionJob?.cancel()
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            query = trimmed,
            suggestions = emptyList(),
            recentSearches = repository.getRecentSearches(),
        )
        performSearch(trimmed, _uiState.value.selectedFilter)
    }

    fun applySuggestion(suggestion: String) {
        submitSearch(suggestion)
    }

    fun fillQuery(query: String) {
        onQueryChange(query)
    }

    fun performSearch(
        query: String = _uiState.value.query,
        filter: OnlineSearchFilter = _uiState.value.selectedFilter,
    ) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSearching = true, error = null)

            repository.searchOnline(trimmed, filter)
                .onSuccess { bundle ->
                    if (_uiState.value.query.trim().equals(trimmed, ignoreCase = true) &&
                        _uiState.value.selectedFilter == filter
                    ) {
                        _uiState.value = _uiState.value.copy(
                            topSong = bundle.topSong,
                            topArtist = bundle.topArtist,
                            searchResults = bundle.songs,
                            videoResults = bundle.videos,
                            artistResults = bundle.artists,
                            playlistResults = bundle.playlists,
                            isSearching = false,
                            error = null,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isSearching = false,
                        error = ErrorMessages.friendly(error.localizedMessage),
                    )
                }
        }
    }

    fun removeRecentSearch(query: String) {
        repository.removeRecentSearch(query)
        _uiState.value = _uiState.value.copy(recentSearches = repository.getRecentSearches())
    }

    fun clearRecentSearches() {
        repository.clearRecentSearches()
        _uiState.value = _uiState.value.copy(recentSearches = emptyList())
    }

    fun clearSearch() {
        suggestionJob?.cancel()
        searchJob?.cancel()
        _uiState.value = SearchUiState(recentSearches = repository.getRecentSearches())
    }
}
