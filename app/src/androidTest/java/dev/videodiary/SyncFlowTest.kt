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
import java.io.File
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
            waitFor(By.desc("Upload videos on Wi-Fi only")).click()
            waitFor(By.desc("Transcripts and automatic tags").enabled(true)).click()
            waitFor(By.text("Turn on")).click()
            waitFor(By.desc("Transcripts and automatic tags").checked(true))
            waitFor(By.textStartsWith("Synchronised "))
            screenshot("s1-settings")
            waitFor(By.desc("Back")).click()

            waitFor(By.desc("Record")).click()
            waitFor(By.desc("Stop recording"))
            Thread.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            waitFor(By.desc("Tags")).click()
            // The follow-up run brings the result of the processing.
            waitFor(By.text("auto tag"), timeout = 90_000)
            waitFor(By.text("This is a fixed transcript of the dev server."))
            screenshot("s2-transcript")
        }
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
