package com.flowmax.flowdive.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("flow", Context.MODE_PRIVATE)

    private fun string(key: String, default: String) = prefs.getString(key, default) ?: default
    private fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()

    var backendUrl: String
        get() = string("backend", "")
        set(v) = put("backend", v.trim().trimEnd('/'))
    var model: String
        get() = string("model", "gemini-4-live")
        set(v) = put("model", v.trim())
    var voice: String
        get() = string("voice", "Kore")
        set(v) = put("voice", v.trim())
    var language: String
        get() = string("language", "ar")
        set(v) = put("language", v)
    var instructions: String
        get() = string("instructions", "")
        set(v) = put("instructions", v.take(2000))
    var saveHistory: Boolean
        get() = prefs.getBoolean("history", true)
        set(v) = prefs.edit().putBoolean("history", v).apply()

    /** Secrets are encrypted with a key that never leaves the Android Keystore. */
    var appToken: String
        get() = readSecret("token")
        set(v) = writeSecret("token", v)
    var geminiKey: String
        get() = readSecret("gemini")
        set(v) = writeSecret("gemini", v)

    private fun readSecret(name: String): String = runCatching {
        val data = Base64.decode(string(name, ""), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        String(cipher.doFinal(data, 12, data.size - 12))
    }.getOrDefault("")

    private fun writeSecret(name: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        put(name, Base64.encodeToString(cipher.iv + cipher.doFinal(value.trim().toByteArray()), Base64.NO_WRAP))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val ALIAS = "flow_token"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
