package com.vidmax.player.tools

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.GetAudio
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Parse
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Converts video or audio files to real CBR MP3 files using Android MediaExtractor +
 * MediaCodec for decoding and the open-source pure-Java LAME encoder (`de.sciss:jump3r`).
 *
 * On Android 10+ (API 29+), writes directly into public `MediaStore.Audio.Media`
 * (`Music/VidMax MP3/`) so the MP3 is immediately visible in File Managers and playable
 * by any music app even without All Files Access.
 *
 * Uses `de.sciss.jump3r.mp3.Lame` directly (bypassing `lowlevel.LameEncoder`, which
 * depends on `javax.sound` APIs unavailable on Android).
 */
object VideoToMp3Converter {

    sealed class ConvertResult {
        data class Success(
            val outputFile: File?,
            val outputUri: Uri?,
            val displayName: String,
            val displayPath: String,
            val sizeBytes: Long,
            val copiedDirectly: Boolean
        ) : ConvertResult()
        data class Error(val message: String) : ConvertResult()
        data object Cancelled : ConvertResult()
    }

    private fun getLegacyOutputDir(context: Context): File {
        val publicMusic = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        val dir = File(publicMusic, "VidMax MP3")
        if (!dir.exists()) dir.mkdirs()
        return if (dir.exists() && dir.canWrite()) {
            dir
        } else {
            val fallback = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "VidMax MP3"
            )
            if (!fallback.exists()) fallback.mkdirs()
            fallback
        }
    }

    suspend fun convert(
        context: Context,
        inputPath: String? = null,
        inputUri: Uri? = null,
        outputBaseName: String,
        bitrateKbps: Int = 192,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): ConvertResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val extractor = MediaExtractor()
        var legacyOutFile: File? = null
        var mediaStoreUri: Uri? = null
        var succeeded = false
        var copiedDirectly = false

        try {
            when {
                !inputPath.isNullOrBlank() -> extractor.setDataSource(inputPath)
                inputUri != null -> extractor.setDataSource(appContext, inputUri, null)
                else -> return@withContext ConvertResult.Error("No input file selected")
            }

            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                return@withContext ConvertResult.Error("No audio track found in this file")
            }

            val mime = trackFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                1L
            }
            val cleanBase = sanitizeFileName(
                outputBaseName.removeSuffix(".mp3").removeSuffix(".MP3").ifBlank { "extracted_audio" }
            )
            extractor.selectTrack(audioTrackIndex)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, "$cleanBase.mp3")
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.TITLE, cleanBase)
                    put(MediaStore.Audio.Media.ARTIST, "VidMax MP3")
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/VidMax MP3/")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val inserted = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ConvertResult.Error("Failed to create audio file in Music/VidMax MP3")
                mediaStoreUri = inserted

                val outStream = resolver.openOutputStream(inserted, "w")
                    ?: return@withContext ConvertResult.Error("Cannot open output stream for MP3")

                val ok = if (mime.equals("audio/mpeg", ignoreCase = true)) {
                    copiedDirectly = true
                    copyMp3TrackDirectly(extractor, outStream, durationUs, onProgress, isCancelled)
                } else {
                    decodeAndEncodeWithLame(
                        extractor = extractor,
                        inputFormat = trackFormat,
                        mime = mime,
                        durationUs = durationUs,
                        title = cleanBase,
                        bitrateKbps = bitrateKbps,
                        outputStream = outStream,
                        onProgress = onProgress,
                        isCancelled = isCancelled
                    )
                }
                if (!ok) {
                    return@withContext ConvertResult.Cancelled
                }

                val publishValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(inserted, publishValues, null, null)

                var resolvedPath: String? = null
                var finalDisplayName = "$cleanBase.mp3"
                var finalSize = 0L
                runCatching {
                    resolver.query(
                        inserted,
                        arrayOf(
                            MediaStore.Audio.Media.DATA,
                            MediaStore.Audio.Media.DISPLAY_NAME,
                            MediaStore.Audio.Media.SIZE
                        ),
                        null,
                        null,
                        null
                    )?.use { c ->
                        if (c.moveToFirst()) {
                            val dataIdx = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                            val nameIdx = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                            val sizeIdx = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
                            if (dataIdx >= 0 && !c.isNull(dataIdx)) resolvedPath = c.getString(dataIdx)
                            if (nameIdx >= 0 && !c.isNull(nameIdx)) finalDisplayName = c.getString(nameIdx)
                            if (sizeIdx >= 0 && !c.isNull(sizeIdx)) finalSize = c.getLong(sizeIdx)
                        }
                    }
                }

                val outputFile = resolvedPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                if (finalSize <= 0L && outputFile != null) {
                    finalSize = runCatching { outputFile.length() }.getOrDefault(0L)
                }
                if (outputFile != null) {
                    val scanDone = CompletableDeferred<Unit>()
                    runCatching {
                        MediaScannerConnection.scanFile(
                            appContext,
                            arrayOf(outputFile.absolutePath),
                            arrayOf("audio/mpeg")
                        ) { _, _ -> scanDone.complete(Unit) }
                    }.onFailure { scanDone.complete(Unit) }
                    withTimeoutOrNull(1500L) { scanDone.await() }
                }

                succeeded = true
                onProgress(1f)
                ConvertResult.Success(
                    outputFile = outputFile,
                    outputUri = inserted,
                    displayName = finalDisplayName,
                    displayPath = "Music/VidMax MP3/$finalDisplayName",
                    sizeBytes = finalSize,
                    copiedDirectly = copiedDirectly
                )
            } else {
                val destination = uniqueDestinationFile(getLegacyOutputDir(appContext), "$cleanBase.mp3")
                legacyOutFile = destination
                val outStream = FileOutputStream(destination)

                val ok = if (mime.equals("audio/mpeg", ignoreCase = true)) {
                    copiedDirectly = true
                    copyMp3TrackDirectly(extractor, outStream, durationUs, onProgress, isCancelled)
                } else {
                    decodeAndEncodeWithLame(
                        extractor = extractor,
                        inputFormat = trackFormat,
                        mime = mime,
                        durationUs = durationUs,
                        title = cleanBase,
                        bitrateKbps = bitrateKbps,
                        outputStream = outStream,
                        onProgress = onProgress,
                        isCancelled = isCancelled
                    )
                }
                if (!ok) {
                    return@withContext ConvertResult.Cancelled
                }

                val scannedUriDeferred = CompletableDeferred<Uri?>()
                runCatching {
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(destination.absolutePath),
                        arrayOf("audio/mpeg")
                    ) { _, uri -> scannedUriDeferred.complete(uri) }
                }.onFailure { scannedUriDeferred.complete(null) }
                val scannedUri = withTimeoutOrNull(2500L) { scannedUriDeferred.await() }

                succeeded = true
                onProgress(1f)
                ConvertResult.Success(
                    outputFile = destination,
                    outputUri = scannedUri,
                    displayName = destination.name,
                    displayPath = "Music/VidMax MP3/${destination.name}",
                    sizeBytes = destination.length(),
                    copiedDirectly = copiedDirectly
                )
            }
        } catch (e: Exception) {
            if (isCancelled()) {
                ConvertResult.Cancelled
            } else {
                ConvertResult.Error(e.message ?: "MP3 conversion failed")
            }
        } finally {
            if (!succeeded) {
                runCatching { legacyOutFile?.delete() }
                mediaStoreUri?.let { uri ->
                    runCatching { appContext.contentResolver.delete(uri, null, null) }
                }
            }
            runCatching { extractor.release() }
        }
    }

    private fun copyMp3TrackDirectly(
        extractor: MediaExtractor,
        outputStream: OutputStream,
        durationUs: Long,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): Boolean {
        val readBuf = ByteBuffer.allocate(256 * 1024)
        val scratch = ByteArray(256 * 1024)
        var lastEmit = 0L
        BufferedOutputStream(outputStream, 64 * 1024).use { bos ->
            while (true) {
                if (isCancelled()) return false
                readBuf.clear()
                val size = extractor.readSampleData(readBuf, 0)
                if (size < 0) break
                readBuf.position(0)
                readBuf.get(scratch, 0, size)
                bos.write(scratch, 0, size)
                val pts = extractor.sampleTime
                val now = System.currentTimeMillis()
                if (pts >= 0L && now - lastEmit >= 80L) {
                    lastEmit = now
                    onProgress((pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f))
                }
                extractor.advance()
            }
            bos.flush()
        }
        return true
    }

    private fun decodeAndEncodeWithLame(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        mime: String,
        durationUs: Long,
        title: String,
        bitrateKbps: Int,
        outputStream: OutputStream,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean
    ): Boolean {
        val codec = MediaCodec.createDecoderByType(mime)
        var lame: Lame? = null
        var gfp: LameGlobalFlags? = null
        var outCh = 2
        var inputChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        } else 2
        var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
        } else 44100

        var leftBuf = IntArray(8192)
        var rightBuf = IntArray(8192)
        var mp3Buf = ByteArray(16384)
        var shortPcmBuf = ShortArray(8192)

        try {
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            BufferedOutputStream(outputStream, 64 * 1024).use { bos ->
                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var lastEmit = 0L

                fun ensureLameInitialized() {
                    if (gfp != null) return
                    val wired = createWiredLame(
                        sampleRate = sampleRate,
                        channels = minOf(inputChannels, 2),
                        bitrateKbps = bitrateKbps,
                        title = title
                    )
                    lame = wired.first
                    gfp = wired.second
                    outCh = minOf(inputChannels, 2)
                }

                while (!sawOutputEos) {
                    if (isCancelled()) return false

                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                inBuf.clear()
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime.coerceAtLeast(0L), 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                inputChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                        outIdx >= 0 -> {
                            if (bufferInfo.size > 0) {
                                // Wait until first decoded frame so HE-AAC / SBR output format is final.
                                ensureLameInitialized()
                                val activeLame = lame
                                val activeGfp = gfp
                                val outBuf = codec.getOutputBuffer(outIdx)
                                if (outBuf != null && activeLame != null && activeGfp != null) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                    val totalShorts = shorts.remaining()
                                    if (shortPcmBuf.size < totalShorts) shortPcmBuf = ShortArray(totalShorts)
                                    shorts.get(shortPcmBuf, 0, totalShorts)

                                    val frames = totalShorts / inputChannels
                                    if (frames > 0) {
                                        if (leftBuf.size < frames) leftBuf = IntArray(frames)
                                        if (rightBuf.size < frames) rightBuf = IntArray(frames)
                                        val neededMp3 = (1.25 * frames + 7200).toInt()
                                        if (mp3Buf.size < neededMp3) mp3Buf = ByteArray(neededMp3)

                                        // CRITICAL: LAME lame_encode_buffer_int expects full 32-bit left-aligned PCM.
                                        if (outCh == 1) {
                                            for (i in 0 until frames) {
                                                leftBuf[i] = shortPcmBuf[i * inputChannels].toInt() shl 16
                                            }
                                            val encoded = activeLame.lame_encode_buffer_int(activeGfp, leftBuf, leftBuf, frames, mp3Buf, 0, mp3Buf.size)
                                            if (encoded > 0) bos.write(mp3Buf, 0, encoded)
                                        } else {
                                            for (i in 0 until frames) {
                                                val base = i * inputChannels
                                                leftBuf[i] = shortPcmBuf[base].toInt() shl 16
                                                rightBuf[i] = shortPcmBuf[base + 1].toInt() shl 16
                                            }
                                            val encoded = activeLame.lame_encode_buffer_int(activeGfp, leftBuf, rightBuf, frames, mp3Buf, 0, mp3Buf.size)
                                            if (encoded > 0) bos.write(mp3Buf, 0, encoded)
                                        }
                                    }
                                }
                            }
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 80L && bufferInfo.presentationTimeUs >= 0L) {
                                lastEmit = now
                                onProgress((bufferInfo.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f))
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                        }
                    }
                }

                val activeLame = lame
                val activeGfp = gfp
                if (activeLame != null && activeGfp != null) {
                    val flushed = activeLame.lame_encode_flush(activeGfp, mp3Buf, 0, mp3Buf.size)
                    if (flushed > 0) bos.write(mp3Buf, 0, flushed)
                }
                bos.flush()
            }
            return true
        } finally {
            val activeLame = lame
            val activeGfp = gfp
            if (activeLame != null && activeGfp != null) {
                runCatching { activeLame.lame_close(activeGfp) }
            }
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    /** Wires the 13 jump3r LAME modules directly without touching javax.sound. */
    private fun createWiredLame(
        sampleRate: Int,
        channels: Int,
        bitrateKbps: Int,
        title: String
    ): Pair<Lame, LameGlobalFlags> {
        val lame = Lame()
        val ga = GainAnalysis()
        val bs = BitStream()
        val p = Presets()
        val qupvt = QuantizePVT()
        val qu = Quantize()
        val vbr = VBRTag()
        val ver = Version()
        val id3 = ID3Tag()
        val rv = Reservoir()
        val tak = Takehiro()
        val gaud = GetAudio()
        val parse = Parse()
        val mpg = MPGLib()
        val intf = Interface()
        val common = Common()

        lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        p.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        gaud.setModules(parse, mpg)
        parse.setModules(ver, id3, p)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)

        val gfp = lame.lame_init()
        gfp.num_channels = channels
        gfp.in_samplerate = sampleRate
        gfp.out_samplerate = sampleRate
        gfp.mode = if (channels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        gfp.VBR = VbrMode.vbr_off
        gfp.brate = if (sampleRate < 32000 && bitrateKbps > 160) 160 else bitrateKbps
        gfp.quality = 5

        id3.id3tag_init(gfp)
        id3.id3tag_add_v2(gfp)
        gfp.write_id3tag_automatic = true
        id3.id3tag_set_title(gfp, title)
        id3.id3tag_set_comment(gfp, "Converted with VidMax")

        val rc = lame.lame_init_params(gfp)
        require(rc >= 0) { "LAME init failed ($rc)" }
        return lame to gfp
    }
}
