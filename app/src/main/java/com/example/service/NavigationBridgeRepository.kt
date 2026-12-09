package com.example.service

import android.content.Context
import com.example.ble.BleLink
import com.example.domain.HighwayDisplayMode
import com.example.domain.NavPreferences
import com.example.domain.NavigationData
import com.example.domain.NavigationPresets
import com.example.domain.SignalSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decoupled offline-first state hub shared between [MapsNotificationListenerService],
 * [BleLink], and the Compose UI. Works 100% independently when BLE is offline.
 */
object NavigationBridgeRepository {

    private val _navigationData = MutableStateFlow(NavigationPresets.parseSample(0))
    val navigationData: StateFlow<NavigationData> = _navigationData.asStateFlow()

    private val _highwayDisplayMode = MutableStateFlow(HighwayDisplayMode.STREET_NAME)
    val highwayDisplayMode: StateFlow<HighwayDisplayMode> = _highwayDisplayMode.asStateFlow()

    private val _isListenerBound = MutableStateFlow(false)
    val isListenerBound: StateFlow<Boolean> = _isListenerBound.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        val appCtx = context.applicationContext
        BleLink.init(appCtx)
        if (!initialized) {
            initialized = true
            _highwayDisplayMode.value = NavPreferences.getHighwayDisplayMode(appCtx)
        }
    }

    fun setHighwayDisplayMode(context: Context, mode: HighwayDisplayMode) {
        _highwayDisplayMode.value = mode
        NavPreferences.setHighwayDisplayMode(context.applicationContext, mode)
        val current = _navigationData.value
        BleLink.onNavigationUpdated(
            payload = current.blePayload(mode),
            isNavActive = current.isNavigating
        )
    }

    fun setListenerBound(bound: Boolean) {
        _isListenerBound.value = bound
    }

    /**
     * Publishes a live Google Maps update, immediately updating the on-screen 16x2 preview
     * and forwarding over BleLink using the active highway display mode.
     */
    fun publishLiveNavigation(data: NavigationData) {
        _navigationData.value = data
        val mode = _highwayDisplayMode.value
        BleLink.onNavigationUpdated(
            payload = data.blePayload(mode),
            isNavActive = data.isNavigating
        )
    }

    /**
     * Publishes a simulated navigation signal.
     */
    fun publishSimulatedNavigation(data: NavigationData) {
        _navigationData.value = data
        val mode = _highwayDisplayMode.value
        BleLink.onNavigationUpdated(
            payload = data.blePayload(mode),
            isNavActive = data.isNavigating
        )
    }

    /**
     * Clears active Maps navigation back to standby (IDLE) when the Maps notification is dismissed.
     */
    fun clearLiveNavigationIfActive() {
        if (_navigationData.value.source == SignalSource.LIVE_MAPS) {
            setStandby()
        }
    }

    fun setStandby() {
        val standby = NavigationData.standby()
        _navigationData.value = standby
        val mode = _highwayDisplayMode.value
        BleLink.onNavigationUpdated(
            payload = standby.blePayload(mode),
            isNavActive = false
        )
    }

    fun currentFormattedPayload(): String =
        _navigationData.value.blePayload(_highwayDisplayMode.value)
}
