package io.github.teamclouday.androidMic

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.MainActivity
import io.github.teamclouday.androidMic.ui.home.MicrophoneMeter
import io.github.teamclouday.androidMic.ui.theme.AndroidMicTheme
import io.github.teamclouday.androidMic.ui.theme.MicPalette
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = AndroidMicApp::class, qualifiers = "zh-rCN-w360dp-h800dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MicrophoneMeterTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()
    private val decibels = mutableStateOf<Float?>(null)
    private val width = mutableStateOf(300)
    private val light = mutableStateOf(false)
    private val palette get() = MicPalette(!light.value)

    private fun showMeter() {
        compose.onNodeWithText("AndroidMic").assertExists()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            compose.activity.setContent {
                AndroidMicTheme(if (light.value) Themes.Light else Themes.Dark, dynamicColor = false) {
                    Column(Modifier.width(width.value.dp).background(palette.homeSurface)) {
                        MicrophoneMeter(decibels.value)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
    }

    private fun input(value: Float?, elapsed: Long = 300) {
        compose.runOnIdle { decibels.value = value }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(elapsed)
        compose.waitForIdle()
    }

    private fun image(): Bitmap {
        val bounds = compose.onNodeWithContentDescription("麦克风电平").fetchSemanticsNode().boundsInWindow
        lateinit var image: Bitmap
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val window = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(window))
            image = Bitmap.createBitmap(window, bounds.left.toInt(), bounds.top.toInt(), bounds.width.toInt(), bounds.height.toInt())
        }
        return image
    }

    private fun bars(image: Bitmap): List<IntRange> {
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (x in 0..image.width) {
            val filled = x < image.width && image.getPixel(x, image.height / 2) != palette.homeSurface.toArgb()
            if (filled && start < 0) start = x
            if (!filled && start >= 0) {
                runs.add(start until x)
                start = -1
            }
        }
        return runs
    }

    private fun height(image: Bitmap, bar: IntRange): Int {
        val x = (bar.first + bar.last) / 2
        return (0 until image.height).count { image.getPixel(x, it) != palette.homeSurface.toArgb() }
    }

    @Test
    fun fullScaleRetainsTheOriginalNineteenBarSymmetricContourInBothThemes() {
        showMeter()
        input(0f)
        for (isLight in listOf(false, true)) {
            for (w in listOf(300, 319)) {
                compose.runOnIdle { width.value = w; light.value = isLight }
                compose.waitForIdle()
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                val image = image()
                val bars = bars(image)
                assertEquals(w, image.width)
                assertEquals(56, image.height)
                assertEquals(19, bars.size)
                assertEquals(56, height(image, bars[9]))
                assertEquals(18f, height(image, bars[0]).toFloat(), 1f)
                for (index in 0 until 9) {
                    assertEquals(height(image, bars[index]), height(image, bars[18 - index]))
                }
                bars.forEach { assertEquals(palette.accent.toArgb(), image.getPixel((it.first + it.last) / 2, 28)) }
            }
        }
    }

    @Test
    fun inputLightsMoreCentralColumnsInsteadOfScalingTheWholeContour() {
        showMeter()
        for ((db, litCount) in listOf(-70f to 0, -57.1f to 0, -56.9f to 1,
            -48f to 3, -30f to 9, -6f to 17, 0f to 19, 12f to 19)) {
            input(db, elapsed = 0)
            val image = image()
            val bars = bars(image)
            assertEquals(19, bars.size)
            val lit = bars.mapIndexedNotNull { index, bar ->
                if (image.getPixel((bar.first + bar.last) / 2, 28) == palette.accent.toArgb()) index else null
            }
            assertEquals("Input $db", litCount, lit.size)
            if (litCount > 0) {
                assertEquals(9 - litCount / 2, lit.first())
                assertEquals(9 + litCount / 2, lit.last())
                assertEquals(56, height(image, bars[9]))
            }
        }
    }

    @Test
    fun silenceAndMissingInputImmediatelyClearTheMeterAndConstantInputStaysStill() {
        showMeter()
        for (silent in listOf(-60f, null)) {
            input(0f, elapsed = 0)
            input(silent, elapsed = 0)
            val quiet = image()
            val bars = bars(quiet)
            assertEquals(19, bars.size)
            assertTrue(bars.all { height(quiet, it) <= 6 })
            bars.forEach { assertEquals(palette.selected.toArgb(), quiet.getPixel((it.first + it.last) / 2, 28)) }
            compose.mainClock.advanceTimeBy(1000)
            assertTrue(quiet.sameAs(image()))
        }
        input(-30f)
        val resumed = image()
        assertEquals(56, height(resumed, bars(resumed)[9]))
        compose.mainClock.advanceTimeBy(1300)
        assertTrue(resumed.sameAs(image()))
    }
}
