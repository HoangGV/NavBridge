package com.example.domain

import java.text.Normalizer
import java.util.Locale

/**
 * Strips Vietnamese diacritics (including Đ/đ), normalizes punctuation,
 * and emits pure uppercase printable ASCII safe for HD44780 16x2 LCDs and BLE UART packets.
 */
object TextNormalizer {

    private val COMBINING_DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val MULTI_SPACE = Regex("\\s+")

    /**
     * Converts any Vietnamese/Unicode string to clean lowercase ASCII for keyword matching.
     */
    fun toSearchableAscii(input: String): String {
        if (input.isBlank()) return ""
        val preMapped = replaceSpecialLetters(input)
        val decomposed = Normalizer.normalize(preMapped, Normalizer.Form.NFD)
        val stripped = COMBINING_DIACRITICS.replace(decomposed, "")
        return MULTI_SPACE.replace(stripped, " ").trim().lowercase(Locale.US)
    }

    /**
     * Trims everything from the first '/' symbol onwards.
     * Example: "QL9D Điện biên phủ / đường HCM" -> "QL9D Điện biên phủ"
     */
    fun stripAfterSlash(input: String): String {
        val slashIdx = input.indexOf('/')
        return if (slashIdx >= 0) input.substring(0, slashIdx).trim() else input.trim()
    }

    /**
     * Converts a street name to clean UPPERCASE ASCII without diacritics,
     * cutting from '/' onwards and removing pipe delimiters ('|') to keep BLE framing intact.
     */
    fun normalizeStreetName(input: String): String {
        if (input.isBlank()) return ""
        val beforeSlash = stripAfterSlash(input)
        if (beforeSlash.isBlank()) return ""

        val preMapped = replaceSpecialLetters(beforeSlash)
            .replace('\u00A0', ' ')
            .replace('–', '-')
            .replace('—', '-')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace('|', ' ')

        val decomposed = Normalizer.normalize(preMapped, Normalizer.Form.NFD)
        val noDiacritics = COMBINING_DIACRITICS.replace(decomposed, "")

        val asciiBuilder = StringBuilder(noDiacritics.length)
        for (ch in noDiacritics) {
            if (ch.code in 0x20..0x7E) {
                asciiBuilder.append(ch)
            }
        }

        return MULTI_SPACE.replace(asciiBuilder.toString(), " ")
            .trim()
            .trim('-', ',', '.', ':', ';')
            .trim()
            .uppercase(Locale.US)
    }

    private fun replaceSpecialLetters(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'Đ' -> sb.append('D')
                'đ' -> sb.append('d')
                'Ł' -> sb.append('L')
                'ł' -> sb.append('l')
                'Ø' -> sb.append('O')
                'ø' -> sb.append('o')
                'ß' -> sb.append("ss")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
