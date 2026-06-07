package com.bellease.medmapper.models

import java.util.Locale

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
        fun fromMap(map: Map<String, Any?>): HealthFacility {
            val geometry = map["geometry"] as? Map<*, *>
            val location = geometry?.get("location") as? Map<*, *>
            val latitude = firstDouble(
                map["latitude"],
                map["lat"],
                map["Latitude"],
                location?.get("lat"),
                location?.get("latitude")
            )
            val longitude = firstDouble(
                map["longitude"],
                map["lng"],
                map["lon"],
                map["Longitude"],
                location?.get("lng"),
                location?.get("lon"),
                location?.get("longitude")
            )

            val rawName = firstString(map["name"], map["facility_name"], map["display_name"], map["title"])
            val id = firstString(map["id"], map["_id"], map["facility_id"], map["place_id"])
                .ifBlank { generatedId(rawName, latitude, longitude) }
            val types = map["types"] as? List<*>
            val type = firstString(map["type"], map["facility_type"])
                .ifBlank { types?.firstOrNull()?.toString()?.replace('_', ' ') ?: "Health facility" }
            val isVerifiedStr = map["is_verified"]?.toString()?.lowercase()
            val isVerified = isVerifiedStr == "true" || isVerifiedStr == "1"

            return HealthFacility(
                id = id,
                ownerId = (map["owner_id"] ?: map["ownerId"])?.toString().orEmpty(),
                name = rawName.ifBlank { "Unnamed health facility" },
                type = type,
                address = firstString(map["address"], map["vicinity"], map["formatted_address"]),
                latitude = latitude,
                longitude = longitude,
                contactNumber = firstString(map["contact_number"], map["phone"], map["formatted_phone_number"]).ifBlank { null },
                email = map["email"]?.toString(),
                description = map["description"]?.toString(),
                operatingHours = (map["operating_hours"] ?: map["hours"])?.toString(),
                isVerified = isVerified,
                createdAt = map["created_at"]?.toString().orEmpty()
            )
        }

        private fun firstString(vararg values: Any?): String =
            values.firstNotNullOfOrNull { it?.toString()?.takeIf(String::isNotBlank) }.orEmpty()

        private fun firstDouble(vararg values: Any?): Double? =
            values.firstNotNullOfOrNull { value ->
                when (value) {
                    is Number -> value.toDouble()
                    else -> value?.toString()?.toDoubleOrNull()
                }
            }

        private fun generatedId(name: String, latitude: Double?, longitude: Double?): String {
            val key = listOf(name, latitude?.toString().orEmpty(), longitude?.toString().orEmpty())
                .joinToString("_")
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
            return "facility_${key.ifBlank { System.currentTimeMillis().toString() }}"
        }
    }
}
