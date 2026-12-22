package com.github.mytv.myearthquakealert.harness

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API keys encrypted with an Android Keystore AES-GCM key. Only ciphertext is written to
 * SharedPreferences; plaintext keys leave this class only as the request credential.
 */
class HarnessSecrets(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(profileId: String, apiKey: String): Boolean {
        if (apiKey.isBlank()) {
            delete(profileId)
            return true
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
            val payload = JSONObject().apply {
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("ct", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }
            val all = JSONObject(prefs.getString(KEY_SECRETS, "{}") ?: "{}")
            all.put(profileId, payload)
            prefs.edit().putString(KEY_SECRETS, all.toString()).apply()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to store encrypted API key", e)
            false
        }
    }

    fun get(profileId: String): String? {
        val all = try {
            JSONObject(prefs.getString(KEY_SECRETS, "{}") ?: "{}")
        } catch (e: Exception) {
            return null
        }
        val payload = all.optJSONObject(profileId) ?: return null
        return try {
            val iv = Base64.decode(payload.optString("iv"), Base64.NO_WRAP)
            val encrypted = Base64.decode(payload.optString("ct"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read encrypted API key", e)
            null
        }
    }

    fun has(profileId: String): Boolean = get(profileId)?.isNotBlank() == true

    fun delete(profileId: String) {
        try {
            val all = JSONObject(prefs.getString(KEY_SECRETS, "{}") ?: "{}")
            all.remove(profileId)
            prefs.edit().putString(KEY_SECRETS, all.toString()).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to delete API key", e)
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "HarnessSecrets"
        const val PREFS = "harness_secrets"
        const val KEY_SECRETS = "secrets_v1"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "myHarnessSecretsKey"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
