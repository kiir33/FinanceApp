package com.example.financeapp.auth

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UserSession(
    val userId: Long,
    val username: String,
    val role: String,
    val clientId: Long?,
    val tokenIssuedAt: Long = System.currentTimeMillis(),
    val token: String? = null
)

object SessionManager {
    const val ROLE_ADMIN = "ADMIN"
    const val ROLE_MEMBER = "MEMBER"

    private const val IDLE_TIMEOUT_MS = 5 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _currentSession = MutableStateFlow<UserSession?>(null)
    val currentSession: StateFlow<UserSession?> = _currentSession.asStateFlow()

    private var autoLogoutJob: Job? = null

    @Synchronized
    fun startSession(session: UserSession) {
        cancelAutoLogout()
        _currentSession.value = session
    }

    @Synchronized
    fun clearSession() {
        cancelAutoLogout()
        _currentSession.value = null
    }

    fun isLoggedIn(): Boolean = _currentSession.value != null

    fun isAdmin(): Boolean = _currentSession.value?.role == ROLE_ADMIN

    fun isMember(): Boolean = _currentSession.value?.role == ROLE_MEMBER

    fun getCurrentClientId(): Long? = _currentSession.value?.clientId

    /**
     * Restore a previously persisted Rails-backed session from secure storage.
     * Returns the restored [UserSession] (including its JWT token), or null if none stored.
     */
    suspend fun restoreSession(context: Context): UserSession? = withContext(Dispatchers.IO) {
        val token = JwtTokenStore.getAccessToken(context) ?: return@withContext null
        val userId = JwtTokenStore.getStoredUserId(context) ?: return@withContext null
        val email = JwtTokenStore.getStoredUserEmail(context) ?: return@withContext null
        val role = JwtTokenStore.getStoredUserRole(context) ?: return@withContext null

        val session = UserSession(
            userId = userId,
            username = email,
            role = role,
            clientId = null,
            token = token
        )
        startSession(session)
        session
    }

    /**
     * Persist the current session's JWT token and user profile to secure storage.
     * Call after a successful Rails login.
     */
    suspend fun persistSession(context: Context, session: UserSession) {
        withContext(Dispatchers.IO) {
            JwtTokenStore.storeTokens(
                context = context,
                accessToken = session.token ?: "",
                userId = session.userId,
                userEmail = session.username,
                userRole = session.role,
            )
            Unit
        }
    }

    /**
     * Clear the in-memory session and all persisted Rails JWT tokens.
     * Call on logout.
     */
    suspend fun clearAll(context: Context) {
        withContext(Dispatchers.IO) {
            clearSession()
            JwtTokenStore.clearTokens(context)
            Unit
        }
    }

    @Synchronized
    fun onActivityPaused() {
        val session = _currentSession.value ?: return
        cancelAutoLogout()
        autoLogoutJob = scope.launch {
            delay(IDLE_TIMEOUT_MS)
            if (_currentSession.value == session) {
                clearSession()
            }
        }
    }

    @Synchronized
    fun onActivityResumed() {
        cancelAutoLogout()
    }

    private fun cancelAutoLogout() {
        autoLogoutJob?.cancel()
        autoLogoutJob = null
    }
}
