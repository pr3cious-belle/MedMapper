package com.bellease.medmapper.models

data class User(
    val id: String,
    var email: String,
    var fullName: String,
    var phoneNumber: String? = null,
    var role: String,
    var lastLoginAt: String? = null,
    var createdAt: String,
) {
    fun toMap() = mapOf(
        "id" to id,
        "email" to email,
        "full_name" to fullName,
        "phone_number" to phoneNumber,
        "role" to role,
        "last_login_at" to lastLoginAt,
        "created_at" to createdAt,
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = User(
            id = map["id"]?.toString().orEmpty(),
            email = map["email"]?.toString().orEmpty(),
            fullName = map["full_name"]?.toString().orEmpty(),
            phoneNumber = map["phone_number"]?.toString(),
            role = map["role"]?.toString().orEmpty(),
            lastLoginAt = map["last_login_at"]?.toString(),
            createdAt = map["created_at"]?.toString().orEmpty(),
        )
    }
}
