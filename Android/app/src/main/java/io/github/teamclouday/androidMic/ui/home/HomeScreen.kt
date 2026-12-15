package io.github.teamclouday.androidMic.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.Dialogs
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.ui.MainViewModel
import io.github.teamclouday.androidMic.ui.home.dialog.DialogEndpointId
import io.github.teamclouday.androidMic.ui.home.dialog.DialogIpPort
import kotlinx.coroutines.launch


@Composable
internal fun ConnectionLog(
    vm: MainViewModel,
    modifier: Modifier
) {
    Box(
        modifier = modifier
            .background(color = MaterialTheme.colorScheme.secondary)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        vm.cleanLog()
                    }
                )
            }
    )
    {
        Text(
            text = vm.textLog.value,
            color = MaterialTheme.colorScheme.onSecondary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .verticalScroll(ScrollState(Int.MAX_VALUE))
                .padding(15.dp)
        )
    }
}

@Composable
internal fun ConnectButton(
    vm: MainViewModel,
    modifier: Modifier,
    openAppSettings: () -> Unit
) {

    val dialogIpPortExpanded = rememberSaveable {
        mutableStateOf(false)
    }
    val dialogPortExpanded = rememberSaveable {
        mutableStateOf(false)
    }
    val dialogEndpointIdExpanded = rememberSaveable {
        mutableStateOf(false)
    }
    val dialogPermissionRationalExpanded = rememberSaveable {
        mutableStateOf(false)
    }

    val permissionResultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->

        val permsDeclined = perms.filter { !it.value }.map { it.key }.toList()

        if (permsDeclined.isNotEmpty()) {
            dialogPermissionRationalExpanded.value = true
            vm.showPermissionDialog(permsDeclined)
            return@rememberLauncherForActivityResult
        } else {
            dialogPermissionRationalExpanded.value = false
        }

        val dialog = vm.onConnectButton()

        if (dialog != null) {
            when (dialog) {
                Dialogs.IpPort -> {
                    dialogIpPortExpanded.value = true
                }

                Dialogs.Port -> {
                    dialogPortExpanded.value = true
                }

                Dialogs.EndpointId -> {
                    dialogEndpointIdExpanded.value = true
                }
            }
        }
    }

    DialogIpPort(vm = vm, expanded = dialogIpPortExpanded, portOnly = false)
    DialogIpPort(vm = vm, expanded = dialogPortExpanded, portOnly = true)
    DialogEndpointId(vm = vm, expanded = dialogEndpointIdExpanded)

    PermissionDialog(
        vm = vm,
        expanded = dialogPermissionRationalExpanded,
        onRequestPermissionAgain = {
            permissionResultLauncher.launch(vm.perms.toTypedArray())
        },
        openAppSettings = openAppSettings
    )


    val onClick: () -> Unit = {
        val perms = getRecordAudioPermission()
        when (vm.prefs.mode.getBlocking()) {
            Mode.WIFI -> perms.addAll(getWifiPermission())
            Mode.USB -> perms.addAll(getUsbPermission())
            else -> Unit
        }
        permissionResultLauncher.launch(perms.toTypedArray())
    }
    val connected = vm.isStreamStarted.value
    val label = stringResource(if (connected) R.string.disconnect else R.string.connect)
    val enabled = vm.isButtonConnectClickable.value
    if (connected) {
        OutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(13.dp)) {
            Text(label)
        }
    } else {
        Button(onClick, modifier.heightIn(min = 52.dp), enabled = enabled, shape = RoundedCornerShape(13.dp)) {
            Text(label)
        }
    }
}
