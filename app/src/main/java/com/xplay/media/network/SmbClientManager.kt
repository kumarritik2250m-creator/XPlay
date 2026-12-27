package com.xplay.media.network

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.EnumSet
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SmbServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 445,
    val shareName: String,
    val username: String = "",
    val password: String = "",
    val isGuest: Boolean = true,
)

data class SmbDirectoryEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val extension: String,
) {
    val isAudio: Boolean
        get() = extension in AUDIO_EXTENSIONS

    val isVideo: Boolean
        get() = extension in VIDEO_EXTENSIONS

    companion object {
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm", "mov", "m4v", "ts")
        val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "aac", "ogg", "opus")
        val SUPPORTED_MEDIA_EXTENSIONS = VIDEO_EXTENSIONS + AUDIO_EXTENSIONS
    }
}

object SmbServersCodec {
    fun parse(json: String): List<SmbServerConfig> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val host = obj.optString("host").trim()
                    val share = obj.optString("shareName").trim()
                    if (host.isEmpty() || share.isEmpty()) continue
                    add(
                        SmbServerConfig(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = obj.optString("name").ifBlank { host },
                            host = host,
                            port = obj.optInt("port", 445).coerceIn(1, 65535),
                            shareName = share,
                            username = obj.optString("username"),
                            password = obj.optString("password"),
                            isGuest = obj.optBoolean("isGuest", true),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(servers: List<SmbServerConfig>): String {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("host", s.host)
                    put("port", s.port)
                    put("shareName", s.shareName)
                    put("username", s.username)
                    put("password", s.password)
                    put("isGuest", s.isGuest)
                },
            )
        }
        return arr.toString()
    }
}

/**
 * Keeps saved SMB server configs in memory so Media3 playback URIs only carry
 * `smb://<serverId>/<encodedPath>` without exposing credentials in URIs or logs.
 */
object SmbSessionRegistry {
    private val servers = ConcurrentHashMap<String, SmbServerConfig>()

    fun syncServers(list: List<SmbServerConfig>) {
        servers.clear()
        list.forEach { servers[it.id] = it }
    }

    fun get(serverId: String): SmbServerConfig? = servers[serverId]

    fun buildMediaUri(serverId: String, relativePath: String): String {
        val normalized = relativePath.replace('\\', '/').trimStart('/')
        val encoded = normalized.split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        return "smb://$serverId/$encoded"
    }

    fun decodePathFromUri(uri: Uri): String {
        val raw = uri.encodedPath?.trimStart('/').orEmpty()
        if (raw.isEmpty()) return ""
        return raw.split('/')
            .filter { it.isNotEmpty() }
            .joinToString("\\") { URLDecoder.decode(it, "UTF-8") }
    }
}

object SmbClientHelper {
    fun buildClient(): SMBClient {
        val config = SmbConfig.builder()
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(20, TimeUnit.SECONDS)
            .withSigningRequired(false)
            .build()
        return SMBClient(config)
    }

    fun buildAuthContext(server: SmbServerConfig): AuthenticationContext {
        return if (server.isGuest || server.username.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(server.username.trim(), server.password.toCharArray(), "")
        }
    }

    suspend fun listDirectory(
        server: SmbServerConfig,
        relativePath: String,
    ): Result<List<SmbDirectoryEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanShare = server.shareName.trim().trim('\\', '/')
            val smbFolder = relativePath.replace('/', '\\').trim('\\')
            buildClient().use { client ->
                client.connect(server.host.trim(), server.port).use { connection ->
                    connection.authenticate(buildAuthContext(server)).use { session ->
                        val share = session.connectShare(cleanShare) as? DiskShare
                            ?: throw IOException("Share \"$cleanShare\" is not a disk share.")
                        share.use { diskShare ->
                            diskShare.list(smbFolder).mapNotNull { info ->
                                val name = info.fileName ?: return@mapNotNull null
                                if (name == "." || name == "..") return@mapNotNull null
                                val isDir = EnumWithValue.EnumUtils.isSet(
                                    info.fileAttributes,
                                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY,
                                )
                                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                                if (!isDir && ext !in SmbDirectoryEntry.SUPPORTED_MEDIA_EXTENSIONS) {
                                    return@mapNotNull null
                                }
                                val childPath = if (smbFolder.isEmpty()) name else "$smbFolder\\$name"
                                SmbDirectoryEntry(
                                    name = name,
                                    relativePath = childPath,
                                    isDirectory = isDir,
                                    sizeBytes = if (isDir) 0L else info.endOfFile.coerceAtLeast(0L),
                                    extension = ext,
                                )
                            }.sortedWith(
                                compareByDescending<SmbDirectoryEntry> { it.isDirectory }
                                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
                            )
                        }
                    }
                }
            }
        }
    }
}

