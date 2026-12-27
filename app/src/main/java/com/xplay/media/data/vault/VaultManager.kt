package com.xplay.media.data.vault

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.xplay.media.data.db.VaultItemEntity
import com.xplay.media.data.db.XPlayDatabase
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Result of permanently removing an original MediaStore file after encrypting its Vault copy.
 */
sealed interface OriginalDeleteOutcome {
    data object Deleted : OriginalDeleteOutcome
    data class NeedsConfirmation(val intentSender: IntentSender) : OriginalDeleteOutcome
    data class Failed(val message: String) : OriginalDeleteOutcome
}

/**
 * Production Android Keystore AES-256-GCM Private Vault manager.
 * - Salted PBKDF2-HMAC-SHA256 PIN hash stored in Room UserPrefs.
 * - Encrypted media stored inside app-private filesDir/vault/ (invisible to Gallery/other apps).
 * - Decrypted playback temp files live in cacheDir/vault_play/ and are wiped on lock/exit.
 */
class VaultManager(
    private val appContext: Context,
    private val database: XPlayDatabase,
) {
    private val vaultDir: File by lazy {
        File(appContext.filesDir, "vault").apply { mkdirs() }
    }
    private val tempPlayDir: File by lazy {
        File(appContext.cacheDir, "vault_play").apply { mkdirs() }
    }

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        return Base64.encodeToString(hash, Base64.NO_WRAP) to
            Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, storedHashB64: String, storedSaltB64: String): Boolean {
        val salt = Base64.decode(storedSaltB64, Base64.NO_WRAP)
        val expected = Base64.decode(storedHashB64, Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 12_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    suspend fun lockVideo(video: VideoItem): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        encryptFromUri(
            sourceUri = Uri.parse(video.contentUri),
            originalMediaStoreId = video.mediaStoreId,
            displayName = video.displayName,
            relativePath = video.relativePath,
            mimeType = video.mimeType,
            mediaType = MediaKind.VIDEO,
            sizeBytes = video.sizeBytes,
            durationMs = video.durationMs,
            width = video.width,
            height = video.height,
        )
    }

    suspend fun lockAudio(track: AudioItem): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        encryptFromUri(
            sourceUri = Uri.parse(track.contentUri),
            originalMediaStoreId = track.mediaStoreId,
            displayName = track.displayName,
            relativePath = track.relativePath,
            mimeType = track.mimeType,
            mediaType = MediaKind.AUDIO,
            sizeBytes = track.sizeBytes,
            durationMs = track.durationMs,
            width = 0,
            height = 0,
        )
    }

    private suspend fun encryptFromUri(
        sourceUri: Uri,
        originalMediaStoreId: Long,
        displayName: String,
        relativePath: String,
        mimeType: String,
        mediaType: MediaKind,
        sizeBytes: Long,
        durationMs: Long,
        width: Int,
        height: Int,
    ): Result<VaultItemEntity> = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val outFile = File(vaultDir, "${UUID.randomUUID()}.xpv")

        try {
            val input = appContext.contentResolver.openInputStream(sourceUri)
                ?: error("Could not read local media stream.")
            input.use { src ->
                FileOutputStream(outFile).use { fos ->
                    CipherOutputStream(fos, cipher).use { dst ->
                        src.copyTo(dst, bufferSize = 64 * 1024)
                        dst.flush()
                    }
                    runCatching { fos.fd.sync() }
                }
            }

            if (!outFile.exists() || outFile.length() <= 0L) {
                error("Encrypted Vault copy could not be verified.")
            }

            val entity = VaultItemEntity(
                originalMediaStoreId = originalMediaStoreId,
                originalDisplayName = displayName,
                originalRelativePath = relativePath,
                originalMimeType = mimeType,
                mediaType = mediaType.name,
                encryptedFilePath = outFile.absolutePath,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                width = width,
                height = height,
                ivBase64 = ivB64,
                lockedAtMs = System.currentTimeMillis(),
            )
            val id = database.vaultDao().insert(entity)
            entity.copy(id = id)
        } catch (t: Throwable) {
            runCatching { if (outFile.exists()) outFile.delete() }
            throw t
        }
    }

    /**
     * Permanently deletes the original MediaStore file (bypassing Gallery & Recycle Bin).
     * Always call ONLY after [lockVideo] / [lockAudio] succeeds and the encrypted file is verified.
     */
    suspend fun deleteOriginalMedia(
        originalUri: Uri,
        relativePath: String,
        displayName: String,
        isVideo: Boolean,
    ): OriginalDeleteOutcome = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                if (Environment.isExternalStorageManager()) {
                    val rows = runCatching { resolver.delete(originalUri, null, null) }.getOrDefault(0)
                    if (rows > 0 || !mediaUriExists(originalUri)) {
                        return@withContext OriginalDeleteOutcome.Deleted
                    }
                    if (tryDeletePhysicalFallback(originalUri, relativePath, displayName, isVideo)) {
                        return@withContext OriginalDeleteOutcome.Deleted
                    }
                }
                return@withContext try {
                    val pending = MediaStore.createDeleteRequest(resolver, listOf(originalUri))
                    OriginalDeleteOutcome.NeedsConfirmation(pending.intentSender)
                } catch (e: Exception) {
                    OriginalDeleteOutcome.Failed(
                        e.localizedMessage ?: "Could not request permission to remove original file.",
                    )
                }
            }

            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                try {
                    val rows = resolver.delete(originalUri, null, null)
                    if (rows > 0 || !mediaUriExists(originalUri)) {
                        OriginalDeleteOutcome.Deleted
                    } else if (tryDeletePhysicalFallback(originalUri, relativePath, displayName, isVideo)) {
                        OriginalDeleteOutcome.Deleted
                    } else {
                        OriginalDeleteOutcome.Failed("Could not remove the original file from Gallery.")
                    }
                } catch (e: RecoverableSecurityException) {
                    OriginalDeleteOutcome.NeedsConfirmation(e.userAction.actionIntent.intentSender)
                } catch (e: Exception) {
                    OriginalDeleteOutcome.Failed(
                        e.localizedMessage ?: "Could not remove the original file from Gallery.",
                    )
                }
            }

            else -> {
                val rows = runCatching { resolver.delete(originalUri, null, null) }.getOrDefault(0)
                if (rows > 0 || !mediaUriExists(originalUri)) {
                    OriginalDeleteOutcome.Deleted
                } else if (tryDeletePhysicalFallback(originalUri, relativePath, displayName, isVideo)) {
                    OriginalDeleteOutcome.Deleted
                } else {
                    OriginalDeleteOutcome.Failed("Could not remove the original file from Gallery.")
                }
            }
        }
    }

    /**
     * Completes original deletion after user approves the system confirmation dialog.
     * On API 30+, [MediaStore.createDeleteRequest] already deletes the item; on API 29,
     * [RecoverableSecurityException] grants one-shot permission so delete must be retried.
     */
    suspend fun confirmOriginalDeletedAfterGrant(
        originalUri: Uri,
        relativePath: String,
        displayName: String,
        isVideo: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            val rows = runCatching { appContext.contentResolver.delete(originalUri, null, null) }.getOrDefault(0)
            if (rows > 0 || !mediaUriExists(originalUri)) return@withContext true
            return@withContext tryDeletePhysicalFallback(originalUri, relativePath, displayName, isVideo)
        }
        // On API 30+, createDeleteRequest already removed the file permanently on RESULT_OK.
        if (!mediaUriExists(originalUri)) return@withContext true
        val fallbackRows = runCatching { appContext.contentResolver.delete(originalUri, null, null) }.getOrDefault(0)
        fallbackRows > 0 || tryDeletePhysicalFallback(originalUri, relativePath, displayName, isVideo)
    }

    private fun tryDeletePhysicalFallback(
        originalUri: Uri,
        relativePath: String,
        displayName: String,
        isVideo: Boolean,
    ): Boolean {
        val file = resolvePublicFile(relativePath, displayName, isVideo) ?: return false
        if (!file.exists()) return !mediaUriExists(originalUri)
        val deleted = runCatching { file.delete() }.getOrDefault(false)
        if (deleted) {
            runCatching { appContext.contentResolver.delete(originalUri, null, null) }
            MediaScannerConnection.scanFile(appContext, arrayOf(file.absolutePath), null, null)
        }
        return deleted
    }

    @Suppress("DEPRECATION")
    private fun resolvePublicFile(
        relativePath: String,
        displayName: String,
        isVideo: Boolean,
    ): File? {
        if (displayName.isBlank()) return null
        val safeName = displayName.substringAfterLast('/').substringAfterLast('\\')
        val cleanRel = relativePath.trim().trimStart('/').trimEnd('/')
        if (cleanRel.isNotBlank() && !cleanRel.contains("..")) {
            val candidate = File(File(Environment.getExternalStorageDirectory(), cleanRel), safeName)
            if (candidate.exists()) return candidate
        }
        val baseDir = if (isVideo) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        } else {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        }
        val xplayCandidate = File(File(baseDir, "XPlay"), safeName)
        return if (xplayCandidate.exists()) xplayCandidate else null
    }

    private fun mediaUriExists(uri: Uri): Boolean {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                null,
                null,
                null,
            )?.use { cursor -> cursor.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    suspend fun decryptToTempFile(item: VaultItemEntity): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val encFile = File(item.encryptedFilePath)
            if (!encFile.exists()) error("Encrypted Vault file missing.")
            val iv = Base64.decode(item.ivBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))

            val ext = item.originalDisplayName.substringAfterLast('.', "mp4")
            val outFile = File(tempPlayDir, "vault_${item.id}.$ext")
            CipherInputStream(FileInputStream(encFile), cipher).use { src ->
                FileOutputStream(outFile).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }
            outFile
        }
    }

    suspend fun restoreToPublicMedia(item: VaultItemEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val encFile = File(item.encryptedFilePath)
            if (!encFile.exists() || encFile.length() <= 0L) error("Encrypted Vault file missing.")
            val iv = Base64.decode(item.ivBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))

            val isVideo = item.mediaType == MediaKind.VIDEO.name
            val collection = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val defaultDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
            val targetRelPath = item.originalRelativePath.takeIf { it.isNotBlank() }
                ?: "$defaultDir/XPlay/"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.originalDisplayName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.originalMimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelPath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = appContext.contentResolver
            val newUri = resolver.insert(collection, values)
                ?: error("Failed to create restored media file.")

            try {
                val output = resolver.openOutputStream(newUri)
                    ?: error("Failed to open output stream for restored file.")

                val bytesWritten = CipherInputStream(FileInputStream(encFile), cipher).use { src ->
                    output.use { dst ->
                        val copied = src.copyTo(dst, bufferSize = 64 * 1024)
                        dst.flush()
                        copied
                    }
                }
                if (bytesWritten <= 0L) {
                    error("Restored media file is empty.")
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(newUri, done, null, null)
                }

                // Trigger MediaScanner so Gallery / Music index the restored file immediately.
                val resolvedPath = queryDataPath(newUri)
                    ?: resolvePublicFile(targetRelPath, item.originalDisplayName, isVideo)?.absolutePath
                if (resolvedPath != null) {
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(resolvedPath),
                        arrayOf(item.originalMimeType),
                        null,
                    )
                }

                // Verify the restored entry exists and is readable with non-zero bytes before deleting Vault copy.
                val restoredVerified = verifyRestoredUri(newUri, resolvedPath)
                if (!restoredVerified) {
                    error("Could not verify restored media file.")
                }

                encFile.delete()
                database.vaultDao().delete(item)
                newUri
            } catch (t: Throwable) {
                runCatching { resolver.delete(newUri, null, null) }
                throw t
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun queryDataPath(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun verifyRestoredUri(uri: Uri, resolvedPath: String?): Boolean {
        if (resolvedPath != null) {
            val f = File(resolvedPath)
            if (f.exists() && f.length() > 0L) return true
        }
        val sizeFromQuery = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (sizeFromQuery > 0L) return true

        return runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length > 0L || afd.parcelFileDescriptor.statSize > 0L
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun deletePermanently(item: VaultItemEntity) = withContext(Dispatchers.IO) {
        runCatching { File(item.encryptedFilePath).delete() }
        database.vaultDao().delete(item)
    }

    fun clearTempDecryptedFiles() {
        runCatching {
            tempPlayDir.listFiles()?.forEach { it.delete() }
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "xplay_vault_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
