package io.github.teamclouday.androidMic

import io.github.teamclouday.androidMic.domain.ConnectionFailure
import io.github.teamclouday.androidMic.domain.service.*
import org.junit.Assert.*
import org.junit.Test

class SessionStateTest {
    @Test
    fun stoppingDuringReconnectOnlyReportsTimeoutWhenRetriesExhausted() {
        val reconnecting = SessionState(SessionPhase.Reconnecting, muted = true)
        assertEquals(true, reconnecting.response().isConnected)
        val stopped = reconnecting.stopped(StopReason.User).response()
        assertEquals(SessionPhase.Idle, stopped.phase)
        assertNull(stopped.failure)
        assertEquals(false, stopped.isMuted)
        assertEquals(false, stopped.isConnected)

        val exhausted = reconnecting.stopped(StopReason.RetryExhausted).response()
        assertEquals(SessionPhase.Failed, exhausted.phase)
        assertEquals(ConnectionFailure.Timeout, exhausted.failure)
        assertEquals(false, exhausted.isConnected)
    }
}
