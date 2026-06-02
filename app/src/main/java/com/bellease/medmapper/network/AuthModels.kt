package com.bellease.medmapper.network

import com.google.gson.annotations.SerializedName

data class SignUpRequest(
    val fullName: String,
    val email: String,
    val password: String,
)

data class SignUpResponse(
    val success: Int,
    val message: String,
)

data class SignInRequest(
    val email: String,
    val password: String,
)

data class SignInResponse(
    val success: Int,
    val accessToken: String?,
    val userLevel: Int?,
    val fullName: String?,
    val message: String,
)
