package com.xplay.media.network

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class WiFiDropTransferStatus {
    IN_PROGRESS,
    COMPLETED,
    FAILED,
}

enum class WiFiDropDirection {
    UPLOAD,
    DOWNLOAD,
}

data class WiFiDropTransfer(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val direction: WiFiDropDirection,
    val status: WiFiDropTransferStatus,
    val timestampMs: Long,
    val isVideo: Boolean = true,
)

data class WiFiDropServerState(
    val isRunning: Boolean = false,
    val ipAddress: String = "",
    val port: Int = 0,
    val accessPin: String = "",
    val qrToken: String = "",
    val errorMessage: String? = null,
    val transfers: List<WiFiDropTransfer> = emptyList(),
) {
    val displayAddress: String
        get() = if (ipAddress.isNotBlank() && port > 0) "$ipAddress : $port" else ""

    val url: String
        get() = if (ipAddress.isNotBlank() && port > 0) "http://$ipAddress:$port" else ""

    val qrUrl: String
        get() = if (url.isNotBlank() && qrToken.isNotBlank()) "$url/?token=$qrToken" else url
}

private data class ShareableMediaEntry(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val kind: String,
    val contentUri: Uri,
)

private data class PinFailureRecord(
    val failedCount: Int,
    val blockedUntilMs: Long,
)

/**
 * Pure-Kotlin local HTTP/1.1 Wi-Fi Drop server using [ServerSocket] on ports 8080..8090.
 * - Protected by a per-session 4-digit Access PIN and QR one-scan auto-login token.
 * - All protected endpoints (`/api/files`, `/download/{id}`, `/upload`) strictly require
 *   a valid `XPlaySession` HttpOnly SameSite=Strict cookie or `X-XPlay-Token` header.
 * - Brute-force protection blocks an IP for 30s after 5 failed PIN attempts (`HTTP 429`).
 * - Streams multipart uploads directly into MediaStore without buffering entire files in memory,
 *   and serves chunked downloads strictly from public MediaStore (never Private Vault files).
 */
