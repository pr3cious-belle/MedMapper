package com.bellease.medmapper.models

data class HealthFacility(
    val id: String,
    val ownerId: String,
    var name: String,
    var type: String,
    var address: String,
    var latitude: Double? = null,
    var longitude: Double? = null,
    var contactNumber: String? = null,
    var email: String? = null,
    var description: String? = null,
    var operatingHours: String? = null,
    var isVerified: Boolean = false,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "owner_id" to ownerId,
        "name" to name,
        "type" to type,
        "address" to address,
        "latitude" to latitude,
        "longitude" to longitude,
        "contact_number" to contactNumber,
        "email" to email,
        "description" to description,
        "operating_hours" to operatingHours,
        "is_verified" to isVerified,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = HealthFacility(
            id = map["id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            name = map["name"]?.toString().orEmpty(),
            type = map["type"]?.toString().orEmpty(),
            address = map["address"]?.toString().orEmpty(),
            latitude = map["latitude"]?.toString()?.toDoubleOrNull(),
            longitude = map["longitude"]?.toString()?.toDoubleOrNull(),
            contactNumber = map["contact_number"]?.toString(),
            email = map["email"]?.toString(),
            description = map["description"]?.toString(),
            operatingHours = map["operating_hours"]?.toString(),
            isVerified = map["is_verified"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
