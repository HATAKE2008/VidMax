package com.vidmax.player.data.model

enum class OnlineSearchFilter {
    ALL,
    SONGS,
    VIDEOS,
    ARTISTS,
    PLAYLISTS,
}

data class RemotePlaylistCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String,
    val browseId: String? = null,
    val query: String? = null,
    val badge: String? = null,
    val seedSongs: List<SongItem> = emptyList(),
)

data class EditorialPick(
    val eyebrow: String,
    val song: SongItem,
    val caption: String,
    val accentSeed: Int = song.videoId.hashCode(),
)

data class CuratedMix(
    val id: String,
    val badge: String,
    val title: String,
    val artistsLine: String,
    val songs: List<SongItem>,
    val accentIndex: Int,
)

data class OnlineSearchBundle(
    val topSong: SongItem? = null,
    val topArtist: ArtistItem? = null,
    val songs: List<SongItem> = emptyList(),
    val videos: List<SongItem> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val playlists: List<RemotePlaylistCard> = emptyList(),
)

data class ExploreCatalogSnapshot(
    val trendingSongs: List<SongItem>,
    val newReleaseSongs: List<SongItem>,
    val appleChartSongs: List<SongItem>,
    val chartPlaylists: List<RemotePlaylistCard>,
    val topArtists: List<ArtistItem>,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

data class LyricsPayload(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
)

enum class OnlineRepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class OnlineDownloadStatus {
    IDLE,
    DOWNLOADING,
    SAVED,
    ERROR,
}
