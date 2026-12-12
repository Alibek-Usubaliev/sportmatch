package com.sportmatch.data.local

import androidx.room.TypeConverter
import com.sportmatch.data.SupabaseClient
import com.sportmatch.domain.model.Booking
import com.sportmatch.domain.model.SportType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.time.LocalDateTime
import java.time.ZoneOffset

class TypeConverters {

    private val json = SupabaseClient.responseJson

    @TypeConverter
    fun fromBookings(value: String?): List<Booking>? {
        return value?.let { json.decodeFromString<List<Booking>>(it) }
    }

    @TypeConverter
    fun toBookings(value: List<Booking>?): String? {
        return value?.let { json.encodeToString(it) }
    }

    @TypeConverter
    fun fromTimestamp(value: Long?): LocalDateTime? {
        return value?.let { LocalDateTime.ofEpochSecond(it, 0, ZoneOffset.UTC) }
    }

    @TypeConverter
    fun fromDateTime(value: LocalDateTime?): Long? {
        return value?.toEpochSecond(ZoneOffset.UTC)
    }

    @TypeConverter
    fun fromSportType(value: String?): SportType? {
        return value?.let { SportType.valueOf(it) }
    }

    @TypeConverter
    fun fromSportType(value: SportType?): String? {
        return value?.name
    }
}