package dev.videodiary

import android.os.SystemClock
import android.os.Build
import android.Manifest
import dev.videodiary.data.BuildConfig
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import dev.videodiary.sync.Crc32c
import dev.videodiary.sync.RemoteNewVideo
import dev.videodiary.sync.ResumableUploader
import dev.videodiary.sync.ServerApi
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Sign-in, upload, processing and automatic tags against the local dev server. Skipped in other builds. */
@RunWith(AndroidJUnit4::class)
class SyncFlowTest {

    @get:Rule
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO,
        Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Test
    fun recordingIsUploadedAndGetsATranscriptAndTags() {
        assumeTrue("Needs a build with DEV_TOKEN", BuildConfig.DEV_TOKEN.isNotEmpty())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Sign in with Google")).click()
            waitFor(By.text("Signed in as ${BuildConfig.DEV_TOKEN}"))
            // An earlier run may have left the switches in the wanted position.
            val wifiOnly = waitFor(By.desc("Upload videos on Wi-Fi only"))
            if (wifiOnly.isChecked) wifiOnly.click()
            waitFor(By.textStartsWith("Synchronised "))
            val transcripts = waitFor(By.desc("Transcripts and automatic tags").enabled(true))
            if (!transcripts.isChecked) {
                transcripts.click()
                waitFor(By.text("Turn on")).click()
            }
            waitFor(By.desc("Transcripts and automatic tags").checked(true))
            waitFor(By.textStartsWith("Synchronised "))
            screenshot("s1-settings")
            waitFor(By.desc("Back")).click()

            tap(By.desc("Record"))
            tap(By.desc("Start recording").enabled(true))
            waitFor(By.desc("Stop recording"))
            Thread.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            // The follow-up run brings the result of the processing to the panel over the video.
            waitFor(By.text("auto tag"), timeout = 90_000)
            // The suggestion of the model is shown until the user chooses another mood.
            waitFor(By.text("\uD83D\uDE42"))
            screenshot("s2-panel")
            // The technical log of the upload has reached the server.
            val events = URL("${BuildConfig.SERVER_URL}/admin/api/events").openConnection() as HttpURLConnection
            events.setRequestProperty("Authorization", "Bearer ${BuildConfig.DEV_TOKEN}")
            val log = events.inputStream.bufferedReader().readText()
            assertTrue("No upload in the technical log: $log", "upload_done" in log)
            val play = waitFor(By.desc("Play")).visibleBounds
            assertTrue("A panel covers Play", waitFor(By.text("Read transcript")).visibleBounds.top >= play.bottom)
            waitFor(By.desc("Choose mood")).click()
            waitFor(By.desc("Mood: very bad")).click()
            waitFor(By.text("\uD83D\uDE22"))
            waitFor(By.desc("Choose mood")).click()
            waitFor(By.desc("Mood: very bad")).click()
            waitFor(By.text("\uD83D\uDE42"))
            waitFor(By.text("Read transcript")).click()
            waitFor(By.text("This is a fixed transcript of the dev server."))
            screenshot("s2-transcript")

            // The first Back may only close the sheet or the keyboard.
            repeat(3) {
                if (!device.hasObject(By.desc("Record"))) {
                    device.pressBack()
                    Thread.sleep(1_000)
                }
            }
            waitFor(By.desc("Calendar view")).click()
            waitFor(By.desc("Expand all")).click()
            // Videos processed before the consent have no transcript, so the list must become shorter, but not empty.
            val notes = By.descStartsWith("Note ")
            waitFor(notes)
            val all = device.findObjects(notes).size
            waitFor(By.clazz("android.widget.EditText")).text = "fixed transcript"
            waitFor(By.text("fixed transcript"))
            val found = (1..20).asSequence().map { Thread.sleep(500); device.findObjects(notes).size }.firstOrNull { it in 1 until all }
            assertNotNull("The search did not narrow the list of $all videos", found)
            screenshot("s3-search")
            waitFor(By.clazz("android.widget.EditText")).text = "nothingmatches"
            waitFor(By.text("No videos match the search, tags and dates."))
            waitFor(By.desc("Clear search")).click()

            // A question is answered from the diary, with the recordings on which the answer rests.
            waitFor(By.clazz("android.widget.EditText")).text = "What did I say?"
            tap(By.text("Answer my question"))
            waitFor(By.textStartsWith("Fixed answer:"), timeout = 60_000)
            screenshot("s3a-answer")
            waitFor(By.desc("Clear search")).click()

            // Audio first: the tags come back without waiting for the upload of the video.
            tap(By.desc("Settings"))
            tap(By.desc("How tags are made"))
            tap(By.text("Developer mode"))
            tap(By.desc("B. Audio first"))
            screenshot("s7-ways")
            waitFor(By.desc("Back")).click()
            tap(By.desc("Record"))
            tap(By.desc("Start recording").enabled(true))
            waitFor(By.desc("Stop recording"))
            Thread.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            waitFor(By.text("quick tag"), timeout = 90_000)
            // The developer mode also shows why the model suggested this mood.
            waitFor(By.textStartsWith("Model mood: good. Fixed reason"))
            screenshot("s8-audio-first")
            device.pressBack()
            tap(By.desc("Settings"))
            tap(By.desc("How tags are made"))
            repeat(6) {
                if (!device.hasObject(By.textContains("tags after"))) device.swipe(500, 1700, 500, 500, 30)
            }
            screenshot("s9-runs")
            assertTrue("No time was recorded", device.hasObject(By.textContains("tags after")))
            backToServerWay()

            // Recognition during the recording: an emulator may have no recognizer, the recording must be saved anyway.
            tap(By.desc("Settings"))
            tap(By.desc("How tags are made"))
            if (!device.hasObject(By.desc("D. Phone, while recording"))) device.swipe(500, 1700, 500, 900, 100)
            // A tap while the list still moves only stops it.
            Thread.sleep(2_000)
            tap(By.desc("D. Phone, while recording"))
            waitFor(By.textStartsWith("DEV  D."))
            waitFor(By.desc("Back")).click()
            tap(By.desc("Record"))
            tap(By.desc("Start recording").enabled(true))
            waitFor(By.desc("Stop recording"))
            Thread.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            screenshot("s10-live-saved")
            device.pressBack()
            tap(By.desc("Settings"))
            tap(By.desc("How tags are made"))
            var reported = false
            repeat(20) {
                if (!reported) {
                    reported = device.wait(Until.hasObject(By.text(java.util.regex.Pattern.compile("(?s)(Last )?D\\. \\d+ s video:.*"))), 2_000)
                    if (!reported) device.swipe(500, 1700, 500, 900, 30)
                }
            }
            screenshot("s11-live-result")
            backToServerWay()

            // The uploaded videos are marked in the gallery.
            waitFor(By.desc("Synchronised"))
            screenshot("s3b-gallery-marks")

            // The information of the developer mode lies over the screens; from here on the test reads what is under it.
            tap(By.desc("Settings"))
            tap(By.desc("How tags are made"))
            tap(By.text("Developer mode"))
            waitFor(By.desc("Back")).click()

            // A video recorded without a network is uploaded when the network returns.
            network(false)
            try {
                tap(By.desc("Record"))
                tap(By.desc("Start recording").enabled(true))
                waitFor(By.desc("Stop recording"))
                Thread.sleep(2_000)
                waitFor(By.desc("Stop recording")).click()
                waitFor(By.textStartsWith("No network."))
                screenshot("s3c-offline")
            } finally {
                network(true)
            }
            waitFor(By.text("Read transcript"), timeout = 120_000)
            screenshot("s3d-back-online")
            device.pressBack()

            // A video from another phone appears after a synchronisation and is played from the server.
            val tag = "other phone ${UUID.randomUUID().toString().take(4)}"
            uploadFromAnotherPhone(tag)
            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Sync now")).click()
            waitFor(By.desc("Back")).click()
            openAllTags()
            assertNotNull("The tag of the other phone is not listed", searchTags(tag))
            clickTag(tag)
            waitFor(By.textStartsWith("Show ")).click()
            waitFor(By.text(tag))
            Thread.sleep(2_000)
            screenshot("s4-other-phone")
            waitFor(By.descStartsWith("Note ")).click()
            waitFor(By.desc("Delete"))
            Thread.sleep(3_000)
            screenshot("s5-remote-player")
            waitFor(By.desc("Back")).click()

            // The files that the server has can be removed from the phone; the videos then play from the server.
            val files = File(instrumentation.targetContext.filesDir, "videos")
            val before = files.listFiles()!!.size
            tap(By.desc("Settings"))
            tap(By.text("Delete local copies"))
            screenshot("s12-delete-copies")
            tap(By.text("Delete copies"))
            waitFor(By.textContains("Deleted "), timeout = 90_000)
            screenshot("s13-copies-deleted")
            assertTrue("No file was removed", files.listFiles()!!.size < before)
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Calendar view")).click()
            // Without the tag filter, the second video is one that was recorded on this phone.
            tap(By.text(tag))
            waitFor(By.desc("Record"))
            Thread.sleep(2_000)
            screenshot("s14-gallery-without-files")
            waitFor(By.descStartsWith("Note "))
            device.findObjects(By.descStartsWith("Note "))[1].click()
            waitFor(By.desc("Delete"))
            Thread.sleep(3_000)
            screenshot("s15-played-from-server")
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Record"))
            Thread.sleep(1_000)

            // One more recording, so that the phone has a file of its own again.
            tap(By.desc("Record"))
            tap(By.desc("Start recording").enabled(true))
            waitFor(By.desc("Stop recording"))
            Thread.sleep(2_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            device.pressBack()
            waitFor(By.desc("Record"))
            Thread.sleep(1_000)

            // After the deletion of the account the videos of this phone stay, the others are gone.
            tap(By.desc("Settings"))
            waitFor(By.text("Delete account")).click()
            waitFor(By.text("Delete")).click()
            waitFor(By.text("Sign in with Google"))
            waitFor(By.desc("Back")).click()
            openAllTags()
            val listed = searchTags(tag)
            screenshot("s6-account-deleted")
            assertNull("A video of the other phone is still shown", listed)
        }
    }