class WiFiDropServer(
    private val context: Context,
    private val videosProvider: () -> List<VideoItem>,
    private val audioProvider: () -> List<AudioItem>,
    private val onMediaUploaded: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureRandom = SecureRandom()
    private val sessionTokens = ConcurrentHashMap.newKeySet<String>()
    private val failedAttemptsByIp = ConcurrentHashMap<String, PinFailureRecord>()
    private val vaultPathPrefix: String by lazy {
        File(context.filesDir, "vault").absolutePath
    }
    private val vaultTempPrefix: String by lazy {
        File(context.cacheDir, "vault_play").absolutePath
    }

    @Volatile
    private var activePin: String = ""

    @Volatile
    private var activeQrToken: String = ""

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _state = MutableStateFlow(WiFiDropServerState())
    val state: StateFlow<WiFiDropServerState> = _state.asStateFlow()

    fun start() {
        if (_state.value.isRunning) return
        val ip = resolveLocalWifiIpv4()
        if (ip == null) {
            _state.update {
                it.copy(
                    isRunning = false,
                    ipAddress = "",
                    port = 0,
                    errorMessage = "Connect to Wi-Fi or turn on Mobile Hotspot to use Wi-Fi Drop",
                )
            }
            return
        }

        scope.launch {
            var boundSocket: ServerSocket? = null
            var boundPort = 0
            for (candidate in 8080..8090) {
                try {
                    boundSocket = ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress("0.0.0.0", candidate))
                    }
                    boundPort = candidate
                    break
                } catch (_: Exception) {
                    // Try next port in range
                }
            }

            if (boundSocket == null) {
                _state.update {
                    it.copy(
                        isRunning = false,
                        errorMessage = "Ports 8080–8090 are currently busy.",
                    )
                }
                return@launch
            }

            sessionTokens.clear()
            failedAttemptsByIp.clear()
            val newPin = generatePin()
            val newQrToken = generateHexToken(32)
            activePin = newPin
            activeQrToken = newQrToken

            serverSocket = boundSocket
            _state.update {
                it.copy(
                    isRunning = true,
                    ipAddress = ip,
                    port = boundPort,
                    accessPin = newPin,
                    qrToken = newQrToken,
                    errorMessage = null,
                )
            }

            acceptJob = scope.launch {
                try {
                    while (!boundSocket.isClosed) {
                        val client = boundSocket.accept()
                        scope.launch { handleClient(client) }
                    }
                } catch (_: Exception) {
                    // Socket closed normally on stop()
                } finally {
                    clearSecurityState()
                    _state.update {
                        it.copy(
                            isRunning = false,
                            port = 0,
                            accessPin = "",
                            qrToken = "",
                        )
                    }
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clearSecurityState()
        _state.update {
            it.copy(
                isRunning = false,
                port = 0,
                accessPin = "",
                qrToken = "",
            )
        }
    }

    /**
     * Rotates the 4-digit Access PIN and QR auto-login token and immediately revokes
     * all existing browser sessions.
     */
    fun regeneratePin() {
        if (!_state.value.isRunning) return
        sessionTokens.clear()
        failedAttemptsByIp.clear()
        val newPin = generatePin()
        val newQrToken = generateHexToken(32)
        activePin = newPin
        activeQrToken = newQrToken
        _state.update {
            it.copy(
                accessPin = newPin,
                qrToken = newQrToken,
            )
        }
    }

    private fun clearSecurityState() {
        sessionTokens.clear()
        failedAttemptsByIp.clear()
        activePin = ""
        activeQrToken = ""
    }

    private fun generatePin(): String {
        return String.format(Locale.US, "%04d", secureRandom.nextInt(10_000))
    }

    private fun generateHexToken(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        val hexChars = CharArray(bytes.size * 2)
        val alphabet = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hexChars[i * 2] = alphabet[v ushr 4]
            hexChars[i * 2 + 1] = alphabet[v and 0x0F]
        }
        return String(hexChars)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        return MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun extractSessionToken(headers: Map<String, String>): String? {
        val headerToken = headers["x-xplay-token"]?.trim()?.takeIf { it.isNotEmpty() }
        if (headerToken != null) return headerToken
        val cookieHeader = headers["cookie"].orEmpty()
        if (cookieHeader.isBlank()) return null
        return cookieHeader
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$SESSION_COOKIE_NAME=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun hasValidSession(headers: Map<String, String>): Boolean {
        val candidate = extractSessionToken(headers) ?: return false
        for (valid in sessionTokens) {
            if (constantTimeEquals(candidate, valid)) return true
        }
        return false
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split('&')
            .asSequence()
            .mapNotNull { pair ->
                val eq = pair.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrNull()
                if (k != key) return@mapNotNull null
                runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrNull()
            }
            .firstOrNull()
    }

    private fun buildSessionCookie(token: String): String {
        return "$SESSION_COOKIE_NAME=$token; HttpOnly; SameSite=Strict; Path=/"
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 60_000
                val clientIp = sock.inetAddress?.hostAddress ?: "unknown"
                val input = BufferedInputStream(sock.getInputStream(), 64 * 1024)
                val output = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    sendSimpleResponse(output, 400, "Bad Request", "Invalid HTTP request")
                    return
                }
                val method = parts[0].uppercase(Locale.US)
                val rawTarget = parts[1]
                val rawPath = rawTarget.substringBefore('?')
                val rawQuery = rawTarget.substringAfter('?', "")

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase(Locale.US)
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                    }
                }

                when {
                    method == "GET" && (rawPath == "/" || rawPath == "/index.html") -> {
                        val tokenParam = parseQueryParam(rawQuery, "token")
                        val currentQr = activeQrToken
                        if (!tokenParam.isNullOrEmpty() && constantTimeEquals(tokenParam, currentQr)) {
                            val newSession = generateHexToken(32)
                            sessionTokens.add(newSession)
                            writeHeaders(
                                output = output,
                                code = 302,
                                reason = "Found",
                                contentType = "text/plain; charset=utf-8",
                                contentLength = 0L,
                                extra = mapOf(
                                    "Location" to "/",
                                    "Set-Cookie" to buildSessionCookie(newSession),
                                ),
                            )
                            output.flush()
                            return
                        }

                        val html = if (hasValidSession(headers)) WEB_APP_HTML else LOGIN_HTML
                        val htmlBytes = html.toByteArray(StandardCharsets.UTF_8)
                        writeHeaders(output, 200, "OK", "text/html; charset=utf-8", htmlBytes.size.toLong())
                        output.write(htmlBytes)
                        output.flush()
                    }
                    method == "POST" && rawPath == "/api/auth" -> {
                        handleAuth(clientIp, headers, input, output)
                    }
                    method == "POST" && rawPath == "/api/logout" -> {
                        extractSessionToken(headers)?.let { sessionTokens.remove(it) }
                        val body = """{"ok":true}""".toByteArray(StandardCharsets.UTF_8)
                        writeHeaders(
                            output = output,
                            code = 200,
                            reason = "OK",
                            contentType = "application/json; charset=utf-8",
                            contentLength = body.size.toLong(),
                            extra = mapOf(
                                "Set-Cookie" to "$SESSION_COOKIE_NAME=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0",
                            ),
                        )
                        output.write(body)
                        output.flush()
                    }
                    method == "GET" && rawPath == "/api/files" -> {
                        if (!hasValidSession(headers)) {
                            sendUnauthorized(output)
                            return
                        }
                        val jsonBytes = buildFilesJson().toByteArray(StandardCharsets.UTF_8)
                        writeHeaders(output, 200, "OK", "application/json; charset=utf-8", jsonBytes.size.toLong())
                        output.write(jsonBytes)
                        output.flush()
                    }
                    method == "GET" && rawPath.startsWith("/download/") -> {
                        if (!hasValidSession(headers)) {
                            sendUnauthorized(output)
                            return
                        }
                        val fileId = runCatching {
                            URLDecoder.decode(rawPath.removePrefix("/download/"), "UTF-8")
                        }.getOrDefault("")
                        handleDownload(fileId, output)
                    }
                    method == "POST" && rawPath == "/upload" -> {
                        if (!hasValidSession(headers)) {
                            sendUnauthorized(output)
                            return
                        }
                        handleUpload(headers, input, output)
                    }
                    else -> {
                        sendSimpleResponse(output, 404, "Not Found", "Endpoint not found")
                    }
                }
            }
        }
    }

    private fun handleAuth(
        clientIp: String,
        headers: Map<String, String>,
        input: BufferedInputStream,
        output: OutputStream,
    ) {
        val now = System.currentTimeMillis()
        val existing = failedAttemptsByIp[clientIp]
        if (existing != null && now < existing.blockedUntilMs) {
            val retrySeconds = ((existing.blockedUntilMs - now + 999L) / 1000L).coerceAtLeast(1L)
            sendJsonResponse(
                output = output,
                code = 429,
                reason = "Too Many Requests",
                json = JSONObject().put("error", "Too many failed attempts. Try again in ${retrySeconds}s.").toString(),
                extra = mapOf("Retry-After" to retrySeconds.toString()),
            )
            return
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_AUTH_BODY_BYTES) ?: 0
        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val r = input.read(buf, offset, contentLength - offset)
                if (r <= 0) break
                offset += r
            }
            buf.copyOf(offset)
        } else {
            ByteArray(0)
        }
        val bodyText = String(bodyBytes, StandardCharsets.UTF_8).trim()
        val submittedPin = extractPinFromBody(bodyText)
        val expectedPin = activePin

        if (expectedPin.length == 4 && submittedPin.length == 4 && constantTimeEquals(submittedPin, expectedPin)) {
            failedAttemptsByIp.remove(clientIp)
            val newSession = generateHexToken(32)
            sessionTokens.add(newSession)
            sendJsonResponse(
                output = output,
                code = 200,
                reason = "OK",
                json = """{"ok":true}""",
                extra = mapOf("Set-Cookie" to buildSessionCookie(newSession)),
            )
            return
        }

        val prevCount = if (existing != null && now >= existing.blockedUntilMs) 0 else (existing?.failedCount ?: 0)
        val nextCount = prevCount + 1
        if (nextCount >= MAX_PIN_FAILURES) {
            failedAttemptsByIp[clientIp] = PinFailureRecord(
                failedCount = nextCount,
                blockedUntilMs = now + LOCKOUT_DURATION_MS,
            )
            sendJsonResponse(
                output = output,
                code = 429,
                reason = "Too Many Requests",
                json = JSONObject().put("error", "Too many failed attempts. Blocked for 30 seconds.").toString(),
                extra = mapOf("Retry-After" to "30"),
            )
        } else {
            failedAttemptsByIp[clientIp] = PinFailureRecord(
                failedCount = nextCount,
                blockedUntilMs = 0L,
            )
            val remaining = MAX_PIN_FAILURES - nextCount
            sendJsonResponse(
                output = output,
                code = 401,
                reason = "Unauthorized",
                json = JSONObject().put("error", "Incorrect PIN ($remaining attempts left).").toString(),
            )
        }
    }

    private fun extractPinFromBody(bodyText: String): String {
        if (bodyText.isEmpty()) return ""
        if (bodyText.startsWith("{")) {
            return runCatching { JSONObject(bodyText).optString("pin", "").trim() }.getOrDefault("")
        }
        return parseQueryParam(bodyText, "pin")?.trim().orEmpty()
    }

    private fun sendUnauthorized(output: OutputStream) {
        sendJsonResponse(
            output = output,
            code = 401,
            reason = "Unauthorized",
            json = """{"error":"Unauthorized"}""",
        )
    }

    private fun sendJsonResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        json: String,
        extra: Map<String, String> = emptyMap(),
    ) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        writeHeaders(output, code, reason, "application/json; charset=utf-8", bytes.size.toLong(), extra)
        output.write(bytes)
        output.flush()
    }

    private fun isPublicMediaUri(uriString: String): Boolean {
        if (!uriString.startsWith("content://", ignoreCase = true)) return false
        if (uriString.contains("/vault/", ignoreCase = true)) return false
        if (uriString.contains("/vault_play/", ignoreCase = true)) return false
        if (uriString.contains(vaultPathPrefix, ignoreCase = true)) return false
        if (uriString.contains(vaultTempPrefix, ignoreCase = true)) return false
        return true
    }

    private fun buildShareableList(): List<ShareableMediaEntry> {
        val videos = videosProvider()
            .filter { it.mediaStoreId > 0L && isPublicMediaUri(it.contentUri) }
            .map { v ->
                ShareableMediaEntry(
                    id = "v_${v.mediaStoreId}",
                    name = v.displayName.ifBlank { v.title },
                    sizeBytes = v.sizeBytes,
                    mimeType = v.mimeType.ifBlank { "video/mp4" },
                    kind = "video",
                    contentUri = Uri.parse(v.contentUri),
                )
            }
        val audio = audioProvider()
            .filter { it.mediaStoreId > 0L && isPublicMediaUri(it.contentUri) }
            .map { a ->
                ShareableMediaEntry(
                    id = "a_${a.mediaStoreId}",
                    name = a.displayName.ifBlank { a.title },
                    sizeBytes = a.sizeBytes,
                    mimeType = a.mimeType.ifBlank { "audio/mpeg" },
                    kind = "audio",
                    contentUri = Uri.parse(a.contentUri),
                )
            }
        return videos + audio
    }

    private fun buildFilesJson(): String {
        val arr = JSONArray()
        buildShareableList().forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("name", entry.name)
                    put("size", entry.sizeBytes)
                    put("sizeText", MediaFormatters.formatBytes(entry.sizeBytes))
                    put("kind", entry.kind)
                },
            )
        }
        return arr.toString()
    }

    private fun handleDownload(fileId: String, output: OutputStream) {
        if (!SAFE_FILE_ID_REGEX.matches(fileId)) {
            sendJsonResponse(output, 400, "Bad Request", """{"error":"Invalid file ID"}""")
            return
        }
        val target = buildShareableList().firstOrNull { it.id == fileId }
        if (target == null) {
            sendSimpleResponse(output, 404, "Not Found", "File no longer available")
            return
        }

        val transferId = UUID.randomUUID().toString()
        recordTransfer(
            WiFiDropTransfer(
                id = transferId,
                fileName = target.name,
                sizeBytes = target.sizeBytes,
                direction = WiFiDropDirection.DOWNLOAD,
                status = WiFiDropTransferStatus.IN_PROGRESS,
                timestampMs = System.currentTimeMillis(),
                isVideo = target.kind == "video",
            ),
        )

        var bytesSent = 0L
        try {
            val stream = context.contentResolver.openInputStream(target.contentUri)
                ?: throw IllegalStateException("Cannot open media stream")
            val encodedName = URLEncoder.encode(target.name, "UTF-8").replace("+", "%20")
            val safeHeaderName = target.name.replace('"', '_')
            val extraHeaders = mapOf(
                "Content-Disposition" to "attachment; filename=\"$safeHeaderName\"; filename*=UTF-8''$encodedName",
            )
            writeHeaders(
                output = output,
                code = 200,
                reason = "OK",
                contentType = target.mimeType,
                contentLength = target.sizeBytes.takeIf { it > 0L },
                extra = extraHeaders,
            )
            stream.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    bytesSent += read
                }
            }
            output.flush()
            updateTransfer(transferId, bytesSent.coerceAtLeast(target.sizeBytes), WiFiDropTransferStatus.COMPLETED)
        } catch (_: Exception) {
            updateTransfer(transferId, bytesSent.coerceAtLeast(target.sizeBytes), WiFiDropTransferStatus.FAILED)
        }
    }

    private fun handleUpload(
        headers: Map<String, String>,
        input: BufferedInputStream,
        output: OutputStream,
    ) {
        val contentType = headers["content-type"].orEmpty()
        val boundaryRaw = contentType
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("boundary=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim()
            ?.trim('"')

        if (boundaryRaw.isNullOrBlank()) {
            sendSimpleResponse(output, 400, "Bad Request", "Missing multipart boundary")
            return
        }

        val boundaryLineBytes = ("--$boundaryRaw").toByteArray(StandardCharsets.ISO_8859_1)
        val partBoundaryBytes = ("\r\n--$boundaryRaw").toByteArray(StandardCharsets.ISO_8859_1)

        var uploadedCount = 0
        var lastError: String? = null

        try {
            // Consume preamble up to the first boundary line
            val firstLine = readAsciiLine(input) ?: return
            if (!firstLine.startsWith("--$boundaryRaw")) {
                sendSimpleResponse(output, 400, "Bad Request", "Invalid multipart preamble")
                return
            }
            if (firstLine.endsWith("--")) {
                sendSimpleResponse(output, 400, "Bad Request", "No files uploaded")
                return
            }

            while (true) {
                var partFileName: String? = null
                var partMimeType: String? = null
                while (true) {
                    val headerLine = readAsciiLine(input) ?: return
                    if (headerLine.isEmpty()) break
                    val lower = headerLine.lowercase(Locale.US)
                    if (lower.startsWith("content-disposition:")) {
                        partFileName = extractFilename(headerLine)
                    } else if (lower.startsWith("content-type:")) {
                        partMimeType = headerLine.substringAfter(':').trim()
                    }
                }

                if (!partFileName.isNullOrBlank()) {
                    val safeName = sanitizeFileName(partFileName)
                    val mime = resolveMimeType(safeName, partMimeType)
                    val isVideo = mime.startsWith("video/")
                    val isAudio = mime.startsWith("audio/")
                    val transferId = UUID.randomUUID().toString()
                    recordTransfer(
                        WiFiDropTransfer(
                            id = transferId,
                            fileName = safeName,
                            sizeBytes = 0L,
                            direction = WiFiDropDirection.UPLOAD,
                            status = WiFiDropTransferStatus.IN_PROGRESS,
                            timestampMs = System.currentTimeMillis(),
                            isVideo = isVideo || !isAudio,
                        ),
                    )
                    try {
                        val written = saveUploadedPart(safeName, mime, isVideo, isAudio, input, partBoundaryBytes)
                        updateTransfer(transferId, written, WiFiDropTransferStatus.COMPLETED)
                        uploadedCount++
                    } catch (e: Exception) {
                        updateTransfer(transferId, 0L, WiFiDropTransferStatus.FAILED)
                        lastError = e.localizedMessage
                    }
                } else {
                    // Skip non-file form field up to next boundary
                    drainUntilBoundary(input, partBoundaryBytes)
                }

                // After boundary, either "--\r\n" (EOF) or "\r\n" (next part)
                val endMarker = readAsciiLine(input) ?: break
                if (endMarker.startsWith("--") || boundaryLineBytes.isEmpty()) break
            }

            if (uploadedCount > 0) {
                onMediaUploaded()
            }

            val resp = JSONObject().apply {
                put("uploaded", uploadedCount)
                if (lastError != null) put("error", lastError)
            }.toString().toByteArray(StandardCharsets.UTF_8)
            writeHeaders(output, 200, "OK", "application/json; charset=utf-8", resp.size.toLong())
            output.write(resp)
            output.flush()
        } catch (e: Exception) {
            sendSimpleResponse(output, 500, "Internal Server Error", e.localizedMessage ?: "Upload failed")
        }
    }

    private fun saveUploadedPart(
        fileName: String,
        mimeType: String,
        isVideo: Boolean,
        isAudio: Boolean,
        input: BufferedInputStream,
        partBoundary: ByteArray,
    ): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val (collection, relativePath) = when {
                isVideo -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MOVIES}/XPlay"
                isAudio -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MUSIC}/XPlay"
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                    "${Environment.DIRECTORY_DOWNLOADS}/XPlay"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create MediaStore entry for $fileName")
            var written = 0L
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    written = copyUntilBoundary(input, partBoundary, out)
                } ?: throw IllegalStateException("Could not open output stream for $fileName")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return written
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val baseDir = when {
                isVideo -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                isAudio -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            }
            val dir = File(baseDir, "XPlay").apply { mkdirs() }
            val outFile = File(dir, fileName)
            val written = FileOutputStream(outFile).use { out ->
                copyUntilBoundary(input, partBoundary, out)
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf(mimeType),
                null,
            )
            return written
        }
    }

    /**
     * Streaming boundary-safe reader using [BufferedInputStream.mark]/[BufferedInputStream.reset]:
     * flushes bytes up to `buffered - boundaryLen` so multi-GB video uploads use constant RAM
     * and never miss a boundary split across read chunks or consume bytes past the boundary.
     */
    private fun copyUntilBoundary(
        input: BufferedInputStream,
        boundary: ByteArray,
        output: OutputStream?,
    ): Long {
        val readBuf = ByteArray(32 * 1024)
        var pending = ByteArray(0)
        var totalWritten = 0L
        val keepTail = boundary.size

        while (true) {
            input.mark(readBuf.size + 16)
            val read = input.read(readBuf)
            if (read == -1) {
                if (pending.isNotEmpty() && output != null) {
                    output.write(pending)
                    totalWritten += pending.size
                }
                return totalWritten
            }
            val combined = ByteArray(pending.size + read)
            System.arraycopy(pending, 0, combined, 0, pending.size)
            System.arraycopy(readBuf, 0, combined, pending.size, read)

            val matchIdx = indexOfBytes(combined, boundary)
            if (matchIdx >= 0) {
                if (matchIdx > 0 && output != null) {
                    output.write(combined, 0, matchIdx)
                    totalWritten += matchIdx
                }
                val consumedFromThisRead = (matchIdx + boundary.size) - pending.size
                input.reset()
                if (consumedFromThisRead > 0) {
                    var skipped = 0L
                    while (skipped < consumedFromThisRead) {
                        val s = input.skip(consumedFromThisRead - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                }
                return totalWritten
            }

            val flushCount = (combined.size - keepTail).coerceAtLeast(0)
            if (flushCount > 0) {
                if (output != null) {
                    output.write(combined, 0, flushCount)
                    totalWritten += flushCount
                }
                pending = combined.copyOfRange(flushCount, combined.size)
            } else {
                pending = combined
            }
        }
    }

    private fun drainUntilBoundary(input: BufferedInputStream, boundary: ByteArray) {
        copyUntilBoundary(input, boundary, null)
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        val max = haystack.size - needle.size
        outer@ for (i in 0..max) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) baos.toString("ISO-8859-1") else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
        }
        return baos.toString("ISO-8859-1")
    }

    private fun writeHeaders(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        contentLength: Long?,
        extra: Map<String, String> = emptyMap(),
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        if (contentLength != null) {
            sb.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        sb.append("Cache-Control: no-store\r\n")
        sb.append("Connection: close\r\n")
        extra.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.ISO_8859_1))
    }

    private fun sendSimpleResponse(output: OutputStream, code: Int, reason: String, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        writeHeaders(output, code, reason, "text/plain; charset=utf-8", bytes.size.toLong())
        output.write(bytes)
        output.flush()
    }

    private fun extractFilename(header: String): String? {
        val regex = Regex("filename=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        val quoted = regex.find(header)?.groupValues?.getOrNull(1)
        if (!quoted.isNullOrBlank()) return quoted
        val unquoted = Regex("filename=([^;\\s]+)", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
        return unquoted?.trim('"')
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]"), "_")
            .trim()
        return base.ifBlank { "xplay_upload_${System.currentTimeMillis()}" }
    }

    private fun resolveMimeType(fileName: String, partMime: String?): String {
        if (!partMime.isNullOrBlank() && partMime != "application/octet-stream") return partMime
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "ts" -> "video/mp2t"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "aac" -> "audio/aac"
            "ogg", "opus" -> "audio/ogg"
            else -> "application/octet-stream"
        }
    }

    private fun recordTransfer(entry: WiFiDropTransfer) {
        _state.update { s ->
            s.copy(transfers = (listOf(entry) + s.transfers).take(30))
        }
    }

    private fun updateTransfer(id: String, sizeBytes: Long, status: WiFiDropTransferStatus) {
        _state.update { s ->
            s.copy(
                transfers = s.transfers.map { t ->
                    if (t.id == id) t.copy(sizeBytes = sizeBytes, status = status) else t
                },
            )
        }
    }

    private fun resolveLocalWifiIpv4(): String? {
        // Priority 1: Active Wi-Fi network via ConnectivityManager (immune to Mobile Data ON).
        val fromWifiTransport = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching null
            @Suppress("DEPRECATION")
            for (network in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val linkProps = cm.getLinkProperties(network) ?: continue
                val ifaceName = linkProps.interfaceName?.lowercase(Locale.US).orEmpty()
                if (ifaceName.isNotEmpty() && isExcludedInterface(ifaceName)) continue
                for (linkAddr in linkProps.linkAddresses) {
                    val addr = linkAddr.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.isNotBlank()) return@runCatching host
                    }
                }
            }
            null
        }.getOrNull()
        if (!fromWifiTransport.isNullOrBlank()) return fromWifiTransport

        // Priority 2 & 3: Active NetworkInterface enumeration excluding cellular/VPN/dummy/lo.
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val wifiHotspotCandidates = mutableListOf<Pair<Int, String>>()
            val fallbackCandidates = mutableListOf<String>()

            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                val name = nif.name.lowercase(Locale.US)
                if (isExcludedInterface(name)) continue
                val isWifiOrHotspot = isWifiOrHotspotInterface(name)

                for (addr in nif.inetAddresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                    val host = addr.hostAddress ?: continue
                    val isLan192Or172 = isRfc1918192Or172(host)

                    if (isWifiOrHotspot) {
                        val rank = when {
                            isLan192Or172 -> 0
                            host.startsWith("10.") -> 1
                            else -> 2
                        }
                        wifiHotspotCandidates.add(rank to host)
                    } else if (isLan192Or172) {
                        // Only accept 192.168.* or 172.16-31.* on other non-excluded LAN interfaces.
                        // Never accept 10.* from unknown interfaces to avoid vendor-named cellular CGNAT IPs.
                        fallbackCandidates.add(host)
                    }
                }
            }

            wifiHotspotCandidates.minByOrNull { it.first }?.second
                ?: fallbackCandidates.firstOrNull()
        }.getOrNull()
    }

    private fun isExcludedInterface(name: String): Boolean {
        return name == "lo" ||
            name.startsWith("rmnet") ||
            name.startsWith("v4-rmnet") ||
            name.startsWith("ccmni") ||
            name.startsWith("pdp") ||
            name.startsWith("tun") ||
            name.startsWith("tap") ||
            name.startsWith("ppp") ||
            name.startsWith("dummy")
    }

    private fun isWifiOrHotspotInterface(name: String): Boolean {
        return name.startsWith("wlan") ||
            name.startsWith("ap") ||
            name.startsWith("swlan") ||
            name.startsWith("softap") ||
            name.startsWith("wifi") ||
            name.startsWith("rndis")
    }

    private fun isRfc1918192Or172(host: String): Boolean {
        if (host.startsWith("192.168.")) return true
        if (host.startsWith("172.")) {
            val secondOctet = host.substringAfter("172.").substringBefore('.').toIntOrNull()
            return secondOctet != null && secondOctet in 16..31
        }
        return false
    }

    companion object {
        private const val SESSION_COOKIE_NAME = "XPlaySession"
        private const val MAX_PIN_FAILURES = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
        private const val MAX_AUTH_BODY_BYTES = 4096
        private val SAFE_FILE_ID_REGEX = Regex("^[va]_\\d+$")

        private const val LOGIN_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>XPlay Wi-Fi Drop — Access PIN</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, 'Inter', sans-serif; }
  body { margin: 0; background: #000; color: #fff; min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 24px 16px; }
  .card { width: 100%; max-width: 380px; background: #141418; border-radius: 20px; padding: 28px 24px; text-align: center; }
  h1 { margin: 0 0 6px; font-size: 24px; letter-spacing: -0.4px; }
  .dot { color: #E50914; }
  .sub { color: #94949E; font-size: 13px; margin: 0 0 22px; line-height: 1.45; }
  .pin { width: 100%; background: #09090B; color: #fff; border: 1px solid #2A2A32; border-radius: 14px; padding: 14px 16px; font-size: 28px; font-weight: 700; letter-spacing: 12px; text-align: center; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; outline: none; }
  .pin:focus { border-color: #fff; }
  .btn { width: 100%; background: #fff; color: #09090B; border: none; border-radius: 999px; padding: 14px 20px; font-weight: 700; font-size: 15px; cursor: pointer; margin-top: 16px; }
  .btn:disabled { opacity: 0.55; cursor: default; }
  .err { color: #FF5A5F; font-size: 13px; margin-top: 12px; min-height: 18px; }
</style>
</head>
<body>
<div class="card">
  <h1>XPlay<span class="dot">.</span></h1>
  <p class="sub">Enter the 4-digit Access PIN shown on your phone to unlock Wi-Fi Drop.</p>
  <form id="authForm">
    <input id="pin" class="pin" type="password" inputmode="numeric" pattern="[0-9]{4}" maxlength="4" autocomplete="one-time-code" placeholder="0000" autofocus/>
    <button id="submitBtn" class="btn" type="submit">Unlock</button>
    <div id="err" class="err"></div>
  </form>
</div>
<script>
const form = document.getElementById('authForm');
const pinEl = document.getElementById('pin');
const btn = document.getElementById('submitBtn');
const errEl = document.getElementById('err');

pinEl.addEventListener('input', () => {
  pinEl.value = pinEl.value.replace(/[^0-9]/g, '').slice(0, 4);
});

form.addEventListener('submit', e => {
  e.preventDefault();
  const pin = pinEl.value.trim();
  if (pin.length !== 4) {
    errEl.textContent = 'Enter a 4-digit PIN.';
    return;
  }
  btn.disabled = true;
  errEl.textContent = '';
  fetch('/api/auth', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ pin: pin })
  }).then(async r => {
    if (r.ok) {
      window.location.replace('/');
      return;
    }
    const data = await r.json().catch(() => ({}));
    errEl.textContent = data.error || 'Incorrect PIN.';
    pinEl.value = '';
    pinEl.focus();
  }).catch(() => {
    errEl.textContent = 'Connection error. Please try again.';
  }).finally(() => {
    btn.disabled = false;
  });
});
</script>
</body>
</html>"""

        private const val WEB_APP_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>XPlay Wi-Fi Drop</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, 'Inter', sans-serif; }
  body { margin: 0; background: #000; color: #fff; padding: 24px 16px 48px; }
  .wrap { max-width: 720px; margin: 0 auto; }
  .head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 6px; }
  h1 { margin: 0; font-size: 24px; letter-spacing: -0.4px; }
  .dot { color: #E50914; }
  .lock { background: #141418; color: #D4D4DC; border: none; border-radius: 999px; padding: 8px 14px; font-size: 12px; font-weight: 600; cursor: pointer; }
  .sub { color: #94949E; font-size: 13px; margin: 0 0 22px; }
  .card { background: #141418; border-radius: 16px; padding: 20px; margin-bottom: 20px; }
  .drop { border: 1.5px dashed #32323D; border-radius: 12px; padding: 28px 16px; text-align: center; cursor: pointer; }
  .drop.over { border-color: #E50914; background: #1B1214; }
  .btn { display: inline-block; background: #E50914; color: #fff; border: none; border-radius: 999px; padding: 12px 24px; font-weight: 700; font-size: 14px; cursor: pointer; margin-top: 12px; }
  .prog { height: 6px; background: #232329; border-radius: 99px; overflow: hidden; margin-top: 14px; display: none; }
  .bar { height: 100%; width: 0; background: #E50914; transition: width .15s; }
  .status { font-size: 13px; color: #A8A8B3; margin-top: 10px; }
  .row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; border-bottom: 1px solid #1C1C22; }
  .row:last-child { border-bottom: none; }
  .name { font-size: 14px; font-weight: 600; word-break: break-all; }
  .meta { font-size: 12px; color: #94949E; margin-top: 2px; }
  .dl { background: #232329; color: #fff; text-decoration: none; border-radius: 999px; padding: 8px 16px; font-size: 12px; font-weight: 600; flex-shrink: 0; }
</style>
</head>
<body>
<div class="wrap">
  <div class="head">
    <h1>XPlay<span class="dot">.</span> Wi-Fi Drop</h1>
    <button id="logoutBtn" class="lock" type="button">Lock</button>
  </div>
  <p class="sub">Upload videos or audio straight to XPlay, or download files on this device.</p>
  <div class="card">
    <div id="drop" class="drop">
      <div>Drop media files here or tap to browse</div>
      <input id="fileInput" type="file" multiple style="display:none"/>
      <button class="btn" type="button" onclick="document.getElementById('fileInput').click()">Choose Files</button>
    </div>
    <div id="prog" class="prog"><div id="bar" class="bar"></div></div>
    <div id="status" class="status"></div>
  </div>
  <div class="card">
    <h2 style="margin:0 0 10px;font-size:16px">Files on Device</h2>
    <div id="files" class="status">Loading…</div>
  </div>
</div>
<script>
const drop = document.getElementById('drop');
const input = document.getElementById('fileInput');
const prog = document.getElementById('prog');
const bar = document.getElementById('bar');
const statusEl = document.getElementById('status');
document.getElementById('logoutBtn').addEventListener('click', () => {
  fetch('/api/logout', { method: 'POST' }).finally(() => window.location.reload());
});

['dragenter','dragover'].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.classList.add('over'); }));
['dragleave','drop'].forEach(ev => drop.addEventListener(ev, e => { e.preventDefault(); drop.classList.remove('over'); }));
drop.addEventListener('drop', e => { if (e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files); });
input.addEventListener('change', () => { if (input.files.length) uploadFiles(input.files); });

function uploadFiles(files) {
  const fd = new FormData();
  for (const f of files) fd.append('files', f, f.name);
  prog.style.display = 'block';
  bar.style.width = '0%';
  statusEl.textContent = 'Uploading ' + files.length + ' file(s)…';
  const xhr = new XMLHttpRequest();
  xhr.open('POST', '/upload');
  xhr.upload.onprogress = e => {
    if (e.lengthComputable) bar.style.width = Math.round((e.loaded / e.total) * 100) + '%';
  };
  xhr.onload = () => {
    if (xhr.status === 401) {
      window.location.reload();
      return;
    }
    if (xhr.status >= 200 && xhr.status < 300) {
      statusEl.textContent = 'Upload complete.';
      bar.style.width = '100%';
      input.value = '';
      loadFiles();
    } else {
      statusEl.textContent = 'Upload failed (' + xhr.status + ').';
    }
  };
  xhr.onerror = () => { statusEl.textContent = 'Connection error during upload.'; };
  xhr.send(fd);
}

function loadFiles() {
  fetch('/api/files').then(r => {
    if (r.status === 401) { window.location.reload(); return null; }
    return r.json();
  }).then(list => {
    if (!list) return;
    const box = document.getElementById('files');
    if (!list.length) { box.textContent = 'No media files found.'; return; }
    box.innerHTML = list.map(f =>
      '<div class="row"><div><div class="name">' + escapeHtml(f.name) + '</div>' +
      '<div class="meta">' + f.kind.toUpperCase() + ' · ' + escapeHtml(f.sizeText) + '</div></div>' +
      '<a class="dl" href="/download/' + encodeURIComponent(f.id) + '">Download</a></div>'
    ).join('');
  }).catch(() => { document.getElementById('files').textContent = 'Could not load files.'; });
}

function escapeHtml(s) {
  return String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}
loadFiles();
</script>
</body>
</html>"""
    }
}
