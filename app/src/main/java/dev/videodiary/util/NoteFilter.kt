package dev.videodiary.util

import dev.videodiary.data.VideoNote
import java.time.Instant
import java.time.ZoneId

data class TagCount(val tag: String, val count: Int)

/** User tags with the number of notes, the most used first. Automatic date tags are left out. */
fun tagCounts(notes: List<VideoNote>): List<TagCount> =
    notes.flatMap { it.tags }
        .filterNot(Tags::isDefaultTag)
        .groupingBy { it }
        .eachCount()
        .map { TagCount(it.key, it.value) }
        .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tag.lowercase() })

/** Day of the note in the phone's time zone, as an epoch day. */
fun noteDay(createdAt: Long): Long =
    Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Notes that have at least one of [tags] (all notes if it is empty) and were created within [startDay]..[endDay] (epoch days, inclusive). */
fun filterNotes(notes: List<VideoNote>, tags: List<String>, startDay: Long?, endDay: Long?): List<VideoNote> =
    notes.filter { note ->
        (tags.isEmpty() || tags.any { it in note.tags }) &&
            (startDay == null || noteDay(note.createdAt) in startDay..(endDay ?: startDay))
    }
