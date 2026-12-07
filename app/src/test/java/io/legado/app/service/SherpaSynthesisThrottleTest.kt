package io.legado.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaSynthesisThrottleTest {
    @Test
    fun `allows synthesizing current and bounded lookahead cues while playing`() {
        assertFalse(shouldThrottleLocalSherpaSynthesis(targetIndex = 2, currentIndex = 2, isPaused = false, lookahead = 3))
        assertFalse(shouldThrottleLocalSherpaSynthesis(targetIndex = 5, currentIndex = 2, isPaused = false, lookahead = 3))
    }

    @Test
    fun `throttles cues beyond lookahead window until playback advances`() {
        assertTrue(shouldThrottleLocalSherpaSynthesis(targetIndex = 6, currentIndex = 2, isPaused = false, lookahead = 3))
        assertFalse(shouldThrottleLocalSherpaSynthesis(targetIndex = 6, currentIndex = 3, isPaused = false, lookahead = 3))
    }

    @Test
    fun `does not throttle loop when paused so pause exit check runs immediately`() {
        assertFalse(shouldThrottleLocalSherpaSynthesis(targetIndex = 20, currentIndex = 0, isPaused = true, lookahead = 3))
    }
}
