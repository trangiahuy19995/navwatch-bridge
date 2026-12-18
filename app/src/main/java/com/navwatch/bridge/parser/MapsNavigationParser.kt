package com.navwatch.bridge.parser

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import com.navwatch.bridge.model.ManeuverDirection
import com.navwatch.bridge.model.NavigationInstruction
import kotlin.math.roundToInt

object MapsNavigationParser {

    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    private val distanceRegex = Regex(
        """(\d+(?:[.,]\d+)?)\s*(km|mét|m|mi|dặm|ft)\b""",
        RegexOption.IGNORE_CASE
    )

    private val etaRegex = Regex(
        """(\b\d+\s*(?:phút|giờ|min|mins|hr|hrs|h)\b|\b\d{1,2}:\d{2}\b)""",
        RegexOption.IGNORE_CASE
    )

    fun isGoogleMapsNavigation(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName != GOOGLE_MAPS_PACKAGE) return false
        val notification = sbn.notification ?: return false

        if (notification.category == Notification.CATEGORY_NAVIGATION) {
            return true
        }

        val channelId = notification.channelId.orEmpty().lowercase()
        if (channelId.contains("nav") || channelId.contains("direction")) {
            return true
        }

        if (sbn.isOngoing) {
            val extras = notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val sub = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val combined = "$title $text $sub"
            return distanceRegex.containsMatchIn(combined) || etaRegex.containsMatchIn(combined)
        }

