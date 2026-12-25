package com.vidmax.player.data.repository

import com.vidmax.player.data.model.CuratedMix
import com.vidmax.player.data.model.EditorialPick
import com.vidmax.player.data.model.SongItem
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

/**
 * 100% original on-device taste, mix synthesis, and radio diversification engine.
 * Works completely account-free using Room listening history, favorites,
 * hidden-artist blocklist, time-of-day mood weighting, and YouTube Music Automix.
 */
object RecommendationEngine {

    const val MAX_TRACKS_PER_ARTIST = 3
    private const val RECENCY_HALF_LIFE_HOURS = 120.0

    fun normalizeArtist(rawArtist: String): String {
        val cleaned = rawArtist
            .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
            .trim()
        val primary = cleaned
            .split(",", "&", " x ", " X ", " feat.", " ft.", "|")
            .firstOrNull()
            ?.trim()
            .orEmpty()
        return primary.ifBlank { cleaned }.lowercase(Locale.US)
    }

    fun isArtistHidden(artist: String, hiddenArtists: Set<String>): Boolean {
        if (hiddenArtists.isEmpty()) return false
        val normalized = normalizeArtist(artist)
        val rawLower = artist.trim().lowercase(Locale.US)
        return normalized in hiddenArtists || rawLower in hiddenArtists
    }

    /**
     * Scores a track from local play history by combining log play count, favorite
     * affinity boost, and exponential recency decay.
     */
    fun scoreTrackAffinity(song: SongItem, nowMs: Long = System.currentTimeMillis()): Double {
        val base = ln(1.0 + song.playCount.coerceAtLeast(1)) * 1.7 +
            if (song.isFavorite) 3.2 else 0.0
        val ageHours = ((nowMs - song.playedAt).coerceAtLeast(0L)).toDouble() / 3_600_000.0
        val recency = 0.45 + 0.55 * exp(-ageHours / RECENCY_HALF_LIFE_HOURS)
        return base * recency
    }

    fun rankTopArtists(
        history: List<SongItem>,
        favorites: List<SongItem>,
        hiddenArtists: Set<String> = emptySet(),
        limit: Int = 8,
    ): List<String> {
        val now = System.currentTimeMillis()
        val scores = linkedMapOf<String, Pair<String, Double>>()
        (favorites + history)
            .distinctBy { it.videoId }
            .filter { it.artist.isNotBlank() && !isArtistHidden(it.artist, hiddenArtists) }
            .forEach { song ->
                val display = song.artist
                    .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
                    .split(",", "&", " feat.", " ft.")
                    .firstOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { song.artist }
                val key = normalizeArtist(song.artist)
                if (key.isBlank() || key == "unknown artist") return@forEach
                val prev = scores[key]?.second ?: 0.0
                scores[key] = display to (prev + scoreTrackAffinity(song, now))
            }
        return scores.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }

    /**
     * Legacy-compatible diversified radio builder.
     */
    fun buildQueue(
        seedVideoId: String,
        related: List<SongItem>,
        history: List<SongItem>,
        favorites: List<SongItem>,
        limit: Int = 30,
    ): List<SongItem> = buildRadioQueue(
        seedVideoId = seedVideoId,
        related = related,
        history = history,
        favorites = favorites,
        hiddenArtists = emptySet(),
        excludeIds = emptySet(),
        limit = limit,
    )

