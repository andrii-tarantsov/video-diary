package dev.videodiary.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.videodiary.domain.DiaryAnswer
import kotlinx.coroutines.launch
import dev.videodiary.domain.NoteRepository
import dev.videodiary.domain.SyncService
import dev.videodiary.domain.TagCount
import dev.videodiary.domain.TagGroup
import dev.videodiary.domain.TagOrder
import dev.videodiary.domain.WeekGroup
import dev.videodiary.domain.groupByTag
import dev.videodiary.domain.groupByWeek
import java.time.temporal.WeekFields
import java.util.Locale
import dev.videodiary.domain.VideoNote
import dev.videodiary.domain.filterNotes
import dev.videodiary.domain.tagCounts
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the gallery shows. */
data class LibraryState(
    /** Notes that pass the filters. */
    val visible: List<VideoNote> = emptyList(),
    /** [visible] grouped for the calendar and for the view by tag. */
    val weeks: List<WeekGroup> = emptyList(),
    val tagGroups: List<TagGroup> = emptyList(),
    val tagOrder: TagOrder = TagOrder.COUNT,
    /** Tags whose folder is open; all others are closed. [UNTAGGED] stands for the notes without a tag. */
    val openFolders: Set<String> = emptySet(),
    /** Months of the calendar that are open, as "2026-12"; all others are closed. */
    val openMonths: Set<String> = emptySet(),
    val hasNotes: Boolean = false,
    val tagCounts: List<TagCount> = emptyList(),
    val selectedTags: List<String> = emptyList(),
    val dayRange: Pair<Long, Long>? = null,
    val searchFailed: Boolean = false,
    /** Search and upload marks need a signed-in user. */
    val signedIn: Boolean = false,
    /** Id and percentage of the video that is being uploaded. */
    val upload: Pair<String, Int>? = null,
)

/** Folder of the notes without a tag. A tag is never empty. */
const val UNTAGGED = ""

/** The filters and the search of the gallery. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    repository: NoteRepository,
    private val sync: SyncService?,
    private val saved: SavedStateHandle,
) : ViewModel() {

    /** Text of the search field. Held as Compose state, so that typing is not delayed. */
    var query by mutableStateOf(saved.get<String>(QUERY).orEmpty())
        private set

    private val selected = saved.getStateFlow(TAGS, arrayListOf<String>())
    private val start = saved.getStateFlow<Long?>(START, null)
    private val end = saved.getStateFlow<Long?>(END, null)

    /** [ids] is null if the server did not answer. */
    private class Matches(val ids: Set<String>?)

    private val matches = snapshotFlow { query }.flatMapLatest { text ->
        flow {
            emit(null)
            if (sync != null && text.isNotBlank()) {
                // Waits for a pause in typing.
                delay(400)
                emit(Matches(sync.search(text.trim())))
            }
        }
    }

    private val account = if (sync == null) {
        flowOf<Pair<Boolean, Pair<String, Int>?>>(false to null)
    } else {
        combine(sync.user, sync.status.map { it.upload }) { user, upload -> (user != null) to upload }
    }

    private data class Folders(val order: TagOrder, val tags: Set<String>, val months: Set<String>)

    private val folders = combine(
        saved.getStateFlow(ORDER, TagOrder.COUNT.name),
        saved.getStateFlow(OPEN, arrayListOf<String>()),
        saved.getStateFlow(MONTHS, arrayListOf<String>()),
    ) { order, open, months -> Folders(TagOrder.valueOf(order), open.toSet(), months.toSet()) }

    private val filtered: StateFlow<LibraryState> = combine(
        repository.observeNotes(),
        selected,
        combine(start, end) { first, last -> first?.let { it to (last ?: it) } },
        matches,
        account,
    ) { notes, tags, days, found, (signedIn, upload) ->
        val counts = tagCounts(notes)
        // A tag that no note has any more (after a deletion) is dropped from the selection.
        val active = tags.filter { tag -> counts.any { it.tag == tag } }
        val ids = found?.ids
        val visible = filterNotes(notes, active, days?.first, days?.second).filter { ids == null || it.uuid in ids }
        LibraryState(
            visible = visible,
            weeks = groupByWeek(visible, WeekFields.of(Locale.getDefault()).firstDayOfWeek),
            hasNotes = notes.isNotEmpty(),
            tagCounts = counts,
            selectedTags = active,
            dayRange = days,
            searchFailed = found != null && found.ids == null,
            signedIn = signedIn,
            upload = upload,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    val state: StateFlow<LibraryState> = combine(filtered, folders) { state, (order, open, months) ->
        state.copy(
            tagGroups = groupByTag(state.visible, state.selectedTags, order),
            tagOrder = order,
            openFolders = open,
            openMonths = months,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    fun toggleMonth(month: String) {
        val open = state.value.openMonths
        saved[MONTHS] = ArrayList(if (month in open) open - month else open + month)
    }

    fun setAllMonthsOpen(open: Boolean) {
        saved[MONTHS] = ArrayList(if (open) state.value.weeks.map { it.month.toString() }.distinct() else emptyList())
    }

    fun setTagOrder(order: TagOrder) {
        saved[ORDER] = order.name
    }

    fun toggleFolder(folder: String) {
        val open = state.value.openFolders
        saved[OPEN] = ArrayList(if (folder in open) open - folder else open + folder)
    }

    /** Answer to the text of the search field; [busy] while the server works. */
    data class Asked(val busy: Boolean = false, val answer: DiaryAnswer? = null, val failed: Boolean = false)

    var asked by mutableStateOf<Asked?>(null)
        private set

    fun ask() {
        val service = sync ?: return
        val question = query.trim()
        if (question.isEmpty()) return
        asked = Asked(busy = true)
        viewModelScope.launch {
            val answer = service.ask(question)
            // The question was changed meanwhile.
            if (query.trim() == question) asked = Asked(answer = answer, failed = answer == null)
        }
    }

    fun onQueryChange(text: String) {
        asked = null
        query = text
        saved[QUERY] = text
    }

    fun toggleTag(tag: String) {
        val active = state.value.selectedTags
        saved[TAGS] = ArrayList(if (tag in active) active - tag else active + tag)
    }

    fun clearTags() {
        saved[TAGS] = arrayListOf<String>()
    }

    fun setDays(first: Long?, last: Long?) {
        saved[START] = first
        saved[END] = last
    }

    /** Preview picture: the video file itself, or an image from the server for a note of another phone. */
    suspend fun thumbnail(note: VideoNote): File? =
        if (note.hasLocalFile) File(note.filePath) else sync?.thumbnail(note.uuid)

    private companion object {
        const val QUERY = "query"
        const val TAGS = "tags"
        const val START = "start_day"
        const val END = "end_day"
        const val ORDER = "tag_order"
        const val OPEN = "open_folders"
        const val MONTHS = "open_months"
    }
}
