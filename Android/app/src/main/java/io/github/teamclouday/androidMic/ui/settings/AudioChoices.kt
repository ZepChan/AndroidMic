package io.github.teamclouday.androidMic.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.ui.components.ChoiceRow
import io.github.teamclouday.androidMic.ui.navigation.MicPage
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun ColumnScope.AudioChoices(parameters: RecordingParameters, page: MicPage, onSelect: (Int) -> Unit) {
    val p = LocalMicPalette.current
    val (rate, channels, format, source) = parameters
    val labels = when (page) {
        MicPage.Rate -> SampleRates.entries.map { it.label() }
        MicPage.Channels -> listOf("单声道", "立体声")
        MicPage.Format -> AudioFormat.entries.map { it.label() }
        else -> AudioSource.entries.map { it.label() }
    }
    val selected = when (page) { MicPage.Rate -> rate.ordinal; MicPage.Channels -> channels.ordinal; MicPage.Format -> format.ordinal; else -> source.ordinal }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Surface(color = p.sheet, shape = MicShapes.button) {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                labels.forEachIndexed { index, label ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = p.divider)
                    ChoiceRow(label, index == selected, if (page == MicPage.Source) sourceDescriptions[index] else null) {
                        onSelect(index)
                    }
                }
            }
        }
    }
}
