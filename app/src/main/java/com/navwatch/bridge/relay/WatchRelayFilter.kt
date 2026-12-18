package com.navwatch.bridge.relay

import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.model.RelayMode
import kotlin.math.abs

data class FilterDecision(
    val shouldNotify: Boolean,
    val reason: String
)

/**
 * Filters rapid Google Maps notification updates so Huawei Watch Fit 4 Pro
 * receives crisp turn alerts without getting spammed or throttled by Huawei Health.
 */
class WatchRelayFilter {

    private var lastPushed: NavigationInstruction? = null
    private var lastBucket: Int? = null

    private val milestonesMeters = intArrayOf(20, 50, 100, 200, 500, 1000)

    fun reset() {
        lastPushed = null
        lastBucket = null
    }

    fun evaluate(
        current: NavigationInstruction,
        mode: RelayMode,
        intervalSeconds: Int
    ): FilterDecision {
        val previous = lastPushed
        val currentBucket = computeBucket(current.distanceMeters)

        if (previous == null) {
            record(current, currentBucket)
            return FilterDecision(true, "Bắt đầu dẫn đường")
        }

        if (current.maneuverKey() != previous.maneuverKey()) {
            record(current, currentBucket)
            return FilterDecision(true, "Đổi hướng / đường mới")
        }

        val elapsedMs = current.timestampMs - previous.timestampMs
        val minCooldownMs = (intervalSeconds.coerceAtLeast(3)) * 1000L

        return when (mode) {
            RelayMode.SMART_MILESTONES -> {
                val prevBucket = lastBucket
                if (currentBucket != null && prevBucket != null && currentBucket < prevBucket) {
                    record(current, currentBucket)
                    FilterDecision(true, "Qua mốc ${current.distanceText}")
                } else if (elapsedMs >= maxOf(minCooldownMs, 10_000L) && hasMeaningfulDistanceChange(previous, current)) {
                    record(current, currentBucket)
                    FilterDecision(true, "Cập nhật khoảng cách")
                } else {
                    FilterDecision(false, "Bỏ qua cập nhật trùng")
                }
            }

            RelayMode.INTERVAL -> {
                if (elapsedMs >= minCooldownMs && current.rawSummary != previous.rawSummary) {
                    record(current, currentBucket)
                    FilterDecision(true, "Định kỳ ${intervalSeconds}s")
                } else {
                    FilterDecision(false, "Chưa tới chu kỳ ${intervalSeconds}s")
                }
            }
        }
    }

    private fun record(instruction: NavigationInstruction, bucket: Int?) {
        lastPushed = instruction
        lastBucket = bucket
    }

    private fun computeBucket(distanceMeters: Int?): Int? {
        if (distanceMeters == null) return null
        for (milestone in milestonesMeters) {
            if (distanceMeters <= milestone) return milestone
        }
        return Int.MAX_VALUE
    }

    private fun hasMeaningfulDistanceChange(prev: NavigationInstruction, curr: NavigationInstruction): Boolean {
        val p = prev.distanceMeters ?: return curr.rawSummary != prev.rawSummary
        val c = curr.distanceMeters ?: return curr.rawSummary != prev.rawSummary
        val diff = abs(p - c)
        return diff >= 50 || (p > 0 && diff.toDouble() / p.toDouble() >= 0.25)
    }
}
