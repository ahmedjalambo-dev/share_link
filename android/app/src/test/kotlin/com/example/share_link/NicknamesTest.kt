package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Test

class NicknamesTest {

    @Test
    fun capNicknames_keepsTheNewest() {
        val names = linkedMapOf("a" to "1", "b" to "2", "c" to "3")
        assertEquals(mapOf("b" to "2", "c" to "3"), capNicknames(names, 2))
        assertEquals(names, capNicknames(names, 5))
    }
}
