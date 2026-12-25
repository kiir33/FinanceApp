package com.example.financeapp.network

import com.google.gson.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for the Rails API (issue #64).
 *
 * All calls are suspending (Coroutines) and return [retrofit2.Response] so callers can inspect
 * status codes (401/409/422/5xx) explicitly rather than throwing on non-2xx responses.
 *
 * Every request carries `Authorization: Bearer <jwt_access_token>` via an OkHttp interceptor in
 * [ApiModule]. Existing auth (PBKDF2, SessionManager) is not modified.
 *
 * Request/response envelope (from Rails):
 *   { "data": <payload>, "meta": { "server_time": "<ISO-8601>" } }
 */
interface ApiService {

    /// POST /api/v1/auth/login — credentials → JWT access token (+ user profile + role)
    @POST(Endpoints.LOGIN)
    suspend fun login(@Body request: LoginRequest): Response<ApiEnvelope<LoginResponse>>

    /// POST /api/v1/auth/logout — invalidate token (client discard + server blocklist)
    @POST(Endpoints.LOGOUT)
    suspend fun logout(): Response<ApiEnvelope<JsonElement>>

    /// POST /api/v1/sync — batch upload of local changes
    @POST(Endpoints.SYNC)
    suspend fun uploadSync(@Body changes: List<JsonElement>): Response<ApiEnvelope<SyncUploadResponse>>

    /// GET /api/v1/sync?since= — delta download
    @GET(Endpoints.SYNC)
    suspend fun downloadSync(@Query("since") since: String?): Response<ApiEnvelope<SyncDownloadResponse>>

    /// GET /api/v1/{resource}
    @GET(Endpoints.RESOURCE)
    suspend fun getResource(@Path("resource") resource: String): Response<ApiEnvelope<List<JsonElement>>>

    /// POST /api/v1/{resource}
    @POST(Endpoints.RESOURCE)
    suspend fun createResource(@Path("resource") resource: String, @Body body: JsonElement): Response<ApiEnvelope<JsonElement>>

    /// PATCH /api/v1/{resource}
    @PATCH(Endpoints.RESOURCE)
    suspend fun patchResource(@Path("resource") resource: String, @Body body: JsonElement): Response<ApiEnvelope<JsonElement>>

    /// DELETE /api/v1/{resource}
    @DELETE(Endpoints.RESOURCE)
    suspend fun deleteResource(@Path("resource") resource: String): Response<ApiEnvelope<JsonElement>>
}

// ---------------------------------------------------------------------------
// Request / response DTOs
// ---------------------------------------------------------------------------

/**
 * Rails response envelope used by every endpoint:
 * { "data": <payload or null>, "meta": { "server_time": "<ISO-8601>" } }
 */
data class ApiEnvelope<T>(
    val data: T?,
    val meta: ApiMeta?
)

data class ApiMeta(
    val server_time: String?
)

/// POST /api/v1/auth/login request body: { "login_id": "...", "password": "..." }
data class LoginRequest(
    val login_id: String,
    val password: String
)

/// POST /api/v1/auth/login response payload (the `data` portion of the envelope).
data class LoginResponse(
    val token: String,
    val user: LoginResponse.UserProfile
) {
    data class UserProfile(
        val id: Long,
        val email: String,
        val role: String
    )
}

/// POST /api/v1/sync upload response payload: { "mappings": { localTempId: publicId, ... } }
data class SyncUploadResponse(
    val mappings: Map<String, String>? = null
)

/// GET /api/v1/sync?since= download response payload.
data class SyncDownloadResponse(
    val changes: List<JsonElement>? = null,
    val last_synced_at: String? = null
)
