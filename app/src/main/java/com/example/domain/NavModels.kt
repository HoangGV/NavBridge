package com.example.domain

/**
 * Standardized 6-state maneuver set mapped to compact BLE icon codes,
 * 5x8 custom LCD glyphs, and uppercase ASCII action text.
 */
enum class ManeuverType(
    val iconCode: String,
    val previewIcon: String,
    val actionText: String,
    val compactAction: String,
    val shortLabel: String
) {
    TURN_LEFT(
        iconCode = "L",
        previewIcon = "←",
        actionText = "T LEFT",
        compactAction = "T L",
        shortLabel = "Left"
    ),
    TURN_RIGHT(
        iconCode = "R",
        previewIcon = "→",
        actionText = "T RIGHT",
        compactAction = "T R",
        shortLabel = "Right"
    ),
    ROUNDABOUT(
        iconCode = "RB",
        previewIcon = "↺",
        actionText = "ROUNDABOUT",
        compactAction = "ROUNDBT",
        shortLabel = "Roundabout"
    ),
    GO_STRAIGHT(
        iconCode = "S",
        previewIcon = "↑",
        actionText = "STRAIGHT",
        compactAction = "STR",
        shortLabel = "Straight"
    ),
    BEAR_LEFT(
        iconCode = "BL",
        previewIcon = "↖",
        actionText = "B LEFT",
        compactAction = "B L",
        shortLabel = "Bear L"
    ),
    BEAR_RIGHT(
        iconCode = "BR",
        previewIcon = "↗",
        actionText = "B RIGHT",
        compactAction = "B R",
        shortLabel = "Bear R"
    );

    companion object {
        fun fromPreviewChar(ch: Char): ManeuverType? =
            entries.firstOrNull { it.previewIcon.firstOrNull() == ch }
    }
}

enum class SignalSource {
    LIVE_MAPS,
    SIMULATED,
    STANDBY
}

data class NavigationData(
    val distance: String,
    val maneuver: ManeuverType,
    val streetName: String,
    val source: SignalSource,
    val rawTitle: String = "",
    val rawText: String = "",
    val timestampMs: Long = System.currentTimeMillis()
) {
    val isNavigating: Boolean
        get() = source != SignalSource.STANDBY

    val lcdRow1: String
        get() = if (source == SignalSource.STANDBY) {
            "NAVBRIDGE READY"
        } else {
            LcdFormatter.formatRow1(distance, maneuver)
        }

    fun lcdRow2(highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME): String =
        if (source == SignalSource.STANDBY) {
            "AWAITING MAPS..."
        } else {
            LcdFormatter.formatRow2(streetName, highwayMode)
        }

    val lcdRow2: String
        get() = lcdRow2(HighwayDisplayMode.STREET_NAME)

    /**
     * Exact single-line ASCII BLE payload without trailing newline (for UI inspection & copy).
     * Example: NAV|30m|L|T LEFT|PHAN CHU TRINH
     */
    fun blePayload(highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME): String =
        if (source == SignalSource.STANDBY) {
            "NAV|0m|S|STRAIGHT|IDLE"
        } else {
            LcdFormatter.buildBlePayload(this, highwayMode)
        }

    val blePayload: String
        get() = blePayload(HighwayDisplayMode.STREET_NAME)

    /**
     * Wire packet terminated with '\n' for ESP32 Nordic UART Service RX characteristic.
     */
    fun bleWirePacket(highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME): String =
        "${blePayload(highwayMode)}\n"

    val bleWirePacket: String
        get() = bleWirePacket(HighwayDisplayMode.STREET_NAME)

    /**
     * 2-line formatted text matching the 16x2 LCD preview.
     */
    fun lcdTwoLineText(highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME): String =
        "$lcdRow1\n${lcdRow2(highwayMode)}"

    val lcdTwoLineText: String
        get() = lcdTwoLineText(HighwayDisplayMode.STREET_NAME)

    fun wireByteCount(highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME): Int =
        bleWirePacket(highwayMode).toByteArray(Charsets.UTF_8).size

    val wireByteCount: Int
        get() = wireByteCount(HighwayDisplayMode.STREET_NAME)

    companion object {
        fun standby(): NavigationData = NavigationData(
            distance = "0m",
            maneuver = ManeuverType.GO_STRAIGHT,
            streetName = "IDLE",
            source = SignalSource.STANDBY
        )
    }
}
