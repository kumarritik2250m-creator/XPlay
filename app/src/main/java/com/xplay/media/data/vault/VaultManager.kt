package com.xplay.media.data.vault

import android.content.ContentValues
import android.content.Context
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

        val input = appContext.contentResolver.openInputStream(sourceUri)
            ?: error("Could not read local media stream.")
        input.use { src ->
            CipherOutputStream(FileOutputStream(outFile), cipher).use { dst ->
                src.copyTo(dst, bufferSize = 64 * 1024)
            }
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
            if (!encFile.exists()) error("Encrypted Vault file missing.")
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

            val newUri = appContext.contentResolver.insert(collection, values)
                ?: error("Failed to create restored media file.")

            val output = appContext.contentResolver.openOutputStream(newUri)
                ?: error("Failed to open output stream for restored file.")

            CipherInputStream(FileInputStream(encFile), cipher).use { src ->
                output.use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                appContext.contentResolver.update(newUri, done, null, null)
            }

            encFile.delete()
            database.vaultDao().delete(item)
            newUri
        }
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
