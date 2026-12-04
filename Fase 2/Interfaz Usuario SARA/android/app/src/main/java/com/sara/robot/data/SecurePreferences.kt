package com.sara.robot.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Gestor de almacenamiento seguro respaldado por Android Keystore (AES-256).
 * Protege la API Key de Gemini (tanto el nuevo formato 'AQ...' como 'AIza...')
 * y sincroniza automáticamente cuando se actualiza el archivo .env.
 */
class SecurePreferences(context: Context) {

    private val sharedPreferences: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        sharedPreferences = EncryptedSharedPreferences.create(
            context,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        // Sincronizar la bóveda segura únicamente cuando cambie la clave inyectada en .env (BuildConfig)
        // o si la bóveda está vacía / contenía la clave heredada bloqueada, sin pisar claves ingresadas manualmente en la app.
        val storedKey = (sharedPreferences.getString(KEY_GEMINI_API_KEY, "") ?: "").trim()
        val buildKey = com.sara.robot.BuildConfig.GEMINI_API_KEY.trim()
        val lastSyncedBuildKey = (sharedPreferences.getString(KEY_LAST_SYNCED_GEMINI_KEY, "") ?: "").trim()

        if (isBlockedLegacyKey(storedKey)) {
            sharedPreferences.edit().remove(KEY_GEMINI_API_KEY).apply()
        }

        val currentStored = (sharedPreferences.getString(KEY_GEMINI_API_KEY, "") ?: "").trim()
        val envChanged = buildKey.isNotBlank() && buildKey != lastSyncedBuildKey
        if (buildKey.isNotBlank() && !isBlockedLegacyKey(buildKey) && (currentStored.isBlank() || envChanged)) {
            sharedPreferences.edit()
                .putString(KEY_GEMINI_API_KEY, buildKey)
                .putString(KEY_LAST_SYNCED_GEMINI_KEY, buildKey)
                .apply()
        }
    }

    private fun isBlockedLegacyKey(key: String): Boolean {
        return key.trim().startsWith(BLOCKED_KEY_PREFIX)
    }

    fun getApiKey(): String {
        val buildKey = com.sara.robot.BuildConfig.GEMINI_API_KEY.trim()
        val storedKey = (sharedPreferences.getString(KEY_GEMINI_API_KEY, "") ?: "").trim()

        // Nunca devolver una clave marcada como bloqueada
        if (storedKey.isNotBlank() && !isBlockedLegacyKey(storedKey)) {
            return storedKey
        }
        if (buildKey.isNotBlank() && !isBlockedLegacyKey(buildKey)) {
            return buildKey
        }
        return ""
    }

    fun setApiKey(apiKey: String) {
        val clean = apiKey.trim().removeSurrounding("\"").removeSurrounding("'").trim()
        sharedPreferences.edit()
            .putString(KEY_GEMINI_API_KEY, clean)
            .apply()
    }

    fun hasApiKey(): Boolean {
        return getApiKey().isNotBlank()
    }

    fun getGoogleCloudApiKey(): String {
        val storedKey = (sharedPreferences.getString(KEY_GOOGLE_CLOUD_API_KEY, "") ?: "").trim()
        if (storedKey.isNotBlank() && !isBlockedLegacyKey(storedKey)) {
            return storedKey
        }
        val buildKey = com.sara.robot.BuildConfig.GOOGLE_CLOUD_API_KEY.trim()
        if (buildKey.isNotBlank() && !isBlockedLegacyKey(buildKey)) {
            return buildKey
        }
        return getApiKey()
    }

    fun setGoogleCloudApiKey(apiKey: String) {
        val clean = apiKey.trim().removeSurrounding("\"").removeSurrounding("'").trim()
        sharedPreferences.edit()
            .putString(KEY_GOOGLE_CLOUD_API_KEY, clean)
            .apply()
    }

    fun hasGoogleCloudApiKey(): Boolean {
        return getGoogleCloudApiKey().isNotBlank()
    }

    fun clear() {
        sharedPreferences.edit().clear().apply()
    }

    companion object {
        private const val PREFS_FILE_NAME = "sara_secure_vault"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key_secure"
        private const val KEY_LAST_SYNCED_GEMINI_KEY = "gemini_api_key_last_synced_build"
        private const val KEY_GOOGLE_CLOUD_API_KEY = "google_cloud_api_key_secure"

        // Prefijo de clave antigua revocada para purgarla de caché sin exponer el string completo en Git
        private const val BLOCKED_KEY_PREFIX = "AIzaSyCpcpFH"
    }
}
