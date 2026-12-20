package io.github.teamclouday.androidMic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun AddressField(label: String, value: String, placeholder: String, invalid: Boolean, error: String,
    keyboard: KeyboardType, onChange: (String) -> Unit) {
    val p = LocalMicPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MicType.label)
        Surface(color = p.surface, shape = MicShapes.field, border = if (invalid) BorderStroke(1.dp, p.error) else null) {
            BasicTextField(value, { onChange(it.trim()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = label; if (invalid) error(error) },
                textStyle = MicType.boardNote.copy(color = p.text), singleLine = true,
                cursorBrush = SolidColor(p.accent), keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                decorationBox = { input ->
                    Box(Modifier.padding(horizontal = 13.dp, vertical = 13.dp), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text(placeholder, style = MicType.boardNote, color = p.secondary)
                        input()
                    }
                })
        }
        if (invalid) Text(error, style = MicType.caption, color = p.error)
    }
}
