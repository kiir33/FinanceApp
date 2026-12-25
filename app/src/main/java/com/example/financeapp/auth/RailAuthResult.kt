package com.example.financeapp.auth

/**
 * Result of calling the Rails `POST /api/v1/auth/login` API.
 *
 * Reuses the existing [UserSession] (layered on top of local PBKDF2 auth — the local login flow
 * is left intact for offline use). The JWT returned by Rails is carried on [UserSession.token];
 * persistent storage of the JWT (EncryptedSharedPreferences) is handled in issue #65.
 *
 * Backend role ("admin"/"member") is mapped to Android role strings ("ADMIN"/"MEMBER") via
 * [mapRailsRoleToAndroid].
 */
sealed interface RailAuthResult {
    data class Success(val session: UserSession) : RailAuthResult

    sealed interface Failure : RailAuthResult {
        data object InvalidCredentials : Failure
        data object UserNotFound : Failure
        data object AccountInactive : Failure
        data object AccountLocked : Failure
        data class UnknownError(val message: String) : Failure
        data object NetworkError : Failure
    }
}

/**
 * Maps the Rails backend role (lowercase "admin"/"member") to the Android role strings used by
 * [SessionManager] (uppercase "ADMIN"/"MEMBER"). Unknown roles default to MEMBER.
 */
fun mapRailsRoleToAndroid(railsRole: String): String = when (railsRole.lowercase()) {
    "admin" -> SessionManager.ROLE_ADMIN
    "member" -> SessionManager.ROLE_MEMBER
    else -> SessionManager.ROLE_MEMBER
}
