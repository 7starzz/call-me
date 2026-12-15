package com.callme.app.domain

import kotlin.math.ceil

class SummonStateMachine {

    companion object {
        const val SUMMON_DURATION_MS = 10_000L
        const val COOLDOWN_DURATION_MS = 60_000L
        // Grace period for in-flight remote ACK packets arriving right after the 10s window
        const val ACK_NETWORK_GRACE_MS = 3_000L
    }

    data class ActiveSummon(
        val eventId: String,
        val initiatorId: String,
        val initiatorName: String,
        val startedAtMs: Long,
        val expiresAtMs: Long,
        val ackedUserIds: Set<String> = emptySet(),
        val firstAckByName: String? = null,
        val firstAckRecorded: Boolean = false
    )

    data class AckResult(
        val accepted: Boolean,
        val triggeredCooldown: Boolean,
        val shouldStopLocalVibration: Boolean
    )

    data class SummonSnapshot(
        val activeEventId: String?,
        val canSummon: Boolean,
        val canAck: Boolean,
        val shouldVibrate: Boolean,
        val isInActiveWindow: Boolean,
        val isInCooldown: Boolean,
        val cooldownRemainingSec: Int,
        val activeSummonRemainingSec: Int,
        val activeInitiatorName: String?,
        val ackedCount: Int,
        val firstAckByName: String?,
        val lastAckByName: String?
    )

    private var activeSummon: ActiveSummon? = null
    private var cooldownEndsAtMs: Long? = null
    private var lastAckByName: String? = null
    private val seenEventIds = LinkedHashSet<String>()
    private val ackedEventIds = LinkedHashSet<String>()

    @Synchronized
    fun onSummonReceived(
        eventId: String,
        initiatorId: String,
        initiatorName: String,
        nowMs: Long
    ): Boolean {
        pruneExpired(nowMs)
        if (eventId in seenEventIds) return false
        val currentActive = activeSummon
        if (currentActive != null && nowMs < currentActive.expiresAtMs) {
            return false
        }
        val currentCooldown = cooldownEndsAtMs
        if (currentCooldown != null && nowMs < currentCooldown) {
            return false
        }

        rememberId(seenEventIds, eventId)
        activeSummon = ActiveSummon(
            eventId = eventId,
            initiatorId = initiatorId,
            initiatorName = initiatorName,
            startedAtMs = nowMs,
            expiresAtMs = nowMs + SUMMON_DURATION_MS
        )
        return true
    }

    @Synchronized
    fun onAckReceived(
        eventId: String,
        ackUserId: String,
        ackUserName: String,
        myDeviceId: String,
        nowMs: Long
    ): AckResult {
        val current = activeSummon ?: return AckResult(
            accepted = false,
            triggeredCooldown = false,
            shouldStopLocalVibration = false
        )
        val isLocalAck = ackUserId == myDeviceId
        val maxAckTime = if (isLocalAck) current.expiresAtMs else current.expiresAtMs + ACK_NETWORK_GRACE_MS
        if (current.eventId != eventId || nowMs >= maxAckTime) {
            return AckResult(
                accepted = false,
                triggeredCooldown = false,
                shouldStopLocalVibration = false
            )
        }
        if (ackUserId == current.initiatorId) {
            return AckResult(
                accepted = false,
                triggeredCooldown = false,
                shouldStopLocalVibration = false
            )
        }
        if (ackUserId in current.ackedUserIds) {
            return AckResult(
                accepted = false,
                triggeredCooldown = false,
                shouldStopLocalVibration = false
            )
        }

        val updatedAcked = current.ackedUserIds + ackUserId
        val isFirstAck = !current.firstAckRecorded
        if (isFirstAck) {
            cooldownEndsAtMs = nowMs + COOLDOWN_DURATION_MS
            lastAckByName = ackUserName
            rememberId(ackedEventIds, eventId)
        }

        activeSummon = current.copy(
            ackedUserIds = updatedAcked,
            firstAckByName = current.firstAckByName ?: ackUserName,
            firstAckRecorded = true
        )

        return AckResult(
            accepted = true,
            triggeredCooldown = isFirstAck,
            shouldStopLocalVibration = isLocalAck
        )
    }

    @Synchronized
    fun restoreRetainedCooldown(
        eventId: String,
        cooldownRemainingMs: Long,
        ackByName: String?,
        nowMs: Long
    ) {
        if (cooldownRemainingMs <= 0L) return
        if (eventId in ackedEventIds) return
        val clampedMs = cooldownRemainingMs.coerceAtMost(COOLDOWN_DURATION_MS)
        val candidateEnd = nowMs + clampedMs
        val existingEnd = cooldownEndsAtMs
        if (existingEnd == null || candidateEnd > existingEnd) {
            cooldownEndsAtMs = candidateEnd
            rememberId(ackedEventIds, eventId)
            if (!ackByName.isNullOrBlank()) {
                lastAckByName = ackByName
            }
        }
    }

    @Synchronized
    fun snapshot(myDeviceId: String, nowMs: Long): SummonSnapshot {
        pruneExpired(nowMs)
        val currentActive = activeSummon
        val inActiveWindow = currentActive != null && nowMs < currentActive.expiresAtMs
        val currentCooldown = cooldownEndsAtMs
        val inCooldown = currentCooldown != null && nowMs < currentCooldown

        val cooldownRemainingSec = if (inCooldown && currentCooldown != null) {
            ceil((currentCooldown - nowMs) / 1000.0).toInt().coerceAtLeast(1)
        } else {
            0
        }

        val activeRemainingSec = if (inActiveWindow && currentActive != null) {
            ceil((currentActive.expiresAtMs - nowMs) / 1000.0).toInt().coerceAtLeast(1)
        } else {
            0
        }

        val isInitiator = currentActive?.initiatorId == myDeviceId
        val hasLocalAcked = currentActive != null && myDeviceId in currentActive.ackedUserIds
        val canAck = inActiveWindow && !isInitiator && !hasLocalAcked
        val canSummon = !inActiveWindow && !inCooldown

        return SummonSnapshot(
            activeEventId = if (inActiveWindow) currentActive?.eventId else null,
            canSummon = canSummon,
            canAck = canAck,
            shouldVibrate = canAck,
            isInActiveWindow = inActiveWindow,
            isInCooldown = inCooldown,
            cooldownRemainingSec = cooldownRemainingSec,
            activeSummonRemainingSec = activeRemainingSec,
            activeInitiatorName = if (inActiveWindow) currentActive?.initiatorName else null,
            ackedCount = if (inActiveWindow) (currentActive?.ackedUserIds?.size ?: 0) else 0,
            firstAckByName = if (inActiveWindow) currentActive?.firstAckByName else null,
            lastAckByName = lastAckByName
        )
    }

    @Synchronized
    fun reset() {
        activeSummon = null
        cooldownEndsAtMs = null
        lastAckByName = null
        seenEventIds.clear()
        ackedEventIds.clear()
    }

    private fun pruneExpired(nowMs: Long) {
        val currentActive = activeSummon
        // Keep activeSummon slightly past expiresAtMs to accept in-flight remote ACKs
        if (currentActive != null && nowMs >= currentActive.expiresAtMs + ACK_NETWORK_GRACE_MS) {
            activeSummon = null
        }
        val currentCooldown = cooldownEndsAtMs
        if (currentCooldown != null && nowMs >= currentCooldown) {
            cooldownEndsAtMs = null
        }
    }

    private fun rememberId(set: LinkedHashSet<String>, id: String) {
        set.add(id)
        if (set.size > 100) {
            val first = set.iterator().next()
            set.remove(first)
        }
    }
}
