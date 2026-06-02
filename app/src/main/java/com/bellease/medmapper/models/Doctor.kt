package com.bellease.medmapper.models

data class Doctor(
    val id: String,
    val healthFacilityId: String,
    val ownerId: String,
    var fullName: String,
    var specialization: String? = null,
    var licenseNumber: String? = null,
    var scheduleInfo: String? = null,
    var isActive: Boolean = true,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "health_facility_id" to healthFacilityId,
        "owner_id" to ownerId,
        "full_name" to fullName,
        "specialization" to specialization,
        "license_number" to licenseNumber,
        "schedule_info" to scheduleInfo,
        "is_active" to isActive,
        "created_at" to createdAt
    )

    companion object {
        /* Utility methods for mapping Doctor objects to/from Map/JSON */
        fun fromMap(map: Map<String, Any?>) = Doctor(
            id = map["id"]?.toString().orEmpty(),
            healthFacilityId = map["health_facility_id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            fullName = map["full_name"]?.toString().orEmpty(),
            specialization = map["specialization"]?.toString(),
            licenseNumber = map["license_number"]?.toString(),
            scheduleInfo = map["schedule_info"]?.toString(),
            isActive = map["is_active"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
