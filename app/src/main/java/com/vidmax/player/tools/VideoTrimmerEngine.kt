package com.vidmax.player.tools

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Lossless keyframe-aligned Video Trimmer and Mute Video engines built directly on
 * Android MediaExtractor + MediaMuxer (no re-encoding, preserves original quality).
 */
object VideoTrimmerEngine {

    sealed class ProcessResult {
        data class Success(val outputFile: File) : ProcessResult()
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
            val fallback = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir, "VidMax")
            if (!fallback.exists()) fallback.mkdirs()
            fallback
        }
    }

    suspend fun trimVideo(
        context: Context,
        inputPath: String,
        startMs: Long,
        endMs: Long,
        outputFile: File,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult = withContext(Dispatchers.IO) {
        remuxVideo(
            context = context,
            inputPath = inputPath,
            outputFile = outputFile,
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
        outputFile: File,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult = withContext(Dispatchers.IO) {
        remuxVideo(
            context = context,
            inputPath = inputPath,
            outputFile = outputFile,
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

    private fun remuxVideo(
        context: Context,
        inputPath: String,
        outputFile: File,
        includeAudio: Boolean,
        startUs: Long,
        endUs: Long,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ProcessResult {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var success = false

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

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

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
                // Anchor base timestamp at the first video sync frame when available.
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
                    // Wait until video track finishes past endUs; skip samples past range.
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
                    onProgress((adjustedPts.toFloat() / spanUs.toFloat()).coerceIn(0f, 0.99f))
                }
                extractor.advance()
            }

            MediaScannerConnection.scanFile(
                context.applicationContext,
                arrayOf(outputFile.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            onProgress(1f)
            success = true
            return ProcessResult.Success(outputFile)
        } catch (e: Exception) {
            return if (isCancelled()) {
                ProcessResult.Cancelled
            } else {
                ProcessResult.Error(e.message ?: "Video processing failed")
            }
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            if (!success) {
                runCatching { outputFile.delete() }
            }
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
