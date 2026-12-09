package com.pawny.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.*
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM encrypted multi-profile vault with migration from the former single-profile file. */
class ProfileVault(private val directory: File) {
    private val alias = "pawny.network.profile.v1"
    private val file = AtomicFile(File(directory, "profile-vault.bin"))
    private val legacy = AtomicFile(File(directory, "active-profile.bin"))
    private val items = linkedMapOf<String, ByteArray>()
    private var selected: String? = null
    private var loaded = false
    private val maxProfile = 256 * 1024
    private val maxVault = 5 * 1024 * 1024
    private val maxCount = 20
    private val magic = 0x50574E31

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun crypt(bytes: ByteArray, encrypt: Boolean): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (encrypt) {
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val result = cipher.doFinal(bytes)
            return ByteBuffer.allocate(4 + cipher.iv.size + result.size).putInt(cipher.iv.size).put(cipher.iv).put(result).array()
        }
        require(bytes.size in 32..maxVault) { "Encrypted profile vault has an invalid size" }
        val buffer = ByteBuffer.wrap(bytes)
        val ivSize = buffer.int
        require(ivSize in 12..16 && buffer.remaining() >= ivSize + 16) { "Invalid encrypted profile vault" }
        val iv = ByteArray(ivSize).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    private fun write(file: AtomicFile, bytes: ByteArray) {
        val stream = file.startWrite()
        try { stream.write(bytes); file.finishWrite(stream) }
        catch (error: Exception) { file.failWrite(stream); throw error }
    }

    private fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(magic); out.writeInt(items.size)
            items.forEach { (name, profile) -> out.writeUTF(name); out.writeInt(profile.size); out.write(profile) }
            out.writeUTF(selected ?: items.keys.first())
        }
        return bytes.toByteArray()
    }

    private fun decode(bytes: ByteArray) {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            require(input.readInt() == magic) { "Unsupported profile vault format" }
            val count = input.readInt()
            require(count in 1..maxCount) { "Invalid profile count" }
            val restored = linkedMapOf<String, ByteArray>()
            repeat(count) {
                val name = input.readUTF()
                require(validName(name) && name !in restored) { "Invalid or duplicate profile name" }
                val size = input.readInt()
                require(size in 1..maxProfile) { "Invalid profile size" }
                restored[name] = ByteArray(size).also(input::readFully)
            }
            val active = input.readUTF()
            require(input.available() == 0 && active in restored) { "Invalid selected profile" }
            items.clear(); items.putAll(restored); selected = active
        }
    }

    private fun ensureLoaded() {
        if (loaded) return
        directory.mkdirs()
        val current = File(directory, "profile-vault.bin")
        val old = File(directory, "active-profile.bin")
        if (current.exists() || File(current.path + ".bak").exists()) {
            decode(crypt(file.openRead().use { it.readBytesBounded(maxVault) }, false))
        } else if (old.exists() || File(old.path + ".bak").exists()) {
            val bytes = crypt(legacy.openRead().use { it.readBytesBounded(maxProfile + 64) }, false)
            require(bytes.isNotEmpty() && bytes.size <= maxProfile) { "Legacy profile size is invalid" }
            items["Default"] = bytes; selected = "Default"; persist(); legacy.delete()
        }
        loaded = true
    }

    private fun InputStream.readBytesBounded(limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer); if (n < 0) break
            require(output.size() + n <= limit) { "Profile data exceeds the allowed size" }
            output.write(buffer, 0, n)
        }
        return output.toByteArray()
    }

    private fun validName(name: String) = name.isNotBlank() && name.length <= 40 &&
        name == name.trim() && name.none { it.isISOControl() }

    private fun persist() {
        require(items.isNotEmpty() && items.size <= maxCount) { "Vault must contain 1–20 profiles" }
        val encrypted = crypt(encode(), true)
        require(encrypted.size <= maxVault) { "Profile vault is too large" }
        write(file, encrypted)
    }

    @Synchronized fun save(name: String, profile: ByteArray) {
        ensureLoaded()
        require(validName(name)) { "Profile name must be 1–40 characters" }
        require(profile.isNotEmpty() && profile.size <= maxProfile) { "Profile must be 1–256 KiB" }
        require(name in items || items.size < maxCount) { "Profile limit reached (20)" }
        val old = items[name]
        val oldSelected = selected
        items[name] = profile.copyOf()
        selected = name
        try { persist() } catch (e: Exception) {
            if (old == null) items.remove(name) else items[name] = old
            selected = oldSelected
            throw e
        }
    }

    @Synchronized fun names(): List<String> { ensureLoaded(); return items.keys.toList() }
    @Synchronized fun selectedName(): String? { ensureLoaded(); return selected }
    @Synchronized fun read(): ByteArray {
        ensureLoaded()
        return items[selected]?.copyOf() ?: error("Import a WireGuard profile first")
    }
    @Synchronized fun select(name: String) {
        ensureLoaded(); require(name in items) { "Profile not found" }
        val old = selected; selected = name
        try { persist() } catch (e: Exception) { selected = old; throw e }
    }
    @Synchronized fun delete(name: String) {
        ensureLoaded(); require(name in items) { "Profile not found" }
        require(items.size > 1) { "Import another profile before deleting the last one" }
        val removed = items.remove(name)!!; val old = selected
        if (selected == name) selected = items.keys.first()
        try { persist() } catch (e: Exception) { items[name] = removed; selected = old; throw e }
    }
    @Synchronized fun exists(): Boolean { ensureLoaded(); return items.isNotEmpty() }
}
