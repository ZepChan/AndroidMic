package io.github.teamclouday.androidMic

import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.ResponseData
import io.github.teamclouday.androidMic.domain.service.SessionPhase
import io.github.teamclouday.androidMic.ui.ConnectionUiState
import org.junit.Assert.*
import org.junit.Test

class ConnectionUiStateTest {
    @Test
    fun cancellingHandshakeLocksCommandsUntilStopAcknowledged() {
        val connecting = ConnectionUiState().receive(
            ResponseData(phase = SessionPhase.Connecting, isConnected = false)
        )
        assertTrue(connecting.canStop)
        assertFalse(connecting.canStart)
        val pending = connecting.copy(stopping = true).receive(
            ResponseData(phase = SessionPhase.Live, isConnected = true, micLevelDb = -20f)
        )
        assertFalse(pending.live)
        assertFalse(pending.canStop)
        assertFalse(pending.canMute)
        assertNull(pending.micLevelDb)
        val idle = pending.receive(ResponseData(phase = SessionPhase.Idle, isConnected = false))
        assertTrue(idle.canStart)
        assertFalse(idle.stopping)
    }

    @Test
    fun muteClearsMeterAndUnmuteWaitsForFreshAudio() {
        val live = ConnectionUiState().receive(ResponseData(isConnected = true, micLevelDb = -15f))
        assertTrue(live.canMute)
        val muted = live.receive(ResponseData(isMuted = true))
        assertNull(muted.micLevelDb)
        val unmuted = muted.receive(ResponseData(micLevelDb = -8f)).receive(ResponseData(isMuted = false))
        assertNull(unmuted.micLevelDb)
        assertEquals(-12f, unmuted.receive(ResponseData(micLevelDb = -12f)).micLevelDb)
    }

    @Test
    fun phaseOnlyUpdatesPreserveReadinessAndClearPreviousFailure() {
        val failed = ConnectionUiState().receive(ResponseData(isConnected = false,
            phase = SessionPhase.Failed, failure = ConnectionFailure.Timeout))
        assertTrue(failed.canStart)
        val retry = failed.receive(ResponseData(phase = SessionPhase.Connecting))
        assertNull(retry.failure)
        assertTrue(retry.canStop)
        val detached = retry.detached()
        assertFalse(detached.canStop)
        assertFalse(detached.receive(ResponseData(phase = SessionPhase.Live)).canMute)
    }
}
