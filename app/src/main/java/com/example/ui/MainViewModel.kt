package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ble.BleLink
import com.example.ble.BleStatus
import com.example.ble.ScannedBleDevice
import com.example.domain.HighwayDisplayMode
import com.example.domain.ManeuverType
import com.example.domain.NavigationData
import com.example.domain.NavigationPresets
import com.example.service.NavigationBridgeRepository
import com.example.service.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val navigation: NavigationData = NavigationPresets.parseSample(0),
    val highwayDisplayMode: HighwayDisplayMode = HighwayDisplayMode.STREET_NAME,
    val notificationAccessGranted: Boolean = false,
    val listenerBound: Boolean = false,
    val blePermissionGranted: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val bleStatus: BleStatus = BleStatus.Disconnected,
    val matchedDevices: List<ScannedBleDevice> = emptyList(),
    val lastWriteTime: String? = null,
    val txCount: Int = 0,
    val currentPresetIndex: Int = 0,
    val payloadCopied: Boolean = false,
    val lcdCopied: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    init {
        NavigationBridgeRepository.init(application)
        BleLink.autoReconnectIfSaved()
    }

    private val _permissionSnapshot = MutableStateFlow(readPermissionSnapshot())
    private val _localUi = MutableStateFlow(LocalUiState())

    val uiState: StateFlow<MainUiState> = combine(
        NavigationBridgeRepository.navigationData,
        NavigationBridgeRepository.highwayDisplayMode,
        NavigationBridgeRepository.isListenerBound,
        BleLink.status,
        BleLink.matchedDevices,
        BleLink.lastWriteTime,
        BleLink.txCount,
        _permissionSnapshot,
        _localUi
    ) { values ->
        val nav = values[0] as NavigationData
        val highwayMode = values[1] as HighwayDisplayMode
        val bound = values[2] as Boolean
        val bleStatus = values[3] as BleStatus
        @Suppress("UNCHECKED_CAST")
        val devices = values[4] as List<ScannedBleDevice>
        val lastWrite = values[5] as String?
        val txCount = values[6] as Int
        val perms = values[7] as PermissionSnapshot
        val local = values[8] as LocalUiState

        MainUiState(
            navigation = nav,
            highwayDisplayMode = highwayMode,
            notificationAccessGranted = perms.notificationAccess,
            listenerBound = bound,
            blePermissionGranted = perms.blePermission,
            bluetoothEnabled = perms.bluetoothEnabled,
            bleStatus = bleStatus,
            matchedDevices = devices,
            lastWriteTime = lastWrite,
            txCount = txCount,
            currentPresetIndex = local.presetIndex,
            payloadCopied = local.payloadCopied,
            lcdCopied = local.lcdCopied
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainUiState()
    )

    fun refreshPermissions() {
        _permissionSnapshot.value = readPermissionSnapshot()
    }

    fun setHighwayDisplayMode(mode: HighwayDisplayMode) {
        NavigationBridgeRepository.setHighwayDisplayMode(getApplication(), mode)
    }

    fun selectManeuverPreset(maneuver: ManeuverType) {
        val idx = NavigationPresets.samples.indexOfFirst { it.maneuver == maneuver }.coerceAtLeast(0)
        _localUi.value = _localUi.value.copy(presetIndex = idx)
        NavigationBridgeRepository.publishSimulatedNavigation(NavigationPresets.parseSample(idx))
    }

    fun cycleNextPreset() {
        val nextIndex = (_localUi.value.presetIndex + 1) % NavigationPresets.samples.size
        _localUi.value = _localUi.value.copy(presetIndex = nextIndex)
        NavigationBridgeRepository.publishSimulatedNavigation(NavigationPresets.parseSample(nextIndex))
    }

    fun setStandby() {
        NavigationBridgeRepository.setStandby()
    }

    fun onPayloadCopied() {
        viewModelScope.launch {
            _localUi.value = _localUi.value.copy(payloadCopied = true)
            delay(1_800L)
            _localUi.value = _localUi.value.copy(payloadCopied = false)
        }
    }

    fun onLcdCopied() {
        viewModelScope.launch {
            _localUi.value = _localUi.value.copy(lcdCopied = true)
            delay(1_800L)
            _localUi.value = _localUi.value.copy(lcdCopied = false)
        }
    }

    fun startBleScan() {
        refreshPermissions()
        BleLink.startScan()
    }

    fun stopBleScan() {
        BleLink.stopScan()
    }

    fun connectToDevice(device: ScannedBleDevice) {
        BleLink.connectToDevice(device)
    }

    fun disconnectBle() {
        BleLink.disconnectByUser()
    }

    fun sendTestPayload() {
        val payload = NavigationBridgeRepository.currentFormattedPayload()
        BleLink.sendTestPayload(payload)
    }

    private fun readPermissionSnapshot(): PermissionSnapshot {
        val ctx = getApplication<Application>()
        return PermissionSnapshot(
            notificationAccess = PermissionHelper.isNotificationListenerEnabled(ctx),
            blePermission = PermissionHelper.hasBlePermissions(ctx),
            bluetoothEnabled = BleLink.isBluetoothEnabled(ctx)
        )
    }

    private data class PermissionSnapshot(
        val notificationAccess: Boolean,
        val blePermission: Boolean,
        val bluetoothEnabled: Boolean
    )

    private data class LocalUiState(
        val presetIndex: Int = 0,
        val payloadCopied: Boolean = false,
        val lcdCopied: Boolean = false
    )
}
