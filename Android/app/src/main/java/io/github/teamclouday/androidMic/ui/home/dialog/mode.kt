package io.github.teamclouday.androidMic.ui.home.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.Mode
import io.github.teamclouday.androidMic.R
import io.github.teamclouday.androidMic.ui.MainViewModel

@Composable
internal fun Mode.transportName(): String = when (this) {
    Mode.WIFI -> "Wi-Fi TCP"
    Mode.UDP -> "Wi-Fi UDP"
    Mode.USB -> stringResource(R.string.mic_transport_usb_serial)
    Mode.ADB -> "USB ADB"
    Mode.QUIC -> "QUIC"
}

@Composable
fun DialogMode(vm: MainViewModel, expanded: MutableState<Boolean>) {
    if (!expanded.value) return

    val current = vm.prefs.mode.getAsState().value
    val dismiss = { expanded.value = false }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.mic_transport_title)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                for (mode in Mode.entries) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                            selected = mode == current,
                            role = Role.RadioButton,
                            onClick = {
                                vm.setMode(mode)
                                dismiss()
                            }
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = mode == current, onClick = null)
                        Text(mode.transportName(), Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = dismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}
