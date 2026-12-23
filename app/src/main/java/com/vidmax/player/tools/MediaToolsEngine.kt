package com.vidmax.player.tools

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TrackInfo(
    val index: Int,
    val type: String, // "Video", "Audio", "Subtitle", "Other"
    val codec: String,
    val mime: String,
    val summary: String,
    val details: List<Pair<String, String>>
)

data class MediaInspectionReport(
    val fileName: String,
    val pathOrUri: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val modifiedDate: String,
    val containerBitrate: String,
    val sha256: String,
    val tracks: List<TrackInfo>
)

object MediaInspector {

    suspend fun inspect(
        context: Context,
        path: String? = null,
        uri: Uri? = null
    ): MediaInspectionReport? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val mmr = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            var fileName = "Unknown"
            var pathOrUri = path ?: uri?.toString().orEmpty()
            var sizeBytes = 0L
            var modifiedDate = "—"

            if (!path.isNullOrBlank()) {
                val f = File(path)
                if (!f.exists()) return@withContext null
                fileName = f.name
                pathOrUri = f.absolutePath
                sizeBytes = f.length()
                modifiedDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(f.lastModified()))
                mmr.setDataSource(path)
                extractor.setDataSource(path)
            } else if (uri != null) {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0 && !c.isNull(nIdx)) fileName = c.getString(nIdx)
                        if (sIdx >= 0 && !c.isNull(sIdx)) sizeBytes = c.getLong(sIdx)
                    }
                }
                mmr.setDataSource(appContext, uri)
                extractor.setDataSource(appContext, uri, null)
            } else {
                return@withContext null
            }

            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrateBps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val rotation = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val containerBitrate = if (bitrateBps > 0L) formatBitrate(bitrateBps) else "—"

            val tracks = mutableListOf<TrackInfo>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                val friendlyCodec = friendlyCodecName(mime)
                val details = mutableListOf<Pair<String, String>>()
                details.add("MIME" to mime)

                when {
                    mime.startsWith("video/") -> {
                        val w = if (fmt.containsKey(MediaFormat.KEY_WIDTH)) fmt.getInteger(MediaFormat.KEY_WIDTH) else 0
                        val h = if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) fmt.getInteger(MediaFormat.KEY_HEIGHT) else 0
                        if (w > 0 && h > 0) details.add("Resolution" to "${w}x${h}")
                        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            val fps = runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }
                                .getOrElse { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            if (fps > 0f) details.add("Frame rate" to String.format(Locale.US, "%.2f fps", fps))
                        }
                        if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            details.add("Bitrate" to formatBitrate(fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong()))
                        }
                        if (rotation != 0) details.add("Rotation" to "${rotation}°")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && fmt.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                            val transfer = fmt.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                            val label = when (transfer) {
                                MediaFormat.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
                                MediaFormat.COLOR_TRANSFER_HLG -> "HLG HDR"
                                MediaFormat.COLOR_TRANSFER_SDR_VIDEO -> "SDR"
                                else -> "Standard ($transfer)"
                            }
                            details.add("Color / HDR" to label)
                        }
                        tracks.add(
                            TrackInfo(
                                index = i + 1,
                                type = "Video",
                                codec = friendlyCodec,
                                mime = mime,
                                summary = if (w > 0 && h > 0) "$friendlyCodec · ${w}×${h}" else friendlyCodec,
                                details = details
                            )
                        )
                    }
                    mime.startsWith("audio/") -> {
                        val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                        val ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                        val lang = fmt.getString(MediaFormat.KEY_LANGUAGE).orEmpty()
                        if (sr > 0) details.add("Sample rate" to "$sr Hz")
                        if (ch > 0) details.add("Channels" to when (ch) { 1 -> "Mono (1)"; 2 -> "Stereo (2)"; 6 -> "5.1 (6)"; 8 -> "7.1 (8)"; else -> "$ch" })
                        if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            details.add("Bitrate" to formatBitrate(fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong()))
                        }
                        if (lang.isNotBlank() && lang != "und") details.add("Language" to lang.uppercase(Locale.US))
                        tracks.add(
                            TrackInfo(
                                index = i + 1,
                                type = "Audio",
                                codec = friendlyCodec,
                                mime = mime,
                                summary = listOfNotNull(friendlyCodec, if (sr > 0) "$sr Hz" else null, if (ch > 0) "${ch}ch" else null).joinToString(" · "),
                                details = details
                            )
                        )
                    }
                    mime.startsWith("text/") || mime.startsWith("application/x-subrip") || mime.contains("subtitle") -> {
                        val lang = fmt.getString(MediaFormat.KEY_LANGUAGE).orEmpty()
                        if (lang.isNotBlank() && lang != "und") details.add("Language" to lang.uppercase(Locale.US))
                        tracks.add(
                            TrackInfo(
                                index = i + 1,
                                type = "Subtitle",
                                codec = friendlyCodec,
                                mime = mime,
                                summary = if (lang.isNotBlank() && lang != "und") "$friendlyCodec · ${lang.uppercase(Locale.US)}" else friendlyCodec,
                                details = details
                            )
                        )
                    }
                    else -> {
                        tracks.add(TrackInfo(i + 1, "Other", friendlyCodec, mime, mime, details))
                    }
                }
            }

            val sha256 = if (!path.isNullOrBlank()) {
                computeSha256(File(path))
            } else if (uri != null && sizeBytes <= 250L * 1024L * 1024L) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        val md = MessageDigest.getInstance("SHA-256")
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            md.update(buf, 0, r)
                        }
                        md.digest().joinToString("") { "%02x".format(it) }
                    } ?: "—"
                }.getOrDefault("—")
            } else {
                "Skipped (>250 MB URI)"
            }

            MediaInspectionReport(
                fileName = fileName,
                pathOrUri = pathOrUri,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                modifiedDate = modifiedDate,
                containerBitrate = containerBitrate,
                sha256 = sha256,
                tracks = tracks
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
            runCatching { extractor.release() }
        }
    }

    fun formatAsText(report: MediaInspectionReport): String = buildString {
        appendLine("VidMax Media Report")
        appendLine("File: ${report.fileName}")
        appendLine("Path: ${report.pathOrUri}")
        appendLine("Size: ${formatToolFileSize(report.sizeBytes)}")
        appendLine("Duration: ${formatDurationMs(report.durationMs)}")
        appendLine("Bitrate: ${report.containerBitrate}")
        appendLine("Modified: ${report.modifiedDate}")
        appendLine("SHA-256: ${report.sha256}")
        report.tracks.forEach { t ->
            appendLine()
            appendLine("[Track #${t.index} · ${t.type}] ${t.summary}")
            t.details.forEach { (k, v) -> appendLine("  $k: $v") }
        }
    }.trim()

    private fun friendlyCodecName(mime: String): String = when (mime.lowercase(Locale.US)) {
        "video/avc" -> "H.264 / AVC"
        "video/hevc" -> "H.265 / HEVC"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/mp4v-es" -> "MPEG-4"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/opus" -> "Opus"
        "audio/flac" -> "FLAC"
        "audio/vorbis" -> "Vorbis"
        "audio/ac3" -> "Dolby Digital (AC-3)"
        "audio/eac3" -> "Dolby Digital+ (E-AC-3)"
        "audio/raw" -> "PCM"
        "application/x-subrip" -> "SRT"
        "text/vtt" -> "WebVTT"
        else -> mime.substringAfter('/').uppercase(Locale.US)
    }

    private fun formatBitrate(bps: Long): String {
        return if (bps >= 1_000_000L) {
            String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
        } else {
            "${bps / 1_000L} kbps"
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun computeSha256(file: File): String {
    return runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("—")
}

data class ScannedMediaFile(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

data class DuplicateGroup(
    val sha256: String,
    val sizeBytes: Long,
    val files: List<ScannedMediaFile>
) {
    val reclaimableBytes: Long get() = sizeBytes * (files.size - 1).coerceAtLeast(0)
}

data class StorageScanResult(
    val duplicates: List<DuplicateGroup>,
    val largeFiles: List<ScannedMediaFile>
)

object DuplicateAndLargeScanner {

    private const val PARTIAL_HASH_BYTES = 64 * 1024
    private const val LARGE_FILE_THRESHOLD = 50L * 1024L * 1024L // 50 MB

    suspend fun scanMedia(
        videos: List<VideoItem>,
        audios: List<AudioItem>,
        onProgress: (Float) -> Unit
    ): StorageScanResult = withContext(Dispatchers.IO) {
        val all = buildList {
            videos.forEach { v ->
                val f = File(v.path)
                if (f.exists() && f.isFile) {
                    add(ScannedMediaFile(v.path, f.name, f.length(), isVideo = true))
                }
            }
            audios.forEach { a ->
                val f = File(a.path)
                if (f.exists() && f.isFile) {
                    add(ScannedMediaFile(a.path, f.name, f.length(), isVideo = false))
                }
            }
        }.distinctBy { it.path }

        val largeFiles = all
            .filter { it.sizeBytes >= LARGE_FILE_THRESHOLD }
            .sortedByDescending { it.sizeBytes }

        // Stage 1: Group strictly by exact byte size
        val sizeCandidates = all
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size >= 2 }

        val partialGroups = mutableListOf<List<ScannedMediaFile>>()
        val stage1Total = sizeCandidates.sumOf { it.size }.coerceAtLeast(1)
        var done1 = 0
        for (group in sizeCandidates) {
            val byPartial = group.groupBy { f ->
                done1++
                onProgress((done1.toFloat() / stage1Total.toFloat()) * 0.45f)
                partialHash(File(f.path), f.sizeBytes)
            }
            byPartial.values.filter { it.size >= 2 }.forEach { partialGroups.add(it) }
        }

        // Stage 3: Full SHA-256 verification for 100% exact duplicate confidence
        val stage3Total = partialGroups.sumOf { it.size }.coerceAtLeast(1)
        var done3 = 0
        val duplicates = mutableListOf<DuplicateGroup>()
        for (group in partialGroups) {
            val byFull = group.groupBy { f ->
                done3++
                onProgress(0.45f + (done3.toFloat() / stage3Total.toFloat()) * 0.55f)
                computeSha256(File(f.path))
            }
            byFull.forEach { (hash, files) ->
                if (hash != "—" && files.size >= 2) {
                    duplicates.add(
                        DuplicateGroup(
                            sha256 = hash,
                            sizeBytes = files.first().sizeBytes,
                            files = files
                        )
                    )
                }
            }
        }

        onProgress(1f)
        StorageScanResult(
            duplicates = duplicates.sortedByDescending { it.reclaimableBytes },
            largeFiles = largeFiles
        )
    }

    suspend fun deleteMediaFiles(context: Context, files: List<ScannedMediaFile>): Int =
        withContext(Dispatchers.IO) {
            val resolver = context.applicationContext.contentResolver
            var deleted = 0
            for (item in files) {
                val f = File(item.path)
                val removedDisk = if (f.exists()) f.delete() else true
                val uris = if (item.isVideo) {
                    listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaStore.Files.getContentUri("external"))
                } else {
                    listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, MediaStore.Files.getContentUri("external"))
                }
                for (u in uris) {
                    runCatching {
                        resolver.delete(u, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(item.path))
                    }
                }
                if (removedDisk) deleted++
            }
            deleted
        }

    private fun partialHash(file: File, size: Long): String {
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(size.toString().toByteArray())
            val buf = ByteArray(PARTIAL_HASH_BYTES)
            RandomAccessFile(file, "r").use { raf ->
                val headRead = raf.read(buf)
                if (headRead > 0) md.update(buf, 0, headRead)
                if (size > PARTIAL_HASH_BYTES) {
                    val tailPos = (size - PARTIAL_HASH_BYTES).coerceAtLeast(0L)
                    raf.seek(tailPos)
                    val tailRead = raf.read(buf)
                    if (tailRead > 0) md.update(buf, 0, tailRead)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault(file.absolutePath)
    }
}
