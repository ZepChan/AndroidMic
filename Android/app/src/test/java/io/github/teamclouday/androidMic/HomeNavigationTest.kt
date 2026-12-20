package io.github.teamclouday.androidMic

import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.os.Messenger
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import io.github.teamclouday.androidMic.domain.service.Command
import io.github.teamclouday.androidMic.domain.service.ForegroundService
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = AndroidMicApp::class)
@LooperMode(LooperMode.Mode.PAUSED)
class HomeNavigationTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private var servicePhase = SessionPhase.Live

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication() as AndroidMicApp
            val service = Messenger(Handler(Looper.getMainLooper()) { message ->
                when (message.what) {
                    Command.StopStream.ordinal -> servicePhase = SessionPhase.Idle
                    Command.GetStatus.ordinal -> message.replyTo.send(
                        ResponseData(isConnected = servicePhase == SessionPhase.Live, phase = servicePhase).toResponseMsg()
                    )
                }
                true
            })
            shadowOf(app).setComponentNameAndServiceForBindService(
                ComponentName(app, ForegroundService::class.java), service.binder
            )
        }
    }).around(compose)

    @Test
    fun homeBackBackgroundsEvenANonRootActivityAndKeepsLiveSessionOnReturn() {
        compose.onNodeWithText("AndroidMic").assertIsDisplayed()
        compose.runOnIdle {
            shadowOf(compose.activity).setIsTaskRoot(false)
            assertEquals(SessionPhase.Live, compose.activity.vm.connection.value.phase)
            compose.activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(shadowOf(compose.activity).isTaskMovedToBack)
            assertFalse(compose.activity.isFinishing)
        }

        // Robolectric records moveTaskToBack but does not run the system task manager.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.runOnIdle {
            assertEquals(SessionPhase.Live, compose.activity.vm.connection.value.phase)
            assertTrue(compose.activity.vm.connection.value.live)
            assertTrue(compose.activity.vm.connection.value.serviceReady)
        }
    }

    @Test
    fun systemBackClosesThemeThenReturnsThroughSettingsBeforeBackgroundingHome() {
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("主题").performScrollTo().performClick()
        compose.onNodeWithText("取消").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("取消").assertDoesNotExist()
        compose.onNodeWithText("恢复默认录音参数").assertIsDisplayed()
        compose.runOnIdle { assertFalse(shadowOf(compose.activity).isTaskMovedToBack) }

        for (parameter in listOf("采样率", "通道数量", "音频格式", "音频来源")) {
            compose.onNodeWithText(parameter).performScrollTo().performClick()
            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("恢复默认录音参数").assertIsDisplayed()
            compose.runOnIdle { assertFalse(shadowOf(compose.activity).isTaskMovedToBack) }
        }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("AndroidMic").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(shadowOf(compose.activity).isTaskMovedToBack)
            shadowOf(compose.activity).setIsTaskRoot(true)
            compose.activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(shadowOf(compose.activity).isTaskMovedToBack)
            assertFalse(compose.activity.isFinishing)
        }
    }
}
