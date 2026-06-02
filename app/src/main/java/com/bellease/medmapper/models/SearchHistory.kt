package com.bellease.medmapper.models

data class SearchHistory(
    val id: String,
    val ownerId: String,
    var query: String? = null,
    var serviceKeyword: String? = null,
    var latitude: Double? = null,
    var longitude: Double? = null,
    var isSynchronized: Boolean = false,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "owner_id" to ownerId,
        "query" to query,
        "service_keyword" to serviceKeyword,
        "latitude" to latitude,
        "longitude" to longitude,
        "is_synchronized" to isSynchronized,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = SearchHistory(
            id = map["id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            query = map["query"]?.toString(),
            serviceKeyword = map["service_keyword"]?.toString(),
            latitude = map["latitude"]?.toString()?.toDoubleOrNull(),
            longitude = map["longitude"]?.toString()?.toDoubleOrNull(),
            isSynchronized = map["is_synchronized"].toString().toBoolean(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
