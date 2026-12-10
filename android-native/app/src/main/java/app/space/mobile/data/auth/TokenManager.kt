package app.space.mobile.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Strictly separates HTTP authentication tokens from E2EE cryptographic keys inside
 * Android Keystore-backed EncryptedSharedPreferences.
 */
class TokenManager(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val authPrefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "space_auth_tokens_v1",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val vaultPrefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "space_e2ee_vault_v1",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private val appPrefs: SharedPreferences =
        context.getSharedPreferences("space_app_prefs_v1", Context.MODE_PRIVATE)

    @Volatile
    private var cachedAccessToken: String? = authPrefs.getString(KEY_ACCESS_TOKEN, null)

    @Volatile
    private var cachedRefreshToken: String? = authPrefs.getString(KEY_REFRESH_TOKEN, null)

    fun getAccessToken(): String? = cachedAccessToken?.takeIf { it.isNotBlank() }

    fun getRefreshToken(): String? = cachedRefreshToken?.takeIf { it.isNotBlank() }

    fun saveTokens(accessToken: String, refreshToken: String?) {
        cachedAccessToken = accessToken
        if (!refreshToken.isNullOrBlank()) {
            cachedRefreshToken = refreshToken
        }
        authPrefs.edit().apply {
            putString(KEY_ACCESS_TOKEN, accessToken)
            if (!refreshToken.isNullOrBlank()) putString(KEY_REFRESH_TOKEN, refreshToken)
            apply()
        }
    }

    fun clearAuthTokens() {
        cachedAccessToken = null
        cachedRefreshToken = null
        authPrefs.edit().clear().apply()
    }

    fun saveE2eeKeyPair(userId: String, privateKeyB64: String, publicKeyB64: String) {
        vaultPrefs.edit()
            .putString("${KEY_E2EE_PRIV_PREFIX}$userId", privateKeyB64)
            .putString("${KEY_E2EE_PUB_PREFIX}$userId", publicKeyB64)
            .apply()
    }

    fun getPrivateKey(userId: String): String? =
        vaultPrefs.getString("${KEY_E2EE_PRIV_PREFIX}$userId", null)?.takeIf { it.isNotBlank() }

    fun getPublicKey(userId: String): String? =
        vaultPrefs.getString("${KEY_E2EE_PUB_PREFIX}$userId", null)?.takeIf { it.isNotBlank() }

    fun getServerUrl(): String =
        appPrefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL)?.trimEnd('/') ?: DEFAULT_SERVER_URL

    fun setServerUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isNotBlank()) {
            appPrefs.edit().putString(KEY_SERVER_URL, clean).apply()
        }
    }

    fun getThemeId(): String =
        appPrefs.getString(KEY_THEME_ID, "frutiger-metro") ?: "frutiger-metro"

    fun setThemeId(themeId: String) {
        appPrefs.edit().putString(KEY_THEME_ID, themeId).apply()
    }

    fun getFoldersJson(userId: String): String =
        appPrefs.getString("space_folders_$userId", "[]") ?: "[]"

    fun setFoldersJson(userId: String, json: String) {
        appPrefs.edit().putString("space_folders_$userId", json).apply()
    }

    companion object {
        const val DEFAULT_SERVER_URL = "http://192.168.1.8:3000"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_E2EE_PRIV_PREFIX = "priv_"
        private const val KEY_E2EE_PUB_PREFIX = "pub_"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_THEME_ID = "theme_id"
    }
}
