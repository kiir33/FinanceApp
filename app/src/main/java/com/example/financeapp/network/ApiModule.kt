package com.example.financeapp.network

import android.content.Context
import com.example.financeapp.database.AppDatabase
import com.example.financeapp.database.dao.AppSettingsDao
import com.example.financeapp.database.entities.AppSettings
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Manual dependency-injection singleton for the Rails API client (issue #64).
 *
 * Responsibilities:
 * - Build and hold a singleton [Retrofit]/[ApiService] pointed at the configured [BASE_URL].
 * - [BASE_URL] is read from [AppSettings] (Room) via [AppSettingsDao], defaulting to the dev tunnel
 *   URL `http://localhost:3000`. It can be overridden (e.g. from the Settings screen) via
 *   [setBaseUrl], which persists the value and rebuilds the client immediately.
 * - Adds an `Authorization: Bearer <jwt_access_token>` header to every request through
 *   [AuthInterceptor]. The token is supplied by the auth layer via [setJwtAccessToken]
 *   (JWT persistent storage is issue #65; this layer only transports the header).
 *
 * Existing auth (PBKDF2, SessionManager) is not modified.
 */
object ApiModule {
    private const val DEFAULT_BASE_URL = "http://localhost:3000"
    private const val SETTING_KEY_BASE_URL = "base_url"
    private const val SETTING_KEY_AUTO_SYNC = "auto_sync"
    private const val DEFAULT_AUTO_SYNC = true

    @Volatile
    private var apiService: ApiService? = null

    /** JWT access token issued by Rails; null while unauthenticated. */
    @Volatile
    private var jwtAccessToken: String? = null

    fun setJwtAccessToken(token: String?) {
        jwtAccessToken = token
        apiService = null // force rebuild so the interceptor sends the new token
    }

    /**
     * Initialize the Retrofit client. [BASE_URL] is read from [AppSettings] (Room); falls back to
     * [DEFAULT_BASE_URL] when no setting is stored.
     *
     * The DB read runs on [Dispatchers.IO] so it is safe to call from the main thread (one-time
     * startup cost).
     */
    fun init(context: Context): ApiService = getOrCreate(context)

    /** The singleton [ApiService]. Throws if [init] has not been called yet. */
    val service: ApiService
        get() =
            apiService ?: error("ApiModule.init(context) must be called before accessing ApiModule.service")

    /**
     * Persist a new [BASE_URL] (e.g. from the Settings screen) and rebuild the client so it takes
     * effect immediately. Call from a coroutine.
     */
    suspend fun setBaseUrl(context: Context, baseUrl: String) {
        require(baseUrl.isNotBlank()) { "BASE_URL must not be blank" }
        AppDatabase.getDatabase(context).appSettingsDao().insertSetting(
            AppSettings(SETTING_KEY_BASE_URL, baseUrl)
        )
        apiService = null
    }

    /**
     * Read the configured [BASE_URL] from [AppSettings], defaulting to [DEFAULT_BASE_URL].
     * Safe to call from a coroutine.
     */
    suspend fun getBaseUrl(context: Context): String = withContext(Dispatchers.IO) {
        AppDatabase.getDatabase(context).appSettingsDao().getSettingValue(SETTING_KEY_BASE_URL)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL
    }

    /**
     * Read the auto-sync setting from [AppSettings], defaulting to [DEFAULT_AUTO_SYNC].
     * Safe to call from a coroutine.
     */
    suspend fun getAutoSync(context: Context): Boolean = withContext(Dispatchers.IO) {
        AppDatabase.getDatabase(context).appSettingsDao().getSettingValue(SETTING_KEY_AUTO_SYNC)
            ?.let { it == "true" } ?: DEFAULT_AUTO_SYNC
    }

    /**
     * Persist the auto-sync setting to [AppSettings] under key [SETTING_KEY_AUTO_SYNC].
     * Safe to call from a coroutine.
     */
    suspend fun setAutoSync(context: Context, enabled: Boolean) {
        AppDatabase.getDatabase(context).appSettingsDao().insertSetting(
            AppSettings(SETTING_KEY_AUTO_SYNC, enabled.toString())
        )
    }

    private fun getOrCreate(context: Context): ApiService {
        return apiService ?: synchronized(this) {
            apiService ?: buildService(context).also { apiService = it }
        }
    }

    private fun buildService(context: Context): ApiService {
        // One-time blocking read of BASE_URL from Room (dispatches DB work to IO).
        val storedUrl = runBlocking(Dispatchers.IO) {
            AppDatabase.getDatabase(context).appSettingsDao().getSettingValue(SETTING_KEY_BASE_URL)
        }
        val baseUrl = normalizeBaseUrl(storedUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_BASE_URL)

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor { jwtAccessToken })
            .build()

        val gson = GsonBuilder().setLenient().create()
        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

        return retrofit.create(ApiService::class.java)
    }

    private fun normalizeBaseUrl(url: String): String =
        if (url.endsWith("/")) url else "$url/"

    private class AuthInterceptor(private val tokenProvider: () -> String?) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val token = tokenProvider()
            val request = chain.request()
            val newRequest =
                if (token.isNullOrBlank()) request else request.newBuilder().header("Authorization", "Bearer $token").build()
            return chain.proceed(newRequest)
        }
    }
}
