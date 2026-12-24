package dev.videodiary.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Tags {

    private const val SEPARATOR = "\u001F"
    private val defaultFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

    /** Default tag: the note creation date and time, e.g. "20.12.2026 14:30". */
    fun defaultTag(createdAtMillis: Long): String =
        Instant.ofEpochMilli(createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(defaultFormatter)

    private val defaultTagPattern = Regex("""\d{2}\.\d{2}\.\d{4} \d{2}:\d{2}""")

    /** True for automatic date tags; they are not offered as suggestions. */
    fun isDefaultTag(tag: String): Boolean = defaultTagPattern.matches(tag)

    /** The tag of the place of a recording: the town from a place name such as "Town, Country". */
    fun placeTag(placeName: String?): String? = placeName?.substringBefore(',')?.trim()?.ifEmpty { null }

    fun normalize(raw: String): String = raw.replace(SEPARATOR, "").trim()

    fun encode(tags: List<String>): String =
        tags.map(::normalize)
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(SEPARATOR)

    fun decode(raw: String): List<String> =
        if (raw.isEmpty()) emptyList() else raw.split(SEPARATOR)
}
