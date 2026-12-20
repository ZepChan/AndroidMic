package io.github.teamclouday.androidMic.ui

import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import org.json.JSONArray

data class ConnectionEvent(val time: Long, val kind: String, val message: String)

data class ConnectionUiState(
    val phase: SessionPhase = SessionPhase.Idle,
    val failure: ConnectionFailure? = null,
    val serviceReady: Boolean = false,
    val stopping: Boolean = false,
    val isMuted: Boolean = false,
    val micLevelDb: Float? = null,
    val events: List<ConnectionEvent> = emptyList(),
) {
    val busy get() = phase == SessionPhase.Connecting || phase == SessionPhase.Reconnecting
    val live get() = phase == SessionPhase.Live
    val active get() = live || busy
    val canStart get() = serviceReady && !active && !stopping
    val canStop get() = serviceReady && active && !stopping
    val canMute get() = canStop && live
    val canConfigure get() = canStart || (live && canStop)

    // Unbinding the activity does not end the background session.
    internal fun detached() = copy(serviceReady = false, stopping = false, micLevelDb = null)

    // A service reply can contain just a meter sample, a log, or a phase change.
    internal fun receive(data: ResponseData): ConnectionUiState {
        val reported = data.phase ?: when (data.isConnected) {
            true -> SessionPhase.Live
            false -> SessionPhase.Idle
            null -> phase
        }
        val ready = serviceReady || data.isConnected != null
        val pendingStop = stopping && reported != SessionPhase.Idle && reported != SessionPhase.Failed
        val next = if (pendingStop) phase else reported
        val muted = (next == SessionPhase.Live || next == SessionPhase.Reconnecting) &&
            (data.isMuted ?: isMuted)
        return copy(
            phase = next,
            serviceReady = ready,
            stopping = pendingStop,
            failure = if (next == SessionPhase.Failed) data.failure ?: failure else null,
            isMuted = muted,
            micLevelDb = if (ready && next == SessionPhase.Live && !muted && !pendingStop)
                data.micLevelDb ?: micLevelDb else null,
            events = data.events?.let(::parseEvents) ?: events,
        )
    }
}

private fun parseEvents(json: String): List<ConnectionEvent> {
    val array = JSONArray(json)
    return List(array.length()) { index ->
        val item = array.getJSONObject(index)
        ConnectionEvent(item.getLong("time"), item.getString("kind"), item.getString("message"))
    }
}
