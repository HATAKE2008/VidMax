package com.vidmax.player.tools

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaScannerConnection
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Proxy
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * LocalSend Protocol v2.1 engine for LAN discovery, peer-to-peer sending/receiving
 * (interoperable with official LocalSend apps on Android/iOS/Windows/macOS/Linux),
 * plus Reverse File Transfer (browser download/upload link + ZXing QR code).
 */
object LocalSendDefaults {
    const val MULTICAST_GROUP = "224.0.0.167"
    const val DEFAULT_PORT = 53317
    const val PROTOCOL_VERSION = "2.1"
    const val BUFFER_SIZE = 64 * 1024
    const val OFFER_TIMEOUT_MS = 60_000L
}

enum class LocalSendMode {
    SEND_NEARBY,
    SEND_LINK,
    RECEIVE
}

enum class TransferState {
    IDLE,
    WAITING_ACCEPT,
    TRANSFERRING,
    COMPLETED,
    FAILED,
    CANCELLED,
    PIN_REQUIRED
}

data class LocalSendDevice(
    val alias: String,
    val version: String,
    val deviceModel: String,
    val deviceType: String,
    val fingerprint: String,
    val ip: String,
    val port: Int,
    val protocol: String,
    val download: Boolean,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class SendFileItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val file: File? = null,
    val uri: Uri? = null
)

data class OfferedFile(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val fileType: String,
    val sha256: String?
)

data class IncomingTransferOffer(
    val sessionId: String,
    val senderAlias: String,
    val senderModel: String,
    val senderIp: String,
    val files: List<OfferedFile>,
    val responseDeferred: CompletableDeferred<Boolean>
) {
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }
}

data class TransferProgress(
    val currentFileName: String = "",
    val currentFileIndex: Int = 0,
    val totalFiles: Int = 0,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val state: TransferState = TransferState.IDLE,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class ReceivedFileRecord(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val receivedAtMs: Long = System.currentTimeMillis()
)

/** Returns local IPv4 addresses sorted with Wi-Fi / hotspot interfaces first. */
fun getLocalIpv4Addresses(): List<String> {
    val prioritized = mutableListOf<Pair<Int, String>>()
    runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement()
            if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
            val name = nif.name.lowercase(Locale.US)
            val priority = when {
                name.startsWith("wlan") -> 0
                name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 1
                name.startsWith("eth") -> 2
                name.startsWith("rndis") || name.startsWith("bt-pan") -> 3
                else -> 4
            }
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                    val host = addr.hostAddress ?: continue
                    if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("172.")) {
                        prioritized.add(priority to host)
                    } else {
                        prioritized.add((priority + 10) to host)
                    }
                }
            }
        }
    }
    return prioritized.sortedBy { it.first }.map { it.second }.distinct()
}

/** Generates a crisp QR bitmap using ZXing core (Apache 2.0). */
fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}

fun formatToolFileSize(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.1f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }
}

fun guessMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isEmpty()) return "application/octet-stream"
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: when (ext) {
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "opus" -> "audio/opus"
            "mp3" -> "audio/mpeg"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
}

fun resolveSendFileFromUri(context: Context, uri: Uri): SendFileItem? {
    return runCatching {
        var name = "shared_file"
        var size = -1L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
            }
        }
        if (size < 0L) {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                size = afd.length
            }
        }
        val mime = context.contentResolver.getType(uri) ?: guessMimeType(name)
        SendFileItem(
            fileName = sanitizeFileName(name),
            sizeBytes = size.coerceAtLeast(0L),
            mimeType = mime,
            uri = uri
        )
    }.getOrNull()
}

fun sanitizeFileName(raw: String): String {
    val stripped = raw
        .replace('\\', '/')
        .substringAfterLast('/')
        .replace("\u0000", "")
        .replace(Regex("[\\r\\n\\t:*?\"<>|]"), "_")
        .trim()
        .trimStart('.')
    return if (stripped.isBlank() || stripped == "." || stripped == "..") {
        "file_${System.currentTimeMillis()}"
    } else {
        stripped.take(180)
    }
}

fun uniqueDestinationFile(dir: File, rawName: String): File {
    val safeName = sanitizeFileName(rawName)
    var candidate = File(dir, safeName)
    if (!candidate.exists()) return candidate
    val dot = safeName.lastIndexOf('.')
    val base = if (dot > 0) safeName.substring(0, dot) else safeName
    val ext = if (dot > 0) safeName.substring(dot) else ""
    var counter = 1
    while (candidate.exists()) {
        candidate = File(dir, "$base ($counter)$ext")
        counter++
    }
    return candidate
}

fun getVidMaxDownloadDir(context: Context): File {
    val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val dir = File(publicDownloads, "VidMax")
    if (!dir.exists()) dir.mkdirs()
    return if (dir.exists() && dir.canWrite()) {
        dir
    } else {
        val fallback = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "VidMax")
        if (!fallback.exists()) fallback.mkdirs()
        fallback
    }
}

private fun publishReceivedFileIfPrivate(appContext: Context, file: File, mime: String): File {
    val isPrivate = file.absolutePath.contains("/Android/data/") ||
        file.absolutePath.startsWith(appContext.filesDir.absolutePath)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isPrivate) {
        val resolver = appContext.contentResolver
        var insertedUri: Uri? = null
        val published = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VidMax/")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            insertedUri = uri
            val out = resolver.openOutputStream(uri, "w") ?: return@runCatching null
            FileInputStream(file).use { input ->
                out.use { output ->
                    input.copyTo(output, 64 * 1024)
                    output.flush()
                }
            }
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }, null, null)
            val resolvedPath = resolver.query(
                uri,
                arrayOf(MediaStore.Downloads.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(MediaStore.Downloads.DATA)
                    if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                } else null
            }
            val publicFile = resolvedPath?.takeIf { it.isNotBlank() }?.let { File(it) }
            if (publicFile != null) {
                runCatching { file.delete() }
                MediaScannerConnection.scanFile(appContext, arrayOf(publicFile.absolutePath), arrayOf(mime), null)
                publicFile
            } else {
                file
            }
        }.onFailure {
            insertedUri?.let { u -> runCatching { resolver.delete(u, null, null) } }
        }.getOrNull()
        if (published != null) return published
    }
    MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), arrayOf(mime), null)
    return file
}

