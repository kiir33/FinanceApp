package com.example.financeapp.auth

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Retrofit service for the Rails JSON API.
 *
 * Defines the `POST /api/v1/auth/login` endpoint per the agreed auth contract. The Retrofit/Ktor
 * client itself (issue #64) is referenced here but not required to be complete — this interface is
 * the contract the client implements against.
 */
interface RailsApiService {
    @POST("/api/v1/auth/login")
    suspend fun login(@Body request: RailLoginRequest): Response<RailLoginResponse>
}
