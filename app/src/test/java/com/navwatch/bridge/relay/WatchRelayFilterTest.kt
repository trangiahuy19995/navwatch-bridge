package com.navwatch.bridge.relay

import com.navwatch.bridge.model.ManeuverDirection
import com.navwatch.bridge.model.NavigationInstruction
import com.navwatch.bridge.model.RelayMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRelayFilterTest {

    private fun sample(
        direction: ManeuverDirection = ManeuverDirection.TURN_RIGHT,
        distanceText: String = "450 m",
        distanceMeters: Int? = 450,
        street: String = "Rẽ phải vào Đ. Nguyễn Huệ",
        timeMs: Long = 0L
    ) = NavigationInstruction(
        direction = direction,
        distanceText = distanceText,
        distanceMeters = distanceMeters,
        primaryText = street,
        etaText = "8 phút",
        rawSummary = "$distanceText | $street",
        timestampMs = timeMs
    )

    @Test
    fun `smart mode notifies on first instruction and milestone crossings without spamming`() {
        val filter = WatchRelayFilter()

        // Initial instruction -> notify
        assertTrue(
            filter.evaluate(sample(distanceText = "450 m", distanceMeters = 450, timeMs = 0L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )

        // Small distance change within same milestone bucket (500m) after 2s -> skip
        assertFalse(
            filter.evaluate(sample(distanceText = "420 m", distanceMeters = 420, timeMs = 2_000L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )

        // Crosses <= 200m milestone -> notify
        assertTrue(
            filter.evaluate(sample(distanceText = "190 m", distanceMeters = 190, timeMs = 5_000L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )

        // Crosses <= 50m milestone -> notify
        assertTrue(
            filter.evaluate(sample(distanceText = "45 m", distanceMeters = 45, timeMs = 7_000L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )
    }

    @Test
    fun `notifies immediately when maneuver street changes`() {
        val filter = WatchRelayFilter()

        assertTrue(
            filter.evaluate(sample(street = "Đ. Lê Lợi", timeMs = 0L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )

        assertTrue(
            filter.evaluate(sample(direction = ManeuverDirection.TURN_LEFT, street = "Đ. Pasteur", timeMs = 1_000L), RelayMode.SMART_MILESTONES, 8)
                .shouldNotify
        )
    }

    @Test
    fun `interval mode respects configured seconds`() {
        val filter = WatchRelayFilter()

        assertTrue(
            filter.evaluate(sample(distanceText = "500 m", distanceMeters = 500, timeMs = 0L), RelayMode.INTERVAL, 10)
                .shouldNotify
        )

        assertFalse(
            filter.evaluate(sample(distanceText = "460 m", distanceMeters = 460, timeMs = 5_000L), RelayMode.INTERVAL, 10)
                .shouldNotify
        )

        assertTrue(
            filter.evaluate(sample(distanceText = "410 m", distanceMeters = 410, timeMs = 10_000L), RelayMode.INTERVAL, 10)
                .shouldNotify
        )
    }
}
