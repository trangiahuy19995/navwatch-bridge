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
    const val GOOGLE_MAPS_GO_PACKAGE = "com.google.android.apps.mapslite"

    private val supportedPackages = setOf(GOOGLE_MAPS_PACKAGE, GOOGLE_MAPS_GO_PACKAGE)

    private val distanceRegex = Regex(
        """(\d+(?:[.,]\d+)?)\s*(km|mét|m|mi|dặm|ft)\b""",
        RegexOption.IGNORE_CASE
    )

    private val etaRegex = Regex(
        """(\b\d+\s*(?:phút|giờ|min|mins|hr|hrs|h)\b|\b\d{1,2}:\d{2}\b)""",
        RegexOption.IGNORE_CASE
    )

    private val roundaboutExitRegex = Regex(
        """(?:lối ra(?: thứ)?\s*(\d+)|(\d+)(?:st|nd|rd|th)\s*exit|exit\s*(\d+))""",
        RegexOption.IGNORE_CASE
    )

    private val nonNavKeywords = listOf(
        "offline map", "bản đồ ngoại tuyến", "downloading", "đang tải xuống",
        "timeline", "dòng thời gian", "upload", "đang tải lên"
    )

    fun isSupportedMapsPackage(packageName: String?): Boolean {
        return packageName != null && packageName in supportedPackages
    }

    fun isGoogleMapsNavigation(sbn: StatusBarNotification, extractedLines: List<String> = emptyList()): Boolean {
        if (!isSupportedMapsPackage(sbn.packageName)) return false
        val notification = sbn.notification ?: return false

        if (notification.category == Notification.CATEGORY_NAVIGATION) {
            return true
        }

        val channelId = notification.channelId.orEmpty().lowercase()
        if (channelId.contains("nav") ||
            channelId.contains("direction") ||
            channelId.contains("route") ||
            channelId.contains("driving")
        ) {
            return true
        }

        if (sbn.isOngoing) {
            val combined = buildString {
                val extras = notification.extras
                append(extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty())
                append(' ')
                append(extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty())
                append(' ')
                append(extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty())
                append(' ')
                append(extractedLines.joinToString(" "))
            }.lowercase()

            if (nonNavKeywords.any { combined.contains(it) }) {
                return false
            }
            if (distanceRegex.containsMatchIn(combined) ||
                etaRegex.containsMatchIn(combined) ||
                detectDirection(combined) != ManeuverDirection.UNKNOWN
            ) {
                return true
            }
            return extractedLines.isNotEmpty()
        }

        return false
    }

    fun parse(context: Context, sbn: StatusBarNotification, nowMs: Long = System.currentTimeMillis()): NavigationInstruction? {
        if (!isSupportedMapsPackage(sbn.packageName)) return null
        val notification = sbn.notification ?: return null
        val extras = notification.extras

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val infoText = extras?.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim()
        val titleBig = extras?.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim()
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        val remoteTexts = extractRemoteViewTexts(context, sbn.packageName, notification)
        val allExtraLines = buildList {
            titleBig?.takeIf { it.isNotBlank() }?.let(::add)
            infoText?.takeIf { it.isNotBlank() }?.let(::add)
            addAll(textLines)
            addAll(remoteTexts)
        }.distinct()

        if (!isGoogleMapsNavigation(sbn, allExtraLines)) {
            return null
        }

        return parseFromTexts(
            title = title,
            text = text,
            subText = subText,
            bigText = bigText,
            extraLines = allExtraLines,
            nowMs = nowMs
        )
    }

    fun describeForDiagnostics(context: Context, sbn: StatusBarNotification): String {
        val n = sbn.notification
        val extras = n?.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val sub = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val rvTexts = if (n != null) extractRemoteViewTexts(context, sbn.packageName, n) else emptyList()
        return "pkg=${sbn.packageName}, ch=${n?.channelId}, cat=${n?.category}, ongoing=${sbn.isOngoing}, title='$title', text='$text', sub='$sub', rv=${rvTexts.take(4)}"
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
        val roundaboutExit = if (direction == ManeuverDirection.ROUNDABOUT) {
            extractRoundaboutExit(joinedAll)
        } else {
            null
        }

        // Find distance token (prefer line without ETA bullet summary)
        var distanceText = ""
        var distanceMeters: Int? = null
        for (line in candidates) {
            val match = distanceRegex.find(line)
            if (match != null && !(etaRegex.containsMatchIn(line) && line.contains("•"))) {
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

        // Find ETA / remaining trip summary
        val etaLine = listOfNotNull(
            subText?.takeIf { it.isNotBlank() },
            candidates.lastOrNull { it != title && etaRegex.containsMatchIn(it) }
        ).firstOrNull().orEmpty()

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
            timestampMs = nowMs,
            roundaboutExit = roundaboutExit
        )
    }

    fun detectDirection(raw: String): ManeuverDirection {
        val text = raw.lowercase()
        return when {
            text.containsAny("vòng xuyến", "bùng binh", "vòng xoay", "roundabout", "rotary") ->
                ManeuverDirection.ROUNDABOUT
            text.containsAny("quay đầu", "vòng lại", "quay lại", "u-turn", "u turn", "make a u") ->
                ManeuverDirection.U_TURN
            text.containsAny("ngoặt gấp sang phải", "ngoặt gấp phải", "ngoặt phải", "rẽ gắt phải", "sharp right") ->
                ManeuverDirection.SHARP_RIGHT
            text.containsAny("ngoặt gấp sang trái", "ngoặt gấp trái", "ngoặt trái", "rẽ gắt trái", "sharp left") ->
                ManeuverDirection.SHARP_LEFT
            text.containsAny("chếch sang phải", "chếch phải", "giữ bên phải", "đi bên phải", "làn bên phải", "slight right", "keep right", "bear right") ->
                ManeuverDirection.SLIGHT_RIGHT
            text.containsAny("chếch sang trái", "chếch trái", "giữ bên trái", "đi bên trái", "làn bên trái", "slight left", "keep left", "bear left") ->
                ManeuverDirection.SLIGHT_LEFT
            text.containsAny("rẽ phải", "sang phải", "quẹo phải", "cua phải", "turn right", "right onto", "right toward") ->
                ManeuverDirection.TURN_RIGHT
            text.containsAny("rẽ trái", "sang trái", "quẹo trái", "cua trái", "turn left", "left onto", "left toward") ->
                ManeuverDirection.TURN_LEFT
            text.containsAny("nhập làn", "lối ra", "cầu vượt", "hầm chui", "tách làn", "merge", "take exit", "exit onto", "ramp") ->
                ManeuverDirection.MERGE_EXIT
            text.containsAny("đến nơi", "điểm đến", "đã đến", "sắp tới", "arrived", "arrive", "destination") ->
                ManeuverDirection.ARRIVE
            text.containsAny("đi thẳng", "tiếp tục", "theo đường", "về hướng", "continue", "straight", "head ") ->
                ManeuverDirection.STRAIGHT
            else -> ManeuverDirection.UNKNOWN
        }
    }

    fun extractRoundaboutExit(raw: String): Int? {
        val match = roundaboutExitRegex.find(raw) ?: return null
        return listOf(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            .firstOrNull { it.isNotBlank() }
            ?.toIntOrNull()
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

    @Suppress("DEPRECATION")
    private fun extractRemoteViewTexts(
        context: Context,
        packageName: String,
        notification: Notification
    ): List<String> {
        val result = linkedSetOf<String>()
        val viewsToInspect: List<RemoteViews?> = listOf(
            notification.bigContentView,
            notification.contentView,
            notification.headsUpContentView
        )

        val packageContext = runCatching {
            context.createPackageContext(packageName, Context.CONTEXT_IGNORE_SECURITY)
        }.getOrDefault(context)

        for (remoteViews in viewsToInspect) {
            if (remoteViews == null) continue

            runCatching {
                val container = FrameLayout(packageContext)
                val appliedView = remoteViews.apply(packageContext, container)
                collectTextViews(appliedView, result)
            }

            if (result.isEmpty()) {
                extractViaActionsReflection(remoteViews, result)
            }
        }
        return result.toList()
    }

    private fun extractViaActionsReflection(remoteViews: RemoteViews, out: MutableSet<String>) {
        runCatching {
            val actionsField = findField(remoteViews.javaClass, "mActions") ?: return
            actionsField.isAccessible = true
            val actions = actionsField.get(remoteViews) as? List<*> ?: return
            for (action in actions) {
                if (action == null) continue
                val methodName = runCatching {
                    findField(action.javaClass, "methodName")?.apply { isAccessible = true }?.get(action) as? String
                }.getOrNull()
                if (methodName != null && methodName != "setText" && methodName != "setContentDescription") {
                    continue
                }
                val valueField = findField(action.javaClass, "value") ?: continue
                valueField.isAccessible = true
                val rawValue = valueField.get(action)
                if (rawValue is CharSequence) {
                    val str = rawValue.toString().trim()
                    if (str.isNotBlank()) {
                        out.add(str)
                    }
                }
            }
        }
    }

    private fun findField(clazz: Class<*>, name: String): java.lang.reflect.Field? {
        var current: Class<*>? = clazz
        while (current != null) {
            runCatching { return current.getDeclaredField(name) }
            current = current.superclass
        }
        return null
    }

    private fun collectTextViews(view: View, out: MutableSet<String>) {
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
