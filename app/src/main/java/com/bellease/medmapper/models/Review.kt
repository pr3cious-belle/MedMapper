package com.bellease.medmapper.models

data class Review(
    val id: String,
    val healthFacilityId: String,
    val ownerId: String,
    var rating: Int,
    var comment: String? = null,
    var isSynchronized: Boolean = false,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "health_facility_id" to healthFacilityId,
        "owner_id" to ownerId,
        "rating" to rating,
        "comment" to comment,
        "is_synchronized" to isSynchronized,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = Review(
            id = map["id"]?.toString().orEmpty(),
            healthFacilityId = map["health_facility_id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            rating = map["rating"]?.toString()?.toIntOrNull() ?: 0,
            comment = map["comment"]?.toString(),
            isSynchronized = map["is_synchronized"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
