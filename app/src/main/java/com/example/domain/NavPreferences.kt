package com.example.domain

import android.content.Context

/**
 * User preference for streets containing a Vietnamese National Highway ("QL...") prefix,
 * e.g. "QL9D Điện biên phủ / đường HCM":
 * - [STREET_NAME] (default): shows the attached street name ("DIEN BIEN PHU") when present,
 *   falling back to the highway code ("QL49") if no street name is attached.
 * - [HIGHWAY_CODE]: shows the highway code ("QL9D", "QL49").
 */
enum class HighwayDisplayMode {
    STREET_NAME,
    HIGHWAY_CODE
}

object NavPreferences {
    private const val PREFS_NAME = "navbridge_prefs"
    private const val KEY_HIGHWAY_MODE = "highway_display_mode"
    private const val KEY_LAST_BLE_ADDRESS = "last_ble_address"
    private const val KEY_LAST_BLE_NAME = "last_ble_name"

    fun getHighwayDisplayMode(context: Context): HighwayDisplayMode {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HIGHWAY_MODE, HighwayDisplayMode.STREET_NAME.name)
        return runCatching { HighwayDisplayMode.valueOf(raw ?: HighwayDisplayMode.STREET_NAME.name) }
            .getOrDefault(HighwayDisplayMode.STREET_NAME)
    }

    fun setHighwayDisplayMode(context: Context, mode: HighwayDisplayMode) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_HIGHWAY_MODE, mode.name).apply()
    }

    fun getLastBleDevice(context: Context): Pair<String, String>? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val address = prefs.getString(KEY_LAST_BLE_ADDRESS, null)?.takeIf { it.isNotBlank() } ?: return null
        val name = prefs.getString(KEY_LAST_BLE_NAME, "NAVI-LCD").orEmpty().ifBlank { "NAVI-LCD" }
        return address to name
    }

    fun saveLastBleDevice(context: Context, address: String, name: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_LAST_BLE_ADDRESS, address)
            .putString(KEY_LAST_BLE_NAME, name)
            .apply()
    }
}
