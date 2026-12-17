package com.hikaruocean.glucose.data

import org.json.JSONArray
import org.json.JSONObject

data class Photo(
    val id: String,
    val uploadedAt: String,
    val width: Int,
    val height: Int,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("uploaded_at", uploadedAt)
        put("width", width)
        put("height", height)
    }

    companion object {
        fun fromJson(o: JSONObject): Photo = Photo(
            id = o.getString("id"),
            uploadedAt = o.optString("uploaded_at", ""),
            width = o.optInt("width", 0),
            height = o.optInt("height", 0),
        )
    }
}

data class Record(
    val id: String,
    val meal: String,
    val glucose: Int,
    val mealTime: String,
    val measurementTime: String,
    val photos: List<Photo>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("meal", meal)
        put("glucose", glucose)
        put("meal_time", mealTime)
        put("measurement_time", measurementTime)
        put("photos", JSONArray().apply { photos.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): Record = Record(
            id = o.getString("id"),
            meal = o.getString("meal"),
            glucose = o.optInt("glucose", 0),
            mealTime = o.optString("meal_time", ""),
            measurementTime = o.optString("measurement_time", ""),
            photos = o.optJSONArray("photos")?.let { arr ->
                (0 until arr.length()).map { Photo.fromJson(arr.getJSONObject(it)) }
            } ?: emptyList(),
        )
    }
}

data class PendingTicket(
    val id: String,
    val meal: String?,
    val mealTime: String?,
    val mealTimeManual: Boolean,
    val createdAt: String,
    val photos: List<Photo>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("meal", meal ?: JSONObject.NULL)
        put("meal_time", mealTime ?: JSONObject.NULL)
        put("meal_time_manual", mealTimeManual)
        put("created_at", createdAt)
        put("photos", JSONArray().apply { photos.forEach { put(it.toJson()) } })
    }

    companion object {
        /** Android org.json 的 optString 對 JSON null 會回傳字串 "null"，要先擋 isNull。 */
        private fun JSONObject.optStringOrNull(name: String): String? =
            if (isNull(name)) null else optString(name, "").ifEmpty { null }

        fun fromJson(o: JSONObject): PendingTicket = PendingTicket(
            id = o.getString("id"),
            meal = o.optStringOrNull("meal"),
            mealTime = o.optStringOrNull("meal_time"),
            mealTimeManual = o.optBoolean("meal_time_manual", false),
            createdAt = o.optString("created_at", ""),
            photos = o.optJSONArray("photos")?.let { arr ->
                (0 until arr.length()).map { Photo.fromJson(arr.getJSONObject(it)) }
            } ?: emptyList(),
        )
    }
}

object MealCatalog {
    val all = listOf("fasting", "breakfast", "lunch", "dinner")

    fun isValid(meal: String?): Boolean = meal != null && meal in all

    fun label(meal: String?): String = when (meal) {
        "fasting" -> "起床空腹"
        "breakfast" -> "早餐"
        "lunch" -> "中餐"
        "dinner" -> "晚餐"
        else -> ""
    }

    fun emoji(meal: String?): String = when (meal) {
        "fasting" -> "🌤️"
        "breakfast" -> "🌅"
        "lunch" -> "☀️"
        "dinner" -> "🌙"
        else -> "🍽️"
    }

    /** 空腹沒有「用餐」，時間欄位改稱起床時間。 */
    fun timeWord(meal: String?): String = if (meal == "fasting") "起床" else "用餐"
}