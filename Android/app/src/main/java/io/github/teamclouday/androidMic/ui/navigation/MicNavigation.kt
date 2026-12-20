package io.github.teamclouday.androidMic.ui.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.theme.*

internal enum class MicPage(val title: String) {
    Home("AndroidMic"), Setup("添加电脑"), Settings("设置"), Log("连接日志"),
    Rate("采样率"), Channels("通道数量"), Format("音频格式"), Source("音频来源");

    val depth get() = when (this) {
        Home -> 0
        Rate, Channels, Format, Source -> 2
        else -> 1
    }
    val settings get() = this == Settings || depth == 2
}

@Composable
internal fun MicNavigation(
    page: MicPage, busy: Boolean, hasLogs: Boolean, back: () -> Unit,
    settings: () -> Unit, clear: () -> Unit,
    content: @Composable ColumnScope.(MicPage) -> Unit,
) {
    val p = LocalMicPalette.current
    val pageTransition = updateTransition(page, label = "Page navigation")
    Box(Modifier.fillMaxSize()) {
        pageTransition.AnimatedContent(modifier = Modifier.fillMaxSize().clipToBounds(),
            transitionSpec = {
                val forward = targetState.depth >= initialState.depth
                val duration = if (forward) MicMotion.push else MicMotion.pop
                val easing = if (forward) MicMotion.pushEasing else MicMotion.popEasing
                (slideInHorizontally(tween(duration, easing = easing)) { if (forward) it else -(it * .26f).toInt() }
                    .togetherWith(slideOutHorizontally(tween(duration, easing = easing)) { if (forward) -(it * .26f).toInt() else it }))
                    // AnimatedContent retains the entering z-index for the page's later exit.
                    .apply { targetContentZIndex = targetState.depth.toFloat() }.using(null)
            }) { currentPage ->
                val shade by pageTransition.animateFloat(transitionSpec = {
                    tween(if (targetState.depth >= initialState.depth) MicMotion.push else MicMotion.pop,
                        easing = if (targetState.depth >= initialState.depth) MicMotion.pushEasing else MicMotion.popEasing)
                }, label = "Page shade") { if (it.depth > currentPage.depth) .48f else 0f }
                val radius by pageTransition.animateDp(transitionSpec = {
                    tween(if (targetState.depth >= initialState.depth) MicMotion.push else MicMotion.pop,
                        easing = if (targetState.depth >= initialState.depth) MicMotion.pushEasing else MicMotion.popEasing)
                }, label = "Page corner") { if (it.depth < currentPage.depth) 30.dp else 0.dp }
                Surface(color = if (currentPage.settings) p.settings else p.screen, contentColor = p.text,
                    modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.RoundedCornerShape(radius))
                        .drawWithContent { drawContent(); drawRect(Color.Black.copy(alpha = shade)) }) {
                    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                        .padding(bottom = MicSpacing.screen)) {
                        MicToolbar(currentPage, busy, hasLogs, back, settings, clear)
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.weight(1f).padding(horizontal = MicSpacing.screen)) {
                            content(currentPage)
                        }
                    }
                }
        }
        if (pageTransition.isRunning) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
}

@Composable
private fun MicToolbar(page: MicPage, busy: Boolean, hasLogs: Boolean, back: () -> Unit,
    settings: () -> Unit, clear: () -> Unit) {
    val p = LocalMicPalette.current
    Row(Modifier.fillMaxWidth().height(if (page == MicPage.Home) MicSpacing.homeToolbar else MicSpacing.toolbar)
        .padding(start = if (page == MicPage.Home) 16.dp else 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (page != MicPage.Home) {
            Box(Modifier.size(56.dp).clickable(role = Role.Button, onClickLabel = "返回", onClick = back)
                .semantics { contentDescription = "返回" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(16.dp)) {
                    val scale = size.width / 16f
                    val path = Path().apply { moveTo(10 * scale, 3 * scale); lineTo(5 * scale, 8 * scale); lineTo(10 * scale, 13 * scale) }
                    drawPath(path, p.text, style = Stroke(1.8f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Text(page.title, Modifier.weight(1f), style = if (page == MicPage.Home) MicType.homeTitle else MicType.pageTitle,
            color = if (page == MicPage.Home) p.homeText else p.text)
        if (page == MicPage.Home) {
            Box(Modifier.size(56.dp).clickable(enabled = !busy, role = Role.Button, onClick = settings), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.size(50.dp, 44.dp).background(p.homeSurface, MicShapes.field), contentAlignment = Alignment.Center) {
                    Text("设置", style = MicType.label, color = if (busy) p.homeSecondary else p.homeText)
                }
            }
        } else if (page == MicPage.Log) {
            Box(Modifier.size(56.dp).clickable(enabled = hasLogs, role = Role.Button, onClick = clear), contentAlignment = Alignment.Center) {
                Text("清空", style = MicType.setting.copy(fontWeight = FontWeight.SemiBold), color = if (hasLogs) p.accent else p.secondary.copy(alpha = .5f))
            }
        }
    }
}
