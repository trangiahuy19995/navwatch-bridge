package com.navwatch.bridge.model

enum class ManeuverDirection(
    val arrow: String,
    val emoji: String,
    val labelVi: String,
    val actionUpper: String
) {
    TURN_RIGHT("↱", "➡️", "Rẽ phải", "RẼ PHẢI"),
    TURN_LEFT("↰", "⬅️", "Rẽ trái", "RẼ TRÁI"),
    SLIGHT_RIGHT("↗", "↗️", "Chếch phải", "CHẾCH PHẢI"),
    SLIGHT_LEFT("↖", "↖️", "Chếch trái", "CHẾCH TRÁI"),
    SHARP_RIGHT("↪", "↪️", "Ngoặt gấp phải", "NGOẶT GẤP PHẢI"),
    SHARP_LEFT("↩", "↩️", "Ngoặt gấp trái", "NGOẶT GẤP TRÁI"),
    U_TURN("↺", "🔄", "Quay đầu", "QUAY ĐẦU"),
    ROUNDABOUT("⟳", "🔁", "Vào vòng xuyến", "VÒNG XUYẾN"),
    MERGE_EXIT("⑂", "🔀", "Nhập làn / Lối ra", "LỐI RA / NHẬP LÀN"),
    ARRIVE("🏁", "🏁", "Sắp đến nơi", "SẮP ĐẾN NƠI"),
    STRAIGHT("↑", "⬆️", "Đi thẳng", "ĐI THẲNG"),
    UNKNOWN("🧭", "🧭", "Chỉ đường", "CHỈ ĐƯỜNG")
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
    val timestampMs: Long,
    val roundaboutExit: Int? = null
) {
    fun maneuverKey(): String {
        val normalizedPrimary = primaryText
            .lowercase()
            .replace(Regex("\\d+(?:[.,]\\d+)?\\s*(km|m|mét|mi|ft)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return "${direction.name}|${roundaboutExit ?: ""}|$normalizedPrimary"
    }

    fun formatWatchTitle(): String {
        val actionLabel = if (direction == ManeuverDirection.ROUNDABOUT && roundaboutExit != null) {
            "${direction.actionUpper} (Lối ra $roundaboutExit)"
        } else {
            direction.actionUpper
        }

        val isImminentTurn = distanceMeters != null &&
            distanceMeters <= 60 &&
            direction != ManeuverDirection.STRAIGHT &&
            direction != ManeuverDirection.UNKNOWN

        return when {
            isImminentTurn && distanceText.isNotBlank() ->
                "⚠️ ${direction.emoji} $actionLabel NGAY ($distanceText)"
            distanceText.isNotBlank() ->
                "${direction.emoji} $actionLabel • $distanceText"
            else ->
                "${direction.emoji} $actionLabel"
        }
    }

    fun formatWatchBody(includeEta: Boolean): String {
        val street = primaryText.ifBlank { direction.labelVi }
        val streetLine = "📍 $street"
        return if (includeEta && etaText.isNotBlank()) {
            "$streetLine\n⏱ $etaText"
        } else {
            streetLine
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
