package com.bellease.medmapper.network

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.Query
import java.lang.reflect.Type

interface ApiService {
    @POST("signup")
    suspend fun signUp(@Body request: SignUpRequest): Response<SignUpResponse>

    @POST("signin")
    suspend fun signIn(@Body request: SignInRequest): Response<SignInResponse>

    @GET("facilities")
    suspend fun getFacilities(): Response<List<Map<String, Any?>>>

    @GET("nearby")
    suspend fun getNearby(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radius: Int
    ): Response<NearbyResponse>
}

data class NearbyResponse(
    val success: Int,
    val facilities: List<Map<String, Any?>>? = null
)

/**
 * Custom deserializer that handles the backend returning "success" as either
 * an integer (1/0) or a boolean (true/false).
 */
class NearbyResponseDeserializer : JsonDeserializer<NearbyResponse> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): NearbyResponse {
        if (json.isJsonArray) {
            val facilities: List<Map<String, Any?>> = context.deserialize(json, List::class.java)
            return NearbyResponse(success = 1, facilities = facilities)
        }

        val obj = json.asJsonObject
        val success = when {
            obj.has("success") && obj.get("success").isJsonPrimitive -> {
                val prim = obj.getAsJsonPrimitive("success")
                when {
                    prim.isBoolean -> if (prim.asBoolean) 1 else 0
                    prim.isNumber -> prim.asInt
                    else -> 0
                }
            }
            obj.hasFacilityArray() -> 1
            else -> 0
        }
        val facilities = listOf("facilities", "results", "data", "items", "records")
            .firstNotNullOfOrNull { key ->
                obj.takeIf { it.has(key) && !it.get(key).isJsonNull && it.get(key).isJsonArray }
                    ?.let { context.deserialize<List<Map<String, Any?>>>(it.get(key), List::class.java) }
            }
        return NearbyResponse(success, facilities)
    }

    private fun JsonObject.hasFacilityArray(): Boolean =
        listOf("facilities", "results", "data", "items", "records")
            .any { has(it) && !get(it).isJsonNull && get(it).isJsonArray }
}
