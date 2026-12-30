package com.example.share_link

import com.example.share_link.DepartureDetector.Departures
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress

class DepartureDetectorTest {

    private val phone = InetAddress.getByName("192.168.49.37")
    private val laptop = InetAddress.getByName("192.168.49.80")
    private val both = setOf(phone, laptop)
    private val nothing = Departures(emptySet(), emptySet())
    private val detector = DepartureDetector()

    private fun member(id: Int, ip: InetAddress? = null) = GroupMember(mac = "aa:bb:cc:dd:ee:0$id", ip = ip)

    @Test
    fun knownIps_theOneThatLeftIsGoneAtOnce() {
        assertEquals(nothing, detector.check(listOf(member(1, phone), member(2, laptop)), both))
        assertEquals(Departures(setOf(laptop), emptySet()), detector.check(listOf(member(1, phone)), both))
        assertEquals(nothing, detector.check(listOf(member(1, phone)), setOf(phone)))
    }

    @Test
    fun emptyGroup_everyoneIsGone_evenWithoutIps() {
        detector.check(listOf(member(1), member(2)), both)
        assertEquals(Departures(both, emptySet()), detector.check(emptyList(), both))
    }

    @Test
    fun nobodyLeft_nobodyIsAsked() {
        // Android never reports this phone's members, or not the laptop's manual IP.
        repeat(3) { assertEquals(nothing, detector.check(emptyList(), both)) }
        repeat(3) { assertEquals(nothing, detector.check(listOf(member(1, phone), member(2)), both)) }
    }

    @Test
    fun unknownIps_asksEveryone_andTheAnswersTellWhoLeft() {
        detector.check(listOf(member(1), member(2)), both)
        assertEquals(Departures(emptySet(), both), detector.check(listOf(member(1)), both))
        // One member left in the group, and it's the phone.
        assertEquals(setOf(laptop), detector.isHere(phone))
        assertEquals(nothing, detector.check(listOf(member(1)), setOf(phone)))
    }

    @Test
    fun answersDontTell_whileAnotherMemberIsUnknown() {
        detector.check(listOf(member(1), member(2), member(3)), both)
        detector.check(listOf(member(1), member(3)), both)
        // Member 3 doesn't use the proxy, or it's a laptop that doesn't answer.
        assertEquals(emptySet<InetAddress>(), detector.isHere(phone))
        assertEquals(Departures(emptySet(), setOf(laptop)), detector.check(listOf(member(1), member(3)), both))
    }

    @Test
    fun oneThatNeverAnswers_isAskedOnlySoManyTimes_andStays() {
        detector.check(listOf(member(1), member(2)), setOf(laptop))
        repeat(DepartureDetector.TIMES_TO_ASK) {
            assertEquals(Departures(emptySet(), setOf(laptop)), detector.check(listOf(member(2)), setOf(laptop)))
        }
        assertEquals(nothing, detector.check(listOf(member(2)), setOf(laptop)))
    }

    @Test
    fun oneLeftWhileAnotherJoined_isNoticed() {
        val third = InetAddress.getByName("192.168.49.99")
        detector.check(listOf(member(1, phone), member(2, laptop)), both)
        assertEquals(
            Departures(setOf(laptop), emptySet()),
            detector.check(listOf(member(1, phone), member(3, third)), both + third),
        )
    }

    @Test
    fun memberWithoutAnIpYet_isWaitedFor() {
        detector.check(listOf(member(1, phone), member(2, laptop)), both)
        // The laptop left; the phone rejoined and Android doesn't know its IP yet.
        assertEquals(Departures(emptySet(), both), detector.check(listOf(member(1)), both))
        assertEquals(Departures(setOf(laptop), emptySet()), detector.check(listOf(member(1, phone)), both))
    }

    @Test
    fun answersFromBeforeTheLastDeparture_dontCount() {
        detector.check(listOf(member(1), member(2), member(3)), both)
        detector.check(listOf(member(1), member(2)), both)
        assertEquals(emptySet<InetAddress>(), detector.isHere(phone))
        // Now the phone leaves too: its old answer mustn't make the laptop the one that's gone.
        assertEquals(Departures(emptySet(), both), detector.check(listOf(member(2)), both))
        assertEquals(setOf(phone), detector.isHere(laptop))
    }
}
