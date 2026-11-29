package com.example.musicplayer.data.local

import androidx.room.TypeConverter
import com.example.musicplayer.data.local.entity.MediaType

/** Room converters kept at the database boundary so domain models stay Kotlin-native. */
class Converters {
    @TypeConverter
    fun mediaTypeToString(value: MediaType): String = value.name

    @TypeConverter
    fun stringToMediaType(value: String): MediaType = MediaType.valueOf(value)
}
