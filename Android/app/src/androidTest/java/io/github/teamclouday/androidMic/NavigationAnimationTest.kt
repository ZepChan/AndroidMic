package io.github.teamclouday.androidMic

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.teamclouday.androidMic.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class NavigationAnimationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun returningHomeKeepsSettingsInFrontAfterEachParameterPage() = runBlocking {
        val prefs = AndroidMicApp.appModule.appPreferences
        val originalTheme = prefs.theme.get()
        try {
            for (theme in listOf(Themes.Light, Themes.Dark)) {
                prefs.theme.update(theme)
                compose.waitForIdle()
                // Direct return is the control; visiting a parameter must not change pop layering.
                for (parameter in listOf(null, "采样率", "通道数量", "音频格式", "音频来源")) {
                    compose.onNodeWithContentDescription("设置").performClick()
                    compose.waitForIdle()
                    if (parameter != null) {
                        compose.onNodeWithText(parameter).performClick()
                        compose.waitForIdle()
                        compose.onNodeWithContentDescription("返回").performClick()
                        compose.waitForIdle()
                        compose.onNodeWithText("恢复默认录音参数").assertIsDisplayed()
                    }
                    val before = compose.onRoot().captureToImage()
                    val x = (before.width * .55f).toInt()
                    val y = (before.height * .85f).toInt()
                    val background = before.toPixelMap()[x, y]
                    compose.mainClock.autoAdvance = false
                    compose.onNodeWithContentDescription("返回").performClick()
                    compose.mainClock.advanceTimeBy(96)
                    val during = compose.onRoot().captureToImage()
                    val name = "navigation-${theme.name}-${parameter ?: "direct"}"
                    File(compose.activity.getExternalFilesDir(null), "$name.png").outputStream().use {
                        during.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    Log.i("NavigationAnimationTest", "$name: before=$background during=${during.toPixelMap()[x, y]}")
                    assertEquals("The exiting settings page must still cover the home page at 96ms ($name)",
                        background, during.toPixelMap()[x, y])
                    compose.mainClock.autoAdvance = true
                    compose.waitForIdle()
                    compose.onNodeWithText("AndroidMic").assertIsDisplayed()
                }
            }
        } finally {
            compose.mainClock.autoAdvance = true
            prefs.theme.update(originalTheme)
        }
    }
}
