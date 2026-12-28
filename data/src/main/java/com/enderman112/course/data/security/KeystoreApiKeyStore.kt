package com.enderman112.course.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.enderman112.course.core.security.ApiKeyStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores the BYO API key as ciphertext in EncryptedSharedPreferences.
 * The encryption key lives in Android Keystore and never leaves the device.
 */
@Singleton
class KeystoreApiKeyStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : ApiKeyStore {
    @Volatile
    private var cached: SharedPreferences? = null

    @Synchronized
    override fun save(apiKey: String) {
        val saved = prefs().edit().putString(KEY_API_KEY, apiKey.trim()).commit()
        check(saved) { "API Key 写入失败" }
    }

    override fun load(): String? = runCatching {
        prefs().getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }
    }.onFailure { Log.w(TAG, "Unable to read encrypted API key") }.getOrNull()

    @Synchronized
    override fun clear() {
        val cleared = runCatching { prefs().edit().remove(KEY_API_KEY).commit() }
            .onFailure { Log.w(TAG, "Unable to clear encrypted API key", it) }
            .getOrDefault(false)
        if (!cleared) Log.w(TAG, "Unable to clear encrypted API key")
    }

    @Synchronized
    private fun prefs(): SharedPreferences {
        cached?.let { return it }
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val created = EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        cached = created
        return created
    }

    private companion object {
        const val TAG = "ApiKeyStore"
        const val FILE_NAME = "secure_api_config"
        const val KEY_API_KEY = "api_key"
    }
}