    /**
     * Keeps Automix relevance order near the top while weaving in 1 high-affinity
     * personal track every 4 songs and preventing artist clustering.
     */
    fun buildRadioQueue(
        seedVideoId: String,
        related: List<SongItem>,
        history: List<SongItem>,
        favorites: List<SongItem>,
        hiddenArtists: Set<String> = emptySet(),
        excludeIds: Set<String> = emptySet(),
        limit: Int = 35,
    ): List<SongItem> {
        val now = System.currentTimeMillis()
        val blocked = excludeIds + seedVideoId
        val relatedClean = related
            .distinctBy { it.videoId }
            .filter { it.videoId !in blocked && !isArtistHidden(it.artist, hiddenArtists) }

        val personalPool = (favorites + history)
            .distinctBy { it.videoId }
            .filter { it.videoId !in blocked && !isArtistHidden(it.artist, hiddenArtists) }
            .sortedByDescending { scoreTrackAffinity(it, now) }

        val out = mutableListOf<SongItem>()
        val usedIds = mutableSetOf<String>()
        val artistCounts = mutableMapOf<String, Int>()
        var rIdx = 0
        var pIdx = 0

        fun tryAdd(candidate: SongItem): Boolean {
            if (!usedIds.add(candidate.videoId)) return false
            val artistKey = normalizeArtist(candidate.artist)
            val count = artistCounts[artistKey] ?: 0
            if (count >= MAX_TRACKS_PER_ARTIST) {
                usedIds.remove(candidate.videoId)
                return false
            }
            val lastArtist = out.lastOrNull()?.let { normalizeArtist(it.artist) }
            val secondLast = out.getOrNull(out.size - 2)?.let { normalizeArtist(it.artist) }
            if (lastArtist == artistKey && secondLast == artistKey) {
                usedIds.remove(candidate.videoId)
                return false
            }
            artistCounts[artistKey] = count + 1
            out.add(candidate)
            return true
        }

        while (out.size < limit && (rIdx < relatedClean.size || pIdx < personalPool.size)) {
            val takePersonalSlot = out.isNotEmpty() && out.size % 4 == 3 && pIdx < personalPool.size
            var added = false
            if (takePersonalSlot) {
                while (pIdx < personalPool.size && !added) {
                    added = tryAdd(personalPool[pIdx++])
                }
            }
            if (!added) {
                while (rIdx < relatedClean.size && !added) {
                    added = tryAdd(relatedClean[rIdx++])
                }
            }
            if (!added) {
                while (pIdx < personalPool.size && !added) {
                    added = tryAdd(personalPool[pIdx++])
                }
            }
            if (!added) break
        }
        return out
    }

    /**
     * Compact 2x3 Spotify-style Jump Back In grid (up to 6 tracks, max 2 per artist).
     */
    fun buildJumpBackIn(
        recent: List<SongItem>,
        mostPlayed: List<SongItem>,
        favorites: List<SongItem>,
        fallbackTrending: List<SongItem>,
        hiddenArtists: Set<String> = emptySet(),
    ): List<SongItem> {
        val now = System.currentTimeMillis()
        val personal = (recent.take(10) + favorites.take(10) + mostPlayed.take(10))
            .distinctBy { it.videoId }
            .filter { !isArtistHidden(it.artist, hiddenArtists) }
            .sortedByDescending { scoreTrackAffinity(it, now) }

        val picked = capPerArtist(personal, maxPerArtist = 2, limit = 6).toMutableList()
        if (picked.size < 6) {
            val used = picked.map { it.videoId }.toSet()
            val extra = fallbackTrending
                .filter { it.videoId !in used && !isArtistHidden(it.artist, hiddenArtists) }
            picked.addAll(capPerArtist(extra, maxPerArtist = 1, limit = 6 - picked.size))
        }
        return picked.take(6)
    }

