package dev.videodiary.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupingTest {
    private fun note(id: Long, date: String, vararg tags: String) = VideoNote(
        id = id,
        filePath = "",
        createdAt = LocalDate.parse(date).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        durationMs = 1000,
        tags = tags.toList(),
        width = 0,
        height = 0,
        uuid = id.toString(),
        hasLocalFile = false,
        transcriptStatus = null,
        uploaded = true,
        syncError = null,
        moodModel = null,
        moodUser = null,
    )

    private fun day(date: String) = LocalDate.parse(date).toEpochDay()

    @Test
    fun aWeekThatSpansTwoMonthsIsSplit() {
        // Monday 30 November to Sunday 6 December 2026.
        val notes = listOf(note(1, "2026-11-30"), note(2, "2026-12-01"), note(3, "2026-12-06"), note(4, "2026-12-07"))
        val weeks = groupByWeek(notes, DayOfWeek.MONDAY)
        assertEquals(listOf(listOf(4L), listOf(3L, 2L), listOf(1L)), weeks.map { week -> week.notes.map { it.id } })
        assertEquals(YearMonth.of(2026, 12), weeks[1].month)
        assertEquals(day("2026-12-01") to day("2026-12-06"), weeks[1].firstDay to weeks[1].lastDay)
        assertEquals(day("2026-11-30") to day("2026-11-30"), weeks[2].firstDay to weeks[2].lastDay)
    }

    @Test
    fun notesAreGroupedByTagWithTheUntaggedLast() {
        val notes = listOf(
            note(1, "2026-12-03", "work", "family"),
            note(2, "2026-12-02", "work"),
            note(3, "2026-12-01", "01.12.2026 12:00"),
        )
        assertEquals(
            listOf("work" to listOf(1L, 2L), "family" to listOf(1L), null to listOf(3L)),
            groupByTag(notes).map { group -> group.tag to group.notes.map { it.id } },
        )
        assertEquals(listOf("family"), groupByTag(notes, only = listOf("family")).map { it.tag })
        assertEquals(listOf("family", "work", null), groupByTag(notes, order = TagOrder.NAME).map { it.tag })
    }
}
