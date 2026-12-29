package com.vidmax.player.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import com.vidmax.player.data.local.SongHistoryDao
import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.ExploreCatalogSnapshot
import com.vidmax.player.data.model.LyricLine
import com.vidmax.player.data.model.LyricsPayload
import com.vidmax.player.data.model.OnlineSearchBundle
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.resolveArtworkUrls
import com.vidmax.player.ui.components.upgradeMusicArtworkUrl
import com.vidmax.player.utils.OfflineArtworkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

data class AudioStreamCandidate(
    val url: String,
    val userAgent: String,
    val isWebClient: Boolean,
    val isManifest: Boolean = false,
    val isMp4: Boolean = false,
    val bitrate: Int = 0,
    val contentLength: Long = -1L,
    val expireEpochSec: Long = 0L,
) {
    fun isExpired(nowSec: Long = System.currentTimeMillis() / 1000L): Boolean =
        expireEpochSec > 0L && nowSec + 180L >= expireEpochSec
}

data class ResolvedSongStreams(
    val playableSong: SongItem,
    val streamVideoId: String,
    val candidates: List<AudioStreamCandidate>,
)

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
    private val lyricsCache = LruCache<String, LyricsPayload>(60)
    private val mediaHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
    private val probeHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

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

            if ((filter == OnlineSearchFilter.ALL || filter == OnlineSearchFilter.SONGS) && songs.isEmpty() && videos.isNotEmpty()) {
                songs = videos
            }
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
                videos = emptyList(),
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

    private fun extractCandidatesForVideoId(videoId: String): Pair<Long, List<AudioStreamCandidate>> {
        val videoUrl = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
        val durationSec = info.duration.coerceAtLeast(0L)

        val progressive = info.audioStreams
            .filter {
                it.isUrl &&
                    it.content.startsWith("http") &&
                    it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
            }
            .map { stream ->
                val url = stream.content
                val (ua, isWeb) = resolveClientInfo(url)
                val mime = stream.format?.mimeType.orEmpty()
                val isMp4 = mime.contains("mp4", ignoreCase = true) || mime.contains("m4a", ignoreCase = true)
                val isOriginal = stream.audioTrackType == null || stream.audioTrackType == AudioTrackType.ORIGINAL
                val clen = extractQueryParam(url, "clen")?.toLongOrNull()?.takeIf { it > 0L }
                    ?: stream.itagItem?.contentLength?.takeIf { it > 0L }
                    ?: -1L
                val expireSec = extractQueryParam(url, "expire")?.toLongOrNull() ?: 0L
                val cand = AudioStreamCandidate(
                    url = url,
                    userAgent = ua,
                    isWebClient = isWeb,
                    isManifest = false,
                    isMp4 = isMp4,
                    bitrate = stream.bitrate.coerceAtLeast(0),
                    contentLength = clen,
                    expireEpochSec = expireSec,
                )
                Triple(isOriginal, !isWeb && isMp4 && cand.bitrate >= 96_000, cand)
            }
            .sortedWith(
                compareByDescending<Triple<Boolean, Boolean, AudioStreamCandidate>> { it.first }
                    .thenByDescending { !it.third.isWebClient }
                    .thenByDescending { it.second }
                    .thenByDescending { it.third.isMp4 && it.third.bitrate >= 96_000 }
                    .thenByDescending { it.third.bitrate },
            )
            .map { it.third }
            .distinctBy { it.url }

        val manifests = buildList {
            info.hlsUrl?.takeIf { it.startsWith("http") }?.let { hls ->
                val (ua, isWeb) = resolveClientInfo(hls)
                add(
                    AudioStreamCandidate(
                        url = hls,
                        userAgent = ua,
                        isWebClient = isWeb,
                        isManifest = true,
                        expireEpochSec = extractQueryParam(hls, "expire")?.toLongOrNull() ?: 0L,
                    ),
                )
            }
            info.dashMpdUrl?.takeIf { it.startsWith("http") }?.let { dash ->
                val (ua, isWeb) = resolveClientInfo(dash)
                add(
                    AudioStreamCandidate(
                        url = dash,
                        userAgent = ua,
                        isWebClient = isWeb,
                        isManifest = true,
                        expireEpochSec = extractQueryParam(dash, "expire")?.toLongOrNull() ?: 0L,
                    ),
                )
            }
        }

        return durationSec to (progressive + manifests)
    }

    private fun probeCandidateCode(candidate: AudioStreamCandidate): Int = runCatching {
        val builder = Request.Builder()
            .url(candidate.url)
            .header("User-Agent", candidate.userAgent)
            .get()
        if (!candidate.isManifest) {
            builder.header("Range", "bytes=0-1023")
        }
        if (candidate.isWebClient) {
            builder.header("Origin", "https://www.youtube.com")
            builder.header("Referer", "https://www.youtube.com/")
        }
        probeHttpClient.newCall(builder.build()).execute().use { resp -> resp.code }
    }.getOrDefault(-1)

    private fun orderAndVerifyCandidates(raw: List<AudioStreamCandidate>): List<AudioStreamCandidate> {
        if (raw.isEmpty()) return emptyList()
        val maxProbes = minOf(raw.size, 4)
        val rejected = mutableSetOf<String>()
        var verified: AudioStreamCandidate? = null

        for (i in 0 until maxProbes) {
            val cand = raw[i]
            val code = probeCandidateCode(cand)
            if (code in 200..299) {
                verified = cand
                break
            }
            if (code == 403 || code == 404 || code == 410) {
                rejected.add(cand.url)
            }
        }

        if (verified != null) {
            val rest = raw.filter { it.url != verified.url && it.url !in rejected }
            return listOf(verified) + rest
        }

        // If every probed candidate explicitly returned 403/404/410, trigger alternate rescue
        if (rejected.size == maxProbes && rejected.size == raw.size) {
            return emptyList()
        }
        return raw.filter { it.url !in rejected }
    }

    suspend fun resolvePlayableStreams(
        song: SongItem,
        allowAlternateRescue: Boolean = true,
        forceAlternateFirst: Boolean = false,
    ): Result<ResolvedSongStreams> = withContext(Dispatchers.IO) {
        runCatching {
            val playable = ensurePlayableSong(song)
            if (playable.videoId.startsWith("am:")) {
                throw IllegalStateException("Unresolved Apple Music track ID: ${playable.videoId}")
            }

            if (!forceAlternateFirst) {
                val primaryResult = runCatching {
                    val (_, raw) = extractCandidatesForVideoId(playable.videoId)
                    orderAndVerifyCandidates(raw)
                }.getOrDefault(emptyList())
                if (primaryResult.isNotEmpty()) {
                    return@runCatching ResolvedSongStreams(
                        playableSong = playable,
                        streamVideoId = playable.videoId,
                        candidates = primaryResult,
                    )
                }
            }

            if (allowAlternateRescue || forceAlternateFirst) {
                val queryBase = "${playable.title} ${playable.artist}".trim()
                val candidatesFromSearch = buildList {
                    addAll(searchSongsNewPipe("$queryBase audio").getOrDefault(emptyList()))
                    if (size < 4) {
                        addAll(searchSongsNewPipe(queryBase).getOrDefault(emptyList()))
                    }
                }
                    .distinctBy { it.videoId }
                    .filter { it.videoId != playable.videoId && !it.videoId.startsWith("am:") }
                    .sortedBy { cand ->
                        if (playable.duration > 0L && cand.duration > 0L) {
                            kotlin.math.abs(cand.duration - playable.duration)
                        } else {
                            60L
                        }
                    }
                    .filter { cand ->
                        if (playable.duration > 0L && cand.duration > 0L) {
                            kotlin.math.abs(cand.duration - playable.duration) <= 60L
                        } else {
                            true
                        }
                    }
                    .take(3)

                for (alt in candidatesFromSearch) {
                    val verified = runCatching {
                        val (_, raw) = extractCandidatesForVideoId(alt.videoId)
                        orderAndVerifyCandidates(raw)
                    }.getOrDefault(emptyList())
                    if (verified.isNotEmpty()) {
                        return@runCatching ResolvedSongStreams(
                            playableSong = playable,
                            streamVideoId = alt.videoId,
                            candidates = verified,
                        )
                    }
                }
            }

            throw IllegalStateException("Stream unavailable for ${playable.title}")
        }
    }

    suspend fun getAudioStreamUrl(videoId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (videoId.startsWith("am:")) {
                throw IllegalStateException("Unresolved Apple Music track ID: $videoId")
            }
            val (_, raw) = extractCandidatesForVideoId(videoId)
            val verified = orderAndVerifyCandidates(raw)
            verified.firstOrNull()?.url
                ?: throw IllegalStateException("No audio stream found for $videoId")
        }
    }

    suspend fun fetchLyrics(song: SongItem): LyricsPayload = withContext(Dispatchers.IO) {
        val cached = lyricsCache.get(song.videoId)
        if (cached != null) return@withContext cached

        val primaryArtist = song.artist
            .replace(TOPIC_SUFFIX_REGEX, "")
            .split(",", "&", " feat.", " ft.")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        val query = "${song.title} $primaryArtist".trim()
        val encoded = URLEncoder.encode(query, "UTF-8")

        val payload = runCatching {
            val req = Request.Builder()
                .url("https://lrclib.net/api/search?q=$encoded")
                .header("User-Agent", "VidMaxPlayer/1.0 (https://github.com/HATAKE2008/VidMax)")
                .get()
                .build()
            mediaHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use LyricsPayload()
                val body = resp.body?.string() ?: return@use LyricsPayload()
                val arr = JSONArray(body)
                if (arr.length() == 0) return@use LyricsPayload()

                var bestScore = Int.MIN_VALUE
                var bestSynced = ""
                var bestPlain: String? = null
                val targetDurSec = song.duration.toInt()

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                    val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                    val candDur = obj.optDouble("duration", 0.0).toInt()
                    var score = if (synced.isNotBlank()) 100 else if (!plain.isNullOrBlank()) 20 else 0
                    if (targetDurSec > 0 && candDur > 0) {
                        val diff = kotlin.math.abs(candDur - targetDurSec)
                        score += (30 - diff).coerceIn(-30, 30)
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestSynced = synced
                        bestPlain = plain
                    }
                }
                LyricsPayload(
                    syncedLines = parseLrcLines(bestSynced),
                    plainLyrics = bestPlain,
                )
            }
        }.getOrDefault(LyricsPayload())

        if (payload.syncedLines.isNotEmpty() || !payload.plainLyrics.isNullOrBlank()) {
            lyricsCache.put(song.videoId, payload)
        }
        payload
    }

    private fun parseLrcLines(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { raw ->
            val match = lineRegex.find(raw.trim()) ?: return@forEach
            val mins = match.groupValues[1].toLongOrNull() ?: return@forEach
            val secs = match.groupValues[2].toLongOrNull() ?: return@forEach
            val fracStr = match.groupValues[3]
            val ms = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isNotBlank()) {
                lines.add(LyricLine(timeMs = mins * 60_000L + secs * 1_000L + ms, text = text))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun fetchNormalizedCoverJpeg(song: SongItem): ByteArray? {
        val (primaryUrl, secondaryUrl) = resolveArtworkUrls(song.videoId, song.thumbnailUrl)
        val candidates = buildList {
            if (!primaryUrl.isNullOrBlank()) add(primaryUrl)
            if (!secondaryUrl.isNullOrBlank() && secondaryUrl != primaryUrl) add(secondaryUrl)
            if (!song.videoId.startsWith("am:")) {
                val ytFallback = "https://i.ytimg.com/vi/${song.videoId}/hqdefault.jpg"
                if (ytFallback !in this) add(ytFallback)
            }
        }
        for (url in candidates) {
            val raw = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                    )
                    .get()
                    .build()
                mediaHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    if (bytes.size in 512..(8 * 1024 * 1024)) bytes else null
                }
            }.getOrNull() ?: continue
            val normalized = OfflineArtworkManager.normalizeCoverJpeg(raw)
            if (normalized != null && normalized.isNotEmpty()) return normalized
        }
        return null
    }

    suspend fun downloadSongToMusicFolder(
        song: SongItem,
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                onProgress(0.04f)
                val playable = ensurePlayableSong(song)
                if (playable.videoId.startsWith("am:")) {
                    throw IllegalStateException("Could not resolve audio stream for ${song.title}")
                }

                // Fetch & crop cover thumbnail concurrently with audio stream resolution/download
                val coverDeferred = async { fetchNormalizedCoverJpeg(playable) }

                onProgress(0.08f)
                val resolved = resolvePlayableStreams(playable, allowAlternateRescue = true).getOrThrow()
                val progressiveCandidates = resolved.candidates.filter { !it.isManifest }
                val candidate = progressiveCandidates
                    .filter { it.isMp4 }
                    .maxByOrNull { it.bitrate }
                    ?: progressiveCandidates.maxByOrNull { it.bitrate }
                    ?: throw IllegalStateException("No downloadable audio stream found")

                val isMp4 = candidate.isMp4
                val ext = if (isMp4) "m4a" else "webm"
                val mimeType = if (isMp4) "audio/mp4" else "audio/webm"
                val safeBase = "${playable.title} - ${playable.artist}"
                    .replace(Regex("""[\\/:*?"<>|]"""), "_")
                    .trim()
                    .take(90)
                    .ifBlank { playable.videoId }
                val fileName = "$safeBase.$ext"

                val expectedBytes = candidate.contentLength.takeIf { it > 0L } ?: -1L
                val durationSec = playable.duration.takeIf { it > 0L } ?: 180L
                val estimatedBytes = (durationSec * (candidate.bitrate.takeIf { it > 0 } ?: 128_000).toLong() / 8L)
                    .coerceAtLeast(100_000L)

                val tempFile = File(context.cacheDir, "dl_${playable.videoId}_${System.currentTimeMillis()}.$ext")
                try {
                    BufferedOutputStream(FileOutputStream(tempFile), 32 * 1024).use { out ->
                        var downloaded = 0L
                        var lastReportedBytes = 0L
                        val buf = ByteArray(16 * 1024)

                        fun reportBytes(denom: Long) {
                            if (downloaded - lastReportedBytes >= 32 * 1024L || (denom > 0L && downloaded >= denom)) {
                                lastReportedBytes = downloaded
                                val frac = (downloaded.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
                                onProgress(0.10f + 0.80f * frac)
                            }
                        }

                        fun Request.Builder.applyClientHeaders(): Request.Builder = apply {
                            header("User-Agent", candidate.userAgent)
                            if (candidate.isWebClient) {
                                header("Origin", "https://www.youtube.com")
                                header("Referer", "https://www.youtube.com/")
                            }
                        }

                        if (expectedBytes > 0L) {
                            val chunkSize = 512L * 1024L
                            var start = 0L
                            while (start < expectedBytes) {
                                val end = minOf(start + chunkSize - 1L, expectedBytes - 1L)
                                val req = Request.Builder()
                                    .url(candidate.url)
                                    .applyClientHeaders()
                                    .header("Range", "bytes=$start-$end")
                                    .get()
                                    .build()
                                val finishedEarly = mediaHttpClient.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                                    val body = resp.body ?: throw IllegalStateException("Empty stream body")
                                    val isFullBody = start == 0L && resp.code == 200
                                    val denom = if (isFullBody) {
                                        body.contentLength().takeIf { it > 0L } ?: expectedBytes
                                    } else {
                                        expectedBytes
                                    }
                                    body.byteStream().use { input ->
                                        while (true) {
                                            val read = input.read(buf)
                                            if (read == -1) break
                                            out.write(buf, 0, read)
                                            downloaded += read
                                            reportBytes(denom)
                                        }
                                    }
                                    isFullBody
                                }
                                if (finishedEarly) break
                                start = end + 1L
                            }
                        } else {
                            val req = Request.Builder()
                                .url(candidate.url)
                                .applyClientHeaders()
                                .get()
                                .build()
                            mediaHttpClient.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                                val body = resp.body ?: throw IllegalStateException("Empty stream body")
                                val denom = body.contentLength().takeIf { it > 0L } ?: estimatedBytes
                                body.byteStream().use { input ->
                                    while (true) {
                                        val read = input.read(buf)
                                        if (read == -1) break
                                        out.write(buf, 0, read)
                                        downloaded += read
                                        reportBytes(denom)
                                    }
                                }
                            }
                        }
                        out.flush()
                    }

                    onProgress(0.93f)
                    val coverJpeg = coverDeferred.await()
                    if (isMp4) {
                        OfflineArtworkManager.embedM4aMetadataAndCover(
                            audioFile = tempFile,
                            title = playable.title,
                            artist = playable.artist,
                            album = "VidMax Music",
                            coverJpeg = coverJpeg,
                        )
                    }

                    onProgress(0.96f)
                    var resolvedDataPath: String? = null

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val resolver = context.contentResolver
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                            put(MediaStore.Audio.Media.TITLE, playable.title)
                            put(MediaStore.Audio.Media.ARTIST, playable.artist)
                            put(MediaStore.Audio.Media.ALBUM, "VidMax Music")
                            put(MediaStore.Audio.Media.DURATION, durationSec * 1000L)
                            put(MediaStore.Audio.Media.IS_MUSIC, 1)
                            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/VidMax/")
                            put(MediaStore.Audio.Media.IS_PENDING, 1)
                        }
                        val uri: Uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                            ?: throw IllegalStateException("Failed to create file in Music/VidMax")
                        try {
                            resolver.openOutputStream(uri, "w")?.use { out ->
                                FileInputStream(tempFile).use { input ->
                                    input.copyTo(out, 32 * 1024)
                                }
                            } ?: throw IllegalStateException("Cannot open output stream")
                            resolver.update(
                                uri,
                                ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                                null,
                                null,
                            )
                            resolvedDataPath = runCatching {
                                resolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { c ->
                                    if (c.moveToFirst()) c.getString(0) else null
                                }
                            }.getOrNull()
                        } catch (e: Exception) {
                            runCatching { resolver.delete(uri, null, null) }
                            throw e
                        }
                    } else {
                        val outDir = File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                            "VidMax",
                        ).apply { if (!exists()) mkdirs() }
                        val dest = File(outDir, fileName)
                        try {
                            FileInputStream(tempFile).use { input ->
                                FileOutputStream(dest).use { out ->
                                    input.copyTo(out, 32 * 1024)
                                }
                            }
                            resolvedDataPath = dest.absolutePath
                        } catch (e: Exception) {
                            runCatching { dest.delete() }
                            throw e
                        }
                    }

                    if (coverJpeg != null && coverJpeg.isNotEmpty()) {
                        OfflineArtworkManager.saveDownloadedCover(
                            context = context,
                            filePath = resolvedDataPath,
                            fileName = fileName,
                            title = playable.title,
                            jpegBytes = coverJpeg,
                        )
                    }

                    if (!resolvedDataPath.isNullOrBlank()) {
                        withTimeoutOrNull(2500L) {
                            suspendCancellableCoroutine<Unit> { cont ->
                                MediaScannerConnection.scanFile(
                                    context,
                                    arrayOf(resolvedDataPath),
                                    arrayOf(mimeType),
                                ) { _, _ ->
                                    if (cont.isActive) cont.resume(Unit)
                                }
                            }
                        }
                    }

                    onProgress(1f)
                    "Music/VidMax/$fileName"
                } finally {
                    runCatching { tempFile.delete() }
                }
            }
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

        private const val UA_VISIONOS =
            "com.google.ios.youtubevision/1.02 (RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X)"
        private const val UA_IOS =
            "com.google.ios.youtube/21.03.2 (iPhone16,2; U; CPU iOS 18_7_2 like Mac OS X)"
        private const val UA_ANDROID_VR =
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val UA_ANDROID =
            "com.google.android.youtube/21.03.36 (Linux; U; Android 15) gzip"
        private const val UA_WEB_DESKTOP =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

        fun extractQueryParam(url: String, key: String): String? = runCatching {
            Uri.parse(url).getQueryParameter(key)
        }.getOrNull()

        /**
         * Returns `userAgent to isWebClient` matched to the `c=` parameter on a YouTube media URL.
         */
        fun resolveClientInfo(streamUrl: String): Pair<String, Boolean> {
            return when (extractQueryParam(streamUrl, "c")?.uppercase(Locale.US)) {
                "VISIONOS" -> UA_VISIONOS to false
                "IOS" -> UA_IOS to false
                "ANDROID_VR" -> UA_ANDROID_VR to false
                "ANDROID" -> UA_ANDROID to false
                else -> UA_WEB_DESKTOP to true
            }
        }
    }
}