    /**
     * Apple Music-style hero editorial cards combining taste picks, top charts, and fresh releases.
     */
    fun buildEditorialPicks(
        favorites: List<SongItem>,
        mostPlayed: List<SongItem>,
        radioDiscoveries: List<SongItem>,
        appleCharts: List<SongItem>,
        trending: List<SongItem>,
        hiddenArtists: Set<String> = emptySet(),
    ): List<EditorialPick> {
        val picks = mutableListOf<EditorialPick>()
        val usedIds = mutableSetOf<String>()

        fun addPick(eyebrow: String, song: SongItem?, caption: String) {
            if (song == null || isArtistHidden(song.artist, hiddenArtists)) return
            if (!usedIds.add(song.videoId)) return
            picks.add(EditorialPick(eyebrow = eyebrow, song = song, caption = caption))
        }

        val freshHit = radioDiscoveries.firstOrNull { !isArtistHidden(it.artist, hiddenArtists) }
        addPick(
            eyebrow = "MADE FOR YOU",
            song = freshHit,
            caption = freshHit?.let { "Matched to your listening vibe" }.orEmpty(),
        )
        addPick(
            eyebrow = "ON REPEAT",
            song = mostPlayed.firstOrNull { it.videoId !in usedIds && !isArtistHidden(it.artist, hiddenArtists) },
            caption = "Your top track right now",
        )
        addPick(
            eyebrow = "TOP CHART",
            song = appleCharts.firstOrNull { it.videoId !in usedIds && !isArtistHidden(it.artist, hiddenArtists) },
            caption = "#1 on regional & global charts",
        )
        addPick(
            eyebrow = "TRENDING NOW",
            song = trending.firstOrNull { it.videoId !in usedIds && !isArtistHidden(it.artist, hiddenArtists) },
            caption = "Rising fast across listeners",
        )
        addPick(
            eyebrow = "FAVORITE PICK",
            song = favorites.firstOrNull { it.videoId !in usedIds && !isArtistHidden(it.artist, hiddenArtists) },
            caption = "Saved in your collection",
        )
        radioDiscoveries.drop(1).take(3).forEach { track ->
            if (picks.size < 6) {
                addPick(
                    eyebrow = "FRESH DISCOVERY",
                    song = track,
                    caption = "Picked from related radio",
                )
            }
        }
        trending.drop(1).take(4).forEach { track ->
            if (picks.size < 6) {
                addPick(
                    eyebrow = "HOT TRACK",
                    song = track,
                    caption = "Popular right now",
                )
            }
        }
        return picks.take(6)
    }

