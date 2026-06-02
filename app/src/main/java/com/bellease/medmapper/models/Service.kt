package com.bellease.medmapper.models

data class Service(
    val id: String,
    val healthFacilityId: String,
    val ownerId: String,
    var name: String,
    var description: String? = null,
    var priceMin: Double? = null,
    var priceMax: Double? = null,
    var isAvailable: Boolean = true,
    var isSynchronized: Boolean = false,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "health_facility_id" to healthFacilityId,
        "owner_id" to ownerId,
        "name" to name,
        "description" to description,
        "price_min" to priceMin,
        "price_max" to priceMax,
        "is_available" to isAvailable,
        "is_synchronized" to isSynchronized,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = Service(
            id = map["id"]?.toString().orEmpty(),
            healthFacilityId = map["health_facility_id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            name = map["name"]?.toString().orEmpty(),
            description = map["description"]?.toString(),
            priceMin = map["price_min"]?.toString()?.toDoubleOrNull(),
            priceMax = map["price_max"]?.toString()?.toDoubleOrNull(),
            isAvailable = map["is_available"].toString().toBoolean(),
            isSynchronized = map["is_synchronized"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
