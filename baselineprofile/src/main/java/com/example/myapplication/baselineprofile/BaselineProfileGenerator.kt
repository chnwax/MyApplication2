package com.example.myapplication.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates a baseline profile by launching the app and scrolling the home feed,
 * so the Compose list/scroll + image-binding code paths get AOT-compiled at install.
 *
 * Produces app/src/main/baseline-prof.txt via:
 *   ./gradlew :app:generateReleaseBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "com.example.myapplication") {
        pressHome()
        startActivityAndWait()

        // Let the splash resolve and the first home content draw.
        device.waitForIdle()

        // Scroll the feed up and down to capture the menu scroll paths.
        val cx = device.displayWidth / 2
        repeat(3) {
            device.swipe(cx, device.displayHeight * 3 / 4, cx, device.displayHeight / 4, 12)
            device.waitForIdle()
        }
        repeat(3) {
            device.swipe(cx, device.displayHeight / 4, cx, device.displayHeight * 3 / 4, 12)
            device.waitForIdle()
        }
    }
}
