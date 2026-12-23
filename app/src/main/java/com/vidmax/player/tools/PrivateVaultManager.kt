package com.vidmax.player.tools

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * PIN-locked Private Vault for hiding videos, audio, and arbitrary files.
 *
 * - PIN verification and vault key derivation use PBKDF2WithHmacSHA256 (100k iterations)
 *   with separate random salts.
 * - Hiding a file moves it into `.VidMaxVault/` (with `.nomedia`), encrypts its first
 *   4 KB header with AES-256-GCM into `<id>.hdr`, overwrites those header bytes with
 *   random bytes in `<id>.vmx`, and removes the original path from MediaStore.
 *   Even multi-GB videos hide/unhide instantaneously while staying unplayable outside VidMax.
 * - Hidden videos/audio play directly inside PlayerActivity through [VaultStreamProxy],
 *   a token-protected localhost HTTP range proxy that reconstructs the header in memory.
 */
data class VaultEntry(
    val id: String,
    val originalPath: String,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val hiddenAtMs: Long,
    val headerSize: Int
)

object PrivateVaultManager {

    private const val PREFS_NAME = "vidmax_vault_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_AUTH_SALT = "auth_salt"
    private const val KEY_ENC_SALT = "enc_salt"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val HEADER_ENCRYPT_BYTES = 4096
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val INDEX_FILE = "vault_index.enc"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinSet(context: Context): Boolean {
        val p = prefs(context)
        return !p.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !p.getString(KEY_AUTH_SALT, null).isNullOrBlank() &&
            !p.getString(KEY_ENC_SALT, null).isNullOrBlank()
    }

    fun getVaultDir(context: Context): File {
        val extRoot = Environment.getExternalStorageDirectory()
        val extVault = File(extRoot, ".VidMaxVault")
        val target = if (runCatching {
                if (!extVault.exists()) extVault.mkdirs()
                extVault.exists() && extVault.canWrite()
            }.getOrDefault(false)
        ) {
            extVault
        } else {
            File(context.applicationContext.filesDir, "vault").also { if (!it.exists()) it.mkdirs() }
        }
        val nomedia = File(target, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return target
    }

    suspend fun setupPin(context: Context, pin: String): SecretKey = withContext(Dispatchers.IO) {
        require(pin.length in 4..6 && pin.all { it.isDigit() }) { "PIN must be 4 to 6 digits" }
        val rng = SecureRandom()
        val authSalt = ByteArray(16).also { rng.nextBytes(it) }
        val encSalt = ByteArray(16).also { rng.nextBytes(it) }
        val hashBytes = deriveKeyBytes(pin, authSalt)
        val key = SecretKeySpec(deriveKeyBytes(pin, encSalt), "AES")
        prefs(context).edit()
            .putString(KEY_PIN_HASH, Base64.encodeToString(hashBytes, Base64.NO_WRAP))
            .putString(KEY_AUTH_SALT, Base64.encodeToString(authSalt, Base64.NO_WRAP))
            .putString(KEY_ENC_SALT, Base64.encodeToString(encSalt, Base64.NO_WRAP))
            .apply()
        saveEntries(context, emptyList(), key)
        key
    }

    suspend fun verifyPin(context: Context, pin: String): SecretKey? = withContext(Dispatchers.IO) {
        val p = prefs(context)
        val savedHashB64 = p.getString(KEY_PIN_HASH, null) ?: return@withContext null
        val authSaltB64 = p.getString(KEY_AUTH_SALT, null) ?: return@withContext null
        val encSaltB64 = p.getString(KEY_ENC_SALT, null) ?: return@withContext null

        val savedHash = Base64.decode(savedHashB64, Base64.NO_WRAP)
        val authSalt = Base64.decode(authSaltB64, Base64.NO_WRAP)
        val encSalt = Base64.decode(encSaltB64, Base64.NO_WRAP)
        val computed = deriveKeyBytes(pin, authSalt)
        if (!MessageDigest.isEqual(savedHash, computed)) return@withContext null
        SecretKeySpec(deriveKeyBytes(pin, encSalt), "AES")
    }

    suspend fun changePin(context: Context, oldPin: String, newPin: String): SecretKey? =
        withContext(Dispatchers.IO) {
            if (newPin.length !in 4..6 || !newPin.all { it.isDigit() }) return@withContext null
            val oldKey = verifyPin(context, oldPin) ?: return@withContext null
            val entries = loadEntries(context, oldKey)

            val rng = SecureRandom()
            val newAuthSalt = ByteArray(16).also { rng.nextBytes(it) }
            val newEncSalt = ByteArray(16).also { rng.nextBytes(it) }
            val newHash = deriveKeyBytes(newPin, newAuthSalt)
            val newKey = SecretKeySpec(deriveKeyBytes(newPin, newEncSalt), "AES")

            val vaultDir = getVaultDir(context)
            // Re-encrypt every header file with the new key before committing new prefs.
            val updated = mutableListOf<Pair<File, ByteArray>>()
            for (entry in entries) {
                val hdrFile = File(vaultDir, "${entry.id}.hdr")
                if (hdrFile.exists()) {
                    val plainHdr = decryptBytes(hdrFile.readBytes(), oldKey)
                    updated.add(hdrFile to encryptBytes(plainHdr, newKey))
                }
            }
            for ((hdrFile, newCipher) in updated) {
                hdrFile.writeBytes(newCipher)
            }
            saveEntries(context, entries, newKey)
            prefs(context).edit()
                .putString(KEY_PIN_HASH, Base64.encodeToString(newHash, Base64.NO_WRAP))
                .putString(KEY_AUTH_SALT, Base64.encodeToString(newAuthSalt, Base64.NO_WRAP))
                .putString(KEY_ENC_SALT, Base64.encodeToString(newEncSalt, Base64.NO_WRAP))
                .apply()
            newKey
        }

    suspend fun loadEntries(context: Context, key: SecretKey): List<VaultEntry> =
        withContext(Dispatchers.IO) {
            val indexFile = File(getVaultDir(context), INDEX_FILE)
            if (!indexFile.exists()) return@withContext emptyList()
            runCatching {
                val json = String(decryptBytes(indexFile.readBytes(), key), Charsets.UTF_8)
                val arr = JSONArray(json)
                val list = mutableListOf<VaultEntry>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.getString("id")
                    val vmx = File(getVaultDir(context), "$id.vmx")
                    if (!vmx.exists()) continue
                    list.add(
                        VaultEntry(
                            id = id,
                            originalPath = o.getString("originalPath"),
                            originalName = o.getString("originalName"),
                            mimeType = o.optString("mimeType", "application/octet-stream"),
                            sizeBytes = o.optLong("sizeBytes", vmx.length()),
                            hiddenAtMs = o.optLong("hiddenAtMs", 0L),
                            headerSize = o.optInt("headerSize", 0)
                        )
                    )
                }
                list.sortedByDescending { it.hiddenAtMs }
            }.getOrDefault(emptyList())
        }

