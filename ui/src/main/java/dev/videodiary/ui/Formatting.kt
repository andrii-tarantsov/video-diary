package dev.videodiary.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.getDefault())

fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateTimeFormatter)

fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private val shortDateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())
private val dayFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

fun formatShortDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(shortDateTimeFormatter)

private val monthFormatter = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())
private val dayOfMonthFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

fun formatMonth(month: java.time.YearMonth): String = month.format(monthFormatter)

/** Days of one month, e.g. "14 Dec – 20 Dec". */
fun formatDays(first: Long, last: Long): String {
    fun day(epochDay: Long) = java.time.LocalDate.ofEpochDay(epochDay).format(dayOfMonthFormatter)
    return if (first == last) day(first) else "${day(first)} – ${day(last)}"
}

fun formatDay(epochDay: Long): String =
    java.time.LocalDate.ofEpochDay(epochDay).format(dayFormatter)
