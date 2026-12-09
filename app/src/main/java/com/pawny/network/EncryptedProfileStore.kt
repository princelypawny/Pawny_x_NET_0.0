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
    private val maxPlaintextBytes = 256 * 1024
    private val maxIvBytes = 16
    private val minIvBytes = 12
    private val tagBytes = 16

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return kg.generateKey()
    }

    @Synchronized
    fun save(plain: ByteArray) {
        require(plain.isNotEmpty() && plain.size <= maxPlaintextBytes) {
            "Profile must be 1–256 KiB"
        }
        directory.mkdirs()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key())
        }
        val encrypted = cipher.doFinal(plain)
        val payload = ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()

        val temporary = File(directory, "${file.name}.tmp")
        try {
            temporary.outputStream().use { stream ->
                stream.write(payload)
                stream.fd.sync()
            }
            if (!temporary.renameTo(file)) {
                // Some filesystems do not replace an existing destination on rename.
                if (file.exists() && !file.delete()) error("Unable to replace old profile")
                if (!temporary.renameTo(file)) error("Unable to commit encrypted profile")
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    @Synchronized
    fun read(): ByteArray {
        require(file.isFile) { "No encrypted profile has been imported" }
        val maxFileBytes = 4 + maxIvBytes + maxPlaintextBytes + tagBytes
        require(file.length() in (4L + minIvBytes + tagBytes)..maxFileBytes.toLong()) {
            "Encrypted profile file has an invalid size"
        }
        val raw = file.readBytes()
        val input = ByteBuffer.wrap(raw)
        require(input.remaining() >= 4) { "Invalid encrypted profile header" }
        val ivSize = input.int
        require(ivSize in minIvBytes..maxIvBytes && input.remaining() > ivSize + tagBytes - 1) {
            "Invalid encrypted profile"
        }
        val iv = ByteArray(ivSize).also(input::get)
        val ciphertext = ByteArray(input.remaining()).also(input::get)
        require(ciphertext.size <= maxPlaintextBytes + tagBytes) { "Encrypted profile is too large" }
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            doFinal(ciphertext)
        }.also { require(it.isNotEmpty() && it.size <= maxPlaintextBytes) { "Decrypted profile size is invalid" } }
    }

    fun exists(): Boolean = file.isFile
}
