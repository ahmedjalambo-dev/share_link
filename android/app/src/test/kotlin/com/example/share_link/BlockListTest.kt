package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class BlockListTest {

    private val phone = BlockedDevice(ip = "192.168.49.37", mac = "aa:bb:cc:dd:ee:01", name = "Ali")
    private val ipOnly = BlockedDevice(ip = "192.168.49.80", name = "iPhone")

    @Test
    fun withBlocked_replacesTheSameDeviceAndKeepsTheNewest() {
        val list = withBlocked(listOf(phone, ipOnly), phone.copy(ip = "192.168.49.40"), max = 10)
        assertEquals(listOf("192.168.49.80", "192.168.49.40"), list.map { it.ip })
        val capped = withBlocked(listOf(phone, ipOnly), BlockedDevice(ip = "192.168.49.9"), max = 2)
        assertEquals(listOf("192.168.49.80", "192.168.49.9"), capped.map { it.ip })
        assertEquals(listOf(phone), withoutBlocked(listOf(phone, ipOnly), "192.168.49.80"))
    }

    @Test
    fun reconcileBlock_followsTheMac() {
        // The blocked phone came back on a new address.
        assertEquals(BlockChange.BLOCK, reconcileBlock("192.168.49.99", "AA:BB:CC:DD:EE:01", listOf(phone)))
        // Another phone got the blocked phone's old address.
        assertEquals(BlockChange.UNBLOCK, reconcileBlock("192.168.49.37", "aa:bb:cc:dd:ee:02", listOf(phone)))
        // No MAC stored for this IP: keep blocking by IP.
        assertEquals(BlockChange.NONE, reconcileBlock("192.168.49.80", "aa:bb:cc:dd:ee:03", listOf(ipOnly)))
        assertEquals(BlockChange.NONE, reconcileBlock("192.168.49.5", "aa:bb:cc:dd:ee:04", listOf(phone)))
    }

    @Test
    fun learnMac_movesTheEntryOrFillsTheMac() {
        val moved = learnMac(listOf(phone), "192.168.49.99", "aa:bb:cc:dd:ee:01")
        assertEquals("192.168.49.99", moved.single().ip)
        val filled = learnMac(listOf(ipOnly), "192.168.49.80", "aa:bb:cc:dd:ee:03")
        assertEquals("aa:bb:cc:dd:ee:03", filled.single().mac)
    }

    @Test
    fun registry_looksUpABlockedDeviceThatOnlyTriedToConnect() {
        val registry = DeviceRegistry()
        val address = InetAddress.getByName("192.168.49.37")
        var lookedUp: InetAddress? = null
        registry.onNewDevice = { lookedUp = it }
        registry.block(address)
        registry.touch(address)
        assertEquals(address, lookedUp)
        // Its MAC shows it's another phone on the blocked one's old IP.
        registry.setMac(address, "aa:bb:cc:dd:ee:02")
        registry.unblock(address)
        assertEquals("aa:bb:cc:dd:ee:02", registry.snapshot(0, emptyMap()).single().mac)
    }
}
