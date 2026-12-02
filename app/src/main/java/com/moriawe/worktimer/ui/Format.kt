package com.moriawe.worktimer.ui

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockTime = DateTimeFormatter.ofPattern("HH:mm")

fun LocalDateTime.toClockTime(): String = format(clockTime)

/** "onsdag 2 december" / "Wednesday 2 December", in the phone's language. */
fun LocalDate.toDayTitle(locale: Locale = Locale.getDefault()): String =
    format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)).replaceFirstChar { it.titlecase(locale) }

/** Live counter format, e.g. "1:05:09". */
fun Duration.toHoursMinutesSeconds(): String {
    val s = seconds
    return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60)
}
