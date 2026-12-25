package com.example.financeapp.auth

import com.google.gson.annotations.SerializedName

/**
 * Response body for Rails `POST /api/v1/auth/login`.
 *
 * Matches the agreed auth contract:
 *   { "data": { "token": "...", "user": { "id": 1, "email": "...", "role": "admin"|"member" } } }
 *
 * The Rails backend role is lowercase ("admin"/"member"); Android role strings are uppercase
 * ("ADMIN"/"MEMBER", see [SessionManager.ROLE_ADMIN] / [SessionManager.ROLE_MEMBER]). Map with
 * [mapRailsRoleToAndroid] when building the [UserSession].
 */
data class RailLoginResponse(
    @SerializedName("data") val data: RailLoginResponse.LoginData
) {
    data class LoginData(
        @SerializedName("token") val token: String,
        @SerializedName("user") val user: UserProfile
    ) {
        data class UserProfile(
            @SerializedName("id") val id: Long,
            @SerializedName("email") val email: String,
            @SerializedName("role") val role: String
        )
    }
}
