package com.example.domain

import java.util.Locale

/**
 * Parses live Vietnamese and English Google Maps navigation notifications
 * into structured [NavigationData] without any external APIs.
 */
object NavigationParser {

    // Matches "30 m", "150m", "1.2 km", "1,2 km", "500 ft", "0.3 mi", "200 yd"
    private val DISTANCE_REGEX = Regex(
        pattern = "(?i)\\b(\\d+(?:[.,]\\d+)?)\\s*(km|m|ft|mi|yd)\\b"
    )

    // Prepositions introducing target road names in Vietnamese and English (excluding "lối ra" = exit)
    private val STREET_PREPOSITION_REGEX = Regex(
        pattern = "(?i)(?<!lối\\s)(?:\\b(?:vào|ra|lên|trên|theo\\s+hướng|về\\s+hướng|hướng|đến|onto|toward|towards|into|via|along)\\b)\\s+"
    )

    // Strip leading maneuver instructions when extracting fallback street names
    private val LEADING_NOISE_REGEX = Regex(
        pattern = "(?i)^(?:sau\\s+\\d+(?:[.,]\\d+)?\\s*(?:km|m|ft|mi|yd)\\s*(?:nữa)?[,\\s-]*)?" +
            "(?:in\\s+\\d+(?:[.,]\\d+)?\\s*(?:km|m|ft|mi|yd)[,\\s-]*)?" +
            "(?:\\d+(?:[.,]\\d+)?\\s*(?:km|m|ft|mi|yd)\\s*[·•\\-,:\\s]*)?" +
            "(?:tại\\s+vòng\\s+(?:xuyến|xoay)[^,]*,\\s*)?" +
            "(?:at\\s+the\\s+roundabout[^,]*,\\s*)?" +
            "(?:đi\\s+theo\\s+lối\\s+ra\\s+thứ\\s+\\d+\\s*)?" +
            "(?:take\\s+the\\s+\\d+(?:st|nd|rd|th)\\s+exit\\s*)?" +
            "(?:tiếp\\s+tục\\s+)?(?:đi\\s+thẳng|chạy\\s+thẳng|rẽ\\s+trái|rẽ\\s+phải|quẹo\\s+trái|quẹo\\s+phải|" +
            "chếch\\s+(?:sang\\s+)?trái|chếch\\s+(?:sang\\s+)?phải|giữ\\s+bên\\s+trái|giữ\\s+bên\\s+phải|" +
            "vòng\\s+xuyến|vòng\\s+xoay|turn\\s+left|turn\\s+right|sharp\\s+left|sharp\\s+right|" +
            "bear\\s+left|bear\\s+right|slight\\s+left|slight\\s+right|keep\\s+left|keep\\s+right|" +
            "go\\s+straight|continue\\s+straight|continue|roundabout|head\\s+(?:north|south|east|west|straight)?)" +
            "\\s*(?:vào|ra|lên|trên|theo\\s+hướng|về\\s+hướng|onto|toward|towards|on|into|via)?\\s*[·•\\-,:\\s]*"
    )

    // Trim ETA segments like "· 12 phút" or "· 5 min" if concatenated
    private val TRAILING_META_REGEX = Regex(
        pattern = "(?i)\\s*[·•|]\\s*(?:\\d+\\s*(?:phút|giờ|min|hr|h|km|m)\\b.*|ETA.*)$"
    )

    private val ROUNDABOUT_KEYWORDS = listOf(
        "vong xuyen", "vong xoay", "bung binh", "loi ra thu",
        "roundabout", "rotary", "traffic circle"
    )
    private val BEAR_LEFT_KEYWORDS = listOf(
        "chech trai", "chech sang trai", "lech trai", "nghieng trai",
        "giu ben trai", "di ve phia ben trai", "lan ben trai",
        "bear left", "slight left", "keep left", "fork left", "ramp left"
    )
    private val BEAR_RIGHT_KEYWORDS = listOf(
        "chech phai", "chech sang phai", "lech phai", "nghieng phai",
        "giu ben phai", "di ve phia ben phai", "lan ben phai",
        "bear right", "slight right", "keep right", "fork right", "ramp right"
    )
    private val TURN_LEFT_KEYWORDS = listOf(
        "re trai", "queo trai", "sang trai", "ngoan trai",
        "turn left", "sharp left", "left onto", "left toward", "left at"
    )
    private val TURN_RIGHT_KEYWORDS = listOf(
        "re phai", "queo phai", "sang phai", "ngoan phai",
        "turn right", "sharp right", "right onto", "right toward", "right at"
    )
    private val GO_STRAIGHT_KEYWORDS = listOf(
        "di thang", "tiep tuc", "chay thang", "thang tien",
        "go straight", "continue", "proceed", "straight"
    )

