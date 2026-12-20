package io.github.teamclouday.androidMic.ui.settings

import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.teamclouday.androidMic.*
import io.github.teamclouday.androidMic.ui.components.ChoiceRow
import io.github.teamclouday.androidMic.ui.theme.*

@Composable
internal fun ThemeSheet(theme: Themes, onSelect: (Themes) -> Unit, visible: Boolean, onDismiss: () -> Unit) {
    val p = LocalMicPalette.current
    val visibility = remember { MutableTransitionState(false) }
    val sheetOffset = with(LocalDensity.current) { 22.dp.roundToPx() }
    visibility.targetState = visible
    if (!visibility.currentState && !visibility.targetState) return
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f); window?.setWindowAnimations(0) }
        AnimatedVisibility(visibleState = visibility, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) {
        Box(Modifier.fillMaxSize().background(p.scrim).clickable(onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp).padding(bottom = 24.dp), contentAlignment = Alignment.BottomCenter) {
            Surface(color = p.sheet, shape = MicShapes.sheet, modifier = Modifier.fillMaxWidth()
                .animateEnterExit(enter = slideInVertically(tween(MicMotion.sheet, easing = MicMotion.sheetEasing)) { sheetOffset },
                    exit = slideOutVertically(tween(150)) { sheetOffset })
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 12.dp)) {
                    Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = Alignment.Center) { Text("主题", style = MicType.sheetTitle) }
                    Column(Modifier.selectableGroup()) {
                        listOf(Themes.System, Themes.Light, Themes.Dark).forEachIndexed { index, option ->
                            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = p.divider)
                            ChoiceRow(option.label(), theme == option, ring = true) { onSelect(option); onDismiss() }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(46.dp).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        Text("取消", style = MicType.button, color = p.accent)
                    }
                }
            }
        }
        }
    }
}
