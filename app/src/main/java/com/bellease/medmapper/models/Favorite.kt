package com.bellease.medmapper.models

data class Favorite(
    val id: String,
    val healthFacilityId: String,
    val ownerId: String,
    var isSynchronized: Boolean = false,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "health_facility_id" to healthFacilityId,
        "owner_id" to ownerId,
        "is_synchronized" to isSynchronized,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = Favorite(
            id = map["id"]?.toString().orEmpty(),
            healthFacilityId = map["health_facility_id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            isSynchronized = map["is_synchronized"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