    /** Chooses way A in the open list of ways and leaves the settings. */
    private fun backToServerWay() {
        // The heading of the list shows the chosen way; with it on screen, the first choice is fully visible.
        repeat(8) {
            if (!device.hasObject(By.desc("How tags are made"))) device.swipe(500, 900, 500, 1500, 40)
        }
        device.waitForIdle()
        tap(By.desc("A. Server (as before)"))
        waitFor(By.desc("Back")).click()
    }

    /** An element found during a change of screens can be redrawn before the tap; it is then looked up again. */
    private fun tap(selector: BySelector) {
        repeat(3) {
            try {
                waitFor(selector).click()
                return
            } catch (_: StaleObjectException) {
                Thread.sleep(500)
            }
        }
        waitFor(selector).click()
    }

    private fun network(on: Boolean) {
        val state = if (on) "enable" else "disable"
        device.executeShellCommand("svc wifi $state")
        device.executeShellCommand("svc data $state")
    }

    private fun openAllTags() {
        // A tap during the transition between screens can be lost.
        repeat(5) {
            waitFor(By.desc("Tags view")).click()
            if (device.wait(Until.hasObject(By.text("Search tags")), 3_000)) return
        }
    }

    /** Types [tag] into the search field of the open list of tags and returns its chip, if there is one. */
    private fun searchTags(tag: String): UiObject2? {
        waitFor(By.text("Search tags"))
        device.findObjects(By.clazz("android.widget.EditText")).last().text = tag
        Thread.sleep(1_000)
        if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
        return device.findObject(By.clazz("android.widget.TextView").text(tag))
    }

