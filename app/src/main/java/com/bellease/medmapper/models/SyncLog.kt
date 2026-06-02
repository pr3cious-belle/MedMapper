package com.bellease.medmapper.models

data class SyncLog(
    val id: String,
    val ownerId: String,
    var deviceId: String,
    var lastSyncedAt: String? = null,
    var syncStatus: String,
    var createdAt: String
) {
    fun toMap() = mapOf(
        "id" to id,
        "owner_id" to ownerId,
        "device_id" to deviceId,
        "last_synced_at" to lastSyncedAt,
        "sync_status" to syncStatus,
        "created_at" to createdAt
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = SyncLog(
            id = map["id"]?.toString().orEmpty(),
            ownerId = map["owner_id"]?.toString().orEmpty(),
            deviceId = map["device_id"]?.toString().orEmpty(),
            lastSyncedAt = map["last_synced_at"]?.toString(),
            syncStatus = map["sync_status"]?.toString().orEmpty(),
            createdAt = map["created_at"]?.toString().orEmpty()
        )
    }
}
