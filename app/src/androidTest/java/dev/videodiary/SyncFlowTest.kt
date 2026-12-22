package dev.videodiary

import android.Manifest
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import dev.videodiary.sync.Crc32c
import dev.videodiary.sync.RemoteNewVideo
import dev.videodiary.sync.ResumableUploader
import dev.videodiary.sync.ServerApi
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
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
        GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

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

            waitFor(By.desc("Record")).click()
            waitFor(By.desc("Stop recording"))
            Thread.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            // The follow-up run brings the result of the processing to the panel over the video.
            waitFor(By.text("auto tag"), timeout = 90_000)
            screenshot("s2-panel")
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

            // A video from another phone appears after a synchronisation and is played from the server.
            val tag = "other phone ${UUID.randomUUID().toString().take(4)}"
            uploadFromAnotherPhone(tag)
            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Sync now")).click()
            waitFor(By.desc("Back")).click()
            waitFor(By.text("All tags")).click()
            waitFor(By.text(tag)).click()
            device.pressBack()
            waitFor(By.text(tag))
            Thread.sleep(2_000)
            screenshot("s4-other-phone")
            waitFor(By.descStartsWith("Note ")).click()
            waitFor(By.desc("Delete"))
            Thread.sleep(3_000)
            screenshot("s5-remote-player")
            waitFor(By.desc("Back")).click()

            // After the deletion of the account the videos of this phone stay, the others are gone.
            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Delete account")).click()
            waitFor(By.text("Delete")).click()
            waitFor(By.text("Sign in with Google"))
            waitFor(By.desc("Back")).click()
            waitFor(By.text("All tags")).click()
            waitFor(By.text("Search tags"))
            Thread.sleep(1_000)
            screenshot("s6-account-deleted")
            assertFalse("A video of the other phone is still shown", device.hasObject(By.text(tag)))
        }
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
        val found = device.wait(Until.findObject(selector), timeout)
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
