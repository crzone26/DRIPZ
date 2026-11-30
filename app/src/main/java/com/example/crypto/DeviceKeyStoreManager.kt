package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.vaultKeyDataStore by preferencesDataStore(name = "dripz_vault_keystore")

class DeviceKeyStoreManager(private val context: Context) {

    private fun wrappedKeyPref(userId: String) =
        stringPreferencesKey("wrapped_master_key_$userId")

    private fun deviceIdPref(userId: String) =
        stringPreferencesKey("device_id_$userId")

    private fun getOrCreateKeyStoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    suspend fun getOrCreateDeviceId(userId: String): String {
        val prefs = context.vaultKeyDataStore.data.first()
        val existing = prefs[deviceIdPref(userId)]
        if (!existing.isNullOrBlank()) return existing
        val generated = "and_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.vaultKeyDataStore.edit { it[deviceIdPref(userId)] = generated }
        return generated
    }

    suspend fun saveMasterKeyForQuickUnlock(userId: String, masterKey: SecretKey) {
        val wrappingKey = getOrCreateKeyStoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(masterKey.encoded)
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        val encoded = DripzCryptoEngine.encodeB64(combined)
        context.vaultKeyDataStore.edit { prefs ->
            prefs[wrappedKeyPref(userId)] = encoded
        }
    }

    suspend fun loadMasterKeyIfSaved(userId: String): SecretKey? {
        return try {
            val encoded = context.vaultKeyDataStore.data.first()[wrappedKeyPref(userId)]
                ?: return null
            val combined = DripzCryptoEngine.decodeB64(encoded)
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val wrappingKey = getOrCreateKeyStoreKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, iv))
            val rawMaster = cipher.doFinal(ciphertext)
            SecretKeySpec(rawMaster, "AES")
        } catch (_: Exception) {
            clearSavedMasterKey(userId)
            null
        }
    }

    suspend fun clearSavedMasterKey(userId: String) {
        context.vaultKeyDataStore.edit { prefs ->
            prefs.remove(wrappedKeyPref(userId))
        }
    }

    private companion object {
        const val KEYSTORE_ALIAS = "dripz_device_master_wrapper_v1"
    }
}
