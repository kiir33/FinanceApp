package com.example.financeapp.network

/**
 * API path constants for the Rails backend (issue #64).
 *
 * All paths are relative to the configured [BASE_URL] (default `http://localhost:3000`).
 * The full URL is built by Retrofit as `BASE_URL + path`.
 */
object Endpoints {
    const val API_BASE_PATH = "/api/v1"

    // Auth
    const val LOGIN = "$API_BASE_PATH/auth/login"
    const val LOGOUT = "$API_BASE_PATH/auth/logout"

    // Sync
    const val SYNC = "$API_BASE_PATH/sync"

    // Generic resource CRUD (web-first; mobile primarily uses /api/v1/sync)
    const val RESOURCE = "$API_BASE_PATH/{resource}"
    const val SYSTEM_CONFIGS = "$API_BASE_PATH/system_configs"
    const val SYSTEM_CONFIG_KEY = "$API_BASE_PATH/system_configs/{key}"
}
