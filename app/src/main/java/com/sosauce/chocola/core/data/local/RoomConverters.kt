package com.sosauce.chocola.core.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.json.Json

class MediaItemConverter {
    @TypeConverter
    fun encodeOrder(mediaIds: List<String>): String = Json.encodeToString(mediaIds)

    @TypeConverter
    fun decodeOrder(value: String): List<String> = Json.decodeFromString(value)



    @TypeConverter
    fun stringListToString(mediaItems: Set<String>): String {
        return Json.encodeToString(mediaItems)
    }

    @TypeConverter
    fun stringToListString(string: String): Set<String> {
        return Json.decodeFromString(string)
    }


}