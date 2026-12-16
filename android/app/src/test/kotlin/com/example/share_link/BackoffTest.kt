package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Test

class BackoffTest {

    @Test
    fun reconnectDelay_backsOffThenCaps() {
        assertEquals(2_000L, reconnectDelayMs(1))
        assertEquals(4_000L, reconnectDelayMs(2))
        assertEquals(8_000L, reconnectDelayMs(3))
        assertEquals(16_000L, reconnectDelayMs(4))
        assertEquals(30_000L, reconnectDelayMs(5))
        assertEquals(30_000L, reconnectDelayMs(50))
        assertEquals(2_000L, reconnectDelayMs(0))
    }
}
