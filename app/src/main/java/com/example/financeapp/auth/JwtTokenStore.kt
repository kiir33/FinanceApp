package com.example.financeapp.auth

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Securely persists the Rails JWT access token (and optional refresh token) in
 * [EncryptedSharedPreferences] backed by a [MasterKeys] AES-GCM key.
 *
 * Used by issue #65 to layer Rails API auth on top of the existing local PBKDF2 auth.
 * The token survives app restarts so the mobile client can resume an authenticated
 * Rails session without re-entering credentials, until the token expires or the user
 * logs out.
 *
 * Keys are namespaced so they never collide with any other SharedPreferences usage
 * in the app.
 */
object JwtTokenStore {
    private const val PREFS_NAME = "financeapp_rails_jwt"
    private const val KEY_ACCESS_TOKEN = "rails_access_token"
    private const val KEY_REFRESH_TOKEN = "rails_refresh_token"
    private const val KEY_USER_ID = "rails_user_id"
    private const val KEY_USER_EMAIL = "rails_user_email"
    private const val KEY_USER_ROLE = "rails_user_role"

    private val masterKeyAlias: String by lazy {
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
    }

    private fun prefs(context: Context) =
        EncryptedSharedPreferences.create(
            PREFS_NAME,
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

    /** Store the access token (+ optional refresh token) and user profile. */
    suspend fun storeTokens(
        context: Context,
        accessToken: String,
        refreshToken: String? = null,
        userId: Long,
        userEmail: String,
        userRole: String,
    ) = withContext(Dispatchers.IO) {
        val editor = prefs(context).edit()
        editor.putString(KEY_ACCESS_TOKEN, accessToken)
        editor.putString(KEY_REFRESH_TOKEN, refreshToken ?: "")
        editor.putLong(KEY_USER_ID, userId)
        editor.putString(KEY_USER_EMAIL, userEmail)
        editor.putString(KEY_USER_ROLE, userRole)
        editor.apply()
    }

    /** Returns the stored access token, or null if none. */
    fun getAccessToken(context: Context): String? =
        prefs(context).getString(KEY_ACCESS_TOKEN, null)

    /** Returns the stored refresh token, or null if none. */
    fun getRefreshToken(context: Context): String? {
        val v = prefs(context).getString(KEY_REFRESH_TOKEN, null)
        return v.takeIf { it?.isNotBlank() == true }
    }

    /** Returns the stored user id, or null if none. */
    fun getStoredUserId(context: Context): Long? =
        prefs(context).getLong(KEY_USER_ID, -1L).takeIf { it > 0 }

    /** Returns the stored user email, or null if none. */
    fun getStoredUserEmail(context: Context): String? =
        prefs(context).getString(KEY_USER_EMAIL, null)

    /** Returns the stored user role, or null if none. */
    fun getStoredUserRole(context: Context): String? =
        prefs(context).getString(KEY_USER_ROLE, null)

    /** Clear all stored Rails JWT tokens and user profile. */
    suspend fun clearTokens(context: Context) = withContext(Dispatchers.IO) {
        val editor = prefs(context).edit()
        editor.remove(KEY_ACCESS_TOKEN)
        editor.remove(KEY_REFRESH_TOKEN)
        editor.remove(KEY_USER_ID)
        editor.remove(KEY_USER_EMAIL)
        editor.remove(KEY_USER_ROLE)
        editor.apply()
    }

    /** True if an access token is currently stored. */
    fun hasToken(context: Context): Boolean = getAccessToken(context) != null
}
