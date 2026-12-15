package com.callme.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummonStateMachineTest {

    @Test
    fun `initial state allows summon and disables ack`() {
        val sm = SummonStateMachine()
        val snap = sm.snapshot(myDeviceId = "userA", nowMs = 1_000L)

        assertTrue(snap.canSummon)
        assertFalse(snap.canAck)
        assertFalse(snap.shouldVibrate)
        assertFalse(snap.isInCooldown)
        assertEquals(0, snap.cooldownRemainingSec)
    }

    @Test
    fun `summon without any ack expires after 10 seconds with no cooldown`() {
        val sm = SummonStateMachine()
        assertTrue(sm.onSummonReceived("ev1", "userA", "Alice", nowMs = 10_000L))

        val initiatorSnap = sm.snapshot("userA", 11_000L)
        assertFalse(initiatorSnap.canSummon)
        assertFalse(initiatorSnap.canAck)
        assertFalse(initiatorSnap.shouldVibrate)
        assertTrue(initiatorSnap.isInActiveWindow)

        val receiverSnap = sm.snapshot("userB", 11_000L)
        assertFalse(receiverSnap.canSummon)
        assertTrue(receiverSnap.canAck)
        assertTrue(receiverSnap.shouldVibrate)
        assertEquals(9, receiverSnap.activeSummonRemainingSec)

        // Duplicate summon during 10s active window is rejected
        assertFalse(sm.onSummonReceived("ev2", "userB", "Bob", nowMs = 15_000L))

        // At 10s mark (20_000L), no one acked -> back to idle with no cooldown
        val expiredSnap = sm.snapshot("userB", 20_000L)
        assertTrue(expiredSnap.canSummon)
        assertFalse(expiredSnap.canAck)
        assertFalse(expiredSnap.shouldVibrate)
        assertFalse(expiredSnap.isInCooldown)
    }

    @Test
    fun `ack stops only clicking users vibration and starts 60s cooldown for all without extending on second ack`() {
        val sm = SummonStateMachine()
        assertTrue(sm.onSummonReceived("ev1", "userA", "Alice", nowMs = 10_000L))

        // Initiator cannot ack their own summon
        val selfAck = sm.onAckReceived("ev1", "userA", "Alice", myDeviceId = "userA", nowMs = 11_000L)
        assertFalse(selfAck.accepted)

        // User B clicks ACK at t = 13_000L -> cooldown ends at 73_000L
        val ackB = sm.onAckReceived("ev1", "userB", "Bob", myDeviceId = "userB", nowMs = 13_000L)
        assertTrue(ackB.accepted)
        assertTrue(ackB.triggeredCooldown)
        assertTrue(ackB.shouldStopLocalVibration)

        // Duplicate ACK echo from User B is ignored
        val duplicateAckB = sm.onAckReceived("ev1", "userB", "Bob", myDeviceId = "userB", nowMs = 13_200L)
        assertFalse(duplicateAckB.accepted)
        assertFalse(duplicateAckB.triggeredCooldown)

        // User B stops vibrating and sees 60s cooldown
        val snapB = sm.snapshot("userB", 13_000L)
        assertFalse(snapB.shouldVibrate)
        assertFalse(snapB.canAck)
        assertFalse(snapB.canSummon)
        assertTrue(snapB.isInCooldown)
        assertEquals(60, snapB.cooldownRemainingSec)

        // User A (initiator) also enters 60s cooldown
        val snapA = sm.snapshot("userA", 13_000L)
        assertFalse(snapA.canSummon)
        assertTrue(snapA.isInCooldown)
        assertEquals(60, snapA.cooldownRemainingSec)

        // User C (who hasn't acked yet) STILL vibrates during the 10s window AND sees cooldown
        val snapCBeforeAck = sm.snapshot("userC", 14_000L)
        assertTrue(snapCBeforeAck.shouldVibrate)
        assertTrue(snapCBeforeAck.canAck)
        assertFalse(snapCBeforeAck.canSummon)
        assertTrue(snapCBeforeAck.isInCooldown)

        // User C clicks ACK at t = 15_000L -> stops C's vibration, does NOT reset/extend cooldown
        val ackC = sm.onAckReceived("ev1", "userC", "Charlie", myDeviceId = "userC", nowMs = 15_000L)
        assertTrue(ackC.accepted)
        assertFalse(ackC.triggeredCooldown)
        assertTrue(ackC.shouldStopLocalVibration)

        val snapCAfterAck = sm.snapshot("userC", 15_000L)
        assertFalse(snapCAfterAck.shouldVibrate)
        assertFalse(snapCAfterAck.canAck)
        // Remaining cooldown from 13_000 + 60_000 = 73_000, so at 15_000 it is 58s (NOT 60s!)
        assertEquals(58, snapCAfterAck.cooldownRemainingSec)

        // At t = 72_999L still in cooldown
        val almostDone = sm.snapshot("userA", 72_999L)
        assertFalse(almostDone.canSummon)
        assertTrue(almostDone.isInCooldown)

        // At t = 73_000L cooldown finishes -> canSummon is true
        val done = sm.snapshot("userA", 73_000L)
        assertTrue(done.canSummon)
        assertFalse(done.isInCooldown)
        assertEquals(0, done.cooldownRemainingSec)
    }

    @Test
    fun `remote ack arriving within network grace window after 10s still triggers cooldown`() {
        val sm = SummonStateMachine()
        assertTrue(sm.onSummonReceived("ev-late", "userA", "Alice", nowMs = 10_000L))

        // At t = 20_500L (0.5s after 10s window ended on initiator), remote ACK arrives in flight
        val lateRemoteAck = sm.onAckReceived(
            eventId = "ev-late",
            ackUserId = "userB",
            ackUserName = "Bob",
            myDeviceId = "userA",
            nowMs = 20_500L
        )
        assertTrue(lateRemoteAck.accepted)
        assertTrue(lateRemoteAck.triggeredCooldown)

        val snapA = sm.snapshot("userA", 20_500L)
        assertFalse(snapA.canSummon)
        assertTrue(snapA.isInCooldown)
        assertEquals(60, snapA.cooldownRemainingSec)
    }

    @Test
    fun `remote ack arriving after grace window is rejected`() {
        val sm = SummonStateMachine()
        assertTrue(sm.onSummonReceived("ev-expired", "userA", "Alice", nowMs = 10_000L))

        val tooLate = sm.onAckReceived(
            eventId = "ev-expired",
            ackUserId = "userB",
            ackUserName = "Bob",
            myDeviceId = "userA",
            nowMs = 23_000L
        )
        assertFalse(tooLate.accepted)
        assertTrue(sm.snapshot("userA", 23_000L).canSummon)
    }

    @Test
    fun `retained cooldown restoration clamps to 60s, ignores expired, and ignores already acked event`() {
        val sm = SummonStateMachine()
        sm.restoreRetainedCooldown(eventId = "ev-old", cooldownRemainingMs = -5_000L, ackByName = "Bob", nowMs = 1_000L)
        assertTrue(sm.snapshot("userA", 1_000L).canSummon)

        sm.restoreRetainedCooldown(eventId = "ev-ret", cooldownRemainingMs = 45_000L, ackByName = "Bob", nowMs = 1_000L)
        val snap = sm.snapshot("userA", 1_000L)
        assertFalse(snap.canSummon)
        assertEquals(45, snap.cooldownRemainingSec)
        assertEquals("Bob", snap.lastAckByName)

        // Same eventId arriving again with skewed clock (e.g. 60s remaining) must NOT extend cooldown
        sm.restoreRetainedCooldown(eventId = "ev-ret", cooldownRemainingMs = 60_000L, ackByName = "Bob", nowMs = 6_000L)
        assertEquals(40, sm.snapshot("userA", 6_000L).cooldownRemainingSec)
    }
}
