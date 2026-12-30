package com.example.share_link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnBlockDetectorTest {

    private var forbidden = true
    private var probes = 0
    private val detector = VpnBlockDetector<String> { probes++; forbidden }

    @Test
    fun vpnTurnedOnAndOffWhileSharing() {
        assertFalse(detector.onWifi("wifi"))
        assertFalse(detector.blocking)

        assertTrue(detector.onDefaultNetwork(isVpn = true))
        assertTrue(detector.blocking)
        // The same VPN reporting again isn't a change, so the notification isn't redrawn.
        assertFalse(detector.onDefaultNetwork(isVpn = true))

        assertTrue(detector.onDefaultNetwork(isVpn = false))
        assertFalse(detector.blocking)
    }

    @Test
    fun vpnAlreadyOnWhenSharingStarts_inEitherOrder() {
        detector.onDefaultNetwork(isVpn = true)
        assertFalse(detector.blocking)
        assertTrue(detector.onWifi("wifi"))
        assertTrue(detector.blocking)
    }

    @Test
    fun vpnThatAllowsBypass_isNotBlocking() {
        forbidden = false
        detector.onWifi("wifi")
        assertFalse(detector.onDefaultNetwork(isVpn = true))
        assertFalse(detector.blocking)
    }

    @Test
    fun vpnReplacedByOneThatAllowsBypass_stopsBlocking() {
        detector.onWifi("wifi")
        detector.onDefaultNetwork(isVpn = true)
        forbidden = false
        assertTrue(detector.onDefaultNetwork(isVpn = true))
        assertFalse(detector.blocking)
    }

    @Test
    fun wifiLost_isNotBlamedOnTheVpn_untilItReturns() {
        detector.onWifi("wifi")
        detector.onDefaultNetwork(isVpn = true)
        assertTrue(detector.onWifi(null))
        assertFalse(detector.blocking)
        assertTrue(detector.onWifi("wifi again"))
        assertTrue(detector.blocking)
    }

    @Test
    fun withoutAVpn_androidIsNeverAsked() {
        detector.onWifi("wifi")
        detector.onDefaultNetwork(isVpn = false)
        assertFalse(detector.blocking)
        assertEquals(0, probes)
    }
}