    /**
     * Parses notification fields from Google Maps or a single raw test string.
     * Returns null if the text does not look like a navigation update.
     */
    fun parse(
        title: String,
        text: String = "",
        subText: String = "",
        bigText: String = "",
        source: SignalSource = SignalSource.LIVE_MAPS
    ): NavigationData? {
        val cleanTitle = TextNormalizer.stripAfterSlash(title)
        val cleanText = TextNormalizer.stripAfterSlash(text)
        val cleanBig = TextNormalizer.stripAfterSlash(bigText)
        val cleanSub = TextNormalizer.stripAfterSlash(subText)

        if (cleanTitle.isEmpty() && cleanText.isEmpty() && cleanBig.isEmpty()) {
            return null
        }

        // Extract maneuver distance (prioritize title -> text -> bigText; avoid ETA subText unless needed)
        val distance = extractDistance(cleanTitle)
            ?: extractDistance(cleanText)
            ?: extractDistance(cleanBig)

        val combinedForManeuver = listOf(cleanTitle, cleanText, cleanBig)
            .filter { it.isNotBlank() }
            .joinToString(" ")

        val detectedManeuver = detectManeuver(combinedForManeuver)

        // Ignore non-navigation Maps notifications (ratings, offline map promos, etc.)
        if (distance == null && detectedManeuver == null) {
            return null
        }

        val maneuver = detectedManeuver ?: ManeuverType.GO_STRAIGHT
        val resolvedDistance = distance ?: "0m"

        val street = extractStreetName(
            title = cleanTitle,
            text = cleanText,
            bigText = cleanBig
        ).ifBlank {
            // Check subText only if it doesn't look like ETA ("12 min · 4.2 km")
            if (cleanSub.isNotBlank() && !isEtaLike(cleanSub)) {
                TextNormalizer.normalizeStreetName(cleanSub)
            } else {
                ""
            }
        }.ifBlank { "FOLLOW ROUTE" }

        return NavigationData(
            distance = resolvedDistance,
            maneuver = maneuver,
            streetName = street,
            source = source,
            rawTitle = title.trim(),
            rawText = text.trim().ifBlank { bigText.trim() }
        )
    }

    /**
     * Convenience parser for a single pasted/typed raw string in the test inspector.
     */
    fun parseRawString(raw: String, source: SignalSource = SignalSource.SIMULATED): NavigationData? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return if (lines.size >= 2) {
            parse(title = lines[0], text = lines.drop(1).joinToString(" "), source = source)
        } else {
            parse(title = trimmed, text = "", source = source)
        }
    }

    internal fun extractDistance(input: String): String? {
        if (input.isBlank()) return null
        val match = DISTANCE_REGEX.find(input) ?: return null
        val number = match.groupValues[1].replace(',', '.')
        val unit = match.groupValues[2].lowercase(Locale.US)
        return "$number$unit"
    }

    internal fun detectManeuver(input: String): ManeuverType? {
        if (input.isBlank()) return null

        // Direct symbol match (if present in custom strings)
        for (ch in input) {
            val fromArrow = ManeuverType.fromPreviewChar(ch)
            if (fromArrow != null) return fromArrow
        }

        val normalized = TextNormalizer.toSearchableAscii(input)

        // Check specific patterns before generic left/right
        if (ROUNDABOUT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.ROUNDABOUT
        if (BEAR_LEFT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.BEAR_LEFT
        if (BEAR_RIGHT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.BEAR_RIGHT
        if (TURN_LEFT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.TURN_LEFT
        if (TURN_RIGHT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.TURN_RIGHT
        if (GO_STRAIGHT_KEYWORDS.any { normalized.contains(it) }) return ManeuverType.GO_STRAIGHT

        // Bare direction words as a last resort (e.g., "Left - Phan Chu Trinh")
        if (Regex("\\bleft\\b|\\btrai\\b").containsMatchIn(normalized)) return ManeuverType.TURN_LEFT
        if (Regex("\\bright\\b|\\bphai\\b").containsMatchIn(normalized)) return ManeuverType.TURN_RIGHT

        return null
    }

    internal fun extractStreetName(title: String, text: String, bigText: String): String {
        val candidates = listOf(bigText, text, title).filter { it.isNotBlank() }

        // 1. Prefer explicit preposition capture ("vào Phan Chu Trinh", "onto Main St")
        for (candidate in candidates) {
            val cleaned = TRAILING_META_REGEX.replace(candidate, "").trim()
            val matches = STREET_PREPOSITION_REGEX.findAll(cleaned).toList()
            if (matches.isNotEmpty()) {
                val startIndex = matches.last().range.last + 1
                val rawStreet = if (startIndex < cleaned.length) cleaned.substring(startIndex).trim() else ""
                val normalized = TextNormalizer.normalizeStreetName(rawStreet)
                if (normalized.isNotBlank()) return normalized
            }
        }

        // 2. If `text` has no maneuver keyword and no distance (classic Maps: title="30 m", text="Phan Chu Trinh")
        if (text.isNotBlank() && extractDistance(text) == null && detectManeuver(text) == null) {
            val cleaned = TRAILING_META_REGEX.replace(text, "").trim()
            val normalized = TextNormalizer.normalizeStreetName(cleaned)
            if (normalized.isNotBlank()) return normalized
        }

        // 3. Strip distance and maneuver verbs from text, bigText, then title
        for (candidate in listOf(text, bigText, title).filter { it.isNotBlank() }) {
            val noMeta = TRAILING_META_REGEX.replace(candidate, "").trim()
            val stripped = LEADING_NOISE_REGEX.replace(noMeta, "").trim()
            val withoutDistance = DISTANCE_REGEX.replace(stripped, "").trim()
            val normalized = TextNormalizer.normalizeStreetName(withoutDistance)
            if (normalized.isNotBlank() && normalized.length >= 2) {
                return normalized
            }
        }

        return ""
    }

    private fun isEtaLike(input: String): Boolean {
        val lower = TextNormalizer.toSearchableAscii(input)
        return lower.contains("phut") || lower.contains("min") || lower.contains("eta") ||
            Regex("\\d{1,2}:\\d{2}").containsMatchIn(lower)
    }
}
