package com.bellease.medmapper.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface ApiService {
    @POST("signup")
    suspend fun signUp(@Body request: SignUpRequest): Response<SignUpResponse>

    @POST("signin")
    suspend fun signIn(@Body request: SignInRequest): Response<SignInResponse>
}
