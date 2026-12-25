package dev.videodiary

import android.os.Build
import android.content.Intent
import android.graphics.Point
import android.view.InputDevice
import android.view.MotionEvent
import android.Manifest
import android.os.SystemClock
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the app like a user: record, tag, find in the list, play, interrupt a recording. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    @Test
    fun recordTagPlayAndInterrupt() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(By.desc("Record"))
            screenshot("1-empty-list")

            waitFor(By.desc("Help")).click()
            waitFor(By.text("How to use"))
            waitFor(By.textStartsWith("Version "))
            screenshot("1b-help")
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Record"))

            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Theme"))
            // The recordings of this test are made with the noise reduction.
            if (!device.hasObject(By.text("Reduce noise"))) swipeUp()
            waitFor(By.text("Reduce noise")).click()
            if (!device.hasObject(By.text("Ocean"))) swipeUp()
            waitFor(By.text("Ocean")).click()
            SystemClock.sleep(500)
            screenshot("1c-settings")
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Record"))

            startRecording()
            screenshot("3-recording")
            waitFor(By.desc("Pause recording")).click()
            waitFor(By.text("PAUSED"))
            screenshot("3b-paused")
            // Both cameras go into one file.
            waitFor(By.desc("Switch camera")).click()
            SystemClock.sleep(2_000)
            waitFor(By.desc("Resume recording")).click()
            waitFor(By.text("REC"))
            SystemClock.sleep(2_000)
            screenshot("3c-other-camera")
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            waitFor(By.desc("Delete"))
            screenshot("4-saved")

            waitFor(By.desc("Tags")).click()
            waitFor(By.clazz("android.widget.EditText")).text = "smoke"
            waitFor(By.desc("Add tag")).click()
            waitFor(By.text("smoke"))
            screenshot("5-tags")
            // The first Back may only close the keyboard.
            repeat(3) {
                if (!device.hasObject(By.text("Saved"))) {
                    device.pressBack()
                    SystemClock.sleep(1_000)
                }
            }

            waitFor(By.desc("Back")).click()
            // The calendar is the first view; the ball of tags is the last.
            waitFor(By.desc("Tags view")).click()
            waitFor(By.text("Search tags"))
            waitFor(By.text("smoke"))
            screenshot("6-tags-home")

            waitFor(By.desc("By tag view")).click()
            // Folders are closed at first.
            waitFor(By.descStartsWith("Folder smoke"))
            assertFalse(device.hasObject(By.descStartsWith("Note ")))
            screenshot("6a-by-tag")
            waitFor(By.text("A–Z")).click()
            waitFor(By.descStartsWith("Folder smoke")).click()
            waitFor(By.descStartsWith("Note "))
            screenshot("6a2-folder-open")
            waitFor(By.desc("Calendar view")).click()
            // Months are closed at first.
            waitFor(By.descStartsWith("Month "))
            assertFalse(device.hasObject(By.descStartsWith("Note ")))
            screenshot("6b0-calendar-closed")
            waitFor(By.desc("Expand all")).click()
            waitFor(By.descStartsWith("Note "))
            waitFor(By.desc("Collapse all")).click()
            assertTrue(device.wait(Until.gone(By.descStartsWith("Note ")), 5_000))
            waitFor(By.descStartsWith("Month ")).click()
            waitFor(By.descStartsWith("Note "))
            screenshot("6b-calendar-view")

            // Another background colour.
            waitFor(By.desc("Settings")).click()
            waitFor(By.text("Theme"))
            // The colours are at the end of the screen.
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20)
            SystemClock.sleep(1_000)
            waitFor(By.desc("Background Mint")).click()
            SystemClock.sleep(800)
            screenshot("6b2-background")
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Calendar view")).click()

            // Calendar: pick today, the notes stay, clear the dates.
            waitFor(By.desc("Filter by date")).click()
            waitFor(By.text("Apply"))
            waitFor(By.textStartsWith("Today,")).click()
            screenshot("6c-calendar")
            waitFor(By.text("Apply")).click()
            waitFor(By.desc("Clear dates"))
            waitFor(By.descStartsWith("Note "))
            screenshot("6d-date-filter")
            waitFor(By.desc("Clear dates")).click()

            // Filter by the tag and open the note. Only chosen tags are pinned above the list.
            assertFalse(device.hasObject(By.text("smoke")))
            waitFor(By.desc("Tags view")).click()
            waitFor(By.text("smoke")).click()
            waitFor(By.desc("Calendar view")).click()
            waitFor(By.text("smoke"))
            screenshot("6e-tag-filter")
            waitFor(By.descStartsWith("Note ")).click()
            waitFor(By.desc("Delete"))
            SystemClock.sleep(1_500)
            screenshot("7-player")
            waitFor(By.desc("Full screen")).click()
            assertTrue(device.wait(Until.gone(By.desc("Delete")), 5_000))
            screenshot("7b-full-screen")
            waitFor(By.desc("Exit full screen")).click()
            waitFor(By.desc("Choose mood")).click()
            waitFor(By.desc("More moods"))
            screenshot("7c-moods")
            waitFor(By.desc("More moods")).click()
            waitFor(By.desc("Mood: grateful"))
            screenshot("7d-all-moods")
            waitFor(By.desc("Mood: grateful")).click()
            waitFor(By.text("\uD83D\uDE4F"))
            waitFor(By.desc("Back")).click()

            // Leaving the app in the middle of a recording must not lose it.
            startRecording()
            device.pressHome()
            SystemClock.sleep(3_000)
            // Same intent as a launcher tap, so the existing activity is resumed instead of a new one.
            device.executeShellCommand(
                "am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
                    "-f 0x10200000 -n dev.videodiary/.MainActivity",
            )
            waitFor(By.text("Saved"))
            screenshot("8-saved-after-interruption")

            // The other look: every main screen, then back to Classic.
            waitFor(By.desc("Back")).click()
            chooseLook("Cockpit")
            waitFor(By.desc("Tags view")).click()
            waitFor(By.text("Search tags"))
            SystemClock.sleep(1_500)
            screenshot("9a-cockpit-tags")
            waitFor(By.desc("Calendar view")).click()
            waitFor(By.descStartsWith("Note "))
            screenshot("9b-cockpit-calendar")
            waitFor(By.desc("By tag view")).click()
            waitFor(By.descStartsWith("Folder smoke"))
            // The folder stayed open from the Classic look.
            waitFor(By.descStartsWith("Note "))
            screenshot("9c-cockpit-folders")
            waitFor(By.desc("Record")).click()
            waitFor(By.text("STANDBY"))
            waitFor(By.desc("Start recording")).clickWhenEnabled()
            waitFor(By.desc("Stop recording"))
            waitFor(By.textStartsWith("LOG "))
            waitFor(By.text("FRONT CAM"))
            SystemClock.sleep(3_000)
            screenshot("9d-cockpit-record")
            waitFor(By.desc("Pause recording")).click()
            waitFor(By.text("PAUSED"))
            waitFor(By.desc("Resume recording")).click()
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            waitFor(By.desc("Back")).click()
            chooseLook("Classic")
            waitFor(By.desc("Record"))
        }
    }

    /** The widget and the app shortcut send this intent: the recording starts without a further tap. */
    @Test
    fun recordActionStartsRecording() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION_RECORD)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitFor(By.desc("Stop recording"))
            // A recording stopped before the camera delivered a frame is not saved.
            SystemClock.sleep(3_000)
            waitFor(By.desc("Stop recording")).click()
            // The recording is removed again, so that the other test still starts with an empty list.
            waitFor(By.desc("Delete")).click()
            waitFor(By.text("Delete")).click()
            waitFor(By.desc("Record"))
        }
    }

    /** The second camera is switched on in the middle of a recording, and its window is dragged. */
    @Test
    fun switchesTheSecondCameraOnWhileRecording() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION_RECORD)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitFor(By.desc("Stop recording"))
            SystemClock.sleep(3_000)
            screenshot("10a-one-camera")
            waitFor(By.desc("Two cameras")).click()
            waitFor(By.text("2 CAM ON"))
            // The same recording goes on.
            waitFor(By.desc("Stop recording"))
            assertFalse(device.hasObject(By.desc("Switch camera")))
            SystemClock.sleep(2_000)
            screenshot("10b-two-cameras")
            // A tap on the small window swaps the two pictures; the recording goes on.
            doubleTap(waitFor(By.desc("Small picture")).visibleCenter)
            SystemClock.sleep(2_000)
            waitFor(By.desc("Stop recording"))
            screenshot("10b2-swapped")
            doubleTap(waitFor(By.desc("Small picture")).visibleCenter)
            SystemClock.sleep(1_000)
            val window = waitFor(By.desc("Small picture")).visibleCenter
            device.swipe(window.x, window.y, device.displayWidth / 4, device.displayHeight / 3, 40)
            SystemClock.sleep(2_000)
            screenshot("10c-window-moved")
            waitFor(By.desc("Stop recording")).click()
            waitFor(By.text("Saved"))
            SystemClock.sleep(1_500)
            // Frames of the file: from its start with one camera, and from its end with the moved window.
            waitFor(By.desc("Play")).click()
            SystemClock.sleep(1_500)
            screenshot("10d-file-start")
            SystemClock.sleep(12_000)
            screenshot("10e-file-end")
            deleteSaved()
            // Opened from the app, both cameras and the window are set up before anything is recorded.
            waitFor(By.desc("Record")).click()
            waitFor(By.text("2 CAM ON"))
            val placed = waitFor(By.desc("Small picture")).visibleCenter
            device.swipe(placed.x, placed.y, device.displayWidth * 3 / 4, device.displayHeight / 3, 40)
            SystemClock.sleep(2_000)
            assertFalse(device.hasObject(By.desc("Stop recording")))
            screenshot("10f-set-up-before-recording")
            waitFor(By.desc("Start recording")).clickWhenEnabled()
            waitFor(By.desc("Stop recording"))
            SystemClock.sleep(3_000)
            screenshot("10g-recording-after-set-up")
            waitFor(By.desc("Stop recording")).click()
            deleteSaved()
            // Back to one camera, so that the other tests start as usual.
            waitFor(By.desc("Record")).click()
            waitFor(By.desc("Two cameras")).click()
            waitFor(By.desc("Switch camera"))
            waitFor(By.desc("Back")).click()
            waitFor(By.desc("Record"))
        }
    }

    /** The record button is grey until the camera is open. */
    private fun UiObject2.clickWhenEnabled() {
        assertTrue(wait(Until.enabled(true), 30_000))
        click()
    }

    private fun deleteSaved() {
        waitFor(By.desc("Delete")).click()
        waitFor(By.text("Delete")).click()
        waitFor(By.desc("Record"))
    }

    /** Picks a look in the settings and returns to the list. */
    private fun chooseLook(name: String) {
        waitFor(By.desc("Settings")).click()
        waitFor(By.text("Quick recording"))
        // The looks are below the account and location sections.
        repeat(3) {
            if (!device.hasObject(By.desc("Look $name"))) {
                device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20)
                SystemClock.sleep(1_000)
            }
        }
        waitFor(By.desc("Look $name")).click()
        SystemClock.sleep(1_000)
        screenshot("9-settings-$name")
        waitFor(By.desc("Back")).click()
    }

    private fun startRecording() {
        // By default the camera only opens; the recording waits for the record button.
        waitFor(By.desc("Record")).click()
        waitFor(By.desc("Start recording")).clickWhenEnabled()
        waitFor(By.desc("Stop recording"))
        SystemClock.sleep(4_000)
    }

    private fun waitFor(selector: BySelector): UiObject2 {
        // The accessibility cache can keep the previous screen after an animated change of screens.
        val end = SystemClock.uptimeMillis() + 30_000L
        var found = device.wait(Until.findObject(selector), 3_000)
        while (found == null && SystemClock.uptimeMillis() < end) {
            if (Build.VERSION.SDK_INT >= 34) InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            found = device.wait(Until.findObject(selector), 2_000)
        }
        if (found == null) screenshot("failure")
        assertNotNull("Not found on screen: $selector", found)
        return found!!
    }

    /** Two taps with the timing of a finger; separate clicks of UiAutomator may be too far apart. */
    private fun doubleTap(point: Point) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun send(action: Int, downTime: Long) {
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, point.x.toFloat(), point.y.toFloat(), 0,
            )
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            automation.injectInputEvent(event, true)
            event.recycle()
        }
        repeat(2) {
            val down = SystemClock.uptimeMillis()
            send(MotionEvent.ACTION_DOWN, down)
            send(MotionEvent.ACTION_UP, down)
            SystemClock.sleep(100)
        }
    }

    private fun swipeUp() {
        device.swipe(500, 1700, 500, 900, 100)
        // A tap while the list still moves only stops it.
        Thread.sleep(2_000)
    }

    private fun screenshot(name: String) {
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "screens")
        dir.mkdirs()
        device.takeScreenshot(File(dir, "$name.png"))
    }
}
