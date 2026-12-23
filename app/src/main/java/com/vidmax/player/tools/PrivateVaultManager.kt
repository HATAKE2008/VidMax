package com.vidmax.player.tools

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import com.vidmax.player.utils.StorageAccess
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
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
 * - The encrypted index (`vault_index.enc`), encrypted headers (`<id>.hdr`), and all
 *   newly hidden payload files (`<id>.vmx`) live strictly in app-private internal
 *   storage (`context.filesDir/vault/`) so hidden files are completely invisible to
 *   Gallery, File Managers (even with "Show hidden files" ON), USB/MTP, and other apps.
 * - Legacy payloads stored in `.VidMaxVault/` remain readable for seamless migration
 *   and the folder is removed automatically once empty.
 * - Originals are verified removed before committing to the vault index. On Android 11+
 *   without All Files Access, files are staged and deletion consent is requested via
 *   `MediaStore.createDeleteRequest` before committing (or rolled back on cancel).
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

    data class StagedHide(
        val entry: VaultEntry,
        val deleteUri: Uri,
        val originalPath: String?
    )

    sealed class HideOutcome {
        data class Hidden(val entry: VaultEntry) : HideOutcome()
        data class NeedsDeleteConsent(val staged: StagedHide) : HideOutcome()
        data class Failed(val message: String, val needsFullAccess: Boolean = false) : HideOutcome()
    }

    private data class ResolvedUriInfo(
        val filePath: String?,
        val deletableMediaUri: Uri?
    )

    private const val PREFS_NAME = "vidmax_vault_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_AUTH_SALT = "auth_salt"
    private const val KEY_ENC_SALT = "enc_salt"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val HEADER_ENCRYPT_BYTES = 4096
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val INDEX_FILE = "vault_index.enc"

    private val indexLock = Any()
    private val thumbCache = LruCache<String, Bitmap>(24)

    fun clearThumbnailCache() {
        thumbCache.evictAll()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinSet(context: Context): Boolean {
        val p = prefs(context)
        return !p.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !p.getString(KEY_AUTH_SALT, null).isNullOrBlank() &&
            !p.getString(KEY_ENC_SALT, null).isNullOrBlank()
    }

    private fun getInternalVaultDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, "vault")
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    private fun getExternalVaultDir(): File =
        File(Environment.getExternalStorageDirectory(), ".VidMaxVault")

    fun findVmxFile(context: Context, id: String): File? {
        val internal = File(getInternalVaultDir(context), "$id.vmx")
        if (internal.exists()) return internal
        val external = File(getExternalVaultDir(), "$id.vmx")
        return if (external.exists()) external else null
    }

    fun findHdrFile(context: Context, id: String): File? {
        val internal = File(getInternalVaultDir(context), "$id.hdr")
        if (internal.exists()) return internal
        val external = File(getExternalVaultDir(), "$id.hdr")
        return if (external.exists()) external else null
    }

    private fun deleteVaultArtifacts(context: Context, id: String) {
        thumbCache.remove(id)
        val internal = getInternalVaultDir(context)
        val external = getExternalVaultDir()
        runCatching { File(internal, "$id.vmx").delete() }
        runCatching { File(internal, "$id.hdr").delete() }
        runCatching { File(external, "$id.vmx").delete() }
        runCatching { File(external, "$id.hdr").delete() }
        cleanupLegacyExternalVaultIfEmpty()
    }

    private fun cleanupLegacyExternalVaultIfEmpty() {
        runCatching {
            val external = getExternalVaultDir()
            if (!external.exists() || !external.isDirectory) return
            val children = external.listFiles() ?: return
            val hasVmx = children.any { it.name.endsWith(".vmx", ignoreCase = true) }
            if (!hasVmx) {
                children.forEach { if (it.name == ".nomedia" || it.name == INDEX_FILE) runCatching { it.delete() } }
                if (external.listFiles().isNullOrEmpty()) {
                    external.delete()
                }
            }
        }
    }

    private fun hasEnoughInternalSpace(dir: File, requiredBytes: Long): Boolean {
        return runCatching {
            StatFs(dir.absolutePath).availableBytes >= requiredBytes + 8L * 1024L * 1024L
        }.getOrDefault(true)
    }

    private fun deleteHdrArtifacts(context: Context, id: String) {
        runCatching { File(getInternalVaultDir(context), "$id.hdr").delete() }
        runCatching { File(getExternalVaultDir(), "$id.hdr").delete() }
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
        synchronized(indexLock) {
            saveEntriesLocked(context, emptyList(), key)
        }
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
            synchronized(indexLock) {
                val entries = loadEntriesLocked(context, oldKey)

                val rng = SecureRandom()
                val newAuthSalt = ByteArray(16).also { rng.nextBytes(it) }
                val newEncSalt = ByteArray(16).also { rng.nextBytes(it) }
                val newHash = deriveKeyBytes(newPin, newAuthSalt)
                val newKey = SecretKeySpec(deriveKeyBytes(newPin, newEncSalt), "AES")

                val internalDir = getInternalVaultDir(context)
                // Re-encrypt every header file into internal vault dir before committing prefs.
                val updated = mutableListOf<Triple<File, File, ByteArray>>()
                for (entry in entries) {
                    val existingHdr = findHdrFile(context, entry.id) ?: continue
                    val plainHdr = decryptBytes(existingHdr.readBytes(), oldKey)
                    val targetHdr = File(internalDir, "${entry.id}.hdr")
                    updated.add(Triple(existingHdr, targetHdr, encryptBytes(plainHdr, newKey)))
                }
                for ((existingHdr, targetHdr, newCipher) in updated) {
                    targetHdr.writeBytes(newCipher)
                    if (existingHdr.absolutePath != targetHdr.absolutePath) {
                        runCatching { existingHdr.delete() }
                    }
                }
                saveEntriesLocked(context, entries, newKey)
                prefs(context).edit()
                    .putString(KEY_PIN_HASH, Base64.encodeToString(newHash, Base64.NO_WRAP))
                    .putString(KEY_AUTH_SALT, Base64.encodeToString(newAuthSalt, Base64.NO_WRAP))
                    .putString(KEY_ENC_SALT, Base64.encodeToString(newEncSalt, Base64.NO_WRAP))
                    .apply()
                newKey
            }
        }

    suspend fun loadEntries(context: Context, key: SecretKey): List<VaultEntry> =
        withContext(Dispatchers.IO) {
            synchronized(indexLock) {
                loadEntriesLocked(context, key)
            }
        }

    private fun parseIndexFile(context: Context, indexFile: File, key: SecretKey): List<VaultEntry> {
        val json = String(decryptBytes(indexFile.readBytes(), key), Charsets.UTF_8)
        val arr = JSONArray(json)
        val list = mutableListOf<VaultEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.getString("id")
            val vmx = findVmxFile(context, id) ?: continue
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
        return list
    }

    private fun loadEntriesLocked(context: Context, key: SecretKey): List<VaultEntry> {
        val internalIndex = File(getInternalVaultDir(context), INDEX_FILE)
        val mergedById = LinkedHashMap<String, VaultEntry>()

        if (internalIndex.exists()) {
            runCatching { parseIndexFile(context, internalIndex, key) }
                .getOrDefault(emptyList())
                .forEach { mergedById[it.id] = it }
        }

        // Migrate any legacy index stored in external .VidMaxVault/ into internal storage.
        val legacyExtIndex = File(getExternalVaultDir(), INDEX_FILE)
        val legacyReadable = runCatching { legacyExtIndex.exists() && legacyExtIndex.canRead() }
            .getOrDefault(false)
        if (legacyReadable) {
            val legacyEntries = runCatching { parseIndexFile(context, legacyExtIndex, key) }
            legacyEntries.onSuccess { list ->
                var changed = false
                for (entry in list) {
                    if (!mergedById.containsKey(entry.id) && findVmxFile(context, entry.id) != null) {
                        mergedById[entry.id] = entry
                        changed = true
                    }
                }
                if (changed || !internalIndex.exists()) {
                    saveEntriesLocked(context, mergedById.values.toList(), key)
                }
                runCatching { legacyExtIndex.delete() }
            }
        }

        return mergedById.values
            .filter { findVmxFile(context, it.id) != null }
            .sortedByDescending { it.hiddenAtMs }
    }

    private fun saveEntriesLocked(context: Context, entries: List<VaultEntry>, key: SecretKey) {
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
        val indexFile = File(getInternalVaultDir(context), INDEX_FILE)
        val temp = File(indexFile.parentFile, "$INDEX_FILE.tmp")
        temp.writeBytes(encrypted)
        if (!temp.renameTo(indexFile)) {
            indexFile.writeBytes(encrypted)
            runCatching { temp.delete() }
        }
    }

    private fun addEntriesLocked(context: Context, newEntries: List<VaultEntry>, key: SecretKey) {
        if (newEntries.isEmpty()) return
        val newIds = newEntries.map { it.id }.toSet()
        val current = loadEntriesLocked(context, key).filterNot { it.id in newIds }
        saveEntriesLocked(context, newEntries + current, key)
    }

    private fun encryptHeaderInPlace(
        context: Context,
        id: String,
        dst: File,
        key: SecretKey
    ): Int {
        val headerSize = minOf(HEADER_ENCRYPT_BYTES.toLong(), dst.length()).toInt()
        if (headerSize <= 0) return 0

        val hdr = File(getInternalVaultDir(context), "$id.hdr")
        val headerBytes = ByteArray(headerSize)
        RandomAccessFile(dst, "r").use { raf ->
            raf.seek(0L)
            raf.readFully(headerBytes)
        }
        hdr.writeBytes(encryptBytes(headerBytes, key))
        require(hdr.exists() && hdr.length() > GCM_IV_LEN) { "Failed to write encrypted header" }

        val noise = ByteArray(headerSize).also { SecureRandom().nextBytes(it) }
        try {
            RandomAccessFile(dst, "rw").use { raf ->
                raf.seek(0L)
                raf.write(noise)
            }
        } catch (e: Exception) {
            runCatching {
                RandomAccessFile(dst, "rw").use { raf ->
                    raf.seek(0L)
                    raf.write(headerBytes)
                }
            }
            runCatching { hdr.delete() }
            throw e
        }
        return headerSize
    }

    private fun restoreMovedFileOnFailure(dst: File, src: File) {
        runCatching {
            if (!dst.exists()) return
            if (!dst.renameTo(src)) {
                FileInputStream(dst).use { input ->
                    FileOutputStream(src).use { output -> input.copyTo(output, 64 * 1024) }
                }
                if (src.exists() && src.length() == dst.length()) {
                    dst.delete()
                }
            }
        }
    }

    suspend fun hideFile(
        context: Context,
        filePath: String,
        key: SecretKey,
        knownVideoId: Long = -1L
    ): HideOutcome = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val src = File(filePath)
        if (!runCatching { src.exists() && src.isFile }.getOrDefault(false)) {
            return@withContext HideOutcome.Failed("File not found")
        }

        val id = UUID.randomUUID().toString()
        val originalSize = src.length()
        val originalName = src.name
        val mime = guessMimeType(originalName)
        val hasFullAccess = StorageAccess.hasFullStorageAccess(appContext)

        val internalDir = getInternalVaultDir(appContext)
        if (!hasEnoughInternalSpace(internalDir, originalSize)) {
            return@withContext HideOutcome.Failed(
                "Not enough storage space to move this file into Private Vault."
            )
        }

        if (hasFullAccess) {
            val dst = File(internalDir, "$id.vmx")
            val movedAtomically = runCatching { src.renameTo(dst) && dst.exists() && !src.exists() }
                .getOrDefault(false)

            if (!movedAtomically) {
                val copied = runCatching {
                    FileInputStream(src).use { input ->
                        FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    dst.exists() && (originalSize <= 0L || dst.length() == originalSize)
                }.getOrDefault(false)
                if (!copied) {
                    runCatching { dst.delete() }
                    return@withContext HideOutcome.Failed("Failed to move file into vault")
                }

                runCatching { src.delete() }
                if (src.exists()) {
                    val mediaUri = findDeletableMediaStoreUri(appContext, filePath, knownVideoId)
                    if (mediaUri != null) {
                        runCatching { appContext.contentResolver.delete(mediaUri, null, null) }
                    }
                }
                if (src.exists()) {
                    runCatching { dst.delete() }
                    return@withContext HideOutcome.Failed("Could not remove original file from storage.")
                }
            }

            val headerSize = try {
                encryptHeaderInPlace(appContext, id, dst, key)
            } catch (e: Exception) {
                deleteHdrArtifacts(appContext, id)
                restoreMovedFileOnFailure(dst, src)
                return@withContext HideOutcome.Failed(e.message ?: "Failed to encrypt file header")
            }

            val entry = VaultEntry(
                id = id,
                originalPath = filePath,
                originalName = originalName,
                mimeType = mime,
                sizeBytes = originalSize,
                hiddenAtMs = System.currentTimeMillis(),
                headerSize = headerSize
            )
            synchronized(indexLock) {
                addEntriesLocked(appContext, listOf(entry), key)
            }
            purgeMediaStoreAndScan(appContext, filePath)
            return@withContext HideOutcome.Hidden(entry)
        }

        // Without All Files Access: stage encrypted copy internally, then delete original.
        val dst = File(internalDir, "$id.vmx")
        val headerSize = try {
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
            }
            require(dst.exists() && (originalSize <= 0L || dst.length() == originalSize)) {
                "Failed to copy file into vault"
            }
            encryptHeaderInPlace(appContext, id, dst, key)
        } catch (e: Exception) {
            deleteVaultArtifacts(appContext, id)
            return@withContext HideOutcome.Failed(e.message ?: "Failed to prepare vault file")
        }

        val entry = VaultEntry(
            id = id,
            originalPath = filePath,
            originalName = originalName,
            mimeType = mime,
            sizeBytes = originalSize,
            hiddenAtMs = System.currentTimeMillis(),
            headerSize = headerSize
        )

        runCatching { src.delete() }
        if (!src.exists()) {
            synchronized(indexLock) {
                addEntriesLocked(appContext, listOf(entry), key)
            }
            purgeMediaStoreAndScan(appContext, filePath)
            return@withContext HideOutcome.Hidden(entry)
        }

        val mediaUri = findDeletableMediaStoreUri(appContext, filePath, knownVideoId)
        if (mediaUri != null) {
            runCatching { appContext.contentResolver.delete(mediaUri, null, null) }
            if (!src.exists()) {
                synchronized(indexLock) {
                    addEntriesLocked(appContext, listOf(entry), key)
                }
                purgeMediaStoreAndScan(appContext, filePath)
                return@withContext HideOutcome.Hidden(entry)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return@withContext HideOutcome.NeedsDeleteConsent(
                    StagedHide(
                        entry = entry,
                        deleteUri = mediaUri,
                        originalPath = filePath
                    )
                )
            }
        }

        deleteVaultArtifacts(appContext, id)
        HideOutcome.Failed(
            "All Files Access is required to remove the original file.",
            needsFullAccess = true
        )
    }

    suspend fun hideUri(context: Context, uri: Uri, key: SecretKey): HideOutcome =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val uriInfo = resolveUriInfo(appContext, uri)
            val resolvedPath = uriInfo.filePath?.takeIf { it.isNotBlank() }

            if (resolvedPath != null &&
                StorageAccess.hasFullStorageAccess(appContext) &&
                runCatching { File(resolvedPath).let { it.exists() && it.isFile } }.getOrDefault(false)
            ) {
                return@withContext hideFile(appContext, resolvedPath, key)
            }

            var displayName = resolvedPath?.let { File(it).name } ?: "hidden_file_${System.currentTimeMillis()}"
            var expectedSize = 0L
            runCatching {
                appContext.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) {
                            displayName = sanitizeFileName(c.getString(idx))
                        }
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                            expectedSize = c.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
            val mime = appContext.contentResolver.getType(uri) ?: guessMimeType(displayName)
            val id = UUID.randomUUID().toString()
            val internalDir = getInternalVaultDir(appContext)
            if (expectedSize > 0L && !hasEnoughInternalSpace(internalDir, expectedSize)) {
                return@withContext HideOutcome.Failed(
                    "Not enough storage space to move this file into Private Vault."
                )
            }
            val dst = File(internalDir, "$id.vmx")

            val headerSize = try {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
                } ?: error("Cannot open selected file")
                require(dst.exists()) { "Failed to copy selected file" }
                encryptHeaderInPlace(appContext, id, dst, key)
            } catch (e: Exception) {
                deleteVaultArtifacts(appContext, id)
                return@withContext HideOutcome.Failed(e.message ?: "Failed to read selected file")
            }

            val restorePath = resolvedPath ?: File(getVidMaxDownloadDir(appContext), displayName).absolutePath
            val entry = VaultEntry(
                id = id,
                originalPath = restorePath,
                originalName = displayName,
                mimeType = mime,
                sizeBytes = dst.length(),
                hiddenAtMs = System.currentTimeMillis(),
                headerSize = headerSize
            )

            var removed = false
            if (resolvedPath != null) {
                val srcFile = File(resolvedPath)
                if (runCatching { srcFile.exists() && srcFile.delete() }.getOrDefault(false) && !srcFile.exists()) {
                    removed = true
                }
            }

            if (!removed && DocumentsContract.isDocumentUri(appContext, uri)) {
                val deleted = runCatching {
                    DocumentsContract.deleteDocument(appContext.contentResolver, uri)
                }.getOrDefault(false)
                if (deleted && (resolvedPath == null || !File(resolvedPath).exists())) {
                    removed = true
                }
            }

            if (!removed) {
                val mediaUri = uriInfo.deletableMediaUri
                    ?: resolvedPath?.let { findDeletableMediaStoreUri(appContext, it, -1L) }
                if (mediaUri != null) {
                    val rows = runCatching {
                        appContext.contentResolver.delete(mediaUri, null, null)
                    }.getOrDefault(0)
                    val gone = resolvedPath?.let { !File(it).exists() } ?: (rows > 0)
                    if (gone) {
                        removed = true
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        return@withContext HideOutcome.NeedsDeleteConsent(
                            StagedHide(
                                entry = entry,
                                deleteUri = mediaUri,
                                originalPath = resolvedPath
                            )
                        )
                    }
                }
            }

            if (removed) {
                synchronized(indexLock) {
                    addEntriesLocked(appContext, listOf(entry), key)
                }
                if (resolvedPath != null) {
                    purgeMediaStoreAndScan(appContext, resolvedPath)
                }
                return@withContext HideOutcome.Hidden(entry)
            }

            deleteVaultArtifacts(appContext, id)
            HideOutcome.Failed(
                "Could not remove the original file. Grant All Files Access and try again.",
                needsFullAccess = true
            )
        }

    suspend fun commitStagedEntries(
        context: Context,
        staged: List<StagedHide>,
        key: SecretKey
    ): List<VaultEntry> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val committed = mutableListOf<VaultEntry>()
        for (item in staged) {
            val vmxExists = findVmxFile(appContext, item.entry.id) != null
            val originalGone = item.originalPath == null ||
                !runCatching { File(item.originalPath).exists() }.getOrDefault(false)
            if (vmxExists && originalGone) {
                committed.add(item.entry)
            } else {
                deleteVaultArtifacts(appContext, item.entry.id)
            }
        }
        if (committed.isNotEmpty()) {
            synchronized(indexLock) {
                addEntriesLocked(appContext, committed, key)
            }
            for (item in staged) {
                if (item.originalPath != null && committed.any { it.id == item.entry.id }) {
                    purgeMediaStoreAndScan(appContext, item.originalPath)
                }
            }
        }
        committed
    }

    suspend fun rollbackStagedEntries(context: Context, staged: List<StagedHide>) =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            staged.forEach { deleteVaultArtifacts(appContext, it.entry.id) }
        }

    suspend fun unhideEntry(context: Context, entry: VaultEntry, key: SecretKey): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appContext = context.applicationContext
                val vmx = findVmxFile(appContext, entry.id)
                    ?: throw FileNotFoundException("Vault file is missing")
                val hdr = findHdrFile(appContext, entry.id)

                // Decrypt header into memory first so vmx stays intact if restore fails.
                val plainHeader = if (entry.headerSize > 0 && hdr != null && hdr.exists()) {
                    decryptBytes(hdr.readBytes(), key)
                } else {
                    ByteArray(0)
                }

                val hasFullAccess = StorageAccess.hasFullStorageAccess(appContext)
                val intended = File(entry.originalPath)
                val directParent = intended.parentFile?.takeIf {
                    runCatching {
                        (it.exists() || it.mkdirs()) && it.isDirectory && it.canWrite()
                    }.getOrDefault(false)
                }

                val restoredFile: File = if (hasFullAccess || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    val targetDir = directParent ?: getVidMaxDownloadDir(appContext)
                    val restored = uniqueDestinationFile(targetDir, entry.originalName)
                    if (runCatching { vmx.renameTo(restored) && restored.exists() }.getOrDefault(false)) {
                        if (plainHeader.isNotEmpty()) {
                            try {
                                RandomAccessFile(restored, "rw").use { raf ->
                                    raf.seek(0L)
                                    raf.write(plainHeader)
                                }
                            } catch (e: Exception) {
                                runCatching { restored.renameTo(vmx) }
                                throw e
                            }
                        }
                    } else {
                        try {
                            streamDecryptedToOutput(vmx, plainHeader, FileOutputStream(restored))
                            require(restored.exists() && restored.length() == vmx.length()) {
                                "Failed to verify restored file"
                            }
                        } catch (e: Exception) {
                            runCatching { restored.delete() }
                            throw e
                        }
                        runCatching { vmx.delete() }
                    }
                    deleteVaultArtifacts(appContext, entry.id)
                    synchronized(indexLock) {
                        val remaining = loadEntriesLocked(appContext, key).filterNot { it.id == entry.id }
                        saveEntriesLocked(appContext, remaining, key)
                    }
                    val scanDone = CompletableDeferred<Unit>()
                    runCatching {
                        MediaScannerConnection.scanFile(
                            appContext,
                            arrayOf(restored.absolutePath),
                            arrayOf(entry.mimeType)
                        ) { _, _ -> scanDone.complete(Unit) }
                    }.onFailure { scanDone.complete(Unit) }
                    withTimeoutOrNull(2500L) { scanDone.await() }
                    restored
                } else {
                    val restored = restoreViaMediaStore(appContext, entry, vmx, plainHeader)
                    deleteVaultArtifacts(appContext, entry.id)
                    synchronized(indexLock) {
                        val remaining = loadEntriesLocked(appContext, key).filterNot { it.id == entry.id }
                        saveEntriesLocked(appContext, remaining, key)
                    }
                    restored
                }
                restoredFile
            }
        }

    private fun restoreViaMediaStore(
        context: Context,
        entry: VaultEntry,
        vmx: File,
        plainHeader: ByteArray
    ): File {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            error("MediaStore restore requires Android 10+")
        }
        val resolver = context.contentResolver
        val (primaryCollection, allowedRoots, fallbackRelPath) = when {
            entry.mimeType.startsWith("video/") -> Triple(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                setOf("Movies", "DCIM", "Pictures", "Download"),
                "Movies/VidMax/"
            )
            entry.mimeType.startsWith("audio/") -> Triple(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                setOf("Music", "Alarms", "Audiobooks", "Notifications", "Podcasts", "Ringtones", "Download"),
                "Music/VidMax/"
            )
            entry.mimeType.startsWith("image/") -> Triple(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                setOf("Pictures", "DCIM", "Download"),
                "Pictures/VidMax/"
            )
            else -> Triple(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                setOf("Download"),
                "Download/VidMax/"
            )
        }

        val extRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        val parentPath = File(entry.originalPath).parent?.trimEnd('/').orEmpty()
        val derivedRel = if (parentPath.startsWith("$extRoot/")) {
            val rel = parentPath.removePrefix("$extRoot/").trim('/')
            val topDir = rel.substringBefore('/')
            if (topDir in allowedRoots) "$rel/" else fallbackRelPath
        } else {
            fallbackRelPath
        }

        val primaryValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, entry.originalName)
            put(MediaStore.MediaColumns.MIME_TYPE, entry.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, derivedRel)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var targetRelPath = derivedRel
        val insertedUri = runCatching { resolver.insert(primaryCollection, primaryValues) }.getOrNull()
            ?: run {
                targetRelPath = "Download/VidMax/"
                val fallbackValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, entry.originalName)
                    put(MediaStore.MediaColumns.MIME_TYPE, entry.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, fallbackValues)
                    ?: error("Failed to create restored file in MediaStore")
            }

        try {
            val output = resolver.openOutputStream(insertedUri)
                ?: error("Failed to open destination stream")
            streamDecryptedToOutput(vmx, plainHeader, output)
            val doneValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(insertedUri, doneValues, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw e
        }

        val resolvedPath = queryDataColumn(resolver, insertedUri)
        return if (!resolvedPath.isNullOrBlank()) {
            File(resolvedPath)
        } else {
            File(Environment.getExternalStorageDirectory(), "$targetRelPath${entry.originalName}")
        }
    }

    private fun streamDecryptedToOutput(vmx: File, plainHeader: ByteArray, out: OutputStream) {
        out.use { output ->
            if (plainHeader.isNotEmpty()) {
                output.write(plainHeader)
            }
            RandomAccessFile(vmx, "r").use { raf ->
                raf.seek(plainHeader.size.toLong())
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = raf.read(buf)
                    if (n <= 0) break
                    output.write(buf, 0, n)
                }
            }
            output.flush()
        }
    }

    suspend fun deleteEntryPermanently(context: Context, entry: VaultEntry, key: SecretKey) =
        withContext(Dispatchers.IO) {
            deleteVaultArtifacts(context, entry.id)
            synchronized(indexLock) {
                val remaining = loadEntriesLocked(context, key).filterNot { it.id == entry.id }
                saveEntriesLocked(context, remaining, key)
            }
        }

    fun readDecryptedHeader(context: Context, entry: VaultEntry, key: SecretKey): ByteArray {
        if (entry.headerSize <= 0) return ByteArray(0)
        val hdr = findHdrFile(context, entry.id) ?: return ByteArray(0)
        if (!hdr.exists()) return ByteArray(0)
        return decryptBytes(hdr.readBytes(), key)
    }

    /**
     * Loads a small thumbnail entirely in memory without writing unencrypted bytes to disk.
     * Results are cached in RAM ([thumbCache]) and cleared on lock/dispose.
     */
    suspend fun loadVaultThumbnail(
        context: Context,
        entry: VaultEntry,
        key: SecretKey
    ): Bitmap? = withContext(Dispatchers.IO) {
        thumbCache.get(entry.id)?.let { return@withContext it }
        val isVideo = entry.mimeType.startsWith("video/")
        val isImage = entry.mimeType.startsWith("image/")
        if (!isVideo && !isImage) return@withContext null

        val vmx = findVmxFile(context, entry.id) ?: return@withContext null
        if (!vmx.exists()) return@withContext null
        val header = runCatching { readDecryptedHeader(context, entry, key) }.getOrNull()
            ?: return@withContext null

        try {
            val bitmap: Bitmap? = if (isVideo) {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(VaultMediaDataSource(vmx, header))
                    val raw = mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: mmr.getFrameAtTime(0L)
                    raw?.let { frame ->
                        val maxW = 240
                        if (frame.width > maxW) {
                            val targetH = ((frame.height.toFloat() / frame.width.coerceAtLeast(1)) * maxW)
                                .toInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(frame, maxW, targetH, true)
                            if (scaled !== frame) frame.recycle()
                            scaled
                        } else {
                            frame
                        }
                    }
                } finally {
                    runCatching { mmr.release() }
                }
            } else {
                val totalLen = vmx.length()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                VaultDecryptInputStream(vmx, header, 0L, totalLen).use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > 480 || bounds.outHeight / sample > 480) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                VaultDecryptInputStream(vmx, header, 0L, totalLen).use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }
            if (bitmap != null) {
                thumbCache.put(entry.id, bitmap)
            }
            bitmap
        } catch (_: Exception) {
            null
        } finally {
            header.fill(0)
        }
    }

    private class VaultMediaDataSource(
        file: File,
        private val header: ByteArray
    ) : MediaDataSource() {
        private val raf = RandomAccessFile(file, "r")
        private val fileSize = file.length()

        override fun getSize(): Long = fileSize

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= fileSize) return -1
            if (size <= 0) return 0
            val available = (fileSize - position).coerceAtMost(size.toLong()).toInt()
            if (position < header.size) {
                val fromHdr = minOf(available, header.size - position.toInt())
                System.arraycopy(header, position.toInt(), buffer, offset, fromHdr)
                return fromHdr
            }
            synchronized(raf) {
                raf.seek(position)
                return raf.read(buffer, offset, available)
            }
        }

        override fun close() {
            runCatching { raf.close() }
        }
    }

    private fun findDeletableMediaStoreUri(
        context: Context,
        filePath: String,
        knownVideoId: Long
    ): Uri? {
        val resolver = context.applicationContext.contentResolver
        if (knownVideoId > 0L) {
            val candidate = ContentUris.withAppendedId(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                knownVideoId
            )
            if (queryDataColumn(resolver, candidate) == filePath) {
                return candidate
            }
        }
        val collections = listOf(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        )
        for (collection in collections) {
            val foundId = runCatching {
                resolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(filePath),
                    null
                )?.use { c ->
                    if (c.moveToFirst()) c.getLong(0) else null
                }
            }.getOrNull()
            if (foundId != null && foundId > 0L) {
                return ContentUris.withAppendedId(collection, foundId)
            }
        }
        return null
    }

    private fun resolveUriInfo(context: Context, uri: Uri): ResolvedUriInfo {
        val resolver = context.contentResolver
        if (uri.scheme == "file") {
            val path = uri.path
            val mediaUri = path?.let { findDeletableMediaStoreUri(context, it, -1L) }
            return ResolvedUriInfo(path, mediaUri)
        }

        var resolvedPath: String? = null
        var deletableMediaUri: Uri? = null

        if (DocumentsContract.isDocumentUri(context, uri)) {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull().orEmpty()
            when (uri.authority) {
                "com.android.externalstorage.documents" -> {
                    val parts = docId.split(":", limit = 2)
                    val volume = parts.getOrNull(0).orEmpty()
                    val relPath = parts.getOrNull(1).orEmpty()
                    resolvedPath = if (volume.equals("primary", ignoreCase = true)) {
                        if (relPath.isEmpty()) Environment.getExternalStorageDirectory().absolutePath
                        else File(Environment.getExternalStorageDirectory(), relPath).absolutePath
                    } else if (relPath.isNotEmpty()) {
                        val candidate = File("/storage/$volume/$relPath")
                        if (runCatching { candidate.exists() }.getOrDefault(false)) candidate.absolutePath else null
                    } else {
                        null
                    }
                }
                "com.android.providers.media.documents" -> {
                    val parts = docId.split(":", limit = 2)
                    val type = parts.getOrNull(0).orEmpty()
                    val idStr = parts.getOrNull(1).orEmpty()
                    val numericId = idStr.toLongOrNull()
                    val collection = when (type) {
                        "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                        "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        else -> null
                    }
                    if (collection != null && numericId != null && numericId > 0L) {
                        val itemUri = ContentUris.withAppendedId(collection, numericId)
                        deletableMediaUri = itemUri
                        resolvedPath = queryDataColumn(resolver, itemUri)
                    } else if (type == "document" && numericId != null && numericId > 0L) {
                        val filesUri = ContentUris.withAppendedId(
                            MediaStore.Files.getContentUri("external"),
                            numericId
                        )
                        resolvedPath = queryDataColumn(resolver, filesUri)
                    }
                }
                "com.android.providers.downloads.documents" -> {
                    if (docId.startsWith("raw:")) {
                        resolvedPath = docId.removePrefix("raw:")
                    } else {
                        val numericId = if (docId.startsWith("msf:")) {
                            docId.removePrefix("msf:").toLongOrNull()
                        } else {
                            docId.toLongOrNull()
                        }
                        if (numericId != null && numericId > 0L) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val dlUri = ContentUris.withAppendedId(
                                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                    numericId
                                )
                                resolvedPath = queryDataColumn(resolver, dlUri)
                            }
                            if (resolvedPath == null) {
                                val publicDl = ContentUris.withAppendedId(
                                    Uri.parse("content://downloads/public_downloads"),
                                    numericId
                                )
                                resolvedPath = queryDataColumn(resolver, publicDl)
                            }
                            if (resolvedPath == null) {
                                val collections = listOf(
                                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                )
                                for (collection in collections) {
                                    val candidate = ContentUris.withAppendedId(collection, numericId)
                                    val path = queryDataColumn(resolver, candidate)
                                    if (!path.isNullOrBlank()) {
                                        resolvedPath = path
                                        deletableMediaUri = candidate
                                        break
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (resolvedPath == null && uri.scheme == "content") {
            resolvedPath = queryDataColumn(resolver, uri)
            if (uri.authority == MediaStore.AUTHORITY) {
                val segs = uri.pathSegments
                val isTypedMediaItem = segs.size >= 4 &&
                    segs[segs.lastIndex].toLongOrNull() != null &&
                    segs[segs.lastIndex - 2] in setOf("video", "audio", "images")
                if (isTypedMediaItem) {
                    deletableMediaUri = uri
                }
            }
        }

        if (deletableMediaUri == null && !resolvedPath.isNullOrBlank()) {
            deletableMediaUri = findDeletableMediaStoreUri(context, resolvedPath, -1L)
        }
        return ResolvedUriInfo(resolvedPath, deletableMediaUri)
    }

    private fun queryDataColumn(resolver: android.content.ContentResolver, uri: Uri): String? =
        runCatching {
            resolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()

    private suspend fun purgeMediaStoreAndScan(context: Context, path: String) {
        if (runCatching { File(path).exists() }.getOrDefault(false)) return
        val appContext = context.applicationContext
        val resolver = appContext.contentResolver
        val collections = listOf(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )
        for (collection in collections) {
            val matchingIds = runCatching {
                val ids = mutableListOf<Long>()
                resolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(path),
                    null
                )?.use { c ->
                    while (c.moveToNext()) {
                        ids.add(c.getLong(0))
                    }
                }
                ids
            }.getOrDefault(emptyList())
            for (id in matchingIds) {
                runCatching {
                    resolver.delete(ContentUris.withAppendedId(collection, id), null, null)
                }
            }
            runCatching {
                resolver.delete(collection, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(path))
            }
        }
        val scanDone = CompletableDeferred<Unit>()
        runCatching {
            MediaScannerConnection.scanFile(
                appContext,
                arrayOf(path),
                null
            ) { _, _ -> scanDone.complete(Unit) }
        }.onFailure { scanDone.complete(Unit) }
        withTimeoutOrNull(1500L) { scanDone.await() }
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
        val file = PrivateVaultManager.findVmxFile(context, entry.id)
            ?: throw FileNotFoundException("Vault file is missing")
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

internal class VaultDecryptInputStream(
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
