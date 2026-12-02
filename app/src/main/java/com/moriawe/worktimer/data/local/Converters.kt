package com.moriawe.worktimer.data.local

import androidx.room.TypeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Stores local wall-clock time as seconds, treating it as if it were UTC.
 * That keeps the column a sortable number and makes "start between X and Y" a cheap
 * indexed range query. It is not a real instant; that's fine for a one-time-zone app.
 */
class Converters {
    @TypeConverter
    fun fromLocalDateTime(value: LocalDateTime?): Long? = value?.toEpochSecond(ZoneOffset.UTC)

    @TypeConverter
    fun toLocalDateTime(value: Long?): LocalDateTime? = value?.let { LocalDateTime.ofEpochSecond(it, 0, ZoneOffset.UTC) }
}