    /** The list is laid out again while the keyboard opens, so a chip found a moment ago can be gone. */
    private fun clickTag(tag: String) {
        repeat(10) {
            // The accessibility cache can keep the chips that were shown before the search.
            if (Build.VERSION.SDK_INT >= 34) instrumentation.uiAutomation.clearCache()
            try {
                waitFor(By.clazz("android.widget.TextView").text(tag)).click()
                return
            } catch (_: StaleObjectException) {
                Thread.sleep(500)
            }
        }
        screenshot("s-failure")
        device.dumpWindowHierarchy(File(instrumentation.targetContext.getExternalFilesDir(null), "screens/s-failure.xml"))
        fail("The chip of the tag \"$tag\" cannot be clicked")
    }

    /** Uses the API like a second installation that is signed in to the same account. */
    private fun uploadFromAnotherPhone(tag: String) = runBlocking {
        val videos = File(instrumentation.targetContext.filesDir, "videos")
        val file = checkNotNull(videos.listFiles()?.maxByOrNull { it.lastModified() })
        val api = ServerApi(BuildConfig.SERVER_URL) { BuildConfig.DEV_TOKEN }
        val id = UUID.randomUUID().toString()
        api.create(RemoteNewVideo(id, Instant.now().toString(), 3_000, file.length(), "video/mp4", listOf(tag)))
        check(ResumableUploader().upload(file, api.startUpload(id)))
        api.completeUpload(id, file.length(), Crc32c.ofFile(file))
        while (api.video(id).status != "ready") Thread.sleep(500)
    }

    private fun waitFor(selector: BySelector, timeout: Long = 30_000): UiObject2 {
        // The accessibility cache can keep the previous screen after an animated change of screens.
        val end = SystemClock.uptimeMillis() + timeout
        var found = device.wait(Until.findObject(selector), 3_000)
        while (found == null && SystemClock.uptimeMillis() < end) {
            if (Build.VERSION.SDK_INT >= 34) InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            found = device.wait(Until.findObject(selector), 2_000)
        }
        if (found == null) screenshot("s-failure")
        assertNotNull("Not found on screen: $selector", found)
        return found!!
    }

    private fun screenshot(name: String) {
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "screens")
        dir.mkdirs()
        device.takeScreenshot(File(dir, "$name.png"))
    }
}
