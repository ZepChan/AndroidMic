package io.github.teamclouday.androidMic.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.theme.*

private fun ConnectionFailure.title() = when (this) {
    ConnectionFailure.Refused -> "连接被拒绝"
    ConnectionFailure.Timeout -> "连接超时"
    ConnectionFailure.Offline -> "手机未连接 Wi-Fi"
    ConnectionFailure.Address -> "连接设置有误"
    ConnectionFailure.Response -> "接收端响应异常"
    ConnectionFailure.Accessory -> "USB 配件未就绪"
}
private fun ConnectionFailure.help() = when (this) {
    ConnectionFailure.Refused -> "请打开电脑接收端，并核对端口。"
    ConnectionFailure.Timeout -> "请检查是否在同一 Wi-Fi，并核对 IP 和端口。"
    ConnectionFailure.Offline -> "请连接与电脑相同的 Wi-Fi，再重试。"
    ConnectionFailure.Address -> "请检查电脑的 IP 地址和端口。"
    ConnectionFailure.Response -> "请检查 IP、端口和电脑接收端。"
    ConnectionFailure.Accessory -> "请在电脑接收端启动 USB 串口，并允许手机上的配件授权。"
}

@Composable
internal fun StatusCard(phase: SessionPhase, muted: Boolean, error: ConnectionFailure?, level: State<Float?>) {
    val p = LocalMicPalette.current
    val live = phase == SessionPhase.Live
    val busy = phase == SessionPhase.Connecting || phase == SessionPhase.Reconnecting
    val failure = error.takeIf { phase == SessionPhase.Failed }
    val title = failure?.title() ?: when { phase == SessionPhase.Reconnecting -> "正在重新连接"; busy -> "正在连接电脑"; live && muted -> "已静音"; live -> "正在收音"; else -> "麦克风待连接" }
    val titleOpacity = remember(title) { Animatable(.45f) }
    LaunchedEffect(title) { titleOpacity.animateTo(1f, tween(MicMotion.status)) }
    val tone = if (failure != null || phase == SessionPhase.Reconnecting) p.warning else if (live || busy) p.homeAccent else p.homeSecondary
    Surface(color = p.homeSurface, shape = MicShapes.card) {
        Column(Modifier.fillMaxWidth().heightIn(min = 219.dp).padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(8.dp).background(if (live) p.homeAction else tone, CircleShape))
                Text(when { failure != null -> "连接失败"; phase == SessionPhase.Reconnecting -> "连接中断"; busy -> "连接中"; live -> "已连接"; else -> "未连接" }, style = MicType.compactCaption, color = tone)
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(title, Modifier.graphicsLayer {
                    alpha = titleOpacity.value
                    translationY = (1f - titleOpacity.value) / .55f * 3.dp.toPx()
                },
                    style = MicType.statusTitle, color = p.homeText)
                Text(failure?.help() ?: when { busy -> "等待接收端响应，可随时取消。"; live && muted -> "已暂停向电脑发送声音。"; live -> "对着手机说话。"; else -> "连接电脑后开始收音" }, style = MicType.body, color = p.homeSecondary)
            }
            MicrophoneMeter(if (live && !muted) level.value else null)
        }
    }
}
