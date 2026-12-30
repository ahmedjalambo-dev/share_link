package com.example.share_link

import java.net.InetAddress

/** A device in the Wi-Fi Direct group, as Android reports it. Only Android 15+ knows its [ip]. */
data class GroupMember(val mac: String?, val name: String? = null, val ip: InetAddress? = null)

/**
 * Finds out which listed devices left the network, from the group's members at each check.
 *
 * It only looks for one after a member is gone: phones that never report members then keep the
 * list as it is, and a device whose IP Android can't know (a manual one) isn't taken for gone.
 *
 * Main thread only; unit-tested in DepartureDetectorTest.
 */
internal class DepartureDetector {

    /** [gone] left for sure. [unsure] may have: ask them, and report the ones that [isHere]. */
    data class Departures(val gone: Set<InetAddress>, val unsure: Set<InetAddress>)

    private var members = emptyList<GroupMember>()

    /** Devices that may have left, and how many more times to ask each. */
    private val suspects = HashMap<InetAddress, Int>()

    /** Devices that answered since the last member left. */
    private val answered = HashSet<InetAddress>()

    /** [listed] are the devices thought to be on the network. */
    fun check(current: List<GroupMember>, listed: Set<InetAddress>): Departures {
        val before = members
        members = current
        // Comparing the MACs too catches one that left while another one joined.
        if (current.size < before.size || !macs(current).containsAll(macs(before))) {
            answered.clear()
            listed.associateWithTo(suspects) { TIMES_TO_ASK }
        }
        suspects.keys.retainAll(listed - knownHere())
        val gone = takeGone()
        val unsure = suspects.keys.toSet()
        for (address in unsure) {
            val left = suspects.getValue(address) - 1
            if (left > 0) suspects[address] = left else suspects.remove(address)
        }
        return Departures(gone, unsure)
    }

    /** [address] answered, so it isn't the one that left. Returns those that did, if that tells. */
    fun isHere(address: InetAddress): Set<InetAddress> {
        answered.add(address)
        suspects.remove(address)
        return takeGone()
    }

    /** Once every member is known to be some other device, the suspects are the ones that left. */
    private fun takeGone(): Set<InetAddress> {
        if (knownHere().size < members.size) return emptySet()
        return suspects.keys.toSet().also { suspects.clear() }
    }

    private fun knownHere(): Set<InetAddress> = members.mapNotNull { it.ip }.toSet() + answered

    private fun macs(members: List<GroupMember>) = members.mapNotNull { it.mac }.toSet()

    companion object {
        /**
         * About 75 seconds at one check every 5. A device that just left still counts as reachable
         * for up to 53 in Linux: 45 since it was last heard, then 8 of looking for it.
         */
        const val TIMES_TO_ASK = 15
    }
}
