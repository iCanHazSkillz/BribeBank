package com.homeflixlab.bribebank.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Startup plus a kid's everyday path: connect to the server, sign in, then Today, Shop,
 * Activity and Me with a scroll each. Kids are the main users, so their screens are what the
 * profile precompiles. Server and account come from instrumentation arguments (never the repo).
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private val args = InstrumentationRegistry.getArguments()
    private val server = args.getString("bbServer") ?: "http://localhost:3040"
    private val user = requireNotNull(args.getString("bbUser")) { "pass -P...bbUser=<kid username>" }
    private val password = requireNotNull(args.getString("bbPassword")) { "pass -P...bbPassword=<password>" }

    @Test
    fun generate() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        device.executeShellCommand("pm grant $PACKAGE android.permission.POST_NOTIFICATIONS")
        pressHome()
        startActivityAndWait()

        device.signInIfNeeded()
        device.dismissIfShown("Not now") // the one-time fingerprint offer

        listOf("Today", "Shop", "Activity", "Me").forEach { tab ->
            device.findObject(By.text(tab))?.click()
            device.waitForIdle()
            device.findObject(By.scrollable(true))?.let { list ->
                list.setGestureMargin(device.displayWidth / 5)
                list.fling(Direction.DOWN)
                list.fling(Direction.UP)
            }
        }
    }

    private fun UiDevice.signInIfNeeded() {
        if (wait(Until.hasObject(By.text("Server address")), 4_000)) {
            findObject(By.clazz("android.widget.EditText")).text = server
            findObject(By.text("Connect")).click()
        }
        if (wait(Until.hasObject(By.text("Sign in")), 8_000)) {
            val fields = findObjects(By.clazz("android.widget.EditText"))
            fields[0].text = user
            fields[1].text = password
            findObject(By.text("Sign in")).click()
            wait(Until.hasObject(By.text("Today")), 15_000)
        }
    }

    private fun UiDevice.dismissIfShown(button: String) {
        if (wait(Until.hasObject(By.text(button)), 3_000)) findObject(By.text(button)).click()
    }

    private companion object {
        const val PACKAGE = "com.homeflixlab.bribebank"
    }
}
