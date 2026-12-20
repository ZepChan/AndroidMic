package io.github.teamclouday.androidMic.domain.service

import io.github.teamclouday.androidMic.domain.ConnectionFailure
internal enum class StopReason(val failure: ConnectionFailure?) {
    User(null),
    RetryExhausted(ConnectionFailure.Timeout),
    AccessoryLost(ConnectionFailure.Accessory),
    TransportLost(ConnectionFailure.Response),
}

internal data class SessionState(
    val phase: SessionPhase = SessionPhase.Idle,
    val muted: Boolean = false,
    val failure: ConnectionFailure? = null,
) {
    val streaming get() = phase == SessionPhase.Live || phase == SessionPhase.Reconnecting

    fun stopped(reason: StopReason) = if (reason == StopReason.User) SessionState()
        else SessionState(SessionPhase.Failed, failure = reason.failure)

    fun response(message: String? = null) = ResponseData(
        phase = phase, failure = failure, isConnected = streaming, isMuted = muted, msg = message,
    )
}
