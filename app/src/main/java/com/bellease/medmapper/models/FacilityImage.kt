package com.bellease.medmapper.models

data class FacilityImage(
    val id: String,
    val healthFacilityId: String,
    val ownerId: String,
    var imageUrl: String,
    var caption: String? = null,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "health_facility_id" to healthFacilityId,
        "owner_id" to ownerId,
        "image_url" to imageUrl,
        "caption" to caption,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = FacilityImage(
            id = map["id"]?.toString().orEmpty(),
            healthFacilityId = map["health_facility_id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            imageUrl = map["image_url"]?.toString().orEmpty(),
            caption = map["caption"]?.toString(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
