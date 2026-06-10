package com.bellease.medmapper.services

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.bellease.medmapper.models.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Data structure representing the result of a synchronization operation.
 */
data class SyncResult(
    val tableName: String,
    val inserted: Int,
    val updated: Int,
    val conflicts: Int,
    val errors: Int,
)

/**
 * Local-first, offline-capable database service with ACID transactions, soft delete,
 * and robust synchronization capabilities.
 */
class DatabaseService(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "MidnightAtlasDB.db"
        const val DATABASE_VERSION = 2 // Incremented for schema changes

        const val SYNC_STATE_PENDING = 0
        const val SYNC_STATE_SYNCED = 1
        const val SYNC_STATE_CONFLICT = 2
        
        const val COL_SYNC_STATE = "_sync_state"
        const val COL_IS_DELETED = "_is_deleted"

        // Schema mappings: Additive evolution friendly
        // Harmonized with Supabase/Backend structures
        val SCHEMA = mapOf(
            "Doctor" to mapOf(
                "id" to "TEXT PRIMARY KEY", "health_facility_id" to "TEXT", "owner_id" to "TEXT",
                "full_name" to "TEXT", "specialization" to "TEXT", "license_number" to "TEXT",
                "schedule_info" to "TEXT", "is_active" to "TEXT", "created_at" to "TEXT",
            ),
            "FacilityImage" to mapOf(
                "id" to "TEXT PRIMARY KEY", "health_facility_id" to "TEXT", "owner_id" to "TEXT",
                "image_url" to "TEXT", "caption" to "TEXT", "created_at" to "TEXT",
            ),
            "Favorite" to mapOf(
                "id" to "TEXT PRIMARY KEY", "health_facility_id" to "TEXT", "owner_id" to "TEXT",
                "created_at" to "TEXT",
            ),
            "HealthFacility" to mapOf(
                "id" to "TEXT PRIMARY KEY", "owner_id" to "TEXT", "name" to "TEXT", "type" to "TEXT",
                "address" to "TEXT", "latitude" to "REAL", "longitude" to "REAL", 
                "contact_number" to "TEXT", "email" to "TEXT", "description" to "TEXT",
                "operating_hours" to "TEXT", "is_verified" to "TEXT", "created_at" to "TEXT",
            ),
            "Review" to mapOf(
                "id" to "TEXT PRIMARY KEY", "health_facility_id" to "TEXT", "owner_id" to "TEXT",
                "rating" to "INTEGER", "comment" to "TEXT", "created_at" to "TEXT",
            ),
            "SearchHistory" to mapOf(
                "id" to "TEXT PRIMARY KEY", "owner_id" to "TEXT", "query" to "TEXT",
                "service_keyword" to "TEXT", "latitude" to "REAL", "longitude" to "REAL",
                "created_at" to "TEXT",
            ),
            "Service" to mapOf(
                "id" to "TEXT PRIMARY KEY", "health_facility_id" to "TEXT", "owner_id" to "TEXT",
                "name" to "TEXT", "description" to "TEXT", "price_min" to "REAL", 
                "price_max" to "REAL", "is_available" to "TEXT", "created_at" to "TEXT",
            ),
            "SyncLog" to mapOf(
                "id" to "TEXT PRIMARY KEY", "owner_id" to "TEXT", "device_id" to "TEXT",
                "last_synced_at" to "TEXT", "sync_status" to "TEXT", "created_at" to "TEXT",
            ),
            "User" to mapOf(
                "id" to "TEXT PRIMARY KEY", "email" to "TEXT", "full_name" to "TEXT",
                "phone_number" to "TEXT", "role" to "TEXT", "user_level" to "INTEGER",
                "last_login_at" to "TEXT", "created_at" to "TEXT",
            ),
            "AppSettings" to mapOf(
                "id" to "INTEGER PRIMARY KEY", "use_large_text" to "INTEGER DEFAULT 0",
                "keep_screen_on" to "INTEGER DEFAULT 0",
            ),
            "Session" to mapOf(
                "id" to "INTEGER PRIMARY KEY", "user_email" to "TEXT", "access_token" to "TEXT",
                "is_active" to "INTEGER DEFAULT 1",
            ),
        )
    }

    init {
        // Write-Ahead Logging: faster concurrent reads/writes for the local-first store.
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.transaction {
            SCHEMA.forEach { (tableName, columns) ->
                val colsDef = columns.entries.joinToString(", ") { "${it.key} ${it.value}" }
                // Include implicit local fields for offline-first state tracking
                db.execSQL("CREATE TABLE IF NOT EXISTS $tableName ($colsDef, $COL_SYNC_STATE INTEGER DEFAULT 0, $COL_IS_DELETED INTEGER DEFAULT 0)")
            }
            createRelationshipIndices(db)
        }
    }

    /**
     * Index the columns that express data-model relationships (foreign keys) so that
     * lookups like "all services for a facility" stay efficient as the cache grows.
     */
    private fun createRelationshipIndices(db: SQLiteDatabase) {
        val relationColumns = listOf("health_facility_id", "owner_id")
        SCHEMA.forEach { (tableName, columns) ->
            relationColumns.forEach { col ->
                if (columns.containsKey(col)) {
                    db.execSQL("CREATE INDEX IF NOT EXISTS idx_${tableName}_$col ON $tableName($col)")
                }
            }
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Idempotent and additive evolution ensuring no data destruction
        db.transaction {
            SCHEMA.forEach { (tableName, columns) ->
                val cursor = db.rawQuery("PRAGMA table_info($tableName)", null)
                val existingCols = mutableSetOf<String>()
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx != -1) existingCols.add(cursor.getString(nameIdx))
                }
                cursor.close()

                val targetCols = columns.map { it.key to it.value } + 
                    listOf(COL_SYNC_STATE to "INTEGER DEFAULT 0", COL_IS_DELETED to "INTEGER DEFAULT 0")
                
                for ((colName, colType) in targetCols) {
                    if (!existingCols.contains(colName)) {
                        db.execSQL("ALTER TABLE $tableName ADD COLUMN $colName $colType")
                    }
                }
            }
            createRelationshipIndices(db)
        }
    }

    // =========================================================================
    // STORAGE HELPER LAYER & CORE CRUD
    // =========================================================================

    private fun mapToContentValues(tableName: String, map: Map<String, Any?>): ContentValues {
        val cv = ContentValues()
        val schemaCols = SCHEMA[tableName] ?: emptyMap()
        val allowedCols = schemaCols.keys + setOf(COL_SYNC_STATE, COL_IS_DELETED)
        
        map.forEach { (key, value) ->
            if (allowedCols.contains(key)) {
                val colType = schemaCols[key] ?: "TEXT"
                when {
                    value == null -> cv.putNull(key)
                    colType.contains("INTEGER") -> cv.put(key, value.toString().toDoubleOrNull()?.toInt() ?: 0)
                    colType.contains("REAL") -> cv.put(key, value.toString().toDoubleOrNull() ?: 0.0)
                    else -> cv.put(key, value.toString())
                }
            }
        }
        return cv
    }

    private fun cursorToMap(cursor: Cursor): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        for (i in 0 until cursor.columnCount) {
            val colName = cursor.getColumnName(i)
            // Exclude local-only fields from the model
            if ((colName == COL_SYNC_STATE) || (colName == COL_IS_DELETED)) continue
            
            if (cursor.isNull(i)) {
                map[colName] = null
            } else {
                map[colName] = cursor.getString(i)
            }
        }
        return map
    }

    fun insertLocal(tableName: String, map: Map<String, Any?>) {
        val cv = mapToContentValues(tableName, map)
        cv.put(COL_SYNC_STATE, SYNC_STATE_PENDING)
        cv.put(COL_IS_DELETED, 0)
        
        val db = writableDatabase
        val id = map["id"]?.toString() ?: return
        
        db.transaction(exclusive = false) {
            val cursor = db.rawQuery("SELECT 1 FROM $tableName WHERE id = ?", arrayOf(id))
            val exists = cursor.moveToFirst()
            cursor.close()
            
            if (exists) {
                db.update(tableName, cv, "id = ?", arrayOf(id))
            } else {
                db.insert(tableName, null, cv)
            }
        }
    }

    fun softDelete(tableName: String, id: String) {
        val cv = ContentValues()
        cv.put(COL_IS_DELETED, 1)
        cv.put(COL_SYNC_STATE, SYNC_STATE_PENDING)
        
        val db = writableDatabase
        db.transaction(exclusive = false) {
            db.update(tableName, cv, "id = ?", arrayOf(id))
        }
    }

    fun getActiveRecords(tableName: String): List<Map<String, Any?>> {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $tableName WHERE $COL_IS_DELETED = 0", null)
        val list = mutableListOf<Map<String, Any?>>()
        while (cursor.moveToNext()) {
            list.add(cursorToMap(cursor))
        }
        cursor.close()
        return list
    }

    fun getPendingRecords(tableName: String): List<Map<String, Any?>> {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM $tableName WHERE $COL_SYNC_STATE = $SYNC_STATE_PENDING", null)
        val list = mutableListOf<Map<String, Any?>>()
        while (cursor.moveToNext()) {
            list.add(cursorToMap(cursor))
        }
        cursor.close()
        return list
    }

    fun markAsSynced(tableName: String, ids: List<String>) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.transaction(exclusive = false) {
            val cv = ContentValues()
            cv.put(COL_SYNC_STATE, SYNC_STATE_SYNCED)
            val placeholders = ids.joinToString(",") { "?" }
            db.update(tableName, cv, "id IN ($placeholders)", ids.toTypedArray())
        }
    }

    fun clearSoftDeleted(tableName: String, confirmedIds: List<String>) {
        if (confirmedIds.isEmpty()) return
        val db = writableDatabase
        db.transaction(exclusive = false) {
            val placeholders = confirmedIds.joinToString(",") { "?" }
            // Physically delete only if synced & previously soft-deleted
            db.delete(tableName, "id IN ($placeholders) AND $COL_IS_DELETED = 1", confirmedIds.toTypedArray())
        }
    }

    /**
     * Clears all medical-related data from the local database.
     * Used to refresh the cache or remove mock data.
     */
    fun clearMedicalData() {
        val db = writableDatabase
        db.transaction {
            delete("HealthFacility", null, null)
            delete("Doctor", null, null)
            delete("Service", null, null)
            delete("Review", null, null)
            delete("FacilityImage", null, null)
        }
    }

    // =========================================================================
    // EXTERNAL DATA SYNCHRONIZATION
    // =========================================================================

    /**
     * Helper to extract a list of objects regardless of variable root structure.
     */
    private fun parseVariableRootArray(rawData: String): JSONArray {
        try {
            val root = JSONObject(rawData)
            // TODO_MAPPING_REQUIRED: add or modify array roots based on specific external structures
            listOf("data", "items", "results", "payload", "records").forEach { key ->
                root.optJSONArray(key)?.let { return it }
            }
            // Fallback: If single object, wrap in array
            return JSONArray().put(root)
        } catch (_: Exception) {
            // Fallback: Try parsing as raw array
            return try {
                JSONArray(rawData)
            } catch (_: Exception) {
                JSONArray() // empty
            }
        }
    }

    /**
     * Extracts fields handling partial valid data without failing.
     */
    private fun extractFlexibleMap(json: JSONObject): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            // TODO_MAPPING_REQUIRED: Map raw external key to exact local column name if external structure differs completely
            val mappedKey = key.replace(Regex("([a-z])([A-Z]+)"), "$1_$2").lowercase()
            
            if ((value != null) && (value != JSONObject.NULL)) {
                map[mappedKey] = value
            } else {
                map[mappedKey] = null
            }
        }
        return map
    }

    fun syncTableData(tableName: String, rawExternalData: String): SyncResult {
        var inserted = 0
        var updated = 0
        var conflicts = 0
        var errors = 0
        
        val db = writableDatabase
        db.transaction(exclusive = false) {
            val dataArray = parseVariableRootArray(rawExternalData)
            for (i in 0 until dataArray.length()) {
                try {
                    val obj = dataArray.optJSONObject(i) ?: continue
                    
                    val externalMap = extractFlexibleMap(obj)
                    
                    // TODO_MAPPING_REQUIRED: Verify primary identifier field mapping from external data
                    val id = externalMap["id"]?.toString() 
                        ?: externalMap["_id"]?.toString() 
                        ?: externalMap["uuid"]?.toString()
                        ?: externalMap["email"]?.toString() // Fallback for User
                        
                    if (id.isNullOrEmpty()) {
                        errors++
                        continue
                    }
                    
                    val finalMap = externalMap.toMutableMap()
                    finalMap["id"] = id
                    
                    val cursor = db.rawQuery("SELECT $COL_SYNC_STATE FROM $tableName WHERE id = ?", arrayOf(id))
                    var exists = false
                    var localSyncState = SYNC_STATE_SYNCED
                    if (cursor.moveToFirst()) {
                        exists = true
                        localSyncState = cursor.getInt(0)
                    }
                    cursor.close()
                    
                    if (exists) {
                        if (localSyncState == SYNC_STATE_PENDING) {
                            // Preserve unsynced local changes; explicitly mark state as conflict
                            val conflictCv = ContentValues()
                            conflictCv.put(COL_SYNC_STATE, SYNC_STATE_CONFLICT)
                            db.update(tableName, conflictCv, "id = ?", arrayOf(id))
                            conflicts++
                        } else {
                            val cv = mapToContentValues(tableName, finalMap)
                            cv.put(COL_SYNC_STATE, SYNC_STATE_SYNCED)
                            
                            // TODO_MAPPING_REQUIRED: Map external deletion state explicitly if applicable
                            val externalIsDeleted = externalMap["is_deleted"]?.toString()?.toBoolean() ?: false
                            cv.put(COL_IS_DELETED, if (externalIsDeleted) 1 else 0)
                            
                            db.update(tableName, cv, "id = ?", arrayOf(id))
                            updated++
                        }
                    } else {
                        val cv = mapToContentValues(tableName, finalMap)
                        cv.put(COL_SYNC_STATE, SYNC_STATE_SYNCED)
                        
                        val externalIsDeleted = externalMap["is_deleted"]?.toString()?.toBoolean() ?: false
                        cv.put(COL_IS_DELETED, if (externalIsDeleted) 1 else 0)
                        
                        db.insert(tableName, null, cv)
                        inserted++
                    }
                } catch (_: Exception) {
                    errors++ // Skip malformed entry without failing the whole operation
                }
            }
        }
        
        return SyncResult(tableName, inserted, updated, conflicts, errors)
    }

    // =========================================================================
    // MODEL-SPECIFIC CRUD & MAPPING
    // =========================================================================

    // --- Doctor ---
    fun saveDoctor(model: Doctor) = insertLocal("Doctor", model.toMap())
    fun getDoctors(): List<Doctor> = getActiveRecords("Doctor").map { Doctor.fromMap(it) }
    fun deleteDoctor(id: String) = softDelete("Doctor", id)
    fun syncDoctors(rawData: String) = syncTableData("Doctor", rawData)

    // --- FacilityImage ---
    fun saveFacilityImage(model: FacilityImage) = insertLocal("FacilityImage", model.toMap())
    fun getFacilityImages(): List<FacilityImage> = getActiveRecords("FacilityImage").map { FacilityImage.fromMap(it) }
    fun deleteFacilityImage(id: String) = softDelete("FacilityImage", id)
    fun syncFacilityImages(rawData: String) = syncTableData("FacilityImage", rawData)

    // --- Favorite ---
    fun saveFavorite(model: Favorite) = insertLocal("Favorite", model.toMap())
    fun getFavorites(): List<Favorite> = getActiveRecords("Favorite").map { Favorite.fromMap(it) }
    fun deleteFavorite(id: String) = softDelete("Favorite", id)
    fun syncFavorites(rawData: String) = syncTableData("Favorite", rawData)

    // --- HealthFacility ---
    fun saveHealthFacility(model: HealthFacility) = insertLocal("HealthFacility", model.toMap())
    fun getHealthFacilities(): List<HealthFacility> = getActiveRecords("HealthFacility").map { HealthFacility.fromMap(it) }
    fun deleteHealthFacility(id: String) = softDelete("HealthFacility", id)
    fun syncHealthFacilities(rawData: String) = syncTableData("HealthFacility", rawData)

    // --- Review ---
    fun saveReview(model: Review) = insertLocal("Review", model.toMap())
    fun getReviews(): List<Review> = getActiveRecords("Review").map { Review.fromMap(it) }
    fun deleteReview(id: String) = softDelete("Review", id)
    fun syncReviews(rawData: String) = syncTableData("Review", rawData)

    // --- SearchHistory ---
    fun saveSearchHistory(model: SearchHistory) = insertLocal("SearchHistory", model.toMap())
    fun getSearchHistories(): List<SearchHistory> = getActiveRecords("SearchHistory").map { SearchHistory.fromMap(it) }
    fun deleteSearchHistory(id: String) = softDelete("SearchHistory", id)
    fun syncSearchHistories(rawData: String) = syncTableData("SearchHistory", rawData)

    // --- Service ---
    fun saveService(model: Service) = insertLocal("Service", model.toMap())
    fun getServices(): List<Service> = getActiveRecords("Service").map { Service.fromMap(it) }
    fun deleteService(id: String) = softDelete("Service", id)
    fun syncServices(rawData: String) = syncTableData("Service", rawData)

    // =========================================================================
    // RELATIONSHIP QUERIES (driven by the foreign keys in the data models)
    // =========================================================================

    /** Active rows of [tableName] whose [column] equals [value], not soft-deleted. */
    private fun queryByColumn(tableName: String, column: String, value: String): List<Map<String, Any?>> {
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM $tableName WHERE $column = ? AND $COL_IS_DELETED = 0", arrayOf(value)
        )
        val list = mutableListOf<Map<String, Any?>>()
        cursor.use { while (it.moveToNext()) list.add(cursorToMap(it)) }
        return list
    }

    /** Count of active rows of [tableName] whose [column] equals [value]. */
    private fun countByColumn(tableName: String, column: String, value: String): Int {
        val cursor = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $tableName WHERE $column = ? AND $COL_IS_DELETED = 0", arrayOf(value)
        )
        return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun getServicesForFacility(facilityId: String): List<Service> =
        queryByColumn("Service", "health_facility_id", facilityId).map { Service.fromMap(it) }

    fun getDoctorsForFacility(facilityId: String): List<Doctor> =
        queryByColumn("Doctor", "health_facility_id", facilityId).map { Doctor.fromMap(it) }

    fun getReviewsForFacility(facilityId: String): List<Review> =
        queryByColumn("Review", "health_facility_id", facilityId).map { Review.fromMap(it) }

    fun countServicesForFacility(facilityId: String): Int =
        countByColumn("Service", "health_facility_id", facilityId)

    fun countDoctorsForFacility(facilityId: String): Int =
        countByColumn("Doctor", "health_facility_id", facilityId)

    /** Average review rating for a facility, or 0.0 when it has no reviews. */
    fun averageRatingForFacility(facilityId: String): Double {
        val cursor = readableDatabase.rawQuery(
            "SELECT AVG(rating) FROM Review WHERE health_facility_id = ? AND $COL_IS_DELETED = 0",
            arrayOf(facilityId)
        )
        return cursor.use { if (it.moveToFirst() && !it.isNull(0)) it.getDouble(0) else 0.0 }
    }

    fun isFavorite(facilityId: String, ownerId: String): Boolean {
        val cursor = readableDatabase.rawQuery(
            "SELECT 1 FROM Favorite WHERE health_facility_id = ? AND owner_id = ? AND $COL_IS_DELETED = 0 LIMIT 1",
            arrayOf(facilityId, ownerId)
        )
        return cursor.use { it.moveToFirst() }
    }

    // --- SyncLog ---
    fun saveSyncLog(model: SyncLog) = insertLocal("SyncLog", model.toMap())
    fun getSyncLogs(): List<SyncLog> = getActiveRecords("SyncLog").map { SyncLog.fromMap(it) }
    fun deleteSyncLog(id: String) = softDelete("SyncLog", id)
    fun syncSyncLogs(rawData: String) = syncTableData("SyncLog", rawData)

    // --- User ---
    fun saveUser(model: User) = insertLocal("User", model.toMap())
    fun getUsers(): List<User> = getActiveRecords("User").map { User.fromMap(it) }
    fun getUserByEmail(email: String): User? {
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM User WHERE email = ? AND $COL_IS_DELETED = 0 LIMIT 1", arrayOf(email)
        )
        val user = if (cursor.moveToFirst()) User.fromMap(cursorToMap(cursor)) else null
        cursor.close()
        return user
    }
    fun deleteUser(id: String) = softDelete("User", id)
    fun syncUsers(rawData: String) = syncTableData("User", rawData)

    // --- AppSettings ---
    fun getSettings(): AppSettings {
        val cursor = readableDatabase.rawQuery(
            "SELECT * FROM AppSettings WHERE id = 1 AND $COL_IS_DELETED = 0", null
        )
        val settings = if (cursor.moveToFirst()) AppSettings.fromMap(cursorToMap(cursor)) else AppSettings()
        cursor.close()
        return settings
    }

    fun saveSettings(settings: AppSettings) {
        val cv = ContentValues()
        cv.put("id", 1)
        cv.put("use_large_text", if (settings.useLargeText) 1 else 0)
        cv.put("keep_screen_on", if (settings.keepScreenOn) 1 else 0)
        
        writableDatabase.transaction {
            insertWithOnConflict("AppSettings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    // --- Session Management ---
    fun createSession(email: String, token: String) {
        val cv = ContentValues()
        cv.put("id", 1)
        cv.put("user_email", email)
        cv.put("access_token", token)
        cv.put("is_active", 1)
        
        writableDatabase.transaction {
            insertWithOnConflict("Session", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getActiveSession(): Map<String, String>? {
        val cursor = readableDatabase.rawQuery(
            "SELECT user_email, access_token FROM Session WHERE id = 1 AND is_active = 1 AND $COL_IS_DELETED = 0",
            null
        )
        val session = if (cursor.moveToFirst()) {
            mapOf("email" to cursor.getString(0), "token" to cursor.getString(1))
        } else null
        cursor.close()
        return session
    }

    fun clearSession() {
        val cv = ContentValues()
        cv.put("is_active", 0)
        writableDatabase.update("Session", cv, "id = 1", null)
    }
}