        return false
    }

    fun parse(context: Context, sbn: StatusBarNotification, nowMs: Long = System.currentTimeMillis()): NavigationInstruction? {
        if (!isGoogleMapsNavigation(sbn)) return null
        val notification = sbn.notification ?: return null
        val extras = notification.extras

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()

        val remoteTexts = if (title.isNullOrBlank() || text.isNullOrBlank()) {
            extractRemoteViewTexts(context, notification)
        } else {
            emptyList()
        }

        return parseFromTexts(
            title = title,
            text = text,
            subText = subText,
            bigText = bigText,
            extraLines = remoteTexts,
            nowMs = nowMs
        )
    }

    /**
     * Pure Kotlin parser so all Google Maps text formats can be thoroughly unit-tested.
     */
    fun parseFromTexts(
        title: String?,
        text: String?,
        subText: String?,
        bigText: String?,
        extraLines: List<String> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): NavigationInstruction? {
        val candidates = buildList {
            title?.takeIf { it.isNotBlank() }?.let(::add)
            text?.takeIf { it.isNotBlank() }?.let(::add)
            bigText?.takeIf { it.isNotBlank() }?.let(::add)
            subText?.takeIf { it.isNotBlank() }?.let(::add)
            extraLines.map { it.trim() }.filter { it.isNotBlank() }.forEach(::add)
        }.distinct()

        if (candidates.isEmpty()) return null

        val joinedAll = candidates.joinToString(" | ")
        val direction = detectDirection(joinedAll)

        // Find distance token (prefer title or first line containing a distance)
        var distanceText = ""
        var distanceMeters: Int? = null
        for (line in candidates) {
            val match = distanceRegex.find(line)
            if (match != null && !etaRegex.containsMatchIn(line).and(line.contains("•"))) {
                distanceText = match.value.trim()
                distanceMeters = toMeters(match.groupValues[1], match.groupValues[2])
                break
            }
        }
        if (distanceText.isBlank()) {
            val match = distanceRegex.find(joinedAll)
            if (match != null) {
                distanceText = match.value.trim()
                distanceMeters = toMeters(match.groupValues[1], match.groupValues[2])
            }
        }

        // Find ETA / remaining trip summary (often in subText or a line containing time/bullet)
        val etaLine = listOfNotNull(subText, candidates.lastOrNull { it != title && etaRegex.containsMatchIn(it) })
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        // Find primary street / maneuver instruction (exclude pure distance or pure ETA lines)
        val primaryLine = candidates.firstOrNull { line ->
            val stripped = distanceRegex.replace(line, "").trim()
            stripped.isNotBlank() && line != etaLine
        } ?: candidates.firstOrNull { it != etaLine } ?: joinedAll

        val cleanedPrimary = cleanPrimaryText(primaryLine, distanceText)

        return NavigationInstruction(
            direction = direction,
            distanceText = distanceText,
            distanceMeters = distanceMeters,
            primaryText = cleanedPrimary.ifBlank { primaryLine },
            etaText = etaLine,
            rawSummary = joinedAll,
            timestampMs = nowMs
        )
    }

    fun detectDirection(raw: String): ManeuverDirection {
        val text = raw.lowercase()
        return when {
            text.containsAny("vòng xuyến", "bùng binh", "roundabout", "rotary") ->
                ManeuverDirection.ROUNDABOUT
            text.containsAny("quay đầu", "u-turn", "u turn", "make a u") ->
                ManeuverDirection.U_TURN
            text.containsAny("ngoặt gấp sang phải", "ngoặt gấp phải", "ngoặt phải", "sharp right") ->
                ManeuverDirection.SHARP_RIGHT
            text.containsAny("ngoặt gấp sang trái", "ngoặt gấp trái", "ngoặt trái", "sharp left") ->
                ManeuverDirection.SHARP_LEFT
            text.containsAny("chếch sang phải", "chếch phải", "slight right", "keep right", "bear right") ->
                ManeuverDirection.SLIGHT_RIGHT
            text.containsAny("chếch sang trái", "chếch trái", "slight left", "keep left", "bear left") ->
                ManeuverDirection.SLIGHT_LEFT
            text.containsAny("rẽ phải", "sang phải", "turn right", "right onto", "right toward") ->
                ManeuverDirection.TURN_RIGHT
            text.containsAny("rẽ trái", "sang trái", "turn left", "left onto", "left toward") ->
                ManeuverDirection.TURN_LEFT
            text.containsAny("nhập làn", "lối ra", "merge", "take exit", "exit onto", "ramp") ->
                ManeuverDirection.MERGE_EXIT
            text.containsAny("đến nơi", "điểm đến", "sắp tới", "arrived", "arrive", "destination") ->
                ManeuverDirection.ARRIVE
            text.containsAny("đi thẳng", "tiếp tục", "continue", "straight", "head ") ->
                ManeuverDirection.STRAIGHT
            else -> ManeuverDirection.UNKNOWN
        }
    }

    fun parseDistanceMeters(text: String): Int? {
        val match = distanceRegex.find(text) ?: return null
        return toMeters(match.groupValues[1], match.groupValues[2])
    }

    private fun toMeters(numberRaw: String, unitRaw: String): Int? {
        val value = numberRaw.replace(',', '.').toDoubleOrNull() ?: return null
        return when (unitRaw.lowercase()) {
            "km" -> (value * 1000.0).roundToInt()
            "m", "mét" -> value.roundToInt()
            "mi", "dặm" -> (value * 1609.34).roundToInt()
            "ft" -> (value * 0.3048).roundToInt()
            else -> null
        }
    }

    private fun cleanPrimaryText(line: String, distanceText: String): String {
        var result = line
        if (distanceText.isNotBlank() && result.startsWith(distanceText, ignoreCase = true)) {
            result = result.removePrefix(distanceText).trimStart(' ', '-', '•', ':')
        }
        return result.trim()
    }

    private fun String.containsAny(vararg needles: String): Boolean {
        return needles.any { this.contains(it) }
    }

    private fun extractRemoteViewTexts(context: Context, notification: Notification): List<String> {
        val result = mutableListOf<String>()
        val viewsToInspect: List<RemoteViews?> = listOf(notification.bigContentView, notification.contentView)
        for (remoteViews in viewsToInspect) {
            if (remoteViews == null) continue
            try {
                val container = FrameLayout(context)
                val appliedView = remoteViews.apply(context, container)
                collectTextViews(appliedView, result)
                if (result.isNotEmpty()) break
            } catch (_: Throwable) {
                // Ignore OEM/RemoteViews inflation incompatibilities gracefully
            }
        }
        return result
    }

    private fun collectTextViews(view: View, out: MutableList<String>) {
        if (view is TextView) {
            val content = view.text?.toString()?.trim().orEmpty()
            if (content.isNotBlank()) {
                out.add(content)
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }
}
