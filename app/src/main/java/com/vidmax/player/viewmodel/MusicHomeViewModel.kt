package com.vidmax.player.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.CuratedMix
import com.vidmax.player.data.model.EditorialPick
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.RemotePlaylistCard
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.data.repository.MusicRepository
import com.vidmax.player.data.repository.RecommendationEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

data class HomeCategory(
    val title: String,
    val songs: List<SongItem>,
)

data class SimilarRecommendation(
    val seed: SongItem,
    val items: List<SongItem>,
)

data class MusicHomeUiState(
    val categories: List<HomeCategory> = emptyList(),
    val recentlyPlayed: List<SongItem> = emptyList(),
    val favorites: List<SongItem> = emptyList(),
    val jumpBackIn: List<SongItem> = emptyList(),
    val editorialPicks: List<EditorialPick> = emptyList(),
    val quickPicks: List<SongItem> = emptyList(),
    val curatedMixes: List<CuratedMix> = emptyList(),
    val dailyDiscover: List<SongItem> = emptyList(),
    val keepListening: List<SongItem> = emptyList(),
    val forgottenFavorites: List<SongItem> = emptyList(),
    val similarRecommendations: List<SimilarRecommendation> = emptyList(),
    val chartPlaylists: List<RemotePlaylistCard> = emptyList(),
    val appleChartSongs: List<SongItem> = emptyList(),
    val trendingSongs: List<SongItem> = emptyList(),
    val newReleaseSongs: List<SongItem> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val hiddenArtists: Set<String> = emptySet(),
    val topTasteArtists: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class MusicHomeViewModel @Inject constructor(
    private val repository: MusicRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MusicHomeUiState())
    val uiState: StateFlow<MusicHomeUiState> = _uiState.asStateFlow()

    private var lastFetchTime = 0L

    init {
        _uiState.value = _uiState.value.copy(hiddenArtists = repository.getHiddenArtists())
        observeHistory()
        observeFavorites()
        hydrateThenRefresh()
    }

    private fun hydrateThenRefresh() {
        viewModelScope.launch {
            val cached = repository.loadHomeSnapshotJson()
            if (cached != null) {
                val (savedAt, json) = cached
                val hydrated = runCatching { deserializeSnapshot(json) }.getOrNull()
                if (hydrated != null && hydrated.hasContent()) {
                    lastFetchTime = savedAt
                    _uiState.value = hydrated.copy(
                        recentlyPlayed = _uiState.value.recentlyPlayed,
                        favorites = _uiState.value.favorites,
                        hiddenArtists = repository.getHiddenArtists(),
                        isLoading = false,
                        isRefreshing = false,
                    )
                    if (System.currentTimeMillis() - savedAt < CACHE_DURATION_MS) {
                        return@launch
                    }
                    // Refresh quietly in background without blanking existing shelves
                    loadHomeScreenData(forceRefresh = true, quiet = true)
                    return@launch
                }
            }
            loadHomeScreenData(forceRefresh = true, quiet = false)
        }
    }

    fun loadHomeScreenData(forceRefresh: Boolean = false, quiet: Boolean = false) {
        val currentTime = System.currentTimeMillis()
        val hasExistingContent = _uiState.value.hasContent()
        if (!forceRefresh && hasExistingContent && (currentTime - lastFetchTime < CACHE_DURATION_MS)) {
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = !hasExistingContent && !quiet,
                isRefreshing = hasExistingContent && !quiet,
                error = null,
            )

            try {
                val region = Locale.getDefault().country.takeIf { it.isNotBlank() } ?: "US"
                val hiddenArtists = repository.getHiddenArtists()
                val favorites = repository.getFavoritesSnapshot()
                val recent = repository.getRecentlyPlayedSnapshot(40)
                val mostPlayed = repository.getMostPlayedSongs(40)
                val forgotten = repository.getForgottenFavorites(
                    cutoff = currentTime - FORGOTTEN_CUTOFF_MS,
                    limit = 20,
                )

                val catalog = repository.fetchExploreAndCharts(region)

                // Fast supplemental regional discovery ONLY when explore returns sparse tracks
                val fallbackTrending = if (catalog.trendingSongs.size < 10) {
                    repository.getCategorySongs("trending songs 2026")
                } else {
                    emptyList()
                }
                val trendingPool = (catalog.trendingSongs + fallbackTrending)
                    .distinctBy { it.videoId }
                    .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                val newReleasePool = catalog.newReleaseSongs
                    .distinctBy { it.videoId }
                    .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                val appleCharts = catalog.appleChartSongs
                    .distinctBy { it.videoId }
                    .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }

                // Choose up to 3 high-affinity user seeds, preferring distinct primary artists
                // so Daily Mix 1 & Daily Mix 2 don't share the same lead cover artist.
                val rankedPersonal = (mostPlayed + favorites + recent)
                    .filter { !it.videoId.startsWith("am:") && !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                    .distinctBy { it.videoId }
                    .sortedByDescending { RecommendationEngine.scoreTrackAffinity(it, currentTime) }
                val distinctArtistSeeds = rankedPersonal
                    .distinctBy { RecommendationEngine.normalizeArtist(it.artist) }
                    .take(3)
                val personalSeeds = if (distinctArtistSeeds.size >= 3) {
                    distinctArtistSeeds
                } else {
                    val chosenIds = distinctArtistSeeds.map { it.videoId }.toSet()
                    distinctArtistSeeds + rankedPersonal.filter { it.videoId !in chosenIds }.take(3 - distinctArtistSeeds.size)
                }

                val radioSeeds = if (personalSeeds.isNotEmpty()) {
                    personalSeeds
                } else {
                    trendingPool.filter { !it.videoId.startsWith("am:") }.take(2)
                }

                // Fetch RDAMVM Automix radio for seeds in parallel (~200ms each)
                val radioPairs = coroutineScope {
                    radioSeeds.map { seed ->
                        async(Dispatchers.IO) {
                            val tracks = repository.getRelatedSongs(seed.videoId)
                                .getOrDefault(emptyList())
                                .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                            seed to tracks
                        }
                    }.awaitAll()
                }
                val radioBySeed = linkedMapOf<SongItem, List<SongItem>>()
                radioPairs.forEach { (seed, tracks) ->
                    if (tracks.isNotEmpty()) radioBySeed[seed] = tracks
                }
                val allRadioDiscoveries = radioBySeed.values.flatten().distinctBy { it.videoId }

                val hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val jumpBackIn = RecommendationEngine.buildJumpBackIn(
                    recent = recent,
                    mostPlayed = mostPlayed,
                    favorites = favorites,
                    fallbackTrending = trendingPool + appleCharts,
                    hiddenArtists = hiddenArtists,
                )
                val editorialPicks = RecommendationEngine.buildEditorialPicks(
                    favorites = favorites,
                    mostPlayed = mostPlayed,
                    radioDiscoveries = allRadioDiscoveries,
                    appleCharts = appleCharts,
                    trending = trendingPool,
                    hiddenArtists = hiddenArtists,
                )
                val quickPicks = RecommendationEngine.buildQuickPicksGrid(
                    radioBySeed = radioBySeed.values.toList(),
                    favorites = favorites,
                    recent = recent,
                    trending = trendingPool + newReleasePool,
                    hiddenArtists = hiddenArtists,
                    limit = 21,
                )
                val curatedMixes = RecommendationEngine.buildCuratedMixes(
                    mostPlayed = mostPlayed,
                    favorites = favorites,
                    radioBySeed = radioBySeed,
                    explorePool = trendingPool + newReleasePool,
                    appleCharts = appleCharts,
                    hourOfDay = hourOfDay,
                    hiddenArtists = hiddenArtists,
                )
                val similarRows = if (personalSeeds.isNotEmpty()) {
                    radioBySeed.entries.mapNotNull { (seed, tracks) ->
                        if (tracks.isEmpty()) null
                        else SimilarRecommendation(seed = seed, items = tracks.take(15))
                    }
                } else {
                    emptyList()
                }
                val topTasteArtists = RecommendationEngine.rankTopArtists(
                    history = mostPlayed + recent,
                    favorites = favorites,
                    hiddenArtists = hiddenArtists,
                )

                val categories = buildList {
                    if (trendingPool.isNotEmpty()) add(HomeCategory("Trending Now", trendingPool.take(20)))
                    if (newReleasePool.isNotEmpty()) add(HomeCategory("New Releases", newReleasePool.take(20)))
                    if (appleCharts.isNotEmpty()) add(HomeCategory("Top Charts", appleCharts.take(20)))
                }

                // If charts didn't yield enough artists, fallback to top taste/artist query
                val resolvedArtists = if (catalog.topArtists.isNotEmpty()) {
                    catalog.topArtists.filter { !RecommendationEngine.isArtistHidden(it.name, hiddenArtists) }
                } else {
                    val artistQuery = topTasteArtists.firstOrNull() ?: "top music artists"
                    repository.searchOnline(artistQuery, OnlineSearchFilter.ARTISTS)
                        .getOrNull()?.artists.orEmpty()
                        .filter { !RecommendationEngine.isArtistHidden(it.name, hiddenArtists) }
                }

                val newState = _uiState.value.copy(
                    categories = categories,
                    favorites = favorites,
                    jumpBackIn = jumpBackIn,
                    editorialPicks = editorialPicks,
                    quickPicks = quickPicks,
                    curatedMixes = curatedMixes,
                    dailyDiscover = allRadioDiscoveries.take(12),
                    keepListening = mostPlayed
                        .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                        .take(15),
                    forgottenFavorites = forgotten
                        .filter { !RecommendationEngine.isArtistHidden(it.artist, hiddenArtists) }
                        .take(12),
                    similarRecommendations = similarRows,
                    chartPlaylists = catalog.chartPlaylists,
                    appleChartSongs = appleCharts,
                    trendingSongs = trendingPool,
                    newReleaseSongs = newReleasePool,
                    artists = resolvedArtists.take(16),
                    hiddenArtists = hiddenArtists,
                    topTasteArtists = topTasteArtists,
                    isLoading = false,
                    isRefreshing = false,
                    error = if (trendingPool.isEmpty() && appleCharts.isEmpty() && quickPicks.isEmpty()) {
                        "Unable to load music suggestions"
                    } else {
                        null
                    },
                )

                lastFetchTime = currentTime
                _uiState.value = newState
                if (newState.hasContent()) {
                    runCatching { serializeSnapshot(newState) }
                        .getOrNull()
                        ?.let { repository.saveHomeSnapshotJson(it) }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = if (_uiState.value.hasContent()) null else (e.localizedMessage ?: "Failed to load music suggestions"),
                )
            }
        }
    }

    fun fetchArtistSongs(channelId: String, onSongs: (List<SongItem>) -> Unit) {
        viewModelScope.launch {
            repository.getArtistSongs(channelId)
                .onSuccess { onSongs(it) }
                .onFailure { onSongs(emptyList()) }
        }
    }

    fun fetchPlaylist(query: String, onSongs: (List<SongItem>) -> Unit) {
        viewModelScope.launch {
            onSongs(repository.getCategorySongs(query))
        }
    }

    /**
     * Loads a collection from immediate local mix seeds, a YouTube Music `VL...` browse ID,
     * or a search query.
     */
    fun fetchCollectionSongs(
        browseId: String?,
        query: String?,
        seedSongs: List<SongItem> = emptyList(),
        onSongs: (List<SongItem>) -> Unit,
    ) {
        if (seedSongs.isNotEmpty()) {
            onSongs(seedSongs)
            return
        }
        viewModelScope.launch {
            val loaded = when {
                !browseId.isNullOrBlank() -> repository.fetchBrowseTracks(browseId).getOrDefault(emptyList())
                else -> emptyList()
            }
            if (loaded.isNotEmpty()) {
                onSongs(loaded)
                return@launch
            }
            if (!query.isNullOrBlank()) {
                val searched = repository.searchOnline(query, OnlineSearchFilter.SONGS)
                    .getOrNull()
                    ?.let { if (it.songs.isNotEmpty()) it.songs else it.videos }
                    .orEmpty()
                onSongs(searched)
            } else {
                onSongs(emptyList())
            }
        }
    }

    fun toggleSongFavorite(song: SongItem, onResult: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val nowFav = repository.toggleFavoriteForSong(song)
            onResult?.invoke(nowFav)
        }
    }

    fun hideArtist(artist: String) {
        repository.hideArtist(artist)
        val hidden = repository.getHiddenArtists()
        applyHiddenFilter(hidden)
    }

    fun unhideArtist(artist: String) {
        repository.unhideArtist(artist)
        val hidden = repository.getHiddenArtists()
        _uiState.value = _uiState.value.copy(hiddenArtists = hidden)
        loadHomeScreenData(forceRefresh = true, quiet = true)
    }

    fun clearListeningHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _uiState.value = _uiState.value.copy(
                recentlyPlayed = emptyList(),
                favorites = emptyList(),
                keepListening = emptyList(),
                forgottenFavorites = emptyList(),
                similarRecommendations = emptyList(),
                topTasteArtists = emptyList(),
            )
            loadHomeScreenData(forceRefresh = true, quiet = true)
        }
    }

    private fun applyHiddenFilter(hidden: Set<String>) {
        fun List<SongItem>.keepVisible() = filterNot { RecommendationEngine.isArtistHidden(it.artist, hidden) }
        val state = _uiState.value
        _uiState.value = state.copy(
            hiddenArtists = hidden,
            jumpBackIn = state.jumpBackIn.keepVisible(),
            editorialPicks = state.editorialPicks.filterNot { RecommendationEngine.isArtistHidden(it.song.artist, hidden) },
            quickPicks = state.quickPicks.keepVisible(),
            curatedMixes = state.curatedMixes.mapNotNull { mix ->
                val filtered = mix.songs.keepVisible()
                if (filtered.isEmpty()) null else mix.copy(songs = filtered)
            },
            dailyDiscover = state.dailyDiscover.keepVisible(),
            keepListening = state.keepListening.keepVisible(),
            forgottenFavorites = state.forgottenFavorites.keepVisible(),
            similarRecommendations = state.similarRecommendations.mapNotNull { sim ->
                if (RecommendationEngine.isArtistHidden(sim.seed.artist, hidden)) null
                else {
                    val items = sim.items.keepVisible()
                    if (items.isEmpty()) null else sim.copy(items = items)
                }
            },
            appleChartSongs = state.appleChartSongs.keepVisible(),
            trendingSongs = state.trendingSongs.keepVisible(),
            newReleaseSongs = state.newReleaseSongs.keepVisible(),
            artists = state.artists.filterNot { RecommendationEngine.isArtistHidden(it.name, hidden) },
        )
    }

    private fun observeHistory() {
        viewModelScope.launch {
            repository.getRecentlyPlayed().collectLatest { history ->
                val hidden = _uiState.value.hiddenArtists
                _uiState.value = _uiState.value.copy(
                    recentlyPlayed = history,
                    topTasteArtists = RecommendationEngine.rankTopArtists(
                        history = history,
                        favorites = _uiState.value.favorites,
                        hiddenArtists = hidden,
                    ),
                )
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            repository.getFavorites().collectLatest { favorites ->
                val hidden = _uiState.value.hiddenArtists
                _uiState.value = _uiState.value.copy(
                    favorites = favorites,
                    topTasteArtists = RecommendationEngine.rankTopArtists(
                        history = _uiState.value.recentlyPlayed,
                        favorites = favorites,
                        hiddenArtists = hidden,
                    ),
                )
            }
        }
    }

    private fun MusicHomeUiState.hasContent(): Boolean =
        quickPicks.isNotEmpty() || trendingSongs.isNotEmpty() || appleChartSongs.isNotEmpty() || editorialPicks.isNotEmpty()

    // -------------------------------------------------------------------------
    // Lightweight Snapshot Serialization (org.json)
    // -------------------------------------------------------------------------

    private fun serializeSnapshot(state: MusicHomeUiState): String {
        val root = JSONObject()
        root.put("jumpBackIn", songsToJson(state.jumpBackIn))
        root.put("quickPicks", songsToJson(state.quickPicks))
        root.put("dailyDiscover", songsToJson(state.dailyDiscover))
        root.put("appleChartSongs", songsToJson(state.appleChartSongs))
        root.put("trendingSongs", songsToJson(state.trendingSongs))
        root.put("newReleaseSongs", songsToJson(state.newReleaseSongs))

        val picksArr = JSONArray()
        state.editorialPicks.forEach { pick ->
            picksArr.put(
                JSONObject()
                    .put("eyebrow", pick.eyebrow)
                    .put("caption", pick.caption)
                    .put("accentSeed", pick.accentSeed)
                    .put("song", songToJson(pick.song))
            )
        }
        root.put("editorialPicks", picksArr)

        val mixesArr = JSONArray()
        state.curatedMixes.forEach { mix ->
            mixesArr.put(
                JSONObject()
                    .put("id", mix.id)
                    .put("badge", mix.badge)
                    .put("title", mix.title)
                    .put("artistsLine", mix.artistsLine)
                    .put("accentIndex", mix.accentIndex)
                    .put("songs", songsToJson(mix.songs))
            )
        }
        root.put("curatedMixes", mixesArr)

        val playlistsArr = JSONArray()
        state.chartPlaylists.forEach { pl ->
            playlistsArr.put(
                JSONObject()
                    .put("id", pl.id)
                    .put("title", pl.title)
                    .put("subtitle", pl.subtitle)
                    .put("thumbnailUrl", pl.thumbnailUrl)
                    .put("browseId", pl.browseId ?: "")
                    .put("query", pl.query ?: "")
                    .put("badge", pl.badge ?: "")
            )
        }
        root.put("chartPlaylists", playlistsArr)

        val artistsArr = JSONArray()
        state.artists.forEach { ar ->
            artistsArr.put(
                JSONObject()
                    .put("channelId", ar.channelId)
                    .put("name", ar.name)
                    .put("avatarUrl", ar.avatarUrl)
                    .put("subscriberCount", ar.subscriberCount)
            )
        }
        root.put("artists", artistsArr)
        return root.toString()
    }

    private fun deserializeSnapshot(raw: String): MusicHomeUiState {
        val root = JSONObject(raw)
        val picks = buildList {
            val arr = root.optJSONArray("editorialPicks") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val songObj = obj.optJSONObject("song") ?: continue
                val song = jsonToSong(songObj) ?: continue
                add(
                    EditorialPick(
                        eyebrow = obj.optString("eyebrow"),
                        song = song,
                        caption = obj.optString("caption"),
                        accentSeed = obj.optInt("accentSeed", song.videoId.hashCode()),
                    )
                )
            }
        }
        val mixes = buildList {
            val arr = root.optJSONArray("curatedMixes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    CuratedMix(
                        id = obj.optString("id"),
                        badge = obj.optString("badge"),
                        title = obj.optString("title"),
                        artistsLine = obj.optString("artistsLine"),
                        songs = jsonToSongs(obj.optJSONArray("songs")),
                        accentIndex = obj.optInt("accentIndex", i),
                    )
                )
            }
        }
        val playlists = buildList {
            val arr = root.optJSONArray("chartPlaylists") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    RemotePlaylistCard(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        subtitle = obj.optString("subtitle"),
                        thumbnailUrl = obj.optString("thumbnailUrl"),
                        browseId = obj.optString("browseId").takeIf { it.isNotBlank() },
                        query = obj.optString("query").takeIf { it.isNotBlank() },
                        badge = obj.optString("badge").takeIf { it.isNotBlank() },
                    )
                )
            }
        }
        val artists = buildList {
            val arr = root.optJSONArray("artists") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("channelId")
                val name = obj.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    add(
                        ArtistItem(
                            channelId = id,
                            name = name,
                            avatarUrl = obj.optString("avatarUrl"),
                            subscriberCount = obj.optLong("subscriberCount", -1L),
                        )
                    )
                }
            }
        }
        val trending = jsonToSongs(root.optJSONArray("trendingSongs"))
        val newReleases = jsonToSongs(root.optJSONArray("newReleaseSongs"))
        val appleCharts = jsonToSongs(root.optJSONArray("appleChartSongs"))

        return MusicHomeUiState(
            jumpBackIn = jsonToSongs(root.optJSONArray("jumpBackIn")),
            editorialPicks = picks,
            quickPicks = jsonToSongs(root.optJSONArray("quickPicks")),
            curatedMixes = mixes,
            dailyDiscover = jsonToSongs(root.optJSONArray("dailyDiscover")),
            chartPlaylists = playlists,
            appleChartSongs = appleCharts,
            trendingSongs = trending,
            newReleaseSongs = newReleases,
            artists = artists,
            categories = buildList {
                if (trending.isNotEmpty()) add(HomeCategory("Trending Now", trending.take(20)))
                if (newReleases.isNotEmpty()) add(HomeCategory("New Releases", newReleases.take(20)))
                if (appleCharts.isNotEmpty()) add(HomeCategory("Top Charts", appleCharts.take(20)))
            },
        )
    }

    private fun songToJson(song: SongItem): JSONObject = JSONObject()
        .put("videoId", song.videoId)
        .put("title", song.title)
        .put("artist", song.artist)
        .put("thumbnailUrl", song.thumbnailUrl)
        .put("duration", song.duration)

    private fun songsToJson(songs: List<SongItem>): JSONArray {
        val arr = JSONArray()
        songs.forEach { arr.put(songToJson(it)) }
        return arr
    }

    private fun jsonToSong(obj: JSONObject): SongItem? {
        val vid = obj.optString("videoId")
        val title = obj.optString("title")
        if (vid.isBlank() || title.isBlank()) return null
        return SongItem(
            videoId = vid,
            title = title,
            artist = obj.optString("artist", "Unknown Artist"),
            thumbnailUrl = obj.optString("thumbnailUrl"),
            duration = obj.optLong("duration", 0L),
        )
    }

    private fun jsonToSongs(arr: JSONArray?): List<SongItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                jsonToSong(obj)?.let { add(it) }
            }
        }
    }

    companion object {
        private const val CACHE_DURATION_MS = 2L * 60L * 60L * 1000L // 2 hours
        private const val FORGOTTEN_CUTOFF_MS = 30L * 24L * 60L * 60L * 1000L // 30 days
    }
}
