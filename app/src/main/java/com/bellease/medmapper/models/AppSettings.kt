package com.bellease.medmapper.models

data class AppSettings(
    val id: Int = 1,
    var useLargeText: Boolean = false,
    var keepScreenOn: Boolean = false,
) {
    fun toMap() = mapOf(
        "id" to id,
        "use_large_text" to if (useLargeText) 1 else 0,
        "keep_screen_on" to if (keepScreenOn) 1 else 0,
    )

    companion object {
        fun fromMap(map: Map<String, Any?>) = AppSettings(
            id = map["id"]?.toString()?.toIntOrNull() ?: 1,
            useLargeText = map["use_large_text"]?.toString() == "1",
            keepScreenOn = map["keep_screen_on"]?.toString() == "1",
        )
    }
}
