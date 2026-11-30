package com.example.crypto

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBytesPayload(
    val cipherBytes: ByteArray,
    val ivB64: String
)

object DripzCryptoEngine {
    private const val AES_MODE = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val KEY_LENGTH_BITS = 256
    private const val VERIFIER_PLAINTEXT = "DRIPZ_E2EE_VAULT_VERIFIED_V1"
    const val DEFAULT_KDF_ITERATIONS = 120_000

    private val secureRandom = SecureRandom()

    fun generateSalt(length: Int = 16): ByteArray {
        val salt = ByteArray(length)
        secureRandom.nextBytes(salt)
        return salt
    }

    fun encodeB64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun decodeB64(b64: String): ByteArray =
        Base64.decode(b64, Base64.NO_WRAP)

    fun deriveMasterKey(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int = DEFAULT_KDF_ITERATIONS
    ): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_LENGTH_BITS)
        val raw = factory.generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun generateTrackDek(): SecretKey {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(KEY_LENGTH_BITS, secureRandom)
        return keyGen.generateKey()
    }

    fun createVaultVerifier(masterKey: SecretKey): String =
        encryptText(VERIFIER_PLAINTEXT, masterKey)

    fun verifyVaultPassphrase(
        passphrase: CharArray,
        saltB64: String,
        verifierB64: String,
        iterations: Int
    ): SecretKey? {
        return try {
            val salt = decodeB64(saltB64)
            val candidate = deriveMasterKey(passphrase, salt, iterations)
            val decrypted = decryptText(verifierB64, candidate)
            if (decrypted == VERIFIER_PLAINTEXT) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    fun verifyMasterKey(candidate: SecretKey, verifierB64: String): Boolean {
        return try {
            decryptText(verifierB64, candidate) == VERIFIER_PLAINTEXT
        } catch (_: Exception) {
            false
        }
    }

    fun wrapDek(dek: SecretKey, masterKey: SecretKey): String {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(dek.encoded)
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return encodeB64(combined)
    }

    fun unwrapDek(wrappedDekB64: String, masterKey: SecretKey): SecretKey {
        val combined = decodeB64(wrappedDekB64)
        require(combined.size > IV_LENGTH_BYTES) { "Wrapped DEK invalido" }
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val rawDek = cipher.doFinal(ciphertext)
        return SecretKeySpec(rawDek, "AES")
    }

    fun encryptText(plain: String, key: SecretKey): String {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return encodeB64(combined)
    }

    fun decryptText(cipherB64: String, key: SecretKey): String {
        val combined = decodeB64(cipherB64)
        require(combined.size > IV_LENGTH_BYTES) { "Texto cifrado invalido" }
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    fun encryptBytes(plain: ByteArray, key: SecretKey): EncryptedBytesPayload {
        return encryptBytesRange(plain, 0, plain.size, key)
    }

    fun encryptBytesRange(
        plain: ByteArray,
        offset: Int,
        length: Int,
        key: SecretKey
    ): EncryptedBytesPayload {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain, offset, length)
        return EncryptedBytesPayload(
            cipherBytes = encrypted,
            ivB64 = encodeB64(iv)
        )
    }

    fun decryptBytes(cipherBytes: ByteArray, ivB64: String, key: SecretKey): ByteArray {
        val iv = decodeB64(ivB64)
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    fun encryptBytesToB64(plain: ByteArray, key: SecretKey): String {
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plain)
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return encodeB64(combined)
    }

    fun decryptBytesFromB64(cipherB64: String, key: SecretKey): ByteArray {
        val combined = decodeB64(cipherB64)
        require(combined.size > IV_LENGTH_BYTES) { "Datos cifrados inválidos" }
        val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
        val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun keyFingerprint(key: SecretKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    fun generateStrongPassphrase(): String {
        val words = listOf(
            "obsidian", "vinyl", "flauta", "cristal", "cobalto", "frecuencia",
            "espectro", "boveda", "estudio", "pulso", "seda", "eco",
            "nube", "titanio", "aurora", "vector", "prisma", "sonar"
        )
        val picks = List(4) { words[secureRandom.nextInt(words.size)] }
        val digits = 1000 + secureRandom.nextInt(9000)
        return "${picks.joinToString("-")}-$digits"
    }
}
