package com.example.financeapp.auth

import com.google.gson.annotations.SerializedName

/**
 * Request body for Rails `POST /api/v1/auth/login`.
 *
 * Matches the agreed auth contract:
 *   { "login_id": "string", "password": "string" }
 *
 * login_id is whatever identifier the user entered (email, username, or phone number).
 * The Rails backend looks up by email/username/phone_number and verifies with bcrypt.
 */
data class RailLoginRequest(
    @SerializedName("login_id") val loginId: String,
    @SerializedName("password") val password: String
)
