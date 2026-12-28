package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

data class KeystoreProtectionStatus(
    val keystoreAvailable: Boolean,
    val hardwareBacked: Boolean,
    val description: String,
)

class KeystoreVault(private val context: Context) {
    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "koda_admin_voice_template_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "koda_keystore_vault"
        private const val KEY_ENCRYPTED_TEMPLATE = "encrypted_voice_template"
        private const val KEY_IV = "encrypted_voice_iv"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun inspectProtectionStatus(): KeystoreProtectionStatus {
        return try {
            val key = getOrCreateSecretKey()
            val factory = SecretKeyFactory.getInstance(key.algorithm, KEYSTORE_PROVIDER)
            val keyInfo = factory.getKeySpec(key, KeyInfo::class.java) as? KeyInfo
            val hardwareBacked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                keyInfo?.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                    keyInfo?.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
            } else {
                @Suppress("DEPRECATION")
                keyInfo?.isInsideSecureHardware == true
            }
            KeystoreProtectionStatus(
                keystoreAvailable = true,
                hardwareBacked = hardwareBacked,
                description = if (hardwareBacked) {
                    "Hardware-backed Android Keystore (AES-256-GCM)"
                } else {
                    "Android Keystore active (software-backed on this device)"
                },
            )
        } catch (_: Exception) {
            KeystoreProtectionStatus(
                keystoreAvailable = false,
                hardwareBacked = false,
                description = "Keystore unavailable on this runtime environment",
            )
        }
    }

    fun saveEncryptedTemplate(plaintextJson: String): Boolean {
        return try {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintextJson.toByteArray(StandardCharsets.UTF_8))
            prefs.edit()
                .putString(KEY_ENCRYPTED_TEMPLATE, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadDecryptedTemplate(): String? {
        val cipherB64 = prefs.getString(KEY_ENCRYPTED_TEMPLATE, null) ?: return null
        val ivB64 = prefs.getString(KEY_IV, null) ?: return null
        return try {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(cipherB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun clearTemplate() {
        prefs.edit().remove(KEY_ENCRYPTED_TEMPLATE).remove(KEY_IV).apply()
    }

    fun hasTemplate(): Boolean = prefs.contains(KEY_ENCRYPTED_TEMPLATE) && prefs.contains(KEY_IV)

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
