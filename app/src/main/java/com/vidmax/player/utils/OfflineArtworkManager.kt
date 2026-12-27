package com.vidmax.player.utils

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified offline audio artwork & metadata helper:
 * 1. Center-crops and compresses cover thumbnails to clean 1:1 JPEGs.
 * 2. Embeds iTunes-compatible `©nam`, `©ART`, `©alb`, and `covr` atoms directly into
 *    MP4/M4A files while shifting `stco`/`co64`/`tfhd` offsets safely.
 * 3. Maintains a persistent SHA-1 disk cache (`filesDir/downloaded_covers`) plus memory
 *    LRU cache and MediaStore/folder fallback lookup so downloaded tracks always show art.
 */
object OfflineArtworkManager {

    private const val COVER_DIR_NAME = "downloaded_covers"
    private const val MAX_MEMORY_BYTES = 16 * 1024 * 1024
    private const val STREAM_CHUNK_BYTES = 32 * 1024
    private val FOLDER_COVER_NAMES = listOf("cover.jpg", "folder.jpg", "album.jpg", "cover.png", "folder.png")
    private val MOOV_CONTAINERS = setOf("trak", "mdia", "minf", "stbl")

    private val memoryCache = object : LruCache<String, ByteArray>(MAX_MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }
    private val missingPaths = ConcurrentHashMap.newKeySet<String>()

    fun peekMemory(path: String): ByteArray? {
        if (path.isBlank()) return null
        return memoryCache.get(path)
    }

