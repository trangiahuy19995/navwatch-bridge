package com.navwatch.bridge.model

enum class ManeuverDirection(
    val arrow: String,
    val labelVi: String
) {
    TURN_RIGHT("↱", "Rẽ phải"),
    TURN_LEFT("↰", "Rẽ trái"),
    SLIGHT_RIGHT("↗", "Chếch phải"),
    SLIGHT_LEFT("↖", "Chếch trái"),
    SHARP_RIGHT("↪", "Ngoặt gấp phải"),
    SHARP_LEFT("↩", "Ngoặt gấp trái"),
    U_TURN("↺", "Quay đầu"),
    ROUNDABOUT("⟳", "Vào vòng xuyến"),
    MERGE_EXIT("⑂", "Nhập làn / Lối ra"),
    ARRIVE("🏁", "Sắp đến nơi"),
    STRAIGHT("↑", "Đi thẳng"),
    UNKNOWN("🧭", "Chỉ đường")
}

enum class RelayMode {
    SMART_MILESTONES,
    INTERVAL
}

data class NavigationInstruction(
    val direction: ManeuverDirection,
    val distanceText: String,
    val distanceMeters: Int?,
    val primaryText: String,
    val etaText: String,
    val rawSummary: String,
    val timestampMs: Long
) {
    fun maneuverKey(): String {
        val normalizedPrimary = primaryText
            .lowercase()
            .replace(Regex("\\d+(?:[.,]\\d+)?\\s*(km|m|mét|mi|ft)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return "${direction.name}|$normalizedPrimary"
    }

    fun formatWatchTitle(): String {
        return if (distanceText.isNotBlank()) {
            "${direction.arrow} $distanceText • ${direction.labelVi}"
        } else {
            "${direction.arrow} ${direction.labelVi}"
        }
    }

    fun formatWatchBody(includeEta: Boolean): String {
        val street = primaryText.ifBlank { direction.labelVi }
        return if (includeEta && etaText.isNotBlank()) {
            "$street\n⏱ $etaText"
        } else {
            street
        }
    }
}

data class RelayLogEntry(
    val timeFormatted: String,
    val title: String,
    val body: String,
    val reason: String,
    val isSimulated: Boolean = false
)
