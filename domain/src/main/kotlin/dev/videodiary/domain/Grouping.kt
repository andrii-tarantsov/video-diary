package dev.videodiary.domain

import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Notes of one week. A week that spans two months is split, so that every group belongs to one month. */
data class WeekGroup(
    val month: YearMonth,
    /** First and last day of the week within [month], as epoch days. */
    val firstDay: Long,
    val lastDay: Long,
    val notes: List<VideoNote>,
)

/** Newest first. [firstDayOfWeek] depends on the region of the phone. */
fun groupByWeek(notes: List<VideoNote>, firstDayOfWeek: DayOfWeek): List<WeekGroup> =
    notes.sortedByDescending { it.createdAt }
        .groupBy { note ->
            val day = LocalDate.ofEpochDay(noteDay(note.createdAt))
            val start = day.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            val month = YearMonth.from(day)
            Triple(month, maxOf(start, month.atDay(1)), minOf(start.plusDays(6), month.atEndOfMonth()))
        }
        .map { (week, inWeek) -> WeekGroup(week.first, week.second.toEpochDay(), week.third.toEpochDay(), inWeek) }

/** Notes of one tag; [tag] is null for the notes without a tag. */
data class TagGroup(val tag: String?, val notes: List<VideoNote>)

/** The order of the tags in the view by tag. */
enum class TagOrder { COUNT, NAME }

/**
 * The tags in [order], the notes without a tag last. A note with several tags is in several groups.
 * A selection in [only] limits the groups to these tags. [TagOrder.NAME] follows the alphabet of the phone's language.
 */
fun groupByTag(
    notes: List<VideoNote>,
    only: List<String> = emptyList(),
    order: TagOrder = TagOrder.COUNT,
): List<TagGroup> {
    val used = tagCounts(notes).map { it.tag }.filter { only.isEmpty() || it in only }
    val tags = if (order == TagOrder.NAME) used.sortedWith(Collator.getInstance()::compare) else used
    val groups = tags.map { tag -> TagGroup(tag, notes.filter { tag in it.tags }) }
    val untagged = notes.filter { note -> note.tags.all(Tags::isDefaultTag) }
    return if (only.isEmpty() && untagged.isNotEmpty()) groups + TagGroup(null, untagged) else groups
}
