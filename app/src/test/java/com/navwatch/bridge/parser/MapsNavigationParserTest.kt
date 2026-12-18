package com.navwatch.bridge.parser

import com.navwatch.bridge.model.ManeuverDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MapsNavigationParserTest {

    @Test
    fun `parses Vietnamese Google Maps turn right instruction and formats visual title`() {
        val parsed = MapsNavigationParser.parseFromTexts(
            title = "150 m",
            text = "Rẽ phải vào Đ. Nguyễn Huệ",
            subText = "8 phút (2,4 km) • 14:25",
            bigText = null,
            nowMs = 1_000L
        )

        assertNotNull(parsed)
        assertEquals(ManeuverDirection.TURN_RIGHT, parsed!!.direction)
        assertEquals("150 m", parsed.distanceText)
        assertEquals(150, parsed.distanceMeters)
        assertEquals("Rẽ phải vào Đ. Nguyễn Huệ", parsed.primaryText)
        assertEquals("8 phút (2,4 km) • 14:25", parsed.etaText)
        assertEquals("➡️ RẼ PHẢI • 150 m", parsed.formatWatchTitle())
        assertEquals("📍 Rẽ phải vào Đ. Nguyễn Huệ\n⏱ 8 phút (2,4 km) • 14:25", parsed.formatWatchBody(true))
    }

    @Test
    fun `parses kilometer distance with comma decimal`() {
        val parsed = MapsNavigationParser.parseFromTexts(
            title = "1,2 km - Rẽ trái vào Võ Văn Kiệt",
            text = null,
            subText = "12 phút • 15:10",
            bigText = null,
            nowMs = 2_000L
        )

        assertNotNull(parsed)
        assertEquals(ManeuverDirection.TURN_LEFT, parsed!!.direction)
        assertEquals(1200, parsed.distanceMeters)
        assertEquals("Rẽ trái vào Võ Văn Kiệt", parsed.primaryText)
        assertEquals("⬅️ RẼ TRÁI • 1,2 km", parsed.formatWatchTitle())
    }

    @Test
    fun `parses roundabout exit number and imminent turn alert`() {
        val roundabout = MapsNavigationParser.parseFromTexts(
            title = "200 m",
            text = "Tại vòng xuyến, đi theo lối ra thứ 2 vào Đ. Lê Lợi",
            subText = "5 min",
            bigText = null
        )
        assertEquals(ManeuverDirection.ROUNDABOUT, roundabout?.direction)
        assertEquals(2, roundabout?.roundaboutExit)
        assertEquals("🔁 VÒNG XUYẾN (Lối ra 2) • 200 m", roundabout?.formatWatchTitle())

        val urgentLeft = MapsNavigationParser.parseFromTexts(
            title = "50 m",
            text = "Rẽ trái vào Hai Bà Trưng",
            subText = "2 phút",
            bigText = null
        )
        assertEquals("⚠️ ⬅️ RẼ TRÁI NGAY (50 m)", urgentLeft?.formatWatchTitle())

        val uTurn = MapsNavigationParser.parseFromTexts(
            title = "200 m",
            text = "Quay đầu tại giao lộ Võ Thị Sáu",
            subText = "4 phút",
            bigText = null
        )
        assertEquals(ManeuverDirection.U_TURN, uTurn?.direction)
        assertEquals("🔄 QUAY ĐẦU • 200 m", uTurn?.formatWatchTitle())

        val arrive = MapsNavigationParser.parseFromTexts(
            title = "30 m",
            text = "Your destination is on the right",
            subText = "1 min",
            bigText = null
        )
        assertEquals(ManeuverDirection.ARRIVE, arrive?.direction)
        assertEquals("⚠️ 🏁 SẮP ĐẾN NƠI NGAY (30 m)", arrive?.formatWatchTitle())
    }

    @Test
    fun `parses RemoteViews extraLines when standard notification title and text are null`() {
        val parsed = MapsNavigationParser.parseFromTexts(
            title = null,
            text = null,
            subText = null,
            bigText = null,
            extraLines = listOf("250 m", "Quẹo phải vào Trần Hưng Đạo", "11 phút (3,8 km) • 14:40")
        )

        assertNotNull(parsed)
        assertEquals(ManeuverDirection.TURN_RIGHT, parsed!!.direction)
        assertEquals("250 m", parsed.distanceText)
        assertEquals(250, parsed.distanceMeters)
        assertEquals("Quẹo phải vào Trần Hưng Đạo", parsed.primaryText)
        assertEquals("11 phút (3,8 km) • 14:40", parsed.etaText)
    }

    @Test
    fun `returns null when all text fields are blank`() {
        val parsed = MapsNavigationParser.parseFromTexts(
            title = "   ",
            text = null,
            subText = "",
            bigText = null
        )
        assertNull(parsed)
    }
}
