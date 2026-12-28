package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileStatusTest {

    @Test
    fun followsSharingState() {
        assertEquals(TileStatus.OFF, tileStatus(ShareStatus.STOPPED))
        assertEquals(TileStatus.STARTING, tileStatus(ShareStatus.STARTING))
        assertEquals(TileStatus.SHARING, tileStatus(ShareStatus.RUNNING))
        assertEquals(TileStatus.ERROR, tileStatus(ShareStatus.ERROR))
    }

    @Test
    fun onlyStartingAndSharingAreActive() {
        assertTrue(TileStatus.STARTING.isActive)
        assertTrue(TileStatus.SHARING.isActive)
        assertFalse(TileStatus.OFF.isActive)
        assertFalse(TileStatus.ERROR.isActive)
    }
}
