package dev.videodiary.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Tags {

    private const val SEPARATOR = "\u001F"
    private val defaultFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    /** Тег по умолчанию: текущая дата и время создания записи, например "20.12.2026 14:30". */
    fun defaultTag(createdAtMillis: Long): String =
        Instant.ofEpochMilli(createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(defaultFormatter)

    fun normalize(raw: String): String = raw.replace(SEPARATOR, "").trim()

    fun encode(tags: List<String>): String =
        tags.map(::normalize)
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(SEPARATOR)

    fun decode(raw: String): List<String> =
        if (raw.isEmpty()) emptyList() else raw.split(SEPARATOR)
}
