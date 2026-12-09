package com.example.domain

/**
 * Enforces HD44780 16x2 LCD column limits and compact <64-byte ASCII BLE UART payloads.
 */
object LcdFormatter {

    const val LCD_COLS = 16
    const val LCD_ROWS = 2
    const val MAX_WIRE_BYTES = 63 // Strictly under 64 bytes including trailing '\n'

    /**
     * Formats Row 1 strictly within 16 characters:
     * 1. Preferred: "<distance> <icon> <actionText>" (e.g., "30m ← TURN LEFT")
     * 2. Tightened: "<distance><icon><actionText>"  (e.g., "150m↑GO STRAIGHT")
     * 3. Compact fallback for long distances (e.g., "1.2km ↑ STRAIGHT", "12.5km↑STRAIGHT")
     */
    fun formatRow1(distance: String, maneuver: ManeuverType): String {
        val dist = distance.trim()
        val icon = maneuver.previewIcon
        val action = maneuver.actionText

        if (dist.isEmpty()) {
            val noDist = "$icon $action"
            return if (noDist.length <= LCD_COLS) noDist else "$icon$action".take(LCD_COLS)
        }

        val standard = "$dist $icon $action"
        if (standard.length <= LCD_COLS) return standard

        val tightened = "$dist$icon$action"
        if (tightened.length <= LCD_COLS) return tightened

        val compactSpaced = "$dist $icon ${maneuver.compactAction}"
        if (compactSpaced.length <= LCD_COLS) return compactSpaced

        val compactTight = "$dist$icon${maneuver.compactAction}"
        if (compactTight.length <= LCD_COLS) return compactTight

        return tightened.take(LCD_COLS)
    }

    // Matches Vietnamese National Highway tokens like "QL49", "QL9D", "QL1A", "QL 14", or "QUOC LO 49"
    private val HIGHWAY_TOKEN_REGEX = Regex(
        pattern = "\\b(?:QL|QUOC\\s+LO)\\s*(\\d+[A-Z]?)\\b"
    )

    /**
     * Applies user preference for Vietnamese National Highway ("QL...") road names:
     * - "QL9D DIEN BIEN PHU" + STREET_NAME (default) -> "DIEN BIEN PHU"
     * - "QL9D DIEN BIEN PHU" + HIGHWAY_CODE -> "QL9D"
     * - "QL49" (no attached street name) -> "QL49" in both modes
     */
    fun applyHighwayPreference(
        normalizedStreet: String,
        highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME
    ): String {
        if (normalizedStreet.isBlank()) return ""
        val match = HIGHWAY_TOKEN_REGEX.find(normalizedStreet) ?: return normalizedStreet
        val highwayCode = "QL${match.groupValues[1]}"
        val remainingStreet = HIGHWAY_TOKEN_REGEX.replace(normalizedStreet, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', ',', '.', ':', ';')
            .trim()

        if (remainingStreet.isBlank()) {
            return highwayCode
        }

        return when (highwayMode) {
            HighwayDisplayMode.HIGHWAY_CODE -> highwayCode
            HighwayDisplayMode.STREET_NAME -> remainingStreet
        }
    }

    /**
     * Formats Row 2 strictly within 16 uppercase ASCII characters.
     * 1. Strips '/' onwards and normalizes Vietnamese diacritics to uppercase ASCII.
     * 2. Applies QL highway display preference (default: attached street name).
     * 3. If still > 16 chars, abbreviates every word except the last to its initial letter
     *    separated by dots (e.g. "HUYEN TRAN CONG CHUA" -> "H.T.C.CHUA").
     */
    fun formatRow2(
        streetName: String,
        highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME
    ): String {
        val clean = applyHighwayPreference(
            normalizedStreet = TextNormalizer.normalizeStreetName(streetName),
            highwayMode = highwayMode
        )
        if (clean.length <= LCD_COLS) return clean

        val words = clean.split(' ').filter { it.isNotEmpty() }
        if (words.size >= 2) {
            val initials = words.dropLast(1).joinToString(".") { it.first().toString() }
            val abbreviated = "$initials.${words.last()}"
            return if (abbreviated.length <= LCD_COLS) {
                abbreviated
            } else {
                abbreviated.take(LCD_COLS).trimEnd('.')
            }
        }

        return clean.take(LCD_COLS).trimEnd()
    }

    /**
     * Builds the compact ASCII payload:
     * NAV|<distance>|<iconCode>|<actionText>|<streetName>
     * Guarantees the wire packet (payload + "\n") stays strictly under 64 bytes.
     */
    fun buildBlePayload(
        data: NavigationData,
        highwayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME
    ): String {
        val cleanDistance = TextNormalizer.normalizeStreetName(data.distance)
            .lowercase()
            .replace(" ", "")
        val formattedStreet = formatRow2(data.streetName, highwayMode)
        val prefix = "NAV|$cleanDistance|${data.maneuver.iconCode}|${data.maneuver.actionText}|"
        // Reserve 1 byte for '\n' so wire packet length <= 63 (< 64 bytes)
        val maxStreetLen = (MAX_WIRE_BYTES - 1 - prefix.length).coerceAtLeast(0)
        val cappedStreet = if (formattedStreet.length <= maxStreetLen) {
            formattedStreet
        } else {
            formattedStreet.take(maxStreetLen).trimEnd()
        }
        return "$prefix$cappedStreet"
    }
}
