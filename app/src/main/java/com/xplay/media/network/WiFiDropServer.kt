package com.xplay.media.network

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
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
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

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
    val errorMessage: String? = null,
    val transfers: List<WiFiDropTransfer> = emptyList(),
) {
    val displayAddress: String
        get() = if (ipAddress.isNotBlank() && port > 0) "$ipAddress : $port" else ""

    val url: String
        get() = if (ipAddress.isNotBlank() && port > 0) "http://$ipAddress:$port" else ""
}

private data class ShareableMediaEntry(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val kind: String,
    val contentUri: Uri,
)

/**
 * Pure-Kotlin local HTTP/1.1 Wi-Fi Drop server using [ServerSocket] on ports 8080..8090.
 * Streams multipart uploads directly into MediaStore (Movies/XPlay, Music/XPlay, or Download/XPlay)
 * without buffering entire files in memory, and serves chunked downloads of local XPlay media.
 */
class WiFiDropServer(
    private val context: Context,
    private val videosProvider: () -> List<VideoItem>,
    private val audioProvider: () -> List<AudioItem>,
    private val onMediaUploaded: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
                    errorMessage = "Connect to a Wi-Fi network or hotspot first.",
                )
            }
            return
        }

        scope.launch {
            var boundSocket: ServerSocket? = null
            var boundPort = 0
            for (candidate in 8080..8090) {
                try {
                    boundSocket = ServerSocket(candidate).apply { reuseAddress = true }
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

            serverSocket = boundSocket
            _state.update {
                it.copy(
                    isRunning = true,
                    ipAddress = ip,
                    port = boundPort,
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
                    _state.update { it.copy(isRunning = false, port = 0) }
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        _state.update { it.copy(isRunning = false, port = 0) }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 60_000
                val input = BufferedInputStream(sock.getInputStream(), 64 * 1024)
                val output = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) {
                    sendSimpleResponse(output, 400, "Bad Request", "Invalid HTTP request")
                    return
                }
                val method = parts[0].uppercase(Locale.US)
                val rawPath = parts[1].substringBefore('?')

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
                        val htmlBytes = WEB_APP_HTML.toByteArray(StandardCharsets.UTF_8)
                        writeHeaders(output, 200, "OK", "text/html; charset=utf-8", htmlBytes.size.toLong())
                        output.write(htmlBytes)
                        output.flush()
                    }
                    method == "GET" && rawPath == "/api/files" -> {
                        val jsonBytes = buildFilesJson().toByteArray(StandardCharsets.UTF_8)
                        writeHeaders(output, 200, "OK", "application/json; charset=utf-8", jsonBytes.size.toLong())
                        output.write(jsonBytes)
                        output.flush()
                    }
                    method == "GET" && rawPath.startsWith("/download/") -> {
                        val fileId = URLDecoder.decode(rawPath.removePrefix("/download/"), "UTF-8")
                        handleDownload(fileId, output)
                    }
                    method == "POST" && rawPath == "/upload" -> {
                        handleUpload(headers, input, output)
                    }
                    else -> {
                        sendSimpleResponse(output, 404, "Not Found", "Endpoint not found")
                    }
                }
            }
        }
    }

    private fun buildShareableList(): List<ShareableMediaEntry> {
        val videos = videosProvider().map { v ->
            ShareableMediaEntry(
                id = "v_${v.mediaStoreId}",
                name = v.displayName.ifBlank { v.title },
                sizeBytes = v.sizeBytes,
                mimeType = v.mimeType.ifBlank { "video/mp4" },
                kind = "video",
                contentUri = Uri.parse(v.contentUri),
            )
        }
        val audio = audioProvider().map { a ->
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
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<Pair<Int, String>>()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                val name = nif.name.lowercase(Locale.US)
                val priority = when {
                    name.startsWith("wlan") || name.startsWith("wifi") -> 0
                    name.startsWith("ap") || name.startsWith("swlan") -> 1
                    name.startsWith("eth") -> 2
                    else -> 3
                }
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                            candidates.add(priority to host)
                        }
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        }.getOrNull()
    }

    companion object {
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
  h1 { margin: 0 0 6px; font-size: 24px; letter-spacing: -0.4px; }
  .dot { color: #E50914; }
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
  <h1>XPlay<span class="dot">.</span> Wi-Fi Drop</h1>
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
  fetch('/api/files').then(r => r.json()).then(list => {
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
