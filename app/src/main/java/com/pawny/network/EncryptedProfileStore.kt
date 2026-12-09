package com.pawny.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM profile storage backed by a non-exportable Android Keystore key. */
class EncryptedProfileStore(private val directory: File) {
    private val alias = "pawny.network.profile.v1"
    private val file = File(directory, "active-profile.bin")
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        return kg.generateKey()
    }
    fun save(plain: ByteArray) {
        require(plain.isNotEmpty() && plain.size <= 256 * 1024) { "Profile must be 1–256 KiB" }
        directory.mkdirs()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(plain)
        file.writeBytes(ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size).put(cipher.iv).put(encrypted).array())
    }
    fun read(): ByteArray {
        val input = ByteBuffer.wrap(file.readBytes())
        val size = input.int
        require(size in 12..16 && input.remaining() > size) { "Invalid encrypted profile" }
        val iv = ByteArray(size).also(input::get)
        val ciphertext = ByteArray(input.remaining()).also(input::get)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            doFinal(ciphertext)
        }
    }
    fun exists() = file.isFile
}
