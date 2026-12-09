package com.example.domain

/**
 * Built-in simulation presets covering all 6 maneuvers and Vietnamese street names
 * so users can verify 16x2 LCD formatting and BLE payloads with zero hardware connected.
 */
data class SimulationSample(
    val maneuver: ManeuverType,
    val rawTitle: String,
    val rawText: String
)

object NavigationPresets {

    val samples: List<SimulationSample> = listOf(
        SimulationSample(
            maneuver = ManeuverType.TURN_LEFT,
            rawTitle = "30 m",
            rawText = "Rẽ trái vào Phan Chu Trinh"
        ),
        SimulationSample(
            maneuver = ManeuverType.TURN_RIGHT,
            rawTitle = "80 m",
            rawText = "Rẽ phải vào Huyền Trân Công chúa"
        ),
        SimulationSample(
            maneuver = ManeuverType.ROUNDABOUT,
            rawTitle = "200 m",
            rawText = "Tại vòng xuyến, đi theo lối ra thứ 2 vào Lê Lợi"
        ),
        SimulationSample(
            maneuver = ManeuverType.GO_STRAIGHT,
            rawTitle = "150 m",
            rawText = "Tiếp tục đi thẳng trên Trần Hưng Đạo"
        ),
        SimulationSample(
            maneuver = ManeuverType.BEAR_LEFT,
            rawTitle = "120 m",
            rawText = "Chếch trái vào Nguyễn Huệ"
        ),
        SimulationSample(
            maneuver = ManeuverType.BEAR_RIGHT,
            rawTitle = "1,2 km",
            rawText = "Chếch phải vào QL9D Điện biên phủ / đường HCM"
        )
    )

    fun parseSample(index: Int): NavigationData {
        val sample = samples[index.mod(samples.size)]
        return NavigationParser.parse(
            title = sample.rawTitle,
            text = sample.rawText,
            source = SignalSource.SIMULATED
        ) ?: NavigationData(
            distance = "30m",
            maneuver = sample.maneuver,
            streetName = "PHAN CHU TRINH",
            source = SignalSource.SIMULATED,
            rawTitle = sample.rawTitle,
            rawText = sample.rawText
        )
    }

    fun parseForManeuver(maneuver: ManeuverType): NavigationData {
        val idx = samples.indexOfFirst { it.maneuver == maneuver }.coerceAtLeast(0)
        return parseSample(idx)
    }
}
