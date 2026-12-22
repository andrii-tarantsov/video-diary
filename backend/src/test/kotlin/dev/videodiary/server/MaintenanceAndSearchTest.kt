package dev.videodiary.server

import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MaintenanceAndSearchTest {
    private val db = TestDatabase.dataSource
    private val accounts = AccountRepository(db, "test")
    private val videos = VideoRepository(db)
    private val objects = FakeObjectStore()
    private val maintenance = Maintenance(db, objects)

    @BeforeTest
    fun clean() = TestDatabase.clean()

    private fun account(name: String) = accounts.resolve(Identity("test", name, null)).id

    private fun video(account: UUID, vararg tags: String): UUID {
        val id = UUID.randomUUID()
        videos.create(account, NewVideo(id.toString(), "2026-12-22T08:00:00Z", 1, 1, "video/mp4", tags = tags.toList()))
        objects.objects[ObjectKeys.original(account, id)] = StoredObject(1, "x")
        return id
    }

    private fun later(days: Long) = Instant.now().plus(Duration.ofDays(days))

    @Test
    fun deletedVideosArePurgedAfterTheRetentionPeriod() {
        val account = account("a")
        val deleted = video(account)
        val kept = video(account)
        videos.delete(account, deleted, null)
        maintenance.run(later(29))
        assertEquals(2, objects.objects.size)
        maintenance.run(later(31))
        assertEquals(setOf(ObjectKeys.original(account, kept)), objects.objects.keys.toSet())
        assertEquals(listOf(kept.toString()), videos.changes(account, null, 10).items.map { it.id })
    }

    @Test
    fun deletingAnAccountRemovesOnlyItsData() {
        val gone = account("a")
        val other = account("b")
        video(gone)
        val kept = video(other)
        accounts.requestDeletion(gone)
        assertEquals("deletion_pending", accounts.get(gone)?.status)
        maintenance.run()
        assertEquals(null, accounts.get(gone))
        assertEquals(setOf(ObjectKeys.original(other, kept)), objects.objects.keys.toSet())
        // A later sign-in starts a new account.
        assertNotEquals(gone, account("a"))
    }

    @Test
    fun staleUploadsExpireAndCanBeStartedAgain() {
        val account = account("a")
        val id = video(account)
        videos.markUploading(account, id)
        maintenance.run(later(6))
        assertEquals("uploading", videos.find(account, id)?.status)
        maintenance.run(later(8))
        assertEquals("upload_expired", videos.find(account, id)?.status)
        assertEquals("uploading", videos.markUploading(account, id)?.status)
    }

    @Test
    fun searchFindsSpokenWordsAndTagsOfTheAccountOnly() {
        val account = account("a")
        val spoken = video(account)
        val tagged = video(account, "budget")
        val state = ProcessingRepository(db)
        state.saveTranscript(spoken, TranscriptText("We moved the budget meeting", "en", "test", "test"))
        val hits = videos.search(account, "budget", 10).items
        assertEquals(setOf(spoken.toString(), tagged.toString()), hits.map { it.videoId }.toSet())
        assertEquals("We moved the <b>budget</b> meeting", hits.single { it.videoId == spoken.toString() }.snippet)
        assertEquals(emptyList(), videos.search(account, "budget -meeting holiday", 10).items)
        assertEquals(emptyList(), videos.search(account("b"), "budget", 10).items)
    }
}