    /**
     * Multi-seed round-robin Quick Picks grid (up to 21 tracks for 7 pages of 3 rows).
     */
    fun buildQuickPicksGrid(
        radioBySeed: List<List<SongItem>>,
        favorites: List<SongItem>,
        recent: List<SongItem>,
        trending: List<SongItem>,
        hiddenArtists: Set<String> = emptySet(),
        limit: Int = 21,
    ): List<SongItem> {
        val interleaved = mutableListOf<SongItem>()
        val maxLen = radioBySeed.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in radioBySeed) {
                list.getOrNull(i)?.let { interleaved.add(it) }
            }
        }
        val combined = (interleaved + favorites.take(8) + trending + recent.take(6))
            .distinctBy { it.videoId }
            .filter { !isArtistHidden(it.artist, hiddenArtists) }
        val result = capPerArtist(combined, maxPerArtist = 2, limit = limit)
        // Prefer full multiples of 3 when possible for clean 3-row horizontal pages
        val aligned = (result.size / 3) * 3
        return if (aligned >= 6) result.take(aligned) else result
    }

    /**
     * Synthesizes 3–4 Spotify/Apple Music-style Made For You editorial mixes from
     * top artist clusters, RDAMVM radio seeds, time-of-day mood, and regional hits.
     */
    fun buildCuratedMixes(
        mostPlayed: List<SongItem>,
        favorites: List<SongItem>,
        radioBySeed: Map<SongItem, List<SongItem>>,
        explorePool: List<SongItem>,
        appleCharts: List<SongItem>,
        hourOfDay: Int,
        hiddenArtists: Set<String> = emptySet(),
    ): List<CuratedMix> {
        val mixes = mutableListOf<CuratedMix>()
        val seedEntries = radioBySeed.entries
            .filter { (seed, tracks) -> tracks.isNotEmpty() && !isArtistHidden(seed.artist, hiddenArtists) }

        // Mix 1 & Mix 2 from top listening seeds
        seedEntries.take(2).forEachIndexed { idx, (seed, tracks) ->
            val pool = (listOf(seed) + tracks + favorites.filter {
                normalizeArtist(it.artist) == normalizeArtist(seed.artist)
            })
                .distinctBy { it.videoId }
                .filter { !isArtistHidden(it.artist, hiddenArtists) }
            val mixSongs = capPerArtist(pool, maxPerArtist = 3, limit = 24)
            if (mixSongs.size >= 4) {
                mixes.add(
                    CuratedMix(
                        id = "daily_mix_${idx + 1}",
                        badge = "MIX 0${idx + 1}",
                        title = "Daily Mix ${idx + 1}",
                        artistsLine = buildArtistsCaption(mixSongs),
                        songs = mixSongs,
                        accentIndex = idx,
                    )
                )
            }
        }

        // Time-of-day mood mix
        val (moodBadge, moodTitle) = when (hourOfDay) {
            in 5..11 -> "MORNING" to "Morning Energy Mix"
            in 12..16 -> "FOCUS" to "Afternoon Flow Mix"
            in 17..20 -> "EVENING" to "Evening Drive Mix"
            else -> "NIGHT" to "Late Night Chill Mix"
        }
        val moodPool = (radioBySeed.values.flatten().shuffled() + explorePool + favorites)
            .distinctBy { it.videoId }
            .filter { !isArtistHidden(it.artist, hiddenArtists) }
        val moodSongs = capPerArtist(moodPool, maxPerArtist = 2, limit = 22)
        if (moodSongs.size >= 4) {
            mixes.add(
                CuratedMix(
                    id = "time_mood_mix",
                    badge = moodBadge,
                    title = moodTitle,
                    artistsLine = buildArtistsCaption(moodSongs),
                    songs = moodSongs,
                    accentIndex = 2,
                )
            )
        }

        // Chart Hits Mix
        val hitsPool = (appleCharts + explorePool)
            .distinctBy { it.videoId }
            .filter { !isArtistHidden(it.artist, hiddenArtists) }
        val hitsSongs = capPerArtist(hitsPool, maxPerArtist = 2, limit = 25)
        if (hitsSongs.size >= 4) {
            mixes.add(
                CuratedMix(
                    id = "top_hits_mix",
                    badge = "TOP HITS",
                    title = "Global & Regional Hits",
                    artistsLine = buildArtistsCaption(hitsSongs),
                    songs = hitsSongs,
                    accentIndex = 3,
                )
            )
        }

        // Ensure at least 2 mixes on fresh cold start
        if (mixes.size < 2 && explorePool.size >= 8) {
            val discovery = explorePool
                .filter { !isArtistHidden(it.artist, hiddenArtists) }
                .shuffled()
            val mixSongs = capPerArtist(discovery, maxPerArtist = 2, limit = 20)
            if (mixSongs.size >= 4) {
                mixes.add(
                    CuratedMix(
                        id = "fresh_discovery_mix",
                        badge = "DISCOVER",
                        title = "Fresh Discovery Mix",
                        artistsLine = buildArtistsCaption(mixSongs),
                        songs = mixSongs,
                        accentIndex = 4,
                    )
                )
            }
        }

        return mixes.take(5)
    }

    private fun buildArtistsCaption(songs: List<SongItem>): String {
        val names = songs.mapNotNull { song ->
            song.artist
                .replace(Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE), "")
                .split(",", "&", " feat.", " ft.")
                .firstOrNull()
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        }.distinct().take(3)
        return if (names.isEmpty()) "Curated tracks picked for you"
        else "${names.joinToString(", ")} & more"
    }

    private fun capPerArtist(
        pool: List<SongItem>,
        maxPerArtist: Int,
        limit: Int,
    ): List<SongItem> {
        val counts = mutableMapOf<String, Int>()
        val result = mutableListOf<SongItem>()
        for (song in pool) {
            val key = normalizeArtist(song.artist)
            val used = counts[key] ?: 0
            if (used >= maxPerArtist) continue
            counts[key] = used + 1
            result.add(song)
            if (result.size >= limit) break
        }
        return result
    }
}
