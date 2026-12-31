package org.schabi.newpipe.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamErrorRetryPolicyTest {
    private val policy = StreamErrorRetryPolicy()

    @Test
    fun `gives up after the maximum number of retries at the same position`() {
        repeat(StreamErrorRetryPolicy.MAX_RETRIES) { assertTrue(policy.shouldRetry("a", 60_000)) }
        assertFalse(policy.shouldRetry("a", 60_000))
        assertFalse(policy.shouldRetry("a", 60_500))
    }

    @Test
    fun `retries again after playback progressed`() {
        repeat(StreamErrorRetryPolicy.MAX_RETRIES + 1) { policy.shouldRetry("a", 60_000) }
        assertTrue(policy.shouldRetry("a", 120_000))
    }

    @Test
    fun `retries again for another stream`() {
        repeat(StreamErrorRetryPolicy.MAX_RETRIES + 1) { policy.shouldRetry("a", 0) }
        assertTrue(policy.shouldRetry("b", 0))
    }

    @Test
    fun `retries again after a reset`() {
        repeat(StreamErrorRetryPolicy.MAX_RETRIES + 1) { policy.shouldRetry("a", 0) }
        policy.reset()
        assertTrue(policy.shouldRetry("a", 0))
    }
}