    private fun saveEntries(context: Context, entries: List<VaultEntry>, key: SecretKey) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("originalPath", e.originalPath)
                    put("originalName", e.originalName)
                    put("mimeType", e.mimeType)
                    put("sizeBytes", e.sizeBytes)
                    put("hiddenAtMs", e.hiddenAtMs)
                    put("headerSize", e.headerSize)
                }
            )
        }
        val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8), key)
        val indexFile = File(getVaultDir(context), INDEX_FILE)
        val temp = File(indexFile.parentFile, "$INDEX_FILE.tmp")
        temp.writeBytes(encrypted)
        if (!temp.renameTo(indexFile)) {
            indexFile.writeBytes(encrypted)
            runCatching { temp.delete() }
        }
    }

    suspend fun hideFile(context: Context, filePath: String, key: SecretKey): Result<VaultEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(filePath)
                require(src.exists() && src.isFile) { "File not found" }
                val vaultDir = getVaultDir(context)
                val id = UUID.randomUUID().toString()
                val dst = File(vaultDir, "$id.vmx")
                val originalSize = src.length()
                val originalName = src.name
                val mime = guessMimeType(originalName)

                if (!src.renameTo(dst)) {
                    FileInputStream(src).use { input ->
                        FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    require(dst.length() == originalSize) { "Failed to move file into vault" }
                    src.delete()
                }

                val headerSize = minOf(HEADER_ENCRYPT_BYTES.toLong(), dst.length()).toInt()
                if (headerSize > 0) {
                    val headerBytes = ByteArray(headerSize)
                    val noise = ByteArray(headerSize).also { SecureRandom().nextBytes(it) }
                    RandomAccessFile(dst, "rw").use { raf ->
                        raf.seek(0L)
                        raf.readFully(headerBytes)
                        File(vaultDir, "$id.hdr").writeBytes(encryptBytes(headerBytes, key))
                        raf.seek(0L)
                        raf.write(noise)
                    }
                }

                removeFromMediaStore(context, filePath)
                val entry = VaultEntry(
                    id = id,
                    originalPath = filePath,
                    originalName = originalName,
                    mimeType = mime,
                    sizeBytes = originalSize,
                    hiddenAtMs = System.currentTimeMillis(),
                    headerSize = headerSize
                )
                val current = loadEntries(context, key)
                saveEntries(context, listOf(entry) + current, key)
                entry
            }
        }

    suspend fun hideUri(context: Context, uri: Uri, key: SecretKey): Result<VaultEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                var displayName = "hidden_file_${System.currentTimeMillis()}"
                appContext.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) displayName = sanitizeFileName(c.getString(idx))
                    }
                }
                val mime = appContext.contentResolver.getType(uri) ?: guessMimeType(displayName)
                val vaultDir = getVaultDir(appContext)
                val id = UUID.randomUUID().toString()
                val dst = File(vaultDir, "$id.vmx")
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
                } ?: error("Cannot open selected file")

                val headerSize = minOf(HEADER_ENCRYPT_BYTES.toLong(), dst.length()).toInt()
                if (headerSize > 0) {
                    val headerBytes = ByteArray(headerSize)
                    val noise = ByteArray(headerSize).also { SecureRandom().nextBytes(it) }
                    RandomAccessFile(dst, "rw").use { raf ->
                        raf.seek(0L)
                        raf.readFully(headerBytes)
                        File(vaultDir, "$id.hdr").writeBytes(encryptBytes(headerBytes, key))
                        raf.seek(0L)
                        raf.write(noise)
                    }
                }

                val restorePath = File(getVidMaxDownloadDir(appContext), displayName).absolutePath
                val entry = VaultEntry(
                    id = id,
                    originalPath = restorePath,
                    originalName = displayName,
                    mimeType = mime,
                    sizeBytes = dst.length(),
                    hiddenAtMs = System.currentTimeMillis(),
                    headerSize = headerSize
                )
                val current = loadEntries(appContext, key)
                saveEntries(appContext, listOf(entry) + current, key)
                entry
            }
        }

    suspend fun unhideEntry(context: Context, entry: VaultEntry, key: SecretKey): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val vaultDir = getVaultDir(context)
                val vmx = File(vaultDir, "${entry.id}.vmx")
                val hdr = File(vaultDir, "${entry.id}.hdr")
                require(vmx.exists()) { "Vault file is missing" }

                if (entry.headerSize > 0 && hdr.exists()) {
                    val plainHeader = decryptBytes(hdr.readBytes(), key)
                    RandomAccessFile(vmx, "rw").use { raf ->
                        raf.seek(0L)
                        raf.write(plainHeader)
                    }
                }

                val intended = File(entry.originalPath)
                val targetDir = intended.parentFile?.takeIf {
                    if (!it.exists()) it.mkdirs()
                    it.exists() && it.canWrite()
                } ?: getVidMaxDownloadDir(context)
                val restored = uniqueDestinationFile(targetDir, entry.originalName)

                if (!vmx.renameTo(restored)) {
                    FileInputStream(vmx).use { input ->
                        FileOutputStream(restored).use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    vmx.delete()
                }
                runCatching { hdr.delete() }

                val remaining = loadEntries(context, key).filterNot { it.id == entry.id }
                saveEntries(context, remaining, key)
                MediaScannerConnection.scanFile(
                    context.applicationContext,
                    arrayOf(restored.absolutePath),
                    arrayOf(entry.mimeType),
                    null
                )
                restored
            }
        }

    suspend fun deleteEntryPermanently(context: Context, entry: VaultEntry, key: SecretKey) =
        withContext(Dispatchers.IO) {
            val vaultDir = getVaultDir(context)
            runCatching { File(vaultDir, "${entry.id}.vmx").delete() }
            runCatching { File(vaultDir, "${entry.id}.hdr").delete() }
            val remaining = loadEntries(context, key).filterNot { it.id == entry.id }
            saveEntries(context, remaining, key)
        }

    fun readDecryptedHeader(context: Context, entry: VaultEntry, key: SecretKey): ByteArray {
        if (entry.headerSize <= 0) return ByteArray(0)
        val hdr = File(getVaultDir(context), "${entry.id}.hdr")
        if (!hdr.exists()) return ByteArray(0)
        return decryptBytes(hdr.readBytes(), key)
    }

    private fun removeFromMediaStore(context: Context, path: String) {
        val resolver = context.applicationContext.contentResolver
        val uris = listOf(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )
        for (uri in uris) {
            runCatching {
                resolver.delete(uri, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(path))
            }
        }
    }

    private fun deriveKeyBytes(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun encryptBytes(plain: ByteArray, key: SecretKey): ByteArray {
        val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        return iv + encrypted
    }

    private fun decryptBytes(ivAndCipher: ByteArray, key: SecretKey): ByteArray {
        require(ivAndCipher.size > GCM_IV_LEN) { "Corrupted encrypted payload" }
        val iv = ivAndCipher.copyOfRange(0, GCM_IV_LEN)
        val cipherBytes = ivAndCipher.copyOfRange(GCM_IV_LEN, ivAndCipher.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }
}

/**
 * Localhost token-protected HTTP range proxy that decrypts the 4 KB header in memory
 * so hidden vault videos/audio play directly in PlayerActivity with seeking support
 * and zero unencrypted disk writes.
 */
class VaultStreamProxy private constructor() : NanoHTTPD("127.0.0.1", 0) {

    private data class StreamTarget(
        val file: File,
        val header: ByteArray,
        val mimeType: String,
        val totalSize: Long
    )

    private val targets = ConcurrentHashMap<String, StreamTarget>()

    fun register(context: Context, entry: VaultEntry, key: SecretKey): String {
        val file = File(PrivateVaultManager.getVaultDir(context), "${entry.id}.vmx")
        val header = PrivateVaultManager.readDecryptedHeader(context, entry, key)
        val token = UUID.randomUUID().toString()
        targets[token] = StreamTarget(
            file = file,
            header = header,
            mimeType = entry.mimeType,
            totalSize = file.length()
        )
        return "http://127.0.0.1:$listeningPort/vault/$token/${entry.id}"
    }

    fun clear() {
        targets.forEach { (_, t) -> t.header.fill(0) }
        targets.clear()
    }

    override fun serve(session: IHTTPSession): Response {
        val parts = session.uri.orEmpty().split('/').filter { it.isNotBlank() }
        if (parts.size < 3 || parts[0] != "vault") {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
        val target = targets[parts[1]]
            ?: return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Invalid token")
        if (!target.file.exists()) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Missing file")
        }

        val total = target.totalSize
        var start = 0L
        var end = (total - 1L).coerceAtLeast(0L)
        var partial = false
        val range = session.headers["range"]
        if (!range.isNullOrBlank() && range.startsWith("bytes=") && total > 0L) {
            val spec = range.removePrefix("bytes=").substringBefore(',').trim().split('-')
            val s = spec.getOrNull(0)?.toLongOrNull()
            val e = spec.getOrNull(1)?.toLongOrNull()
            if (s != null) {
                start = s.coerceIn(0L, total - 1L)
                end = e?.coerceIn(start, total - 1L) ?: (total - 1L)
                partial = true
            }
        }
        val length = (end - start + 1L).coerceAtLeast(0L)
        val stream = VaultDecryptInputStream(target.file, target.header, start, length)
        val status = if (partial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
        val resp = newFixedLengthResponse(status, target.mimeType, stream, length)
        resp.addHeader("Accept-Ranges", "bytes")
        if (partial) {
            resp.addHeader("Content-Range", "bytes $start-$end/$total")
        }
        return resp
    }

    private class VaultDecryptInputStream(
        file: File,
        private val header: ByteArray,
        startOffset: Long,
        private var remaining: Long
    ) : InputStream() {
        private val raf = RandomAccessFile(file, "r")
        private var position = startOffset

        init {
            if (position >= header.size) {
                raf.seek(position)
            } else {
                raf.seek(header.size.toLong())
            }
        }

        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = if (position < header.size) {
                header[position.toInt()].toInt() and 0xFF
            } else {
                raf.read()
            }
            if (b >= 0) {
                position++
                remaining--
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            if (position < header.size) {
                val fromHdr = minOf(toRead, header.size - position.toInt())
                System.arraycopy(header, position.toInt(), b, off, fromHdr)
                position += fromHdr
                remaining -= fromHdr
                return fromHdr
            }
            val n = raf.read(b, off, toRead)
            if (n > 0) {
                position += n
                remaining -= n
            }
            return n
        }

        override fun close() {
            runCatching { raf.close() }
        }
    }

    companion object {
        @Volatile
        private var instance: VaultStreamProxy? = null

        fun getInstance(): VaultStreamProxy = instance ?: synchronized(this) {
            instance ?: VaultStreamProxy().also {
                it.start(SOCKET_READ_TIMEOUT, false)
                instance = it
            }
        }

        fun stopInstance() {
            synchronized(this) {
                instance?.let {
                    it.clear()
                    runCatching { it.stop() }
                }
                instance = null
            }
        }
    }
}
