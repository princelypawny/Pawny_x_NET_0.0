package com.pawny.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM profile storage backed by a non-exportable Android Keystore key. */
class EncryptedProfileStore(private val directory: File) {
    private val alias = "pawny.network.profile.v1"
    private val file = File(directory, "active-profile.bin")
    private val atomicFile = AtomicFile(file)
    private val maxPlaintextBytes = 256 * 1024
    private val minIvBytes = 12
    private val maxIvBytes = 16
    private val tagBytes = 16
    private val maxFileBytes = 4 + maxIvBytes + maxPlaintextBytes + tagBytes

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
        val payload = java.nio.ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()

        val output = atomicFile.startWrite()
        try {
            output.write(payload)
            atomicFile.finishWrite(output)
        } catch (error: Exception) {
            atomicFile.failWrite(output)
            throw error
        }
    }

    @Synchronized
    fun read(): ByteArray {
        require(file.isFile || File(file.path + ".bak").isFile) {
            "No encrypted profile has been imported"
        }
        val raw = atomicFile.openRead().use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= maxFileBytes) {
                    "Encrypted profile file is too large"
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        require(raw.size in (4 + minIvBytes + tagBytes)..maxFileBytes) {
            "Encrypted profile file has an invalid size"
        }
        val input = java.nio.ByteBuffer.wrap(raw)
        val ivSize = input.int
        require(ivSize in minIvBytes..maxIvBytes && input.remaining() >= ivSize + tagBytes) {
            "Invalid encrypted profile"
        }
        val iv = ByteArray(ivSize).also(input::get)
        val ciphertext = ByteArray(input.remaining()).also(input::get)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            doFinal(ciphertext)
        }.also {
            require(it.isNotEmpty() && it.size <= maxPlaintextBytes) {
                "Decrypted profile size is invalid"
            }
        }
    }

    fun exists(): Boolean = file.isFile || File(file.path + ".bak").isFile
}