/**
 * OkHttp client tuned for local LAN LocalSend transfers.
 * Accepts self-signed certificates because official LocalSend apps generate
 * ephemeral self-signed TLS certs for LAN HTTPS transfers.
 */
@SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
fun createLocalSendOkHttpClient(connectTimeoutMs: Long = 3_000L): OkHttpClient {
    val trustAll = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
    }
    return OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(10, TimeUnit.MINUTES)
        .sslSocketFactory(sslContext.socketFactory, trustAll)
        .hostnameVerifier { _, _ -> true }
        .retryOnConnectionFailure(true)
        .build()
}

private class ReceiveSession(
    val sessionId: String,
    val senderIp: String,
    val files: Map<String, OfferedFile>,
    val tokens: Map<String, String>,
    @Volatile var cancelled: Boolean = false,
    val activeTempFiles: ConcurrentHashMap<String, File> = ConcurrentHashMap()
)

class LocalSendNode(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = createLocalSendOkHttpClient(connectTimeoutMs = 3_000L)
    private val probeClient = createLocalSendOkHttpClient(connectTimeoutMs = 1_200L)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val alias: String = "VidMax (${Build.MODEL.take(20)})"
    val deviceModel: String = Build.MODEL
    val fingerprint: String = run {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }
    }

    private var server: LocalSendHttpServer? = null
    private var multicastSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var discoveryJob: Job? = null
    private var announceJob: Job? = null
    private var scanJob: Job? = null

    @Volatile private var currentMode: LocalSendMode = LocalSendMode.RECEIVE
    @Volatile private var serverPort: Int = LocalSendDefaults.DEFAULT_PORT
    @Volatile private var quickSave: Boolean = false
    @Volatile private var requiredPin: String? = null
    @Volatile private var sharedFiles: List<SendFileItem> = emptyList()
    @Volatile private var downloadSessionId: String = UUID.randomUUID().toString()
    @Volatile private var currentReceiveSession: ReceiveSession? = null

    private val deviceMap = ConcurrentHashMap<String, LocalSendDevice>()
    private val _discoveredDevices = MutableStateFlow<List<LocalSendDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<LocalSendDevice>> = _discoveredDevices.asStateFlow()

    private val _localIp = MutableStateFlow(getLocalIpv4Addresses().firstOrNull() ?: "")
    val localIp: StateFlow<String> = _localIp.asStateFlow()

    private val _activePort = MutableStateFlow(LocalSendDefaults.DEFAULT_PORT)
    val activePort: StateFlow<Int> = _activePort.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _serverRunning = MutableStateFlow(false)
    val serverRunning: StateFlow<Boolean> = _serverRunning.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    private val _incomingOffer = MutableStateFlow<IncomingTransferOffer?>(null)
    val incomingOffer: StateFlow<IncomingTransferOffer?> = _incomingOffer.asStateFlow()

    private val _receiveProgress = MutableStateFlow(TransferProgress())
    val receiveProgress: StateFlow<TransferProgress> = _receiveProgress.asStateFlow()

    private val _receivedFiles = MutableStateFlow<List<ReceivedFileRecord>>(emptyList())
    val receivedFiles: StateFlow<List<ReceivedFileRecord>> = _receivedFiles.asStateFlow()

    private val _downloadCount = MutableStateFlow(0)
    val downloadCount: StateFlow<Int> = _downloadCount.asStateFlow()

    var onFileReceived: ((ReceivedFileRecord) -> Unit)? = null

    fun setQuickSave(enabled: Boolean) {
        quickSave = enabled
    }

    fun setPin(pin: String?) {
        requiredPin = pin?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun updateSharedFiles(files: List<SendFileItem>) {
        sharedFiles = files.toList()
        downloadSessionId = UUID.randomUUID().toString()
        _downloadCount.value = 0
    }

    fun refreshLocalIp(): String {
        val ip = getLocalIpv4Addresses().firstOrNull() ?: ""
        _localIp.value = ip
        return ip
    }

    fun start(mode: LocalSendMode) {
        currentMode = mode
        refreshLocalIp()
        startHttpServer()
        if (mode == LocalSendMode.SEND_NEARBY || mode == LocalSendMode.RECEIVE) {
            startMulticastDiscovery()
        } else {
            stopMulticastDiscovery()
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        _isScanning.value = false
        stopMulticastDiscovery()
        stopHttpServer()
        _incomingOffer.value?.responseDeferred?.complete(false)
        _incomingOffer.value = null
        currentReceiveSession?.cancelled = true
        currentReceiveSession = null
        scope.cancel()
    }

    fun respondToOffer(accepted: Boolean) {
        val offer = _incomingOffer.value ?: return
        offer.responseDeferred.complete(accepted)
        _incomingOffer.value = null
    }

    private fun startHttpServer() {
        if (server != null) return
        _serverError.value = null
        val candidate = try {
            LocalSendHttpServer(LocalSendDefaults.DEFAULT_PORT).also {
                it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            }
        } catch (_: IOException) {
            runCatching {
                LocalSendHttpServer(0).also {
                    it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                }
            }.getOrNull()
        }
        if (candidate != null) {
            server = candidate
            serverPort = candidate.listeningPort
            _activePort.value = serverPort
            _serverRunning.value = true
        } else {
            _serverRunning.value = false
            _serverError.value = "Failed to start local server"
        }
    }

    private fun stopHttpServer() {
        runCatching { server?.stop() }
        server = null
        _serverRunning.value = false
    }

    private fun startMulticastDiscovery() {
        if (discoveryJob?.isActive == true) {
            sendMulticastAnnounce(announce = true)
            return
        }
        discoveryJob = scope.launch {
            runCatching {
                val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                multicastLock = wm?.createMulticastLock("vidmax_localsend")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
            val socket = runCatching {
                MulticastSocket(LocalSendDefaults.DEFAULT_PORT).apply {
                    reuseAddress = true
                    soTimeout = 1500
                    joinGroup(InetAddress.getByName(LocalSendDefaults.MULTICAST_GROUP))
                }
            }.getOrNull() ?: return@launch

            multicastSocket = socket
            val buf = ByteArray(4096)

            announceJob?.cancel()
            announceJob = scope.launch {
                repeat(3) {
                    if (!isActive) return@launch
                    sendMulticastAnnounce(announce = true)
                    delay(800L)
                }
                while (isActive) {
                    delay(8_000L)
                    sendMulticastAnnounce(announce = false)
                }
            }

            while (isActive && !socket.isClosed) {
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val ip = packet.address?.hostAddress ?: continue
                    val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val obj = JSONObject(raw)
                    val peerFp = obj.optString("fingerprint", "")
                    if (peerFp.isBlank() || peerFp == fingerprint) continue

                    val device = LocalSendDevice(
                        alias = obj.optString("alias", "Device"),
                        version = obj.optString("version", "2.0"),
                        deviceModel = obj.optString("deviceModel", "Unknown"),
                        deviceType = obj.optString("deviceType", "mobile"),
                        fingerprint = peerFp,
                        ip = ip,
                        port = obj.optInt("port", LocalSendDefaults.DEFAULT_PORT),
                        protocol = obj.optString("protocol", "https").lowercase(Locale.US),
                        download = obj.optBoolean("download", false)
                    )
                    addOrUpdateDevice(device)

                    if (obj.optBoolean("announce", false)) {
                        scope.launch {
                            registerWithPeer(device.ip, device.port, device.protocol)
                            sendMulticastAnnounce(announce = false)
                        }
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    // Loop to check isActive
                } catch (_: Exception) {
                    if (!isActive) break
                }
            }
        }
    }

    private fun stopMulticastDiscovery() {
        announceJob?.cancel()
        announceJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        runCatching {
            val group = InetAddress.getByName(LocalSendDefaults.MULTICAST_GROUP)
            multicastSocket?.leaveGroup(group)
        }
        runCatching { multicastSocket?.close() }
        multicastSocket = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    fun sendDiscoveryPulse() {
        refreshLocalIp()
        scope.launch {
            sendMulticastAnnounce(announce = true)
        }
    }

    private fun sendMulticastAnnounce(announce: Boolean) {
        scope.launch {
            runCatching {
                val payload = buildInfoJson(includePort = true, includeAnnounce = announce).toString().toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName(LocalSendDefaults.MULTICAST_GROUP)
                val packet = DatagramPacket(payload, payload.size, group, LocalSendDefaults.DEFAULT_PORT)
                val sock = multicastSocket
                if (sock != null && !sock.isClosed) {
                    sock.send(packet)
                } else {
                    MulticastSocket().use { temp ->
                        temp.send(packet)
                    }
                }
            }
        }
    }

    /** Probes /24 subnet concurrently on port 53317 when multicast is blocked by a router/hotspot. */
    fun scanSubnet() {
        if (scanJob?.isActive == true) return
        val ip = refreshLocalIp()
        if (!ip.contains('.')) return
        val prefix = ip.substringBeforeLast('.')
        _isScanning.value = true
        sendMulticastAnnounce(announce = true)

        scanJob = scope.launch {
            try {
                val limiter = Semaphore(24)
                val jobs = (1..254).map { host ->
                    val targetIp = "$prefix.$host"
                    if (targetIp == ip) return@map null
                    launch {
                        limiter.withPermit {
                            val found = registerWithPeer(targetIp, LocalSendDefaults.DEFAULT_PORT, "https")
                                ?: registerWithPeer(targetIp, LocalSendDefaults.DEFAULT_PORT, "http")
                            if (found != null) addOrUpdateDevice(found)
                        }
                    }
                }
                jobs.forEach { it?.join() }
            } finally {
                _isScanning.value = false
            }
        }
    }

    suspend fun probePeer(host: String, port: Int = LocalSendDefaults.DEFAULT_PORT): LocalSendDevice? =
        withContext(Dispatchers.IO) {
            val cleanHost = host.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .substringBefore(':')
            if (cleanHost.isBlank()) return@withContext null
            val device = registerWithPeer(cleanHost, port, "https")
                ?: registerWithPeer(cleanHost, port, "http")
            if (device != null) addOrUpdateDevice(device)
            device
        }

    private fun registerWithPeer(ip: String, port: Int, protocol: String): LocalSendDevice? {
        return runCatching {
            val url = "$protocol://$ip:$port/api/localsend/v2/register"
            val body = RequestBody.create(jsonMediaType, buildInfoJson(includePort = true, includeAnnounce = null).toString())
            val req = Request.Builder().url(url).post(body).build()
            probeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val text = resp.body?.string() ?: return@runCatching null
                val obj = JSONObject(text)
                val peerFp = obj.optString("fingerprint", "$ip:$port")
                if (peerFp == fingerprint) return@runCatching null
                LocalSendDevice(
                    alias = obj.optString("alias", "LocalSend Device"),
                    version = obj.optString("version", "2.0"),
                    deviceModel = obj.optString("deviceModel", "Unknown"),
                    deviceType = obj.optString("deviceType", "desktop"),
                    fingerprint = peerFp,
                    ip = ip,
                    port = port,
                    protocol = protocol,
                    download = obj.optBoolean("download", false)
                )
            }
        }.getOrNull()
    }

    private fun addOrUpdateDevice(device: LocalSendDevice) {
        val key = "${device.ip}:${device.port}"
        deviceMap[key] = device
        _discoveredDevices.value = deviceMap.values
            .sortedByDescending { it.lastSeenMs }
            .toList()
    }

    private fun buildInfoJson(includePort: Boolean, includeAnnounce: Boolean?): JSONObject {
        return JSONObject().apply {
            put("alias", alias)
            put("version", LocalSendDefaults.PROTOCOL_VERSION)
            put("deviceModel", deviceModel)
            put("deviceType", "mobile")
            put("fingerprint", fingerprint)
            if (includePort) {
                put("port", serverPort)
                put("protocol", "http")
            }
            put("download", currentMode == LocalSendMode.SEND_LINK && sharedFiles.isNotEmpty())
            if (includeAnnounce != null) {
                put("announce", includeAnnounce)
            }
        }
    }

    /** Sends selected files to an official LocalSend or VidMax peer using Upload API v2. */
    suspend fun sendFilesToPeer(
        peer: LocalSendDevice,
        files: List<SendFileItem>,
        pin: String? = null,
        onProgress: (TransferProgress) -> Unit,
        isCancelled: () -> Boolean
    ): TransferState = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext TransferState.FAILED
        val totalBytesAll = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        onProgress(
            TransferProgress(
                currentFileName = files.first().fileName,
                currentFileIndex = 1,
                totalFiles = files.size,
                totalBytes = totalBytesAll,
                state = TransferState.WAITING_ACCEPT
            )
        )

        val filesJson = JSONObject()
        files.forEach { item ->
            filesJson.put(
                item.id,
                JSONObject().apply {
                    put("id", item.id)
                    put("fileName", item.fileName)
                    put("size", item.sizeBytes)
                    put("fileType", item.mimeType)
                }
            )
        }
        val preparePayload = JSONObject().apply {
            put("info", buildInfoJson(includePort = true, includeAnnounce = null))
            put("files", filesJson)
        }
        val pinParam = pin?.trim()?.takeIf { it.isNotEmpty() }?.let {
            "?pin=${URLEncoder.encode(it, "UTF-8")}"
        } ?: ""
        val baseUrl = "${peer.protocol}://${peer.ip}:${peer.port}/api/localsend/v2"
        val prepareReq = Request.Builder()
            .url("$baseUrl/prepare-upload$pinParam")
            .post(RequestBody.create(jsonMediaType, preparePayload.toString()))
            .build()

        var sessionId = ""
        val acceptedTokens = mutableMapOf<String, String>()
        try {
            httpClient.newCall(prepareReq).execute().use { resp ->
                when (resp.code) {
                    204 -> {
                        onProgress(TransferProgress(totalFiles = files.size, bytesTransferred = totalBytesAll, totalBytes = totalBytesAll, state = TransferState.COMPLETED))
                        return@withContext TransferState.COMPLETED
                    }
                    401 -> {
                        onProgress(TransferProgress(state = TransferState.PIN_REQUIRED, errorMessage = "PIN required"))
                        return@withContext TransferState.PIN_REQUIRED
                    }
                    403 -> {
                        onProgress(TransferProgress(state = TransferState.CANCELLED, errorMessage = "Rejected by receiver"))
                        return@withContext TransferState.CANCELLED
                    }
                    409 -> {
                        onProgress(TransferProgress(state = TransferState.FAILED, errorMessage = "Receiver is busy with another transfer"))
                        return@withContext TransferState.FAILED
                    }
                    in 200..299 -> {
                        val body = JSONObject(resp.body?.string().orEmpty())
                        sessionId = body.optString("sessionId", "")
                        val map = body.optJSONObject("files") ?: JSONObject()
                        val keys = map.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            acceptedTokens[k] = map.getString(k)
                        }
                    }
                    else -> {
                        onProgress(TransferProgress(state = TransferState.FAILED, errorMessage = "HTTP ${resp.code}"))
                        return@withContext TransferState.FAILED
                    }
                }
            }
        } catch (e: Exception) {
            onProgress(TransferProgress(state = TransferState.FAILED, errorMessage = e.message ?: "Connection failed"))
            return@withContext TransferState.FAILED
        }

        if (isCancelled()) {
            sendCancel(baseUrl, sessionId)
            onProgress(TransferProgress(state = TransferState.CANCELLED))
            return@withContext TransferState.CANCELLED
        }

        val acceptedFiles = files.filter { acceptedTokens.containsKey(it.id) }
        val acceptedTotal = acceptedFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        var sentOverall = 0L
        val startTimeNs = System.nanoTime()

        for ((idx, item) in acceptedFiles.withIndex()) {
            if (isCancelled()) {
                sendCancel(baseUrl, sessionId)
                onProgress(TransferProgress(bytesTransferred = sentOverall, totalBytes = acceptedTotal, state = TransferState.CANCELLED))
                return@withContext TransferState.CANCELLED
            }
            val token = acceptedTokens[item.id] ?: continue
            val uploadUrl = "$baseUrl/upload" +
                "?sessionId=${URLEncoder.encode(sessionId, "UTF-8")}" +
                "&fileId=${URLEncoder.encode(item.id, "UTF-8")}" +
                "&token=${URLEncoder.encode(token, "UTF-8")}"

            val mediaType = runCatching { item.mimeType.toMediaType() }.getOrElse {
                "application/octet-stream".toMediaType()
            }
            val requestBody = object : RequestBody() {
                override fun contentType() = mediaType
                override fun contentLength(): Long = if (item.sizeBytes > 0L) item.sizeBytes else -1L
                override fun writeTo(sink: BufferedSink) {
                    val input: InputStream = when {
                        item.file != null -> FileInputStream(item.file)
                        item.uri != null -> appContext.contentResolver.openInputStream(item.uri)
                        else -> null
                    } ?: throw IOException("Cannot open ${item.fileName}")

                    val buffer = ByteArray(LocalSendDefaults.BUFFER_SIZE)
                    var lastEmit = 0L
                    input.use { stream ->
                        while (true) {
                            if (isCancelled()) throw IOException("Cancelled")
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            sink.write(buffer, 0, read)
                            sentOverall += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 80L) {
                                lastEmit = now
                                val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                onProgress(
                                    TransferProgress(
                                        currentFileName = item.fileName,
                                        currentFileIndex = idx + 1,
                                        totalFiles = acceptedFiles.size,
                                        bytesTransferred = sentOverall,
                                        totalBytes = acceptedTotal,
                                        speedBytesPerSec = (sentOverall / elapsedSec).toLong(),
                                        state = TransferState.TRANSFERRING
                                    )
                                )
                            }
                        }
                    }
                }
            }

            try {
                val req = Request.Builder().url(uploadUrl).post(requestBody).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val msg = if (isCancelled()) "Cancelled" else "Upload failed (HTTP ${resp.code})"
                        onProgress(TransferProgress(state = if (isCancelled()) TransferState.CANCELLED else TransferState.FAILED, errorMessage = msg))
                        return@withContext if (isCancelled()) TransferState.CANCELLED else TransferState.FAILED
                    }
                }
            } catch (e: Exception) {
                if (isCancelled()) {
                    sendCancel(baseUrl, sessionId)
                    onProgress(TransferProgress(state = TransferState.CANCELLED))
                    return@withContext TransferState.CANCELLED
                }
                onProgress(TransferProgress(state = TransferState.FAILED, errorMessage = e.message ?: "Transfer error"))
                return@withContext TransferState.FAILED
            }
        }

        val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
        onProgress(
            TransferProgress(
                currentFileName = acceptedFiles.lastOrNull()?.fileName.orEmpty(),
                currentFileIndex = acceptedFiles.size,
                totalFiles = acceptedFiles.size,
                bytesTransferred = sentOverall,
                totalBytes = acceptedTotal,
                speedBytesPerSec = (sentOverall / elapsedSec).toLong(),
                state = TransferState.COMPLETED
            )
        )
        TransferState.COMPLETED
    }

    private fun sendCancel(baseUrl: String, sessionId: String) {
        if (sessionId.isBlank()) return
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/cancel?sessionId=${URLEncoder.encode(sessionId, "UTF-8")}")
                .post(RequestBody.create(null, ByteArray(0)))
                .build()
            probeClient.newCall(req).execute().close()
        }
    }

    private inner class LocalSendHttpServer(port: Int) : NanoHTTPD("0.0.0.0", port) {

        override fun serve(session: IHTTPSession): Response {
            val uri = session.uri ?: "/"
            val method = session.method
            return try {
                when {
                    method == Method.GET && uri == "/api/localsend/v2/info" -> {
                        jsonResponse(Response.Status.OK, buildInfoJson(includePort = false, includeAnnounce = null))
                    }
                    method == Method.POST && uri == "/api/localsend/v2/register" -> handleRegister(session)
                    method == Method.POST && uri == "/api/localsend/v2/prepare-upload" -> handlePrepareUpload(session)
                    method == Method.POST && uri == "/api/localsend/v2/upload" -> handleUpload(session)
                    method == Method.POST && uri == "/api/localsend/v2/cancel" -> handleCancel(session)
                    method == Method.POST && uri == "/api/localsend/v2/prepare-download" -> handlePrepareDownload(session)
                    method == Method.GET && uri == "/api/localsend/v2/download" -> handleDownload(session)
                    method == Method.GET && (uri == "/" || uri == "/index.html") -> handleWebPage()
                    method == Method.GET && uri.startsWith("/download/") -> handleDirectWebDownload(session, uri.removePrefix("/download/"))
                    method == Method.POST && uri == "/upload" -> handleBrowserUpload(session)
                    method == Method.OPTIONS -> newFixedLengthResponse(Response.Status.OK, "text/plain", "")
                    else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
                }
            } catch (e: Exception) {
                newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", e.message ?: "Server error")
            }
        }

        private fun readBodyBytes(session: IHTTPSession, maxBytes: Int = 2 * 1024 * 1024): ByteArray {
            val len = session.headers["content-length"]?.toIntOrNull() ?: 0
            if (len <= 0) return ByteArray(0)
            val capped = len.coerceAtMost(maxBytes)
            val out = ByteArray(capped)
            var offset = 0
            val stream = session.inputStream
            while (offset < capped) {
                val read = stream.read(out, offset, capped - offset)
                if (read <= 0) break
                offset += read
            }
            return if (offset == capped) out else out.copyOf(offset)
        }

        private fun handleRegister(session: IHTTPSession): Response {
            val text = String(readBodyBytes(session), Charsets.UTF_8)
            val obj = runCatching { JSONObject(text) }.getOrNull()
            val remoteIp = session.remoteIpAddress ?: ""
            if (obj != null && remoteIp.isNotBlank()) {
                val peerFp = obj.optString("fingerprint", "$remoteIp:${obj.optInt("port", LocalSendDefaults.DEFAULT_PORT)}")
                if (peerFp != fingerprint) {
                    addOrUpdateDevice(
                        LocalSendDevice(
                            alias = obj.optString("alias", "Device"),
                            version = obj.optString("version", "2.0"),
                            deviceModel = obj.optString("deviceModel", "Unknown"),
                            deviceType = obj.optString("deviceType", "desktop"),
                            fingerprint = peerFp,
                            ip = remoteIp,
                            port = obj.optInt("port", LocalSendDefaults.DEFAULT_PORT),
                            protocol = obj.optString("protocol", "https").lowercase(Locale.US),
                            download = obj.optBoolean("download", false)
                        )
                    )
                }
            }
            return jsonResponse(Response.Status.OK, buildInfoJson(includePort = false, includeAnnounce = null))
        }

        private fun handlePrepareUpload(session: IHTTPSession): Response {
            val pin = requiredPin
            if (!pin.isNullOrEmpty() && session.parms["pin"] != pin) {
                return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "PIN required")
            }
            if (currentReceiveSession != null) {
                return newFixedLengthResponse(Response.Status.CONFLICT, "text/plain", "Another transfer is in progress")
            }
            val body = runCatching { JSONObject(String(readBodyBytes(session), Charsets.UTF_8)) }.getOrNull()
                ?: return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Invalid JSON")

            val infoObj = body.optJSONObject("info")
            val filesObj = body.optJSONObject("files")
                ?: return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Missing files")

            val offered = mutableListOf<OfferedFile>()
            val keys = filesObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val f = filesObj.optJSONObject(id) ?: continue
                offered.add(
                    OfferedFile(
                        id = f.optString("id", id),
                        fileName = sanitizeFileName(f.optString("fileName", "file")),
                        sizeBytes = f.optLong("size", 0L),
                        fileType = f.optString("fileType", "application/octet-stream"),
                        sha256 = f.optString("sha256", "").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
            }
            if (offered.isEmpty()) {
                return newFixedLengthResponse(Response.Status.NO_CONTENT, "text/plain", "")
            }

            val sessionId = UUID.randomUUID().toString()
            val accepted = if (quickSave) {
                true
            } else {
                val deferred = CompletableDeferred<Boolean>()
                val offer = IncomingTransferOffer(
                    sessionId = sessionId,
                    senderAlias = infoObj?.optString("alias", "Sender") ?: "Sender",
                    senderModel = infoObj?.optString("deviceModel", "") ?: "",
                    senderIp = session.remoteIpAddress ?: "",
                    files = offered,
                    responseDeferred = deferred
                )
                _incomingOffer.value = offer
                val result = kotlinx.coroutines.runBlocking {
                    withTimeoutOrNull(LocalSendDefaults.OFFER_TIMEOUT_MS) { deferred.await() } ?: false
                }
                if (_incomingOffer.value?.sessionId == sessionId) {
                    _incomingOffer.value = null
                }
                result
            }

            if (!accepted) {
                return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Rejected")
            }

            val fileMap = offered.associateBy { it.id }
            val tokenMap = offered.associate { it.id to UUID.randomUUID().toString() }
            currentReceiveSession = ReceiveSession(
                sessionId = sessionId,
                senderIp = session.remoteIpAddress ?: "",
                files = fileMap,
                tokens = tokenMap
            )

            _receiveProgress.value = TransferProgress(
                currentFileName = offered.first().fileName,
                currentFileIndex = 0,
                totalFiles = offered.size,
                bytesTransferred = 0L,
                totalBytes = offered.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                state = TransferState.TRANSFERRING
            )

            val respJson = JSONObject().apply {
                put("sessionId", sessionId)
                put("files", JSONObject(tokenMap))
            }
            return jsonResponse(Response.Status.OK, respJson)
        }

        private fun handleUpload(session: IHTTPSession): Response {
            val sessionId = session.parms["sessionId"] ?: return badRequest("Missing sessionId")
            val fileId = session.parms["fileId"] ?: return badRequest("Missing fileId")
            val token = session.parms["token"] ?: return badRequest("Missing token")
            val active = currentReceiveSession ?: return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "No active session")
            if (active.sessionId != sessionId || active.tokens[fileId] != token) {
                return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Invalid session or token")
            }
            val meta = active.files[fileId] ?: return badRequest("Unknown fileId")
            val contentLength = session.headers["content-length"]?.toLongOrNull() ?: meta.sizeBytes
            val saveDir = getVidMaxDownloadDir(appContext)
            val destFile = uniqueDestinationFile(saveDir, meta.fileName)
            active.activeTempFiles[fileId] = destFile

            val totalExpected = active.files.values.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            val startNs = System.nanoTime()
            val digest = if (meta.sha256 != null) MessageDigest.getInstance("SHA-256") else null
            var received = 0L
            var lastEmit = 0L
            val buffer = ByteArray(LocalSendDefaults.BUFFER_SIZE)

            try {
                FileOutputStream(destFile).use { fos ->
                    val input = session.inputStream
                    var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
                    while (remaining > 0L) {
                        if (active.cancelled) throw IOException("Cancelled")
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        digest?.update(buffer, 0, read)
                        received += read
                        if (remaining != Long.MAX_VALUE) remaining -= read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 80L) {
                            lastEmit = now
                            val elapsed = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                            _receiveProgress.value = TransferProgress(
                                currentFileName = meta.fileName,
                                currentFileIndex = _receiveProgress.value.currentFileIndex.coerceAtLeast(1),
                                totalFiles = active.files.size,
                                bytesTransferred = received,
                                totalBytes = if (contentLength > 0L) contentLength else totalExpected,
                                speedBytesPerSec = (received / elapsed).toLong(),
                                state = TransferState.TRANSFERRING
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                runCatching { destFile.delete() }
                active.activeTempFiles.remove(fileId)
                if (active.cancelled) {
                    currentReceiveSession = null
                    _receiveProgress.value = TransferProgress(state = TransferState.CANCELLED)
                    return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Cancelled")
                }
                _receiveProgress.value = TransferProgress(state = TransferState.FAILED, errorMessage = "Receive failed")
                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Write error")
            }

            active.activeTempFiles.remove(fileId)
            if (digest != null && meta.sha256 != null) {
                val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHex.equals(meta.sha256, ignoreCase = true)) {
                    runCatching { destFile.delete() }
                    return newFixedLengthResponse(
                        Response.Status.lookup(422) ?: Response.Status.BAD_REQUEST,
                        "text/plain",
                        "Checksum mismatch"
                    )
                }
            }

            val mime = guessMimeType(destFile.name)
            val finalFile = publishReceivedFileIfPrivate(appContext, destFile, mime)
            val record = ReceivedFileRecord(finalFile, finalFile.name, finalFile.length(), mime)
            _receivedFiles.value = listOf(record) + _receivedFiles.value
            onFileReceived?.invoke(record)

            val doneCount = (_receiveProgress.value.currentFileIndex + 1).coerceAtMost(active.files.size)
            val isLast = doneCount >= active.files.size
            _receiveProgress.value = TransferProgress(
                currentFileName = meta.fileName,
                currentFileIndex = doneCount,
                totalFiles = active.files.size,
                bytesTransferred = received,
                totalBytes = if (contentLength > 0L) contentLength else totalExpected,
                state = if (isLast) TransferState.COMPLETED else TransferState.TRANSFERRING
            )
            if (isLast) {
                currentReceiveSession = null
            }
            return newFixedLengthResponse(Response.Status.OK, "text/plain", "")
        }

        private fun handleCancel(session: IHTTPSession): Response {
            val sessionId = session.parms["sessionId"]
            val active = currentReceiveSession
            if (active != null && (sessionId == null || active.sessionId == sessionId)) {
                active.cancelled = true
                active.activeTempFiles.values.forEach { runCatching { it.delete() } }
                active.activeTempFiles.clear()
                currentReceiveSession = null
                _receiveProgress.value = TransferProgress(state = TransferState.CANCELLED)
            }
            return newFixedLengthResponse(Response.Status.OK, "text/plain", "")
        }

        private fun handlePrepareDownload(session: IHTTPSession): Response {
            val pin = requiredPin
            if (!pin.isNullOrEmpty() && session.parms["pin"] != pin) {
                return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "PIN required")
            }
            val filesObj = JSONObject()
            sharedFiles.forEach { item ->
                filesObj.put(
                    item.id,
                    JSONObject().apply {
                        put("id", item.id)
                        put("fileName", item.fileName)
                        put("size", item.sizeBytes)
                        put("fileType", item.mimeType)
                    }
                )
            }
            val resp = JSONObject().apply {
                put("info", buildInfoJson(includePort = false, includeAnnounce = null))
                put("sessionId", downloadSessionId)
                put("files", filesObj)
            }
            return jsonResponse(Response.Status.OK, resp)
        }

        private fun handleDownload(session: IHTTPSession): Response {
            val fileId = session.parms["fileId"] ?: return badRequest("Missing fileId")
            val item = sharedFiles.firstOrNull { it.id == fileId }
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "File not found")
            return serveFileWithRange(session, item)
        }

        private fun handleDirectWebDownload(session: IHTTPSession, encodedId: String): Response {
            val pin = requiredPin
            if (!pin.isNullOrEmpty() && session.parms["pin"] != pin) {
                return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "PIN required")
            }
            val id = runCatching { URLDecoder.decode(encodedId, "UTF-8") }.getOrDefault(encodedId)
            val item = sharedFiles.firstOrNull { it.id == id }
                ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "File not found")
            return serveFileWithRange(session, item)
        }

        private fun serveFileWithRange(session: IHTTPSession, item: SendFileItem): Response {
            val totalSize = item.sizeBytes.coerceAtLeast(0L)
            val rangeHeader = session.headers["range"]
            var start = 0L
            var end = if (totalSize > 0L) totalSize - 1L else -1L
            var partial = false

            if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && totalSize > 0L) {
                val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
                val parts = spec.split('-')
                val parsedStart = parts.getOrNull(0)?.toLongOrNull()
                val parsedEnd = parts.getOrNull(1)?.toLongOrNull()
                if (parsedStart != null) {
                    start = parsedStart.coerceIn(0L, totalSize - 1L)
                    end = parsedEnd?.coerceIn(start, totalSize - 1L) ?: (totalSize - 1L)
                    partial = true
                }
            }

            val stream: InputStream = when {
                item.file != null && item.file.exists() -> FileInputStream(item.file)
                item.uri != null -> appContext.contentResolver.openInputStream(item.uri)
                else -> null
            } ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "File unavailable")

            if (start > 0L) {
                var skipped = 0L
                while (skipped < start) {
                    val s = stream.skip(start - skipped)
                    if (s <= 0L) {
                        if (stream.read() < 0) break
                        skipped++
                    } else {
                        skipped += s
                    }
                }
            } else {
                _downloadCount.value = _downloadCount.value + 1
            }

            val contentLen = if (totalSize > 0L) (end - start + 1L) else -1L
            val bounded = if (contentLen >= 0L) BoundedInputStream(stream, contentLen) else stream
            val status = if (partial) Response.Status.PARTIAL_CONTENT else Response.Status.OK
            val resp = if (contentLen >= 0L) {
                newFixedLengthResponse(status, item.mimeType, bounded, contentLen)
            } else {
                newChunkedResponse(status, item.mimeType, bounded)
            }
            resp.addHeader("Accept-Ranges", "bytes")
            val encodedName = URLEncoder.encode(item.fileName, "UTF-8").replace("+", "%20")
            resp.addHeader("Content-Disposition", "attachment; filename=\"${item.fileName}\"; filename*=UTF-8''$encodedName")
            if (partial && totalSize > 0L) {
                resp.addHeader("Content-Range", "bytes $start-$end/$totalSize")
            }
            return resp
        }

        private fun handleBrowserUpload(session: IHTTPSession): Response {
            val pin = requiredPin
            if (!pin.isNullOrEmpty() && session.headers["x-pin"] != pin && session.parms["pin"] != pin) {
                return newFixedLengthResponse(Response.Status.UNAUTHORIZED, "text/plain", "Invalid PIN")
            }
            val rawName = session.headers["x-file-name"]?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            } ?: "upload_${System.currentTimeMillis()}"
            val contentLength = session.headers["content-length"]?.toLongOrNull() ?: -1L
            val saveDir = getVidMaxDownloadDir(appContext)
            val destFile = uniqueDestinationFile(saveDir, rawName)

            val buffer = ByteArray(LocalSendDefaults.BUFFER_SIZE)
            var received = 0L
            val startNs = System.nanoTime()
            var lastEmit = 0L
            try {
                FileOutputStream(destFile).use { fos ->
                    val input = session.inputStream
                    var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
                    while (remaining > 0L) {
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        received += read
                        if (remaining != Long.MAX_VALUE) remaining -= read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 80L) {
                            lastEmit = now
                            val elapsed = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                            _receiveProgress.value = TransferProgress(
                                currentFileName = destFile.name,
                                currentFileIndex = 1,
                                totalFiles = 1,
                                bytesTransferred = received,
                                totalBytes = if (contentLength > 0L) contentLength else received,
                                speedBytesPerSec = (received / elapsed).toLong(),
                                state = TransferState.TRANSFERRING
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                runCatching { destFile.delete() }
                _receiveProgress.value = TransferProgress(state = TransferState.FAILED, errorMessage = "Upload failed")
                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain", "Upload failed")
            }

            val mime = guessMimeType(destFile.name)
            val finalFile = publishReceivedFileIfPrivate(appContext, destFile, mime)
            val record = ReceivedFileRecord(finalFile, finalFile.name, finalFile.length(), mime)
            _receivedFiles.value = listOf(record) + _receivedFiles.value
            onFileReceived?.invoke(record)
            _receiveProgress.value = TransferProgress(
                currentFileName = destFile.name,
                currentFileIndex = 1,
                totalFiles = 1,
                bytesTransferred = received,
                totalBytes = received,
                state = TransferState.COMPLETED
            )
            return jsonResponse(Response.Status.OK, JSONObject().put("saved", destFile.name))
        }

        private fun handleWebPage(): Response {
            val html = if (currentMode == LocalSendMode.SEND_LINK) {
                buildDownloadPageHtml()
            } else {
                buildUploadPageHtml()
            }
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
        }

        private fun buildDownloadPageHtml(): String {
            val needsPin = !requiredPin.isNullOrEmpty()
            val rows = sharedFiles.joinToString("\n") { item ->
                val escName = htmlEscape(item.fileName)
                val sizeLabel = formatToolFileSize(item.sizeBytes)
                val link = "/download/${URLEncoder.encode(item.id, "UTF-8")}"
                """<div class="card"><div><div class="name">$escName</div><div class="meta">$sizeLabel</div></div><a class="btn" href="$link" onclick="return go(this)">Download</a></div>"""
            }.ifEmpty { """<p class="muted">No files shared right now.</p>""" }
            val pinSection = if (needsPin) {
                """<div class="pinBox"><label>PIN Required</label><input id="pin" type="password" placeholder="Enter PIN" /></div>"""
            } else ""
            return """
                <!DOCTYPE html>
                <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>VidMax — LocalSend Share</title>
                <style>
                  body{background:#121216;color:#f1f1f5;font-family:system-ui,-apple-system,sans-serif;margin:0;padding:24px;max-width:680px;margin-inline:auto}
                  h1{font-size:22px;margin:0 0 4px}.muted{color:#9ca0ad;font-size:13px;margin:0 0 20px}
                  .card{background:#1d1e25;border:1px solid #2b2d38;border-radius:16px;padding:14px 16px;margin-bottom:12px;display:flex;align-items:center;justify-content:space-between;gap:12px}
                  .name{font-size:15px;font-weight:600;word-break:break-all}.meta{font-size:12px;color:#9ca0ad;margin-top:3px}
                  .btn{background:#d0bcff;color:#1c1b1f;text-decoration:none;font-weight:600;font-size:13px;padding:10px 16px;border-radius:999px;white-space:nowrap}
                  .pinBox{margin-bottom:16px}.pinBox label{display:block;font-size:12px;color:#9ca0ad;margin-bottom:6px}
                  .pinBox input{width:100%;box-sizing:border-box;background:#1d1e25;color:#fff;border:1px solid #353746;border-radius:12px;padding:10px 12px;font-size:15px}
                </style></head><body>
                <h1>VidMax File Share</h1>
                <p class="muted">From ${htmlEscape(alias)} &middot; LocalSend v2 compatible</p>
                $pinSection
                $rows
                <script>
                  function go(a){var p=document.getElementById('pin');if(p&&p.value){a.href=a.getAttribute('href').split('?')[0]+'?pin='+encodeURIComponent(p.value);}return true;}
                </script></body></html>
            """.trimIndent()
        }

        private fun buildUploadPageHtml(): String {
            val needsPin = !requiredPin.isNullOrEmpty()
            val pinInput = if (needsPin) {
                """<input id="pin" type="password" placeholder="Enter receiver PIN" class="input"/>"""
            } else ""
            return """
                <!DOCTYPE html>
                <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                <title>Send to VidMax</title>
                <style>
                  body{background:#121216;color:#f1f1f5;font-family:system-ui,-apple-system,sans-serif;margin:0;padding:24px;max-width:600px;margin-inline:auto}
                  h1{font-size:22px;margin:0 0 4px}.muted{color:#9ca0ad;font-size:13px;margin:0 0 18px}
                  .drop{border:2px dashed #3c3f52;border-radius:20px;padding:36px 20px;text-align:center;background:#191a21;cursor:pointer}
                  .btn{margin-top:16px;background:#d0bcff;color:#1c1b1f;border:0;border-radius:999px;padding:12px 22px;font-size:14px;font-weight:600;cursor:pointer;width:100%}
                  .input{width:100%;box-sizing:border-box;background:#1d1e25;color:#fff;border:1px solid #353746;border-radius:12px;padding:10px 12px;font-size:15px;margin-bottom:12px}
                  .bar{height:8px;background:#262834;border-radius:99px;overflow:hidden;margin-top:14px}.fill{height:100%;width:0;background:#d0bcff;transition:width .15s}
                  #status{font-size:13px;color:#b8bcc8;margin-top:10px}
                </style></head><body>
                <h1>Send files to VidMax</h1>
                <p class="muted">Target: ${htmlEscape(alias)} (saved to Downloads/VidMax)</p>
                $pinInput
                <label class="drop" for="picker">
                  <div style="font-size:16px;font-weight:600">Tap to choose files</div>
                  <div class="muted" style="margin:6px 0 0">Videos, audio, photos, or any file</div>
                  <input id="picker" type="file" multiple style="display:none"/>
                </label>
                <button class="btn" onclick="uploadAll()">Send Files</button>
                <div class="bar"><div id="fill" class="fill"></div></div>
                <div id="status">Ready</div>
                <script>
                  async function uploadAll(){
                    const files=document.getElementById('picker').files;
                    const status=document.getElementById('status');
                    const fill=document.getElementById('fill');
                    const pinEl=document.getElementById('pin');
                    const pin=pinEl?pinEl.value:'';
                    if(!files.length){status.textContent='Choose at least one file.';return;}
                    for(let i=0;i<files.length;i++){
                      const f=files[i];
                      status.textContent='Uploading '+(i+1)+'/'+files.length+': '+f.name;
                      await new Promise((res,rej)=>{
                        const xhr=new XMLHttpRequest();
                        xhr.open('POST','/upload',true);
                        xhr.setRequestHeader('X-File-Name',encodeURIComponent(f.name));
                        if(pin)xhr.setRequestHeader('X-PIN',pin);
                        xhr.upload.onprogress=(e)=>{if(e.lengthComputable){fill.style.width=((e.loaded/e.total)*100)+'%';}};
                        xhr.onload=()=>xhr.status>=200&&xhr.status<300?res():rej(xhr.responseText||xhr.status);
                        xhr.onerror=()=>rej('Network error');
                        xhr.send(f);
                      }).catch(err=>{status.textContent='Failed: '+err;throw err;});
                    }
                    fill.style.width='100%';
                    status.textContent='Done! '+files.length+' file(s) sent.';
                  }
                </script></body></html>
            """.trimIndent()
        }

        private fun htmlEscape(s: String): String =
            s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

        private fun jsonResponse(status: Response.Status, obj: JSONObject): Response =
            newFixedLengthResponse(status, "application/json; charset=utf-8", obj.toString())

        private fun badRequest(msg: String): Response =
            newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", msg)
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private var remaining: Long
    ) : FilterInputStream(delegate) {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val maxRead = minOf(len.toLong(), remaining).toInt()
            val n = delegate.read(b, off, maxRead)
            if (n > 0) remaining -= n
            return n
        }
    }
}
