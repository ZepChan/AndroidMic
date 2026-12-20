package io.github.teamclouday.androidMic.ui

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import io.github.teamclouday.androidMic.AndroidMicApp
import io.github.teamclouday.androidMic.ui.home.CompactMicScreen
import io.github.teamclouday.androidMic.ui.home.openAppSettings
import io.github.teamclouday.androidMic.ui.theme.AndroidMicTheme

private const val TAG = "MainActivity"

class MainActivity : ComponentActivity() {

    val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")
        enableEdgeToEdge()

        setContent {
            val theme = vm.prefs.theme.getAsState().value
            AndroidMicTheme(
                theme = theme,
                dynamicColor = vm.prefs.dynamicColor.getAsState().value
            ) {
                val darkSystemBarIcons = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = darkSystemBarIcons
                    controller.isAppearanceLightNavigationBars = darkSystemBarIcons
                }

                CompactMicScreen(vm, openAppSettings = ::openAppSettings, onLeaveApp = { moveTaskToBack(true) })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG, "onStart")


        (application as AndroidMicApp).bindService(this) {
            vm.refreshAppVariables()
            vm.askForStatus()
        }
    }


    override fun onStop() {
        super.onStop()
        Log.d(TAG, "onStop")
        vm.clearServiceBinding()
        (application as AndroidMicApp).unBindService(this)
    }

}
