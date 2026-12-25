package com.vidmax.player.data.repository

import android.content.Context
import com.vidmax.player.data.local.SongHistoryDao
import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.ExploreCatalogSnapshot
import com.vidmax.player.data.model.OnlineSearchBundle
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.upgradeMusicArtworkUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicRepository @Inject constructor(
    private val context: Context,
    private val historyDao: SongHistoryDao,
    private val ytMusicClient: YtMusicClient,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val cacheFile by lazy {
        File(context.filesDir, HOME_CACHE_FILE)
    }
    private val resolvedAmIds = ConcurrentHashMap<String, String>()

    // -------------------------------------------------------------------------
    // Hybrid Discovery, Search & Browse
    // -------------------------------------------------------------------------

    suspend fun fetchExploreAndCharts(countryCode: String): ExploreCatalogSnapshot {
        val raw = ytMusicClient.fetchExploreAndCharts(countryCode)
        return raw.copy(
            trendingSongs = raw.trendingSongs
                .map { cleanSong(it) }
                .filter { isPlayableMusicTrack(it.title, it.duration) }
                .distinctBy { it.videoId },
            newReleaseSongs = raw.newReleaseSongs
                .map { cleanSong(it) }
                .filter { isPlayableMusicTrack(it.title, it.duration) }
                .distinctBy { it.videoId },
            appleChartSongs = raw.appleChartSongs.distinctBy { it.videoId },
        )
    }

    suspend fun getSearchSuggestions(input: String): Pair<List<String>, List<SongItem>> {
        val (queries, hits) = ytMusicClient.fetchSearchSuggestions(input)
        val cleanedHits = hits
            .map { cleanSong(it) }
            .filter { isPlayableMusicTrack(it.title, it.duration) }
        return queries to cleanedHits
    }

    suspend fun searchOnline(
        query: String,
        filter: OnlineSearchFilter = OnlineSearchFilter.ALL,
    ): Result<OnlineSearchBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val ytBundle = ytMusicClient.search(query, filter)
            var songs = ytBundle.songs
                .map { cleanSong(it) }
                .filter { isPlayableMusicTrack(it.title, it.duration) }
                .distinctBy { it.videoId }
            val videos = ytBundle.videos
                .map { cleanSong(it) }
                .filter { isPlayableMusicTrack(it.title, it.duration) }
                .distinctBy { it.videoId }
            var artists = ytBundle.artists.distinctBy { it.channelId }
            val playlists = ytBundle.playlists.distinctBy { it.id }

            if ((filter == OnlineSearchFilter.ALL || filter == OnlineSearchFilter.SONGS) && songs.size < 6) {
                val npSongs = searchSongsNewPipe(query).getOrDefault(emptyList())
                songs = (songs + npSongs).distinctBy { it.videoId }
            }
            if (filter == OnlineSearchFilter.ARTISTS && artists.isEmpty()) {
                artists = searchChannels(query).getOrDefault(emptyList())
            }

            val topSong = ytBundle.topSong?.let { cleanSong(it) } ?: songs.firstOrNull()
            OnlineSearchBundle(
                topSong = topSong,
                topArtist = ytBundle.topArtist,
                songs = songs,
                videos = videos,
                artists = artists,
                playlists = playlists,
            )
        }
    }

    suspend fun searchSongs(query: String): Result<List<SongItem>> = withContext(Dispatchers.IO) {
        searchOnline(query, OnlineSearchFilter.SONGS).map { bundle ->
            if (bundle.songs.isNotEmpty()) bundle.songs else bundle.videos
        }
    }

    private suspend fun searchSongsNewPipe(query: String): Result<List<SongItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val musicExtractor = ServiceList.YouTube.getSearchExtractor(
                    query,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                    "",
                )
                musicExtractor.fetchPage()
                val primary = musicExtractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { toSongItem(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                    .distinctBy { it.videoId }

                if (primary.size >= 4) return@runCatching primary

                val videoExtractor = ServiceList.YouTube.getSearchExtractor(
                    query,
                    listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                    "",
                )
                videoExtractor.fetchPage()
                val fallback = videoExtractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { toSongItem(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }

                (primary + fallback).distinctBy { it.videoId }
            }
        }

    suspend fun searchChannels(query: String): Result<List<ArtistItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val extractor = ServiceList.YouTube.getSearchExtractor(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.CHANNELS),
                "",
            )
            extractor.fetchPage()
            extractor.initialPage.items
                .filterIsInstance<ChannelInfoItem>()
                .mapNotNull { toArtistItem(it) }
                .distinctBy { it.channelId }
        }
    }

    suspend fun fetchBrowseTracks(browseId: String): Result<List<SongItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                ytMusicClient.fetchBrowseTracks(browseId)
                    .map { cleanSong(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                    .distinctBy { it.videoId }
            }
        }

    suspend fun getArtistSongs(channelId: String): Result<List<SongItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val ytTracks = ytMusicClient.fetchBrowseTracks(channelId)
                    .map { cleanSong(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                    .distinctBy { it.videoId }
                if (ytTracks.size >= 5) return@runCatching ytTracks.take(40)

                val channelUrl = "https://www.youtube.com/channel/$channelId"
                val info = ChannelInfo.getInfo(ServiceList.YouTube, channelUrl)
                val videosTab = info.tabs
                    .filterIsInstance<ListLinkHandler>()
                    .firstOrNull { it.url.contains("/videos") }
                    ?: return@runCatching ytTracks

                val npTracks = ChannelTabInfo.getInfo(ServiceList.YouTube, videosTab).relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { toSongItem(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                (ytTracks + npTracks).distinctBy { it.videoId }.take(40)
            }
        }

    /**
     * Resolves lazy Apple Music chart entries (`am:<id>`) to playable YouTube video IDs
     * while preserving the crisp 600x600 square album artwork URL.
     */
    suspend fun ensurePlayableSong(song: SongItem): SongItem = withContext(Dispatchers.IO) {
        if (!song.videoId.startsWith("am:")) return@withContext song
        val cachedId = resolvedAmIds[song.videoId]
        if (!cachedId.isNullOrBlank()) {
            return@withContext song.copy(videoId = cachedId)
        }
        val query = "${song.title} ${song.artist}".trim()
        val match = searchSongs(query).getOrNull()?.firstOrNull()
        if (match != null) {
            resolvedAmIds[song.videoId] = match.videoId
            song.copy(
                videoId = match.videoId,
                duration = if (song.duration > 0L) song.duration else match.duration,
            )
        } else {
            song
        }
    }

    suspend fun getAudioStreamUrl(videoId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (videoId.startsWith("am:")) {
                throw IllegalStateException("Unresolved Apple Music track ID: $videoId")
            }
            val videoUrl = "https://www.youtube.com/watch?v=$videoId"
            val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
            info.audioStreams
                .maxByOrNull { it.bitrate }
                ?.content
                ?: throw Exception("No audio stream found for $videoId")
        }
    }

    suspend fun getCategorySongs(categoryQuery: String): List<SongItem> {
        return searchSongs(categoryQuery).getOrDefault(emptyList())
    }

    /**
     * Fast YouTube Music Automix radio lookup (`RDAMVM`) with NewPipe fallback.
     */
    suspend fun getRelatedSongs(videoId: String): Result<List<SongItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val realId = if (videoId.startsWith("am:")) {
                    resolvedAmIds[videoId] ?: return@runCatching emptyList()
                } else {
                    videoId
                }

                val automix = ytMusicClient.fetchAutomixRadio(realId, limit = 36)
                    .map { cleanSong(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                    .distinctBy { it.videoId }
                if (automix.size >= 5) return@runCatching automix

                val videoUrl = "https://www.youtube.com/watch?v=$realId"
                val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
                val fallback = info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .mapNotNull { toSongItem(it) }
                    .filter { isPlayableMusicTrack(it.title, it.duration) }
                (automix + fallback).distinctBy { it.videoId }.take(30)
            }
        }

    // -------------------------------------------------------------------------
    // Room History & Favorites
    // -------------------------------------------------------------------------

    suspend fun saveToHistory(song: SongItem) {
        val playable = if (song.videoId.startsWith("am:")) ensurePlayableSong(song) else song
        if (playable.videoId.startsWith("am:")) return
        val now = System.currentTimeMillis()
        val updated = playable.copy(playedAt = now)
        val inserted = historyDao.insertIfAbsent(updated)
        if (inserted == -1L) {
            historyDao.bumpSong(
                videoId = updated.videoId,
                title = updated.title,
                artist = updated.artist,
                thumbnailUrl = updated.thumbnailUrl,
                playedAt = now,
            )
        }
    }

    suspend fun toggleFavoriteForSong(song: SongItem): Boolean {
        val playable = if (song.videoId.startsWith("am:")) ensurePlayableSong(song) else song
        val currentlyFav = historyDao.isFavorite(playable.videoId) ?: false
        val newFav = !currentlyFav
        val existingCheck = historyDao.insertIfAbsent(
            playable.copy(isFavorite = newFav, playCount = 0, playedAt = System.currentTimeMillis())
        )
        if (existingCheck == -1L) {
            historyDao.setFavorite(playable.videoId, newFav)
        }
        return newFav
    }

    fun getRecentlyPlayed(): Flow<List<SongItem>> = historyDao.getRecentSongs(40)

    fun getFavorites(): Flow<List<SongItem>> = historyDao.getFavoriteSongs()

    suspend fun getRecentlyPlayedSnapshot(limit: Int = 40): List<SongItem> =
        historyDao.getRecentSongsSnapshot(limit)

    suspend fun getFavoritesSnapshot(): List<SongItem> =
        historyDao.getFavoriteSongsSnapshot()

    suspend fun getMostPlayedSongs(limit: Int = 40): List<SongItem> =
        historyDao.getMostPlayedSongsSnapshot(limit)

    suspend fun getForgottenFavorites(cutoff: Long, limit: Int = 20): List<SongItem> =
        historyDao.getForgottenFavoritesSnapshot(cutoff, limit)

    suspend fun getRadioQueue(
        seedVideoId: String,
        limit: Int = 35,
        excludeIds: Set<String> = emptySet(),
    ): Result<List<SongItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val related = getRelatedSongs(seedVideoId).getOrDefault(emptyList())
            val history = getMostPlayedSongs(35)
            val favorites = getFavoritesSnapshot()
            RecommendationEngine.buildRadioQueue(
                seedVideoId = seedVideoId,
                related = related,
                history = history,
                favorites = favorites,
                hiddenArtists = getHiddenArtists(),
                excludeIds = excludeIds,
                limit = limit,
            )
        }
    }

    suspend fun isFavorite(videoId: String): Boolean =
        historyDao.isFavorite(videoId) ?: false

    suspend fun setFavorite(videoId: String, isFavorite: Boolean) {
        historyDao.setFavorite(videoId, isFavorite)
    }

    suspend fun clearHistory() {
        historyDao.clearHistory()
    }

    // -------------------------------------------------------------------------
    // On-Device Taste Blocklist & Recent Searches
    // -------------------------------------------------------------------------

    fun getHiddenArtists(): Set<String> {
        return prefs.getStringSet(KEY_HIDDEN_ARTISTS, emptySet())
            ?.map { it.lowercase(Locale.US) }
            ?.toSet()
            ?: emptySet()
    }

    fun hideArtist(artist: String) {
        val key = RecommendationEngine.normalizeArtist(artist)
        if (key.isBlank()) return
        val updated = getHiddenArtists().toMutableSet().apply { add(key) }
        prefs.edit().putStringSet(KEY_HIDDEN_ARTISTS, updated).apply()
    }

    fun unhideArtist(artist: String) {
        val key = RecommendationEngine.normalizeArtist(artist)
        val raw = artist.trim().lowercase(Locale.US)
        val updated = getHiddenArtists().toMutableSet().apply {
            remove(key)
            remove(raw)
        }
        prefs.edit().putStringSet(KEY_HIDDEN_ARTISTS, updated).apply()
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val updated = buildList {
            add(trimmed)
            getRecentSearches()
                .filterNot { it.equals(trimmed, ignoreCase = true) }
                .take(11)
                .forEach { add(it) }
        }
        saveRecentSearches(updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = getRecentSearches().filterNot { it.equals(query.trim(), ignoreCase = true) }
        saveRecentSearches(updated)
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    private fun saveRecentSearches(items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, arr.toString()).apply()
    }

    // -------------------------------------------------------------------------
    // Instant Home Snapshot Disk Cache
    // -------------------------------------------------------------------------

    suspend fun saveHomeSnapshotJson(json: String) = withContext(Dispatchers.IO) {
        runCatching {
            cacheFile.writeText(json)
        }
    }

    suspend fun loadHomeSnapshotJson(): Pair<Long, String>? = withContext(Dispatchers.IO) {
        runCatching {
            if (!cacheFile.exists()) return@runCatching null
            val text = cacheFile.readText()
            if (text.isBlank()) return@runCatching null
            cacheFile.lastModified() to text
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // Normalization & Filtering
    // -------------------------------------------------------------------------

    private fun toSongItem(item: StreamInfoItem): SongItem? {
        val videoId = item.url
            .substringAfter("v=")
            .substringBefore("&")
        if (videoId.isBlank()) return null
        val thumb = item.thumbnails.maxByOrNull { it.width * it.height }?.url
            ?.let { upgradeMusicArtworkUrl(it) }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val (cleanTitle, cleanArtist) = cleanTrackTitle(
            item.name,
            item.uploaderName ?: "Unknown Artist",
        )
        return SongItem(
            videoId = videoId,
            title = cleanTitle,
            artist = cleanArtist,
            thumbnailUrl = thumb,
            duration = item.duration.coerceAtLeast(0L),
        )
    }

    private fun cleanSong(song: SongItem): SongItem {
        val (cleanTitle, cleanArtist) = cleanTrackTitle(song.title, song.artist)
        return song.copy(
            title = cleanTitle,
            artist = cleanArtist,
            thumbnailUrl = upgradeMusicArtworkUrl(song.thumbnailUrl) ?: song.thumbnailUrl,
        )
    }

    private fun cleanTrackTitle(rawTitle: String, rawArtist: String): Pair<String, String> {
        val trimmedArtist = rawArtist
            .replace(TOPIC_SUFFIX_REGEX, "")
            .trim()
            .ifBlank { "Unknown Artist" }

        var title = rawTitle.trim()
        if (title.contains("|")) {
            val left = title.substringBefore("|").trim()
            if (left.length >= 2) title = left
        }
        title = NOISE_TAG_REGEX.replace(title, "").trim()
        title = title.trimEnd('-', '•', '–', '—', ' ').trim()
        return title.ifBlank { rawTitle.trim() } to trimmedArtist
    }

    private fun toArtistItem(item: ChannelInfoItem): ArtistItem? {
        val channelId = item.url
            .substringAfter("/channel/")
            .substringBefore("/")
        if (channelId.isBlank()) return null
        val avatar = item.thumbnails.maxByOrNull { it.width * it.height }?.url
            ?.let { upgradeMusicArtworkUrl(it) }
            .orEmpty()
        return ArtistItem(
            channelId = channelId,
            name = item.name,
            avatarUrl = avatar,
            subscriberCount = item.subscriberCount,
        )
    }

    /**
     * Allows official movie songs, OSTs, and soundtracks while removing
     * full movies, dramas (natok), trailers, jukeboxes, shorts, and long compilations.
     */
    private fun isPlayableMusicTrack(title: String, durationSec: Long): Boolean {
        if (durationSec > 0L && durationSec !in 40L..960L) return false
        val normalized = title.lowercase(Locale.US)
        return NON_SONG_MARKERS.none { normalized.contains(it) }
    }

    companion object {
        private const val PREFS_NAME = "vidmax_online_taste"
        private const val KEY_HIDDEN_ARTISTS = "hidden_artists"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val HOME_CACHE_FILE = "online_home_cache_v2.json"

        private val TOPIC_SUFFIX_REGEX = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)
        private val NOISE_TAG_REGEX = Regex(
            """[\(\[](?:official\s*(?:music\s*)?(?:video|audio|lyric(?:al)?\s*video|visualizer)|full\s*(?:video|audio|song)|lyrical\s*video|lyrics?|4k(?:\s*video)?|hd(?:\s*video)?|hq)[\)\]]""",
            RegexOption.IGNORE_CASE,
        )

        private val NON_SONG_MARKERS = listOf(
            "full movie", "full natok", "natok", "নাটক", "telefilm", "টেলিফিল্ম",
            "drama serial", "full episode", "সিরিয়াল", "ধারাবাহিক", "ওয়েব সিরিজ",
            "ওয়েবসিরিজ", "অডিও নাটক", "trailer", "teaser", "jukebox", "জুকবক্স",
            "nonstop", "ননস্টপ", "megamix", "মেগামিক্স", "full album",
        )
    }
}
