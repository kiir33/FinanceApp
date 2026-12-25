package com.example.financeapp.auth

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Builds and holds the Retrofit client for the Rails API.
 *
 * BASE_URL is stored in DataStore and overridable via the Settings screen (issue #65 / plan §10).
 * Until that wiring lands, a placeholder default is used so this module compiles standalone.
 * The actual base URL is injected here when issue #64/#65 is completed.
 */
object RailsApiClient {
    /// Placeholder default — replaced by the DataStore-stored BASE_URL in issue #64/#65.
    private const val BASE_URL = "https://financeapp.example.com/"

    private val retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .client(
            OkHttpClient.Builder()
                // Reasonable timeouts for the tunnel/dev server.
                .connectTimeout(java.time.Duration.ofSeconds(10))
                .readTimeout(java.time.Duration.ofSeconds(30))
                .writeTimeout(java.time.Duration.ofSeconds(30))
                .build()
        )
        .build()

    val apiService: RailsApiService by lazy { retrofit.create(RailsApiService::class.java) }
}
