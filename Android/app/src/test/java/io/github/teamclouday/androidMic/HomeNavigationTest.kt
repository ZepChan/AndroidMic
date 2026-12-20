package io.github.teamclouday.androidMic

import android.content.ComponentName
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import io.github.teamclouday.androidMic.domain.service.CommandData
import kotlinx.coroutines.runBlocking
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
    private val actions = mutableListOf<CommandData>()
    private var servicePhase = SessionPhase.Live

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            val app = RuntimeEnvironment.getApplication() as AndroidMicApp
            runBlocking { AndroidMicApp.appModule.appPreferences.saveComputer(Mode.WIFI, "192.168.1.8", "54345", "") }
            val service = Messenger(Handler(Looper.getMainLooper()) { message ->
                if (message.what in listOf(Command.StartStream.ordinal, Command.StopStream.ordinal, Command.RestartStream.ordinal))
                    actions.add(CommandData.fromMessage(message))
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
    fun editingLiveTargetOnlySwitchesAfterConfirmation() {
        val app = RuntimeEnvironment.getApplication() as AndroidMicApp
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.POST_NOTIFICATIONS)
        compose.onNodeWithText("连接目标").performScrollTo().performClick()
        compose.onNodeWithText("重新连接").assertIsDisplayed()
        compose.onNodeWithContentDescription("端口").performTextReplacement("55555")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("192.168.1.8:54345").assertIsDisplayed()
        assertTrue(actions.isEmpty())
        compose.onNodeWithText("连接目标").performScrollTo().performClick()
        compose.onNodeWithText("54345").assertExists()
        compose.onNodeWithContentDescription("端口").performTextReplacement("54346")
        compose.onNodeWithText("重新连接").assertIsEnabled().performClick()
        compose.waitForIdle()
        compose.waitUntil(3000) {
            shadowOf(Looper.getMainLooper()).idle()
            actions.isNotEmpty()
        }
        assertEquals(Command.RestartStream, actions.single().command)
        assertEquals(54346, actions.single().port)
    }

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
        compose.onNodeWithContentDescription("设置").performClick()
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