fun deriveSmbMimeType(fileName: String): String {
    return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "avi" -> "video/x-msvideo"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "ts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        "ogg", "opus" -> "audio/ogg"
        else -> "video/*"
    }
}

/**
 * Custom Media3 [BaseDataSource] streaming files directly from SMB2/SMB3 shares via SMBJ.
 * Supports seeking via [DataSpec.position] without downloading the full file locally.
 */
@OptIn(UnstableApi::class)
class SmbDataSource : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var client: SMBClient? = null
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null
    private var smbFile: SmbFile? = null
    private var readOffset: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        currentUri = uri
        transferInitializing(dataSpec)

        val serverId = uri.host
            ?: throw IOException("Missing SMB server ID in URI: $uri")
        val server = SmbSessionRegistry.get(serverId)
            ?: throw IOException("SMB server configuration not found. Re-open Local Network and try again.")
        val remotePath = SmbSessionRegistry.decodePathFromUri(uri)
        if (remotePath.isBlank()) {
            throw IOException("Empty SMB file path.")
        }

        try {
            val smbClient = SmbClientHelper.buildClient()
            client = smbClient
            val conn = smbClient.connect(server.host.trim(), server.port)
            connection = conn
            val sess = conn.authenticate(SmbClientHelper.buildAuthContext(server))
            session = sess
            val cleanShare = server.shareName.trim().trim('\\', '/')
            val diskShare = sess.connectShare(cleanShare) as? DiskShare
                ?: throw IOException("Share \"$cleanShare\" is not a disk share.")
            share = diskShare

            val file = diskShare.openFile(
                remotePath,
                EnumSet.of(AccessMask.FILE_READ_DATA),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
            )
            smbFile = file

            val fileSize = file.fileInformation.standardInformation.endOfFile.coerceAtLeast(0L)
            if (dataSpec.position > fileSize) {
                throw IOException("Requested seek position exceeds SMB file length.")
            }

            readOffset = dataSpec.position
            val available = fileSize - readOffset
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length.coerceAtMost(available)
            } else {
                available
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            close()
            if (e is IOException) throw e
            throw IOException("SMB stream error: ${e.localizedMessage ?: e.javaClass.simpleName}", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val file = smbFile ?: throw IOException("SMB file not open")

        val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            minOf(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }

        val bytesRead = try {
            file.read(buffer, readOffset, offset, toRead)
        } catch (e: Exception) {
            throw IOException("SMB read error: ${e.localizedMessage ?: e.javaClass.simpleName}", e)
        }

        if (bytesRead <= 0) {
            return C.RESULT_END_OF_INPUT
        }
        readOffset += bytesRead
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        runCatching { smbFile?.close() }
        runCatching { share?.close() }
        runCatching { session?.close() }
        runCatching { connection?.close() }
        runCatching { client?.close() }
        smbFile = null
        share = null
        session = null
        connection = null
        client = null
        readOffset = 0L
        bytesRemaining = C.LENGTH_UNSET.toLong()
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

@OptIn(UnstableApi::class)
class SmbDataSourceFactory : DataSource.Factory {
    override fun createDataSource(): DataSource = SmbDataSource()
}
