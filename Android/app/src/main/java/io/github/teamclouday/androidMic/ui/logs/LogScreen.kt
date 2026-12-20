package io.github.teamclouday.androidMic.ui.logs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.ui.ConnectionEvent
import io.github.teamclouday.androidMic.ui.components.Segments
import io.github.teamclouday.androidMic.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun HomeLog(events: List<ConnectionEvent>, open: () -> Unit) {
    val p = LocalMicPalette.current
    Surface(onClick = open, color = p.homeSurface, shape = MicShapes.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("连接日志 ›", Modifier.weight(1f).heightIn(min = 42.dp).wrapContentHeight(), style = MicType.logTitle, color = p.homeText)
            }
            EventList(events.take(3), false)
        }
    }
}

@Composable
internal fun ColumnScope.LogScreen(events: List<ConnectionEvent>, issues: Boolean, onFilter: (Boolean) -> Unit) {
    val p = LocalMicPalette.current
    val filtered = events.filter { !issues || it.kind != "信息" }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Segments(listOf("全部事件", "警告与错误"), if (issues) 1 else 0) { onFilter(it == 1) }
        Surface(color = p.surface, shape = MicShapes.card) {
            if (filtered.isEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 35.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(if (issues) "✓" else "—", style = MicType.pageTitle, color = p.accent)
                Text(if (issues) "暂无警告或错误" else "暂无连接事件", style = MicType.cardTitle)
                Text(if (issues) "这个筛选下没有需要处理的事件。" else "连接电脑后，这里会显示连接和收音事件。", style = MicType.body, color = p.secondary)
            } else Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) { EventList(filtered, issues) }
        }
        Text("${filtered.size} 条事件", style = MicType.caption, color = p.secondary)
    }
}

@Composable
private fun EventList(events: List<ConnectionEvent>, issues: Boolean) {
    val p = LocalMicPalette.current
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { SimpleDateFormat("MM-dd HH:mm:ss", locale) }
    if (events.isEmpty()) Text(if (issues) "暂无警告或错误" else "暂无连接事件", Modifier.padding(vertical = 10.dp), style = MicType.body, color = p.secondary)
    events.forEachIndexed { index, event ->
        if (index > 0) HorizontalDivider(color = p.divider)
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("● ${event.kind}", style = MicType.smallLabel, color = when (event.kind) { "错误" -> p.error; "警告" -> p.warning; else -> p.accent })
                Text(dateFormat.format(Date(event.time)), style = MicType.caption, color = p.secondary)
            }
            Text(event.message, style = MicType.body, color = p.text)
        }
    }
}