    fun normalizeCoverJpeg(rawBytes: ByteArray, maxSide: Int = 720): ByteArray? {
        if (rawBytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sampleSize = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest > maxSide * 2) {
                while (longest / (sampleSize * 2) >= maxSide) {
                    sampleSize *= 2
                }
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                ?: return@runCatching null

            val side = minOf(decoded.width, decoded.height)
            val cropX = (decoded.width - side) / 2
            val cropY = (decoded.height - side) / 2
            val square = if (decoded.width != decoded.height && side > 0) {
                Bitmap.createBitmap(decoded, cropX, cropY, side, side)
            } else {
                decoded
            }
            val finalBmp = if (square.width > maxSide) {
                Bitmap.createScaledBitmap(square, maxSide, maxSide, true)
            } else {
                square
            }

            val out = ByteArrayOutputStream()
            val ok = finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, out)

            if (finalBmp !== square && finalBmp !== decoded) finalBmp.recycle()
            if (square !== decoded) square.recycle()
            decoded.recycle()

            if (ok && out.size() > 0) out.toByteArray() else null
        }.getOrNull()
    }

    fun saveDownloadedCover(
        context: Context,
        filePath: String?,
        fileName: String,
        title: String,
        jpegBytes: ByteArray,
    ) {
        if (jpegBytes.isEmpty()) return
        runCatching {
            val dir = File(context.applicationContext.filesDir, COVER_DIR_NAME).apply {
                if (!exists()) mkdirs()
            }
            val keys = buildList {
                add("name:${fileName.lowercase(Locale.US)}")
                val baseNoExt = fileName.substringBeforeLast('.').trim()
                if (baseNoExt.isNotBlank()) add("name:${baseNoExt.lowercase(Locale.US)}")
                val cleanTitle = title.trim()
                if (cleanTitle.isNotBlank()) add("title:${cleanTitle.lowercase(Locale.US)}")
                if (!filePath.isNullOrBlank()) {
                    add("path:$filePath")
                    val f = File(filePath)
                    add("name:${f.name.lowercase(Locale.US)}")
                    if (f.nameWithoutExtension.isNotBlank()) {
                        add("name:${f.nameWithoutExtension.lowercase(Locale.US)}")
                    }
                    memoryCache.put(filePath, jpegBytes)
                    missingPaths.remove(filePath)
                }
            }.distinct()

            for (key in keys) {
                val target = File(dir, sha1Hex(key))
                target.writeBytes(jpegBytes)
            }
            missingPaths.clear()
        }
    }

    fun invalidatePath(path: String) {
        if (path.isBlank()) return
        memoryCache.remove(path)
        missingPaths.remove(path)
    }

    suspend fun getArtwork(
        context: Context,
        path: String,
        audioId: Long = -1L,
        title: String? = null,
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        memoryCache.get(path)?.let { return@withContext it }
        if (path in missingPaths) return@withContext null

        val appCtx = context.applicationContext

        // 1. Check persistent downloaded cover cache
        val cachedCover = lookupDiskCover(appCtx, path, title)
        if (cachedCover != null && cachedCover.isNotEmpty()) {
            memoryCache.put(path, cachedCover)
            return@withContext cachedCover
        }

        // 2. Check embedded picture via MediaMetadataRetriever
        val embedded = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                val uri = if (path.startsWith("/")) Uri.fromFile(File(path)) else Uri.parse(path)
                retriever.setDataSource(appCtx, uri)
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        if (embedded != null && embedded.isNotEmpty()) {
            memoryCache.put(path, embedded)
            return@withContext embedded
        }

        // 3. Check MediaStore thumbnail (API 29+) and album art URI fallback
        val mediaStoreArt = lookupMediaStoreArt(appCtx, path, audioId)
        if (mediaStoreArt != null && mediaStoreArt.isNotEmpty()) {
            memoryCache.put(path, mediaStoreArt)
            return@withContext mediaStoreArt
        }

        // 4. Check folder cover image fallback (cover.jpg / folder.jpg / album.jpg)
        val folderArt = lookupFolderCover(path)
        if (folderArt != null && folderArt.isNotEmpty()) {
            memoryCache.put(path, folderArt)
            return@withContext folderArt
        }

        missingPaths.add(path)
        null
    }

    private fun lookupDiskCover(context: Context, path: String, title: String?): ByteArray? {
        val dir = File(context.filesDir, COVER_DIR_NAME)
        if (!dir.exists()) return null
        val file = runCatching { File(path) }.getOrNull()
        val candidates = buildList {
            add("path:$path")
            if (file != null) {
                add("name:${file.name.lowercase(Locale.US)}")
                val base = file.nameWithoutExtension.trim()
                if (base.isNotBlank()) add("name:${base.lowercase(Locale.US)}")
            }
            if (!title.isNullOrBlank()) {
                add("title:${title.trim().lowercase(Locale.US)}")
            }
        }.distinct()

        for (key in candidates) {
            val f = File(dir, sha1Hex(key))
            if (f.exists() && f.length() > 0L) {
                val bytes = runCatching { f.readBytes() }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) return bytes
            }
        }
        return null
    }

    private fun lookupMediaStoreArt(context: Context, path: String, audioIdHint: Long): ByteArray? {
        val resolver = context.contentResolver
        var resolvedId = audioIdHint
        var albumId = -1L

        if (resolvedId <= 0L || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching {
                resolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.ALBUM_ID),
                    "${MediaStore.Audio.Media.DATA}=?",
                    arrayOf(path),
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        if (resolvedId <= 0L) resolvedId = c.getLong(0)
                        albumId = c.getLong(1)
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && resolvedId > 0L) {
            val thumbBytes = runCatching {
                val itemUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, resolvedId)
                val bmp = resolver.loadThumbnail(itemUri, Size(320, 320), null)
                val out = ByteArrayOutputStream()
                val ok = bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                bmp.recycle()
                if (ok && out.size() > 0) out.toByteArray() else null
            }.getOrNull()
            if (thumbBytes != null) return thumbBytes
        }

        if (albumId <= 0L && resolvedId > 0L) {
            runCatching {
                resolver.query(
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, resolvedId),
                    arrayOf(MediaStore.Audio.Media.ALBUM_ID),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) albumId = c.getLong(0)
                }
            }
        }

        if (albumId > 0L) {
            val artUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId,
            )
            val bytes = runCatching {
                resolver.openInputStream(artUri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }
        return null
    }

    private fun lookupFolderCover(path: String): ByteArray? {
        if (!path.startsWith("/")) return null
        val parent = runCatching { File(path).parentFile }.getOrNull() ?: return null
        if (!parent.exists() || !parent.isDirectory) return null
        for (name in FOLDER_COVER_NAMES) {
            val candidate = File(parent, name)
            if (candidate.exists() && candidate.length() in 1L..(3L * 1024L * 1024L)) {
                val bytes = runCatching { candidate.readBytes() }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) return bytes
            }
        }
        return null
    }

    private fun sha1Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    // -------------------------------------------------------------------------
    // Pure-Kotlin MP4 / M4A Metadata & Cover Art Atom Embedder
    // -------------------------------------------------------------------------

    fun embedM4aMetadataAndCover(
        audioFile: File,
        title: String,
        artist: String,
        album: String,
        coverJpeg: ByteArray?,
    ): Boolean {
        if (!audioFile.exists() || audioFile.length() < 16L) return false
        val taggedFile = File(audioFile.parentFile ?: return false, "${audioFile.name}.tagged")
        val ok = runCatching {
            val fileLen = audioFile.length()
            RandomAccessFile(audioFile, "r").use { raf ->
                var offset = 0L
                var moovStart = -1L
                var moovSize = -1L
                var moovHeaderSize = 8
                var seenMdat = false
                var seenMdatBeforeMoov = false

                // First pass: locate `ftyp` / `moov` and verify valid ISO BMFF layout
                while (offset + 8L <= fileLen) {
                    val hdr = readBoxHeader(raf, offset, fileLen) ?: return@runCatching false
                    if (offset == 0L && hdr.type != "ftyp") return@runCatching false
                    if (hdr.type == "mdat") seenMdat = true
                    if (hdr.type == "moov") {
                        moovStart = offset
                        moovSize = hdr.size
                        moovHeaderSize = hdr.headerSize
                        seenMdatBeforeMoov = seenMdat
                        break
                    }
                    offset += hdr.size
                }

                if (moovStart < 0L || moovHeaderSize != 8 || moovSize <= 8L || moovSize > 64L * 1024L * 1024L) {
                    return@runCatching false
                }

                raf.seek(moovStart + 8L)
                val oldPayload = ByteArray((moovSize - 8L).toInt())
                raf.readFully(oldPayload)

                val newUdta = buildItunesUdtaBox(title, artist, album, coverJpeg)
                val newMoovPayload = rebuildMoovPayload(oldPayload, newUdta) ?: return@runCatching false
                val newMoovSize = 8L + newMoovPayload.size.toLong()
                if (newMoovSize > 0xFFFFFFFFL) return@runCatching false

                val delta = newMoovSize - moovSize
                if (!seenMdatBeforeMoov && delta != 0L) {
                    val adjusted = shiftSampleTableOffsets(newMoovPayload, 0, newMoovPayload.size, delta)
                    if (!adjusted) return@runCatching false
                }

                val newMoovHeader = ByteArray(8)
                writeUInt32BE(newMoovHeader, 0, newMoovSize)
                writeFourCC(newMoovHeader, 4, "moov")

                // Write updated MP4 to sibling temp file
                BufferedOutputStream(FileOutputStream(taggedFile), STREAM_CHUNK_BYTES).use { out ->
                    // Copy bytes before `moov`
                    if (moovStart > 0L) {
                        copyRange(raf, 0L, moovStart, out)
                    }
                    // Write updated `moov`
                    out.write(newMoovHeader)
                    out.write(newMoovPayload)

                    // Stream remaining boxes after `moov`, shifting `tfhd` base_data_offset in `moof`
                    var pos = moovStart + moovSize
                    while (pos + 8L <= fileLen) {
                        val hdr = readBoxHeader(raf, pos, fileLen) ?: return@runCatching false
                        if (!seenMdatBeforeMoov && delta != 0L && hdr.type == "moof" && hdr.size <= 8L * 1024L * 1024L) {
                            val moofBytes = ByteArray(hdr.size.toInt())
                            raf.seek(pos)
                            raf.readFully(moofBytes)
                            shiftMoofBaseDataOffsets(moofBytes, hdr.headerSize, moofBytes.size, delta)
                            out.write(moofBytes)
                        } else {
                            copyRange(raf, pos, hdr.size, out)
                        }
                        pos += hdr.size
                    }
                    if (pos < fileLen) {
                        copyRange(raf, pos, fileLen - pos, out)
                    }
                    out.flush()
                }
            }

            if (!taggedFile.exists() || taggedFile.length() < audioFile.length() / 2L) {
                return@runCatching false
            }

            // Replace original atomically when possible
            if (!taggedFile.renameTo(audioFile)) {
                BufferedInputStream(FileInputStream(taggedFile), STREAM_CHUNK_BYTES).use { input ->
                    BufferedOutputStream(FileOutputStream(audioFile), STREAM_CHUNK_BYTES).use { out ->
                        input.copyTo(out, STREAM_CHUNK_BYTES)
                        out.flush()
                    }
                }
                taggedFile.delete()
            }
            true
        }.getOrDefault(false)

        if (!ok) {
            runCatching { taggedFile.delete() }
        }
        return ok
    }

    private data class BoxHeader(val type: String, val size: Long, val headerSize: Int)

    private fun readBoxHeader(raf: RandomAccessFile, offset: Long, fileLen: Long): BoxHeader? {
        if (offset + 8L > fileLen) return null
        raf.seek(offset)
        val buf = ByteArray(8)
        raf.readFully(buf)
        val size32 = readUInt32BE(buf, 0)
        val type = String(buf, 4, 4, Charsets.ISO_8859_1)
        return when (size32) {
            0L -> BoxHeader(type, fileLen - offset, 8)
            1L -> {
                if (offset + 16L > fileLen) return null
                val largeBuf = ByteArray(8)
                raf.readFully(largeBuf)
                val largeSize = readInt64BE(largeBuf, 0)
                if (largeSize < 16L || offset + largeSize > fileLen) return null
                BoxHeader(type, largeSize, 16)
            }
            else -> {
                if (size32 < 8L || offset + size32 > fileLen) return null
                BoxHeader(type, size32, 8)
            }
        }
    }

    private fun copyRange(raf: RandomAccessFile, start: Long, length: Long, out: BufferedOutputStream) {
        raf.seek(start)
        val buf = ByteArray(STREAM_CHUNK_BYTES)
        var remaining = length
        while (remaining > 0L) {
            val toRead = minOf(remaining, buf.size.toLong()).toInt()
            val read = raf.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun rebuildMoovPayload(oldPayload: ByteArray, newUdta: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream(oldPayload.size + newUdta.size)
        var pos = 0
        while (pos + 8 <= oldPayload.size) {
            val rawSize = readUInt32BE(oldPayload, pos)
            val type = String(oldPayload, pos + 4, 4, Charsets.ISO_8859_1)
            val headerSize: Int
            val boxSize: Long
            if (rawSize == 0L) {
                headerSize = 8
                boxSize = (oldPayload.size - pos).toLong()
            } else if (rawSize == 1L) {
                if (pos + 16 > oldPayload.size) return null
                headerSize = 16
                boxSize = readInt64BE(oldPayload, pos + 8)
            } else {
                headerSize = 8
                boxSize = rawSize
            }
            if (boxSize < headerSize || pos + boxSize > oldPayload.size) return null
            if (type != "udta") {
                out.write(oldPayload, pos, boxSize.toInt())
            }
            pos += boxSize.toInt()
        }
        out.write(newUdta)
        return out.toByteArray()
    }

    private fun shiftSampleTableOffsets(data: ByteArray, start: Int, end: Int, delta: Long): Boolean {
        var pos = start
        while (pos + 8 <= end) {
            val rawSize = readUInt32BE(data, pos)
            val type = String(data, pos + 4, 4, Charsets.ISO_8859_1)
            val headerSize: Int
            val boxSize: Long
            if (rawSize == 0L) {
                headerSize = 8
                boxSize = (end - pos).toLong()
            } else if (rawSize == 1L) {
                if (pos + 16 > end) return false
                headerSize = 16
                boxSize = readInt64BE(data, pos + 8)
            } else {
                headerSize = 8
                boxSize = rawSize
            }
            if (boxSize < headerSize || pos + boxSize > end) return false
            val boxEnd = pos + boxSize.toInt()
            val payloadStart = pos + headerSize

            when (type) {
                in MOOV_CONTAINERS -> {
                    if (!shiftSampleTableOffsets(data, payloadStart, boxEnd, delta)) return false
                }
                "stco" -> {
                    if (payloadStart + 8 <= boxEnd) {
                        val count = readUInt32BE(data, payloadStart + 4).toInt()
                        val entriesStart = payloadStart + 8
                        if (count > 0 && entriesStart + count * 4L <= boxEnd) {
                            for (i in 0 until count) {
                                val entryPos = entriesStart + i * 4
                                val updated = readUInt32BE(data, entryPos) + delta
                                if (updated < 0L || updated > 0xFFFFFFFFL) return false
                                writeUInt32BE(data, entryPos, updated)
                            }
                        }
                    }
                }
                "co64" -> {
                    if (payloadStart + 8 <= boxEnd) {
                        val count = readUInt32BE(data, payloadStart + 4).toInt()
                        val entriesStart = payloadStart + 8
                        if (count > 0 && entriesStart + count * 8L <= boxEnd) {
                            for (i in 0 until count) {
                                val entryPos = entriesStart + i * 8
                                val updated = readInt64BE(data, entryPos) + delta
                                if (updated < 0L) return false
                                writeInt64BE(data, entryPos, updated)
                            }
                        }
                    }
                }
            }
            pos = boxEnd
        }
        return true
    }

    private fun shiftMoofBaseDataOffsets(data: ByteArray, start: Int, end: Int, delta: Long) {
        var pos = start
        while (pos + 8 <= end) {
            val rawSize = readUInt32BE(data, pos)
            val type = String(data, pos + 4, 4, Charsets.ISO_8859_1)
            val headerSize = if (rawSize == 1L) 16 else 8
            val boxSize = when {
                rawSize == 0L -> (end - pos).toLong()
                rawSize == 1L && pos + 16 <= end -> readInt64BE(data, pos + 8)
                else -> rawSize
            }
            if (boxSize < headerSize || pos + boxSize > end) return
            val boxEnd = pos + boxSize.toInt()
            val payloadStart = pos + headerSize

            if (type == "traf") {
                shiftMoofBaseDataOffsets(data, payloadStart, boxEnd, delta)
            } else if (type == "tfhd" && payloadStart + 16 <= boxEnd) {
                val flags = ((data[payloadStart + 1].toInt() and 0xFF) shl 16) or
                    ((data[payloadStart + 2].toInt() and 0xFF) shl 8) or
                    (data[payloadStart + 3].toInt() and 0xFF)
                if ((flags and 0x000001) != 0) {
                    val baseOffsetPos = payloadStart + 8
                    val updated = readInt64BE(data, baseOffsetPos) + delta
                    if (updated >= 0L) {
                        writeInt64BE(data, baseOffsetPos, updated)
                    }
                }
            }
            pos = boxEnd
        }
    }

    private fun buildItunesUdtaBox(
        title: String,
        artist: String,
        album: String,
        coverJpeg: ByteArray?,
    ): ByteArray {
        val hdlrPayload = ByteArray(25)
        // version/flags = 0, pre_defined = 0
        writeFourCC(hdlrPayload, 8, "mdir")
        writeFourCC(hdlrPayload, 12, "appl")
        // trailing reserved bytes + null terminator already 0
        val hdlrBox = buildBox("hdlr", hdlrPayload)

        val ilstStream = ByteArrayOutputStream()
        if (title.isNotBlank()) {
            ilstStream.write(buildIlstAtom(byteArrayOf(0xA9.toByte(), 'n'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte()), 1, title.toByteArray(Charsets.UTF_8)))
        }
        if (artist.isNotBlank()) {
            ilstStream.write(buildIlstAtom(byteArrayOf(0xA9.toByte(), 'A'.code.toByte(), 'R'.code.toByte(), 'T'.code.toByte()), 1, artist.toByteArray(Charsets.UTF_8)))
        }
        if (album.isNotBlank()) {
            ilstStream.write(buildIlstAtom(byteArrayOf(0xA9.toByte(), 'a'.code.toByte(), 'l'.code.toByte(), 'b'.code.toByte()), 1, album.toByteArray(Charsets.UTF_8)))
        }
        if (coverJpeg != null && coverJpeg.isNotEmpty()) {
            ilstStream.write(buildIlstAtom("covr".toByteArray(Charsets.ISO_8859_1), 13, coverJpeg))
        }
        val ilstBox = buildBox("ilst", ilstStream.toByteArray())

        val metaPayload = ByteArrayOutputStream(4 + hdlrBox.size + ilstBox.size)
        metaPayload.write(byteArrayOf(0, 0, 0, 0)) // FullBox version + flags
        metaPayload.write(hdlrBox)
        metaPayload.write(ilstBox)
        val metaBox = buildBox("meta", metaPayload.toByteArray())

        return buildBox("udta", metaBox)
    }

    private fun buildIlstAtom(typeBytes: ByteArray, dataTypeFlag: Int, payload: ByteArray): ByteArray {
        val dataPayload = ByteArray(8 + payload.size)
        writeUInt32BE(dataPayload, 0, dataTypeFlag.toLong())
        // bytes 4..7 locale = 0
        System.arraycopy(payload, 0, dataPayload, 8, payload.size)
        val dataBox = buildBox("data", dataPayload)

        val out = ByteArray(8 + dataBox.size)
        writeUInt32BE(out, 0, out.size.toLong())
        System.arraycopy(typeBytes, 0, out, 4, 4)
        System.arraycopy(dataBox, 0, out, 8, dataBox.size)
        return out
    }

    private fun buildBox(type: String, payload: ByteArray): ByteArray {
        val out = ByteArray(8 + payload.size)
        writeUInt32BE(out, 0, out.size.toLong())
        writeFourCC(out, 4, type)
        System.arraycopy(payload, 0, out, 8, payload.size)
        return out
    }

    private fun writeFourCC(buf: ByteArray, offset: Int, fourCC: String) {
        for (i in 0 until 4) {
            buf[offset + i] = fourCC[i].code.toByte()
        }
    }

    private fun readUInt32BE(buf: ByteArray, offset: Int): Long {
        return ((buf[offset].toLong() and 0xFFL) shl 24) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 8) or
            (buf[offset + 3].toLong() and 0xFFL)
    }

    private fun writeUInt32BE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 3] = (value and 0xFFL).toByte()
    }

    private fun readInt64BE(buf: ByteArray, offset: Int): Long {
        return (readUInt32BE(buf, offset) shl 32) or readUInt32BE(buf, offset + 4)
    }

    private fun writeInt64BE(buf: ByteArray, offset: Int, value: Long) {
        writeUInt32BE(buf, offset, (value ushr 32) and 0xFFFFFFFFL)
        writeUInt32BE(buf, offset + 4, value and 0xFFFFFFFFL)
    }
}
