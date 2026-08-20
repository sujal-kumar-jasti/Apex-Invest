package com.apexinvest.app.api

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface EmailVerificationApiService {
    @GET("gi")
    suspend fun verifyEmail(
        @Query("email") email: String
    ): Response<EmailVerificationResponse>
}

data class EmailVerificationResponse(
    val status: String,
    val data: EmailData?
)

data class EmailData(
    val email: String,
    val regex: Boolean,
    val deliverable: Boolean,
    val disposable: Boolean,
    val webmail: Boolean,
    val spam: Boolean,
    val dmarc: Boolean,
    val host_exists: Boolean
)
