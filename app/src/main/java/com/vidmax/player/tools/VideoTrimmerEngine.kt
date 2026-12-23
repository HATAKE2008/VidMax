package com.vidmax.player.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Lossless keyframe-aligned Video Trimmer and Mute Video engines built directly on
 * Android MediaExtractor + MediaMuxer (no re-encoding, preserves original quality).
 *
 * On Android 10+ (API 29+), publishes finished MP4s via `MediaStore.Video.Media`
 * into `Movies/VidMax/` so they are visible everywhere without All Files Access.
 */
object VideoTrimmerEngine {

    sealed class ProcessResult {
        data class Success(
            val outputFile: File?,
            val outputUri: Uri?,
            val displayName: String,
            val displayPath: String,
            val sizeBytes: Long
        ) : ProcessResult()
        data class Error(val message: String) : ProcessResult()
        data object Cancelled : ProcessResult()
    }

    fun getEditedVideosDir(context: Context): File {
        val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val dir = File(movies, "VidMax")
        if (!dir.exists()) dir.mkdirs()
        return if (dir.exists() && dir.canWrite()) {
            dir
        } else {
            val fallback = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
                "VidMax"
            )
            if (!fallback.exists()) fallback.mkdirs()
            fallback
        }
    }

    suspend fun trimVideo(
        context: Context,
        inputPath: String,
        startMs: Long,
        endMs: Long,
        outputBaseName: String,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult = withContext(Dispatchers.IO) {
        remuxVideo(
            context = context,
            inputPath = inputPath,
            outputBaseName = outputBaseName,
            includeAudio = true,
            startUs = (startMs.coerceAtLeast(0L)) * 1000L,
            endUs = if (endMs > startMs) endMs * 1000L else Long.MAX_VALUE,
            onProgress = onProgress,
            isCancelled = isCancelled
        )
    }

    suspend fun muteVideo(
        context: Context,
        inputPath: String,
        outputBaseName: String,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult = withContext(Dispatchers.IO) {
        remuxVideo(
            context = context,
            inputPath = inputPath,
            outputBaseName = outputBaseName,
            includeAudio = false,
            startUs = 0L,
            endUs = Long.MAX_VALUE,
            onProgress = onProgress,
            isCancelled = isCancelled
        )
    }

    suspend fun extractPreviewThumbnails(
        inputPath: String,
        durationMs: Long,
        count: Int = 6
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val mmr = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            mmr.setDataSource(inputPath)
            val stepUs = (durationMs * 1000L) / count
            for (i in 0 until count) {
                val timeUs = (i * stepUs + stepUs / 2L).coerceAtMost(durationMs * 1000L)
                val frame = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                val targetW = 140
                val targetH = ((frame.height.toFloat() / frame.width.coerceAtLeast(1)) * targetW).toInt().coerceAtLeast(60)
                val scaled = Bitmap.createScaledBitmap(frame, targetW, targetH, true)
                if (scaled !== frame) frame.recycle()
                frames.add(scaled)
            }
        } catch (_: Exception) {
            // Return whatever frames were extracted
        } finally {
            runCatching { mmr.release() }
        }
        frames
    }

    private suspend fun remuxVideo(
        context: Context,
        inputPath: String,
        outputBaseName: String,
        includeAudio: Boolean,
        startUs: Long,
        endUs: Long,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult {
        val appContext = context.applicationContext
        val cleanBase = sanitizeFileName(
            outputBaseName.removeSuffix(".mp4").removeSuffix(".MP4").ifBlank { "vidmax_edit" }
        )
        val useMediaStore = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val targetFile = if (useMediaStore) {
            File(appContext.cacheDir, "vidmax_edit_${System.currentTimeMillis()}.mp4")
        } else {
            uniqueDestinationFile(getEditedVideosDir(appContext), "$cleanBase.mp4")
        }

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var remuxOk = false
        var publishedOk = false

        try {
            extractor.setDataSource(inputPath)
            val trackMap = mutableMapOf<Int, Int>()
            var videoTrackSrc = -1
            var durationUs = 1L
            var maxBufferSize = 1024 * 1024

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                val isVideo = mime.startsWith("video/")
                val isAudio = mime.startsWith("audio/")
                if (isVideo && videoTrackSrc < 0) videoTrackSrc = i
                if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                    durationUs = maxOf(durationUs, fmt.getLong(MediaFormat.KEY_DURATION))
                }
                if (isVideo || (includeAudio && isAudio)) {
                    if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                    extractor.selectTrack(i)
                    trackMap[i] = -1
                }
            }

            if (trackMap.isEmpty()) {
                return ProcessResult.Error("No compatible video track found")
            }

            muxer = MediaMuxer(targetFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val rotation = readVideoRotation(inputPath)
            if (rotation != 0) {
                runCatching { muxer.setOrientationHint(rotation) }
            }

            for (srcIdx in trackMap.keys) {
                val fmt = extractor.getTrackFormat(srcIdx)
                trackMap[srcIdx] = muxer.addTrack(fmt)
            }
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceIn(256 * 1024, 4 * 1024 * 1024))
            val info = MediaCodec.BufferInfo()
            val spanUs = ((if (endUs < Long.MAX_VALUE) endUs else durationUs) - startUs).coerceAtLeast(1L)

            var basePtsUs = -1L
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                if (videoTrackSrc >= 0) {
                    val sampleTrack = extractor.sampleTrackIndex
                    if (sampleTrack >= 0) {
                        basePtsUs = extractor.sampleTime.coerceAtLeast(0L)
                    }
                }
            }

            var lastEmit = 0L
            while (true) {
                if (isCancelled()) {
                    return ProcessResult.Cancelled
                }
                val srcTrack = extractor.sampleTrackIndex
                if (srcTrack < 0) break

                val dstTrack = trackMap[srcTrack]
                if (dstTrack == null || dstTrack < 0) {
                    extractor.advance()
                    continue
                }

                val pts = extractor.sampleTime
                if (pts < 0L) break
                if (endUs < Long.MAX_VALUE && pts > endUs) {
                    if (srcTrack == videoTrackSrc || trackMap.size == 1) break
                    extractor.advance()
                    continue
                }

                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                if (basePtsUs < 0L) basePtsUs = pts
                val adjustedPts = (pts - basePtsUs).coerceAtLeast(0L)

                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = adjustedPts
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)

                val now = System.currentTimeMillis()
                if (now - lastEmit >= 80L) {
                    lastEmit = now
                    onProgress((adjustedPts.toFloat() / spanUs.toFloat()).coerceIn(0f, 0.96f))
                }
                extractor.advance()
            }

            remuxOk = true
        } catch (e: Exception) {
            return if (isCancelled()) {
                ProcessResult.Cancelled
            } else {
                ProcessResult.Error(e.message ?: "Video processing failed")
            }
        } finally {
            // CRITICAL: Stop and release MediaMuxer BEFORE copying into MediaStore
            // so the MP4 moov atom is finalized.
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            muxer = null
            runCatching { extractor.release() }
            if (!remuxOk) {
                runCatching { targetFile.delete() }
            }
        }

        return if (useMediaStore) {
            var insertedUri: Uri? = null
            try {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "$cleanBase.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.TITLE, cleanBase)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VidMax/")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Failed to create video file in Movies/VidMax")
                insertedUri = uri

                val outStream = resolver.openOutputStream(uri, "w")
                    ?: error("Failed to open video output stream")
                FileInputStream(targetFile).use { input ->
                    outStream.use { output ->
                        input.copyTo(output, 128 * 1024)
                        output.flush()
                    }
                }
                resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }, null, null)

                var resolvedPath: String? = null
                var finalDisplayName = "$cleanBase.mp4"
                var finalSize = targetFile.length()
                runCatching {
                    resolver.query(
                        uri,
                        arrayOf(
                            MediaStore.Video.Media.DATA,
                            MediaStore.Video.Media.DISPLAY_NAME,
                            MediaStore.Video.Media.SIZE
                        ),
                        null,
                        null,
                        null
                    )?.use { c ->
                        if (c.moveToFirst()) {
                            val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                            val nameIdx = c.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                            val sizeIdx = c.getColumnIndex(MediaStore.Video.Media.SIZE)
                            if (dataIdx >= 0 && !c.isNull(dataIdx)) resolvedPath = c.getString(dataIdx)
                            if (nameIdx >= 0 && !c.isNull(nameIdx)) finalDisplayName = c.getString(nameIdx)
                            if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                                val sz = c.getLong(sizeIdx)
                                if (sz > 0L) finalSize = sz
                            }
                        }
                    }
                }
                val outFile = resolvedPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                if (outFile != null) {
                    val scanDone = CompletableDeferred<Unit>()
                    runCatching {
                        MediaScannerConnection.scanFile(
                            appContext,
                            arrayOf(outFile.absolutePath),
                            arrayOf("video/mp4")
                        ) { _, _ -> scanDone.complete(Unit) }
                    }.onFailure { scanDone.complete(Unit) }
                    withTimeoutOrNull(1500L) { scanDone.await() }
                }
                publishedOk = true
                onProgress(1f)
                ProcessResult.Success(
                    outputFile = outFile,
                    outputUri = uri,
                    displayName = finalDisplayName,
                    displayPath = "Movies/VidMax/$finalDisplayName",
                    sizeBytes = finalSize
                )
            } catch (e: Exception) {
                if (!publishedOk) {
                    insertedUri?.let { runCatching { appContext.contentResolver.delete(it, null, null) } }
                }
                ProcessResult.Error(e.message ?: "Failed to save video")
            } finally {
                runCatching { targetFile.delete() }
            }
        } else {
            val scanDone = CompletableDeferred<Uri?>()
            runCatching {
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf("video/mp4")
                ) { _, uri -> scanDone.complete(uri) }
            }.onFailure { scanDone.complete(null) }
            val scannedUri = withTimeoutOrNull(2500L) { scanDone.await() }
            onProgress(1f)
            ProcessResult.Success(
                outputFile = targetFile,
                outputUri = scannedUri,
                displayName = targetFile.name,
                displayPath = "Movies/VidMax/${targetFile.name}",
                sizeBytes = targetFile.length()
            )
        }
    }

    private fun readVideoRotation(path: String): Int {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(path)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { mmr.release() }
        }
    }
}
