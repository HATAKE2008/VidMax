package com.vidmax.player.data.repository

import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.ExploreCatalogSnapshot
import com.vidmax.player.data.model.OnlineSearchBundle
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.RemotePlaylistCard
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.upgradeMusicArtworkUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight, 100% original client for YouTube Music public WEB_REMIX endpoints
 * and Apple Music RSS public charts. Zero login, zero third-party JSON dependencies.
 */
@Singleton
class YtMusicClient @Inject constructor() {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedClientVersion: String? = null

    @Volatile
    private var cachedClientVersionAt: Long = 0L

    private suspend fun getClientVersion(): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedClientVersion
        if (cached != null && now - cachedClientVersionAt < CLIENT_VERSION_TTL_MS) {
            return@withContext cached
        }
        val fetched = runCatching {
            val req = Request.Builder()
                .url("https://music.youtube.com/sw.js")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                CLIENT_VERSION_REGEX.find(body)?.value
            }
        }.getOrNull()

        val resolved = fetched ?: FALLBACK_CLIENT_VERSION
        cachedClientVersion = resolved
        cachedClientVersionAt = now
        resolved
    }

    private suspend fun postMusicApi(
        endpoint: String,
        bodyExtras: JSONObject,
        regionCode: String? = null,
    ): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val version = getClientVersion()
            val lang = Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "en"
            val clientObj = JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", version)
                .put("hl", lang)
            if (!regionCode.isNullOrBlank()) {
                clientObj.put("gl", regionCode.uppercase(Locale.US))
            }

            val payload = JSONObject().put("context", JSONObject().put("client", clientObj))
            val keys = bodyExtras.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                payload.put(key, bodyExtras.get(key))
            }

            val req = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
                .header("User-Agent", USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", "67")
                .header("X-YouTube-Client-Version", version)
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val text = resp.body?.string() ?: return@use null
                JSONObject(text)
            }
        }.getOrNull()
    }

    /**
     * Fetches YouTube Music's Automix radio continuation (`RDAMVM<videoId>`) in one
     * fast call, returning pure music tracks with duration and upgraded artwork.
     */
    suspend fun fetchAutomixRadio(videoId: String, limit: Int = 40): List<SongItem> =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank() || videoId.startsWith("am:")) return@withContext emptyList()
            val payload = JSONObject()
                .put("videoId", videoId)
                .put("playlistId", "RDAMVM$videoId")
                .put("isAudioOnly", true)
            val root = postMusicApi("next", payload) ?: return@withContext emptyList()

            val panelContents = root.optJSONObject("contents")
                ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
                ?.optJSONObject("tabbedRenderer")
                ?.optJSONObject("watchNextTabbedResultsRenderer")
                ?.optJSONArray("tabs")
                ?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicQueueRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("playlistPanelRenderer")
                ?.optJSONArray("contents")
                ?: return@withContext emptyList()

            val results = mutableListOf<SongItem>()
            for (i in 0 until panelContents.length()) {
                val renderer = panelContents.optJSONObject(i)
                    ?.optJSONObject("playlistPanelVideoRenderer") ?: continue
                val vid = renderer.optString("videoId")
                if (vid.isBlank() || vid == videoId) continue

                val rawTitle = joinRuns(renderer.optJSONObject("title"))
                if (rawTitle.isBlank()) continue
                val bylineObj = renderer.optJSONObject("longBylineText")
                    ?: renderer.optJSONObject("shortBylineText")
                val rawArtist = parseArtistFromRuns(bylineObj)
                val durationSec = parseDurationText(joinRuns(renderer.optJSONObject("lengthText")))
                val thumb = bestThumbnail(renderer.optJSONObject("thumbnail"))
                    ?: "https://i.ytimg.com/vi/$vid/hqdefault.jpg"

                results.add(
                    SongItem(
                        videoId = vid,
                        title = rawTitle,
                        artist = rawArtist.ifBlank { "Unknown Artist" },
                        thumbnailUrl = thumb,
                        duration = durationSec,
                    )
                )
                if (results.size >= limit) break
            }
            results.distinctBy { it.videoId }
        }

    /**
     * Fetches live query autocomplete suggestions plus any direct music hit cards.
     */
    suspend fun fetchSearchSuggestions(input: String): Pair<List<String>, List<SongItem>> =
        withContext(Dispatchers.IO) {
            val trimmed = input.trim()
            if (trimmed.isBlank()) return@withContext emptyList<String>() to emptyList()
            val root = postMusicApi("music/get_search_suggestions", JSONObject().put("input", trimmed))
                ?: return@withContext emptyList<String>() to emptyList()

            val queries = mutableListOf<String>()
            val directHits = mutableListOf<SongItem>()
            val sections = root.optJSONArray("contents") ?: JSONArray()

            for (i in 0 until sections.length()) {
                val items = sections.optJSONObject(i)
                    ?.optJSONObject("searchSuggestionsSectionRenderer")
                    ?.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val entry = items.optJSONObject(j) ?: continue
                    val sugRenderer = entry.optJSONObject("searchSuggestionRenderer")
                    if (sugRenderer != null) {
                        val query = sugRenderer.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("searchEndpoint")
                            ?.optString("query")
                            ?.takeIf { it.isNotBlank() }
                            ?: joinRuns(sugRenderer.optJSONObject("suggestion"))
                        if (query.isNotBlank()) queries.add(query)
                    } else {
                        val listItem = entry.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        parseResponsiveItem(listItem)?.song?.let { directHits.add(it) }
                    }
                }
            }
            queries.distinct().take(8) to directHits.distinctBy { it.videoId }.take(4)
        }

    /**
     * Searches YouTube Music with optional category filter, parsing all three
     * WEB_REMIX result wrappers (musicCardShelfRenderer, musicShelfRenderer, itemSectionRenderer).
     */
    suspend fun search(query: String, filter: OnlineSearchFilter): OnlineSearchBundle =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext OnlineSearchBundle()

            val body = JSONObject().put("query", trimmed)
            val param = when (filter) {
                OnlineSearchFilter.ALL -> null
                OnlineSearchFilter.SONGS -> "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
                OnlineSearchFilter.VIDEOS -> "EgWKAQIQAWoKEAkQChAFEAMQBA=="
                OnlineSearchFilter.ARTISTS -> "EgWKAQIgAWoKEAkQChAFEAMQBA=="
                OnlineSearchFilter.PLAYLISTS -> "EgeKAQQoAEABagoQAxAEEAkQChAF"
            }
            if (param != null) body.put("params", param)

            val root = postMusicApi("search", body, regionCode = null)
                ?: return@withContext OnlineSearchBundle()

            val shelves = root.optJSONObject("contents")
                ?.optJSONObject("tabbedSearchResultsRenderer")
                ?.optJSONArray("tabs")
                ?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
                ?: return@withContext OnlineSearchBundle()

            var topSong: SongItem? = null
            var topArtist: ArtistItem? = null
            val songs = mutableListOf<SongItem>()
            val videos = mutableListOf<SongItem>()
            val artists = mutableListOf<ArtistItem>()
            val playlists = mutableListOf<RemotePlaylistCard>()

            for (i in 0 until shelves.length()) {
                val shelf = shelves.optJSONObject(i) ?: continue

                val card = shelf.optJSONObject("musicCardShelfRenderer")
                if (card != null) {
                    val parsedCard = parseCardShelfTopResult(card)
                    if (parsedCard.song != null && topSong == null) {
                        topSong = parsedCard.song
                        if (filter == OnlineSearchFilter.VIDEOS) videos.add(parsedCard.song)
                        else songs.add(parsedCard.song)
                    }
                    if (parsedCard.artist != null && topArtist == null) {
                        topArtist = parsedCard.artist
                        artists.add(parsedCard.artist)
                    }
                    if (parsedCard.playlist != null) {
                        playlists.add(parsedCard.playlist)
                    }
                    // Optional nested songs inside Top Result card
                    val nested = card.optJSONArray("contents") ?: JSONArray()
                    for (k in 0 until nested.length()) {
                        val listItem = nested.optJSONObject(k)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        val parsed = parseResponsiveItem(listItem)
                        parsed?.song?.let { songs.add(it) }
                        parsed?.artist?.let { artists.add(it) }
                        parsed?.playlist?.let { playlists.add(it) }
                    }
                    continue
                }

                val musicShelf = shelf.optJSONObject("musicShelfRenderer")
                if (musicShelf != null) {
                    val shelfTitle = joinRuns(musicShelf.optJSONObject("title")).lowercase(Locale.US)
                    val items = musicShelf.optJSONArray("contents") ?: JSONArray()
                    for (j in 0 until items.length()) {
                        val listItem = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        val parsed = parseResponsiveItem(listItem) ?: continue
                        parsed.song?.let {
                            if (filter == OnlineSearchFilter.VIDEOS || shelfTitle.contains("video")) {
                                videos.add(it)
                            } else {
                                songs.add(it)
                            }
                        }
                        parsed.artist?.let { artists.add(it) }
                        parsed.playlist?.let { playlists.add(it) }
                    }
                    continue
                }

                val itemSection = shelf.optJSONObject("itemSectionRenderer")
                if (itemSection != null) {
                    val items = itemSection.optJSONArray("contents") ?: JSONArray()
                    for (j in 0 until items.length()) {
                        val listItem = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        val parsed = parseResponsiveItem(listItem) ?: continue
                        parsed.song?.let {
                            if (filter == OnlineSearchFilter.VIDEOS) videos.add(it)
                            else songs.add(it)
                        }
                        parsed.artist?.let { artists.add(it) }
                        parsed.playlist?.let { playlists.add(it) }
                    }
                }
            }

            OnlineSearchBundle(
                topSong = topSong ?: songs.firstOrNull(),
                topArtist = topArtist,
                songs = songs.distinctBy { it.videoId },
                videos = videos.distinctBy { it.videoId },
                artists = artists.distinctBy { it.channelId },
                playlists = playlists.distinctBy { it.id },
            )
        }

    /**
     * Fetches trending songs, new releases, chart/genre playlists, top artists,
     * and Apple Music RSS Top 25 charts concurrently without login.
     */
    suspend fun fetchExploreAndCharts(countryCode: String): ExploreCatalogSnapshot = coroutineScope {
        val region = countryCode.uppercase(Locale.US).ifBlank { "US" }
        val exploreDeferred = async {
            postMusicApi("browse", JSONObject().put("browseId", "FEmusic_explore"), regionCode = region)
        }
        val chartsDeferred = async {
            postMusicApi(
                "browse",
                JSONObject()
                    .put("browseId", "FEmusic_charts")
                    .put("params", "sgYPRkVtdXNpY19leHBsb3Jl"),
                regionCode = region,
            )
        }
        val newReleasesDeferred = async {
            postMusicApi("browse", JSONObject().put("browseId", "FEmusic_new_releases"), regionCode = region)
        }
        val appleDeferred = async {
            fetchAppleMusicTopSongs(region)
        }

        val trendingSongs = mutableListOf<SongItem>()
        val newReleaseSongs = mutableListOf<SongItem>()
        val chartPlaylists = mutableListOf<RemotePlaylistCard>()
        val topArtists = mutableListOf<ArtistItem>()

        exploreDeferred.await()?.let { explore ->
            parseExploreShelves(explore, trendingSongs, newReleaseSongs, chartPlaylists)
        }

        newReleasesDeferred.await()?.let { nr ->
            val extraPlaylists = mutableListOf<RemotePlaylistCard>()
            parseExploreShelves(nr, newReleaseSongs, newReleaseSongs, extraPlaylists)
            chartPlaylists.addAll(extraPlaylists.take(6))
        }

        chartsDeferred.await()?.let { charts ->
            val shelves = charts.optJSONObject("contents")
                ?.optJSONObject("singleColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")
                ?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
                ?: JSONArray()
            for (i in 0 until shelves.length()) {
                val carousel = shelves.optJSONObject(i)
                    ?.optJSONObject("musicCarouselShelfRenderer") ?: continue
                val shelfTitle = joinRuns(
                    carousel.optJSONObject("header")
                        ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                        ?.optJSONObject("title")
                ).lowercase(Locale.US)
                if (shelfTitle.contains("podcast")) continue

                val items = carousel.optJSONArray("contents") ?: JSONArray()
                for (j in 0 until items.length()) {
                    val entry = items.optJSONObject(j) ?: continue
                    val twoRow = entry.optJSONObject("musicTwoRowItemRenderer")
                    if (twoRow != null) {
                        val parsed = parseTwoRowItem(twoRow, shelfTitle)
                        parsed.song?.let { trendingSongs.add(it) }
                        parsed.playlist?.let { chartPlaylists.add(it) }
                        continue
                    }
                    val listItem = entry.optJSONObject("musicResponsiveListItemRenderer")
                    if (listItem != null) {
                        val parsed = parseResponsiveItem(listItem) ?: continue
                        parsed.song?.let { trendingSongs.add(it) }
                        parsed.artist?.let { topArtists.add(it) }
                        parsed.playlist?.let { chartPlaylists.add(it) }
                    }
                }
            }
        }

        val appleCharts = appleDeferred.await()

        ExploreCatalogSnapshot(
            trendingSongs = trendingSongs.distinctBy { it.videoId }.take(40),
            newReleaseSongs = newReleaseSongs.distinctBy { it.videoId }.take(30),
            appleChartSongs = appleCharts.distinctBy { it.videoId }.take(25),
            chartPlaylists = chartPlaylists.distinctBy { it.browseId ?: it.id }.take(18),
            topArtists = topArtists.distinctBy { it.channelId }.take(20),
        )
    }

    /**
     * Fetches tracks inside a YouTube Music playlist (`VL...` / `PL...`),
     * album (`MPRE...`), or artist (`UC...`) browse page.
     */
    suspend fun fetchBrowseTracks(browseId: String): List<SongItem> = withContext(Dispatchers.IO) {
        if (browseId.isBlank()) return@withContext emptyList()
        val normalizedId = if (browseId.startsWith("PL")) "VL$browseId" else browseId
        val root = postMusicApi("browse", JSONObject().put("browseId", normalizedId))
            ?: return@withContext emptyList()

        val tracks = mutableListOf<SongItem>()
        val contents = root.optJSONObject("contents") ?: return@withContext emptyList()

        // Two-column playlist layout
        contents.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { sections ->
                extractTracksFromSections(sections, tracks)
            }

        // Single-column playlist/artist/album layout
        contents.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { sections ->
                extractTracksFromSections(sections, tracks)
            }

        tracks.distinctBy { it.videoId }.take(60)
    }

    private fun extractTracksFromSections(sections: JSONArray, out: MutableList<SongItem>) {
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            val listItems = section.optJSONObject("musicPlaylistShelfRenderer")?.optJSONArray("contents")
                ?: section.optJSONObject("musicShelfRenderer")?.optJSONArray("contents")
            if (listItems != null) {
                for (j in 0 until listItems.length()) {
                    val item = listItems.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveItem(item)?.song?.let { out.add(it) }
                }
            }
            val carouselItems = section.optJSONObject("musicCarouselShelfRenderer")?.optJSONArray("contents")
            if (carouselItems != null) {
                for (j in 0 until carouselItems.length()) {
                    val twoRow = carouselItems.optJSONObject(j)
                        ?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                    parseTwoRowItem(twoRow, "").song?.let { out.add(it) }
                }
            }
        }
    }

    private fun parseExploreShelves(
        root: JSONObject,
        trendingOut: MutableList<SongItem>,
        newReleaseOut: MutableList<SongItem>,
        playlistsOut: MutableList<RemotePlaylistCard>,
    ) {
        val shelves = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?: return

        for (i in 0 until shelves.length()) {
            val carousel = shelves.optJSONObject(i)
                ?.optJSONObject("musicCarouselShelfRenderer") ?: continue
            val shelfTitle = joinRuns(
                carousel.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")
            ).lowercase(Locale.US)
            if (shelfTitle.contains("podcast")) continue

            val isNewShelf = shelfTitle.contains("new") || shelfTitle.contains("release")
            val items = carousel.optJSONArray("contents") ?: JSONArray()
            for (j in 0 until items.length()) {
                val entry = items.optJSONObject(j) ?: continue
                val twoRow = entry.optJSONObject("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    val parsed = parseTwoRowItem(twoRow, shelfTitle)
                    parsed.song?.let {
                        if (isNewShelf) newReleaseOut.add(it) else trendingOut.add(it)
                    }
                    parsed.playlist?.let { playlistsOut.add(it) }
                    continue
                }
                val listItem = entry.optJSONObject("musicResponsiveListItemRenderer")
                if (listItem != null) {
                    val parsed = parseResponsiveItem(listItem) ?: continue
                    parsed.song?.let {
                        if (isNewShelf) newReleaseOut.add(it) else trendingOut.add(it)
                    }
                    parsed.playlist?.let { playlistsOut.add(it) }
                }
            }
        }
    }

    private suspend fun fetchAppleMusicTopSongs(regionCode: String): List<SongItem> =
        withContext(Dispatchers.IO) {
            val lower = regionCode.lowercase(Locale.US)
            val candidates = buildList {
                if (lower in SUPPORTED_APPLE_REGIONS) add(lower)
                if (lower == "bd" && "in" !in this) add("in")
                if ("us" !in this) add("us")
            }
            for (country in candidates) {
                val songs = runCatching {
                    val url = "https://rss.applemarketingtools.com/api/v2/$country/music/most-played/25/songs.json"
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val json = JSONObject(resp.body?.string() ?: return@use emptyList())
                        val results = json.optJSONObject("feed")?.optJSONArray("results") ?: JSONArray()
                        buildList {
                            for (i in 0 until results.length()) {
                                val obj = results.optJSONObject(i) ?: continue
                                val id = obj.optString("id")
                                val title = obj.optString("name")
                                val artist = obj.optString("artistName")
                                val art = obj.optString("artworkUrl100")
                                    .replace("100x100bb", "600x600bb")
                                if (id.isNotBlank() && title.isNotBlank()) {
                                    add(
                                        SongItem(
                                            videoId = "am:$id",
                                            title = title,
                                            artist = artist.ifBlank { "Unknown Artist" },
                                            thumbnailUrl = upgradeMusicArtworkUrl(art) ?: art,
                                            duration = 0L,
                                        )
                                    )
                                }
                            }
                        }
                    }
                }.getOrDefault(emptyList())
                if (songs.isNotEmpty()) return@withContext songs
            }
            emptyList()
        }

    private data class ParsedItem(
        val song: SongItem? = null,
        val artist: ArtistItem? = null,
        val playlist: RemotePlaylistCard? = null,
    )

    private fun parseCardShelfTopResult(card: JSONObject): ParsedItem {
        val titleObj = card.optJSONObject("title")
        val title = joinRuns(titleObj)
        val subtitle = joinRuns(card.optJSONObject("subtitle"))
        val thumb = bestThumbnail(
            card.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")
        ).orEmpty()
        val nav = titleObj?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
            ?: card.optJSONObject("onTap")
        val videoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()

        return when {
            videoId.isNotBlank() && title.isNotBlank() -> {
                val (artist, duration) = splitSubtitleMeta(subtitle)
                ParsedItem(
                    song = SongItem(
                        videoId = videoId,
                        title = title,
                        artist = artist.ifBlank { "Unknown Artist" },
                        thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                        duration = duration,
                    )
                )
            }
            browseId.startsWith("UC") && title.isNotBlank() -> {
                ParsedItem(
                    artist = ArtistItem(
                        channelId = browseId,
                        name = title,
                        avatarUrl = thumb,
                        subscriberCount = parseAudienceCount(subtitle),
                    )
                )
            }
            (browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("MPRE")) && title.isNotBlank() -> {
                ParsedItem(
                    playlist = RemotePlaylistCard(
                        id = browseId,
                        title = title,
                        subtitle = subtitle,
                        thumbnailUrl = thumb,
                        browseId = if (browseId.startsWith("PL")) "VL$browseId" else browseId,
                    )
                )
            }
            else -> ParsedItem()
        }
    }

    private fun parseResponsiveItem(item: JSONObject): ParsedItem? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        val col0 = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val col1 = flexColumns.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val title = joinRuns(col0)
        if (title.isBlank()) return null

        val subtitleRaw = joinRuns(col1)
        val thumb = bestThumbnail(
            item.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        ).orEmpty()

        val videoId = item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: item.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: col0?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }

        if (videoId != null) {
            val (artist, durationFromSub) = splitSubtitleMeta(subtitleRaw)
            val fixedDurationText = item.optJSONArray("fixedColumns")
                ?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.let { joinRuns(it) }
                .orEmpty()
            val duration = parseDurationText(fixedDurationText).takeIf { it > 0L } ?: durationFromSub
            return ParsedItem(
                song = SongItem(
                    videoId = videoId,
                    title = title,
                    artist = artist.ifBlank { "Unknown Artist" },
                    thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                    duration = duration,
                )
            )
        }

        val browseId = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() }
            ?: col0?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        return when {
            browseId.startsWith("UC") -> ParsedItem(
                artist = ArtistItem(
                    channelId = browseId,
                    name = title,
                    avatarUrl = thumb,
                    subscriberCount = parseAudienceCount(subtitleRaw),
                )
            )
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("MPRE") -> ParsedItem(
                playlist = RemotePlaylistCard(
                    id = browseId,
                    title = title,
                    subtitle = subtitleRaw,
                    thumbnailUrl = thumb,
                    browseId = if (browseId.startsWith("PL")) "VL$browseId" else browseId,
                )
            )
            else -> null
        }
    }

    private fun parseTwoRowItem(item: JSONObject, shelfTitleLower: String): ParsedItem {
        val title = joinRuns(item.optJSONObject("title"))
        if (title.isBlank()) return ParsedItem()
        val subtitle = joinRuns(item.optJSONObject("subtitle"))
        val thumb = bestThumbnail(
            item.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
        ).orEmpty()
        val nav = item.optJSONObject("navigationEndpoint")
        val videoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()

        return when {
            videoId.isNotBlank() -> {
                val (artist, duration) = splitSubtitleMeta(subtitle)
                ParsedItem(
                    song = SongItem(
                        videoId = videoId,
                        title = title,
                        artist = artist.ifBlank { "Unknown Artist" },
                        thumbnailUrl = thumb.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
                        duration = duration,
                    )
                )
            }
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("MPRE") -> {
                val badge = when {
                    shelfTitleLower.contains("chart") -> "CHART"
                    shelfTitleLower.contains("genre") -> "GENRE"
                    shelfTitleLower.contains("new") || shelfTitleLower.contains("release") -> "NEW"
                    else -> null
                }
                ParsedItem(
                    playlist = RemotePlaylistCard(
                        id = browseId,
                        title = title,
                        subtitle = subtitle,
                        thumbnailUrl = thumb,
                        browseId = if (browseId.startsWith("PL")) "VL$browseId" else browseId,
                        badge = badge,
                    )
                )
            }
            else -> ParsedItem()
        }
    }

    private fun joinRuns(textObj: JSONObject?): String {
        val runs = textObj?.optJSONArray("runs") ?: return textObj?.optString("simpleText").orEmpty()
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun parseArtistFromRuns(textObj: JSONObject?): String {
        val joined = joinRuns(textObj)
        return splitSubtitleMeta(joined).first
    }

    private fun splitSubtitleMeta(subtitle: String): Pair<String, Long> {
        if (subtitle.isBlank()) return "" to 0L
        val parts = subtitle.split("•").map { it.trim() }.filter { it.isNotBlank() }
        var duration = 0L
        var artistCandidate = ""
        for (part in parts) {
            val lower = part.lowercase(Locale.US)
            if (TYPE_TOKENS.contains(lower)) continue
            val parsedDur = parseDurationText(part)
            if (parsedDur > 0L) {
                duration = parsedDur
                continue
            }
            if (lower.contains("views") || lower.contains("plays") || lower.contains("subscribers") || lower.contains("monthly")) {
                continue
            }
            if (artistCandidate.isBlank()) {
                artistCandidate = part
            }
        }
        return artistCandidate to duration
    }

    private fun parseDurationText(raw: String): Long {
        val trimmed = raw.trim()
        if (!DURATION_REGEX.matches(trimmed)) return 0L
        val segments = trimmed.split(":").mapNotNull { it.toLongOrNull() }
        return when (segments.size) {
            2 -> segments[0] * 60 + segments[1]
            3 -> segments[0] * 3600 + segments[1] * 60 + segments[2]
            else -> 0L
        }
    }

    private fun parseAudienceCount(subtitle: String): Long {
        val match = AUDIENCE_REGEX.find(subtitle) ?: return -1L
        val value = match.groupValues[1].toDoubleOrNull() ?: return -1L
        return when (match.groupValues[2].uppercase(Locale.US)) {
            "B" -> (value * 1_000_000_000.0).toLong()
            "M" -> (value * 1_000_000.0).toLong()
            "K" -> (value * 1_000.0).toLong()
            else -> value.toLong()
        }
    }

    private fun bestThumbnail(thumbnailObj: JSONObject?): String? {
        val list = thumbnailObj?.optJSONArray("thumbnails") ?: return null
        var bestUrl: String? = null
        var bestArea = -1
        for (i in 0 until list.length()) {
            val t = list.optJSONObject(i) ?: continue
            val url = t.optString("url").takeIf { it.isNotBlank() } ?: continue
            val area = t.optInt("width", 0) * t.optInt("height", 0)
            if (area >= bestArea) {
                bestArea = area
                bestUrl = url
            }
        }
        val normalized = bestUrl?.let { if (it.startsWith("//")) "https:$it" else it }
        return upgradeMusicArtworkUrl(normalized)
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val FALLBACK_CLIENT_VERSION = "1.20261213.16.00"
        private const val CLIENT_VERSION_TTL_MS = 6L * 60L * 60L * 1000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val CLIENT_VERSION_REGEX = Regex("""1\.202\d{5}\.\d{2}\.\d{2}""")
        private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")
        private val AUDIENCE_REGEX = Regex("""(\d+(?:\.\d+)?)\s*([KMBkmb]?)\s+(?:subscribers|monthly)""")
        private val TYPE_TOKENS = setOf(
            "song", "video", "album", "single", "ep", "artist", "playlist", "chart", "youtube charts",
        )
        private val SUPPORTED_APPLE_REGIONS = setOf(
            "us", "in", "gb", "ca", "au", "pk", "ae", "sa", "de", "fr", "jp", "kr", "id", "my", "sg",
        )
    }
}
