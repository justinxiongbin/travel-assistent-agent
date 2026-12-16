package com.yq.travel.android.api

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface TokenStore {
    fun read(): String?
    fun write(token: String)
    fun clear()
}

/** 不持久化账号密码或在线工作区。令牌加密后只可用于签发它的服务地址。 */
internal class EncryptedTokenStore(
    private val directory: File,
    endpoint: String,
    fileName: String = "travel-session-v1",
    private val key: () -> SecretKey = ::deviceKey
) : TokenStore {
    private val file = File(directory, fileName)
    private val associatedData = endpoint.toByteArray()

    override fun write(token: String) {
        val encrypted = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(associatedData)
            cipher.iv + cipher.doFinal(token.toByteArray())
        } catch (_: GeneralSecurityException) {
            error("无法安全保存登录状态，请检查设备后重试")
        }
        val temp = File.createTempFile("session", ".tmp", directory)
        try {
            temp.writeBytes(encrypted)
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    override fun read(): String? {
        if (!file.exists()) return null
        return try {
            val bytes = file.readBytes()
            require(bytes.size > 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            cipher.updateAAD(associatedData)
            cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
        } catch (_: GeneralSecurityException) {
            clear()
            null
        } catch (_: IllegalArgumentException) {
            clear()
            null
        }
    }

    override fun clear() {
        Files.deleteIfExists(file.toPath())
    }
}

private fun deviceKey(): SecretKey {
    val alias = "travel_assistant_session_v1"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let { return it }
    val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply { init(spec) }.generateKey()
}
