package com.example

import com.example.ble.BleStatus
import com.example.domain.HighwayDisplayMode
import com.example.domain.LcdFormatter
import com.example.domain.ManeuverType
import com.example.domain.NavigationParser
import com.example.domain.NavigationPresets
import com.example.domain.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationParserAndFormatterTest {

    @Test
    fun vietnameseDiacriticsAndSlashCuttingNormalizedToUpperAscii() {
        assertEquals("PHAN CHU TRINH", TextNormalizer.normalizeStreetName("Phan Chu Trinh"))
        assertEquals("LE LOI", TextNormalizer.normalizeStreetName("Lê Lợi"))
        assertEquals("TRAN HUNG DAO", TextNormalizer.normalizeStreetName("Trần Hưng Đạo"))
        assertEquals("NGUYEN HUE", TextNormalizer.normalizeStreetName("Nguyễn Huệ"))
        assertEquals("DIEN BIEN PHU", TextNormalizer.normalizeStreetName("Điện Biên Phủ"))
        assertEquals(
            "QL9D DIEN BIEN PHU",
            TextNormalizer.normalizeStreetName("QL9D Điện biên phủ / đường HCM")
        )
    }

    @Test
    fun actionTextMatchesCompactAbbreviationRules() {
        assertEquals("T LEFT", ManeuverType.TURN_LEFT.actionText)
        assertEquals("T RIGHT", ManeuverType.TURN_RIGHT.actionText)
        assertEquals("B LEFT", ManeuverType.BEAR_LEFT.actionText)
        assertEquals("B RIGHT", ManeuverType.BEAR_RIGHT.actionText)
        assertEquals("STRAIGHT", ManeuverType.GO_STRAIGHT.actionText)
        assertEquals("ROUNDABOUT", ManeuverType.ROUNDABOUT.actionText)
    }

    @Test
    fun highwayPreferenceSupportsDefaultStreetNameAndHighwayCode() {
        val nav = NavigationParser.parse(
            title = "1,2 km",
            text = "Chếch phải vào QL9D Điện biên phủ / đường HCM"
        )!!

        // Default (STREET_NAME): strips QL9D and shows "DIEN BIEN PHU"
        assertEquals("DIEN BIEN PHU", nav.lcdRow2(HighwayDisplayMode.STREET_NAME))
        assertEquals("NAV|1.2km|BR|B RIGHT|DIEN BIEN PHU", nav.blePayload(HighwayDisplayMode.STREET_NAME))

        // Optional (HIGHWAY_CODE): shows "QL9D"
        assertEquals("QL9D", nav.lcdRow2(HighwayDisplayMode.HIGHWAY_CODE))
        assertEquals("NAV|1.2km|BR|B RIGHT|QL9D", nav.blePayload(HighwayDisplayMode.HIGHWAY_CODE))

        // Standalone highway without attached street name shows "QL49" in both modes
        val qlOnly = NavigationParser.parse(
            title = "500 m",
            text = "Tiếp tục đi thẳng trên QL49"
        )!!
        assertEquals("QL49", qlOnly.lcdRow2(HighwayDisplayMode.STREET_NAME))
        assertEquals("QL49", qlOnly.lcdRow2(HighwayDisplayMode.HIGHWAY_CODE))
        assertEquals("NAV|500m|S|STRAIGHT|QL49", qlOnly.blePayload(HighwayDisplayMode.STREET_NAME))
    }

    @Test
    fun streetNameOver16CharsAbbreviatesInitialsExceptLastWord() {
        assertEquals("H.T.C.CHUA", LcdFormatter.formatRow2("Huyền Trân Công chúa"))
        assertEquals("N.T.M.KHAI", LcdFormatter.formatRow2("Nguyễn Thị Minh Khai"))
        assertEquals("PHAN CHU TRINH", LcdFormatter.formatRow2("Phan Chu Trinh"))

        val nav = NavigationParser.parse(
            title = "80 m",
            text = "Rẽ phải vào Huyền Trân Công chúa"
        )!!
        assertEquals("80m → T RIGHT", nav.lcdRow1)
        assertEquals("H.T.C.CHUA", nav.lcdRow2)
        assertEquals("NAV|80m|R|T RIGHT|H.T.C.CHUA", nav.blePayload)
    }

    @Test
    fun row1AutoTightensSpacingToFit16Columns() {
        assertEquals("30m ← T LEFT", LcdFormatter.formatRow1("30m", ManeuverType.TURN_LEFT))
        assertEquals("30m → T RIGHT", LcdFormatter.formatRow1("30m", ManeuverType.TURN_RIGHT))
        assertEquals("150m ↑ STRAIGHT", LcdFormatter.formatRow1("150m", ManeuverType.GO_STRAIGHT))
        assertEquals("1.2km ↑ STRAIGHT", LcdFormatter.formatRow1("1.2km", ManeuverType.GO_STRAIGHT))
        assertEquals("120m ↖ B LEFT", LcdFormatter.formatRow1("120m", ManeuverType.BEAR_LEFT))
        assertEquals("1.2km ↗ B RIGHT", LcdFormatter.formatRow1("1.2km", ManeuverType.BEAR_RIGHT))
        assertEquals("200m↺ROUNDABOUT", LcdFormatter.formatRow1("200m", ManeuverType.ROUNDABOUT))
    }

    @Test
    fun bleStatusTextMatchesExactSpecification() {
        assertEquals("BLE: chưa kết nối", BleStatus.Disconnected.statusText)
        assertEquals("BLE: đang quét…", BleStatus.Scanning.statusText)
        assertEquals("BLE: đang kết nối…", BleStatus.Connecting("NAVI-LCD", "AA:BB").statusText)
        assertEquals("BLE: đã kết nối – NAVI-LCD", BleStatus.Connected("NAVI-LCD", "AA:BB").statusText)
        assertEquals("BLE: lỗi – timeout", BleStatus.Error("timeout").statusText)
    }

    @Test
    fun ignoresNonNavigationMapsNotifications() {
        val nonNav = NavigationParser.parse(
            title = "Share your review",
            text = "How was Coffee House?"
        )
        assertNull(nonNav)
    }

    @Test
    fun allSixPresetsFitLcdAndBleByteLimitsInBothHighwayModes() {
        assertEquals(6, NavigationPresets.samples.size)
        for (mode in HighwayDisplayMode.entries) {
            NavigationPresets.samples.indices.forEach { idx ->
                val nav = NavigationPresets.parseSample(idx)
                assertNotNull(nav)
                assertTrue("Row 1 > 16: '${nav.lcdRow1}'", nav.lcdRow1.length <= 16)
                assertTrue("Row 2 > 16: '${nav.lcdRow2(mode)}'", nav.lcdRow2(mode).length <= 16)
                assertTrue("Wire bytes >= 64: ${nav.wireByteCount(mode)}", nav.wireByteCount(mode) < 64)
                assertTrue(
                    "Payload must be pure ASCII: ${nav.blePayload(mode)}",
                    nav.blePayload(mode).all { it.code in 0x20..0x7E }
                )
            }
        }
    }
}
