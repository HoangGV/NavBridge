package com.example.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import com.example.domain.NavPreferences
import com.example.service.PermissionHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ScannedBleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val advertisesNus: Boolean
)

sealed interface BleStatus {
    val statusText: String

    data object Disconnected : BleStatus {
        override val statusText: String = "BLE: chưa kết nối"
    }

    data object Scanning : BleStatus {
        override val statusText: String = "BLE: đang quét…"
    }

    data class Connecting(val deviceName: String, val address: String) : BleStatus {
        override val statusText: String = "BLE: đang kết nối…"
    }

    data class Connected(val deviceName: String, val address: String) : BleStatus {
        override val statusText: String = "BLE: đã kết nối – $deviceName"
    }

    data class Error(val message: String) : BleStatus {
        override val statusText: String = "BLE: lỗi – $message"
    }
}

/**
 * Application-scoped BLE singleton implementing Nordic UART Service (NUS) over android.bluetooth APIs.
 * Survives Activity destruction so NotificationListenerService continues streaming to ESP32.
 */
object BleLink {

    val NUS_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")

    private val NUS_PARCEL_UUID = ParcelUuid(NUS_SERVICE_UUID)

    private const val SCAN_TIMEOUT_MS = 10_000L
    private const val FIRST_MATCH_COLLECT_WINDOW_MS = 1_200L
    private const val REQUESTED_MTU = 185
    private const val MTU_TIMEOUT_MS = 2_000L
    private const val DEFAULT_CHUNK_BYTES = 20
    private const val CHUNK_ACK_TIMEOUT_MS = 20L
    private const val MIN_SEND_INTERVAL_MS = 300L
    private const val HEARTBEAT_INTERVAL_MS = 5_000L
    private const val RECONNECT_INTERVAL_MS = 5_000L
    private const val MAX_RECONNECT_ATTEMPTS = 12

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    @Volatile
    private var appContext: Context? = null

    private val _status = MutableStateFlow<BleStatus>(BleStatus.Disconnected)
    val status: StateFlow<BleStatus> = _status.asStateFlow()

    private val _matchedDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val matchedDevices: StateFlow<List<ScannedBleDevice>> = _matchedDevices.asStateFlow()

    private val _lastWriteTime = MutableStateFlow<String?>(null)
    val lastWriteTime: StateFlow<String?> = _lastWriteTime.asStateFlow()

    private val _txCount = MutableStateFlow(0)
    val txCount: StateFlow<Int> = _txCount.asStateFlow()

    @Volatile
    private var bluetoothGatt: BluetoothGatt? = null

    @Volatile
    private var rxCharacteristic: BluetoothGattCharacteristic? = null

    @Volatile
    private var isLinkReady: Boolean = false

    @Volatile
    private var maxChunkBytes: Int = DEFAULT_CHUNK_BYTES

    @Volatile
    private var activeDeviceName: String = "NAVI-LCD"

    @Volatile
    private var activeDeviceAddress: String = ""

    @Volatile
    private var userInitiatedDisconnect: Boolean = false

    @Volatile
    private var reconnectAttempts: Int = 0

    @Volatile
    private var chunkWriteAck: CompletableDeferred<Boolean>? = null

    private var scanCallback: ScanCallback? = null
    private var scanTimeoutJob: Job? = null
    private var firstMatchJob: Job? = null
    private var mtuTimeoutJob: Job? = null
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var throttledSendJob: Job? = null

    // Send state (latest-only, never queues when offline)
    @Volatile
    private var latestPayload: String? = null

    @Volatile
    private var latestNavActive: Boolean = false

    @Volatile
    private var lastSentPayload: String? = null

    @Volatile
    private var lastSendTimeMs: Long = 0L

    @Volatile
    private var idleAlreadySent: Boolean = false

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return runCatching { manager?.adapter?.isEnabled == true }.getOrDefault(false)
    }

    fun isConnectedOrConnecting(): Boolean {
        val st = _status.value
        return st is BleStatus.Connected || st is BleStatus.Connecting
    }

    /**
     * Auto-reconnects to the last saved ESP32 device when the app opens or NotificationListenerService binds,
     * if Bluetooth is ON and permissions are already granted.
     */
    fun autoReconnectIfSaved() {
        val ctx = appContext ?: return
        if (isConnectedOrConnecting() || _status.value is BleStatus.Scanning) return
        if (!PermissionHelper.hasBlePermissions(ctx) || !isBluetoothEnabled(ctx)) return

        val saved = NavPreferences.getLastBleDevice(ctx) ?: return
        userInitiatedDisconnect = false
        reconnectAttempts = 0
        connectToAddress(saved.first, saved.second)
    }

    /**
     * Starts a 10-second BLE scan filtering for Nordic UART Service UUID or names starting with "NAVI".
     * Auto-connects on single match; shows selectable list if multiple matching devices appear.
     */
    @SuppressLint("MissingPermission")
    fun startScan() {
        val ctx = appContext ?: return
        if (!PermissionHelper.hasBlePermissions(ctx)) {
            _status.value = BleStatus.Error("thiếu quyền Bluetooth")
            return
        }
        val adapter = getAdapter(ctx)
        if (adapter == null) {
            _status.value = BleStatus.Error("thiết bị không hỗ trợ BLE")
            return
        }
        if (!adapter.isEnabled) {
            _status.value = BleStatus.Error("Bluetooth đang tắt")
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            _status.value = BleStatus.Error("không thể mở bộ quét BLE")
            return
        }

        cancelReconnect()
        stopScanInternal(updateStatusToDisconnected = false)
        closeGattInternal()
        userInitiatedDisconnect = false
        reconnectAttempts = 0
        _matchedDevices.value = emptyList()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleScanResult(result)
            }

            override fun onBatchScanResults(results: List<ScanResult>) {
                results.forEach { handleScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                stopScanInternal(updateStatusToDisconnected = false)
                _status.value = BleStatus.Error("quét thất bại ($errorCode)")
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanCallback = callback
        _status.value = BleStatus.Scanning

        runCatching {
            // Software filter handles BOTH NUS service UUID and "NAVI*" prefix reliably across ESP32 stacks
            scanner.startScan(null, settings, callback)
            scanTimeoutJob = scope.launch {
                delay(SCAN_TIMEOUT_MS)
                val found = _matchedDevices.value
                stopScanInternal(updateStatusToDisconnected = found.isEmpty())
                if (found.size == 1) {
                    val only = found.first()
                    connectToAddress(only.address, only.name)
                } else if (found.size > 1) {
                    _status.value = BleStatus.Disconnected
                }
            }
        }.onFailure { err ->
            scanCallback = null
            _status.value = BleStatus.Error(err.message ?: "không thể quét BLE")
        }
    }

    fun stopScan() {
        stopScanInternal(updateStatusToDisconnected = true)
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val record = result.scanRecord
        val advertisedName = (record?.deviceName ?: runCatching { device.name }.getOrNull()).orEmpty().trim()
        val hasNusUuid = record?.serviceUuids?.contains(NUS_PARCEL_UUID) == true
        val startsWithNavi = advertisedName.startsWith("NAVI", ignoreCase = true)

        if (!hasNusUuid && !startsWithNavi) return

        val displayName = advertisedName.ifEmpty { "NAVI-LCD" }
        val entry = ScannedBleDevice(
            name = displayName,
            address = address,
            rssi = result.rssi,
            advertisesNus = hasNusUuid
        )

        var updatedList: List<ScannedBleDevice> = emptyList()
        _matchedDevices.update { current ->
            val map = current.associateBy { it.address }.toMutableMap()
            map[address] = entry
            val sorted = map.values.sortedWith(
                compareByDescending<ScannedBleDevice> { it.advertisesNus }
                    .thenByDescending { it.rssi }
            )
            updatedList = sorted
            sorted
        }

        if (updatedList.size == 1 && firstMatchJob == null) {
            // Brief window to detect whether multiple ESP32 peripherals are nearby;
            // if only 1 matches, stop scan and auto-connect immediately.
            firstMatchJob = scope.launch {
                delay(FIRST_MATCH_COLLECT_WINDOW_MS)
                val current = _matchedDevices.value
                if (current.size == 1 && _status.value is BleStatus.Scanning) {
                    val target = current.first()
                    stopScanInternal(updateStatusToDisconnected = false)
                    connectToAddress(target.address, target.name)
                }
            }
        } else if (updatedList.size > 1) {
            // Multiple matching devices found — keep list visible for user selection
            firstMatchJob?.cancel()
            firstMatchJob = null
        }
    }

    fun connectToDevice(device: ScannedBleDevice) {
        stopScanInternal(updateStatusToDisconnected = false)
        _matchedDevices.value = emptyList()
        userInitiatedDisconnect = false
        reconnectAttempts = 0
        connectToAddress(device.address, device.name)
    }

    @SuppressLint("MissingPermission")
    private fun connectToAddress(address: String, deviceName: String) {
        val ctx = appContext ?: return
        if (!PermissionHelper.hasBlePermissions(ctx)) {
            _status.value = BleStatus.Error("thiếu quyền Bluetooth")
            return
        }
        val adapter = getAdapter(ctx)
        if (adapter == null || !adapter.isEnabled) {
            _status.value = BleStatus.Error("Bluetooth đang tắt")
            return
        }

        stopScanInternal(updateStatusToDisconnected = false)
        closeGattInternal()

        val remoteDevice: BluetoothDevice = runCatching {
            adapter.getRemoteDevice(address)
        }.getOrElse {
            _status.value = BleStatus.Error("địa chỉ BLE không hợp lệ")
            return
        }

        activeDeviceAddress = address
        activeDeviceName = deviceName.ifBlank { "NAVI-LCD" }
        maxChunkBytes = DEFAULT_CHUNK_BYTES
        isLinkReady = false
        _status.value = BleStatus.Connecting(activeDeviceName, activeDeviceAddress)

        bluetoothGatt = runCatching {
            remoteDevice.connectGatt(
                ctx,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        }.onFailure { err ->
            closeGattInternal()
            _status.value = BleStatus.Error(err.message ?: "kết nối GATT thất bại")
            scheduleReconnectIfAllowed()
        }.getOrNull()

        if (bluetoothGatt == null && _status.value is BleStatus.Connecting) {
            _status.value = BleStatus.Error("không thể khởi tạo GATT")
            scheduleReconnectIfAllowed()
        }
    }

    /**
     * Explicit user disconnect: cancels auto-reconnect and closes GATT cleanly.
     */
    fun disconnectByUser() {
        userInitiatedDisconnect = true
        cancelReconnect()
        stopScanInternal(updateStatusToDisconnected = false)
        _matchedDevices.value = emptyList()
        closeGattInternal()
        _status.value = BleStatus.Disconnected
    }

    /**
     * Publishes the latest navigation payload according to transport rules:
     * - Offline: do not queue, just remember latest state.
     * - nav=true: send on payload change (min 300ms spacing, latest-only) + 5s heartbeat.
     * - nav=false (IDLE): stop heartbeat and send IDLE once.
     */
    fun onNavigationUpdated(payload: String, isNavActive: Boolean) {
        latestPayload = payload
        latestNavActive = isNavActive

        if (!isLinkReady || bluetoothGatt == null || rxCharacteristic == null) {
            return
        }

        if (!isNavActive) {
            stopHeartbeat()
            if (!idleAlreadySent) {
                scheduleThrottledSend(payload, markIdleOnSuccess = true)
            }
            return
        }

        idleAlreadySent = false
        ensureHeartbeatRunning()

        if (payload != lastSentPayload) {
            scheduleThrottledSend(payload, markIdleOnSuccess = false)
        }
    }

    /**
     * Manual "GỬI THỬ" action: transmits current payload immediately if connected,
     * bypassing deduplication.
     */
    fun sendTestPayload(payload: String) {
        latestPayload = payload
        if (!isLinkReady || bluetoothGatt == null || rxCharacteristic == null) {
            return
        }
        throttledSendJob?.cancel()
        throttledSendJob = scope.launch {
            performChunkedWrite(payload, markIdleOnSuccess = !latestNavActive)
        }
    }

    private fun scheduleThrottledSend(payload: String, markIdleOnSuccess: Boolean) {
        throttledSendJob?.cancel()
        throttledSendJob = scope.launch {
            val elapsed = System.currentTimeMillis() - lastSendTimeMs
            if (elapsed < MIN_SEND_INTERVAL_MS) {
                delay(MIN_SEND_INTERVAL_MS - elapsed)
            }
            // Always send the latest payload available at send time
            val payloadToSend = latestPayload ?: payload
            val shouldMarkIdle = markIdleOnSuccess && !latestNavActive
            performChunkedWrite(payloadToSend, markIdleOnSuccess = shouldMarkIdle)
        }
    }

    private fun ensureHeartbeatRunning() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive && isLinkReady && latestNavActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (!isLinkReady || !latestNavActive) break
                val payload = latestPayload ?: continue
                val elapsed = System.currentTimeMillis() - lastSendTimeMs
                if (elapsed >= HEARTBEAT_INTERVAL_MS) {
                    performChunkedWrite(payload, markIdleOnSuccess = false)
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun performChunkedWrite(payload: String, markIdleOnSuccess: Boolean) {
        writeMutex.withLock {
            val gatt = bluetoothGatt ?: return
            val rxChar = rxCharacteristic ?: return
            if (!isLinkReady) return

            val bytes = "$payload\n".toByteArray(Charsets.UTF_8)
            if (bytes.isEmpty()) return

            val chunkSize = maxChunkBytes.coerceAtLeast(DEFAULT_CHUNK_BYTES)
            var offset = 0
            var allChunksOk = true

            while (offset < bytes.size) {
                if (!isLinkReady || bluetoothGatt == null) {
                    allChunksOk = false
                    break
                }
                val end = (offset + chunkSize).coerceAtMost(bytes.size)
                val chunk = bytes.copyOfRange(offset, end)
                val ack = CompletableDeferred<Boolean>()
                chunkWriteAck = ack

                val writeStarted = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(
                            rxChar,
                            chunk,
                            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        ) == android.bluetooth.BluetoothStatusCodes.SUCCESS
                    } else {
                        rxChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                        rxChar.value = chunk
                        gatt.writeCharacteristic(rxChar)
                    }
                }.getOrDefault(false)

                if (!writeStarted) {
                    chunkWriteAck = null
                    allChunksOk = false
                    break
                }

                // Wait for onCharacteristicWrite OR 20 ms for WRITE_TYPE_NO_RESPONSE before next chunk
                withTimeoutOrNull(CHUNK_ACK_TIMEOUT_MS) { ack.await() }
                chunkWriteAck = null
                offset = end
            }

            if (allChunksOk) {
                lastSentPayload = payload
                lastSendTimeMs = System.currentTimeMillis()
                if (markIdleOnSuccess) {
                    idleAlreadySent = true
                }
                _txCount.update { it + 1 }
                _lastWriteTime.value = timeFormat.format(Date(lastSendTimeMs))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            if (gatt == null) return

            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                handleUnexpectedDisconnect(gatt)
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _status.value = BleStatus.Connecting(activeDeviceName, activeDeviceAddress)
                    val discovered = runCatching { gatt.discoverServices() }.getOrDefault(false)
                    if (!discovered) {
                        closeGattInternal(gatt)
                        _status.value = BleStatus.Error("không thể quét dịch vụ GATT")
                        scheduleReconnectIfAllowed()
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    handleUnexpectedDisconnect(gatt)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            if (gatt == null) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                closeGattInternal(gatt)
                _status.value = BleStatus.Error("lỗi tìm dịch vụ ($status)")
                scheduleReconnectIfAllowed()
                return
            }

            val nusService = runCatching { gatt.getService(NUS_SERVICE_UUID) }.getOrNull()
            val rx = nusService?.getCharacteristic(NUS_RX_CHAR_UUID)
            if (nusService == null || rx == null) {
                closeGattInternal(gatt)
                _status.value = BleStatus.Error("không tìm thấy Nordic UART")
                return
            }

            rxCharacteristic = rx
            maxChunkBytes = DEFAULT_CHUNK_BYTES

            // Request MTU 185 and wait for onMtuChanged (or 2 s timeout) before first write
            mtuTimeoutJob?.cancel()
            mtuTimeoutJob = scope.launch {
                delay(MTU_TIMEOUT_MS)
                if (!isLinkReady && bluetoothGatt === gatt) {
                    maxChunkBytes = DEFAULT_CHUNK_BYTES
                    markConnectionReady(gatt)
                }
            }

            val mtuRequested = runCatching { gatt.requestMtu(REQUESTED_MTU) }.getOrDefault(false)
            if (!mtuRequested) {
                mtuTimeoutJob?.cancel()
                maxChunkBytes = DEFAULT_CHUNK_BYTES
                markConnectionReady(gatt)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt?, mtu: Int, status: Int) {
            if (gatt == null || bluetoothGatt !== gatt) return
            mtuTimeoutJob?.cancel()
            mtuTimeoutJob = null

            maxChunkBytes = if (status == BluetoothGatt.GATT_SUCCESS && mtu >= 23) {
                (mtu - 3).coerceAtLeast(DEFAULT_CHUNK_BYTES)
            } else {
                DEFAULT_CHUNK_BYTES
            }

            if (!isLinkReady) {
                markConnectionReady(gatt)
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            chunkWriteAck?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }
    }

    private fun markConnectionReady(gatt: BluetoothGatt) {
        if (bluetoothGatt !== gatt || rxCharacteristic == null) return
        isLinkReady = true
        reconnectAttempts = 0
        lastSentPayload = null
        idleAlreadySent = false

        appContext?.let { ctx ->
            NavPreferences.saveLastBleDevice(ctx, activeDeviceAddress, activeDeviceName)
        }

        _status.value = BleStatus.Connected(activeDeviceName, activeDeviceAddress)

        val currentPayload = latestPayload
        if (currentPayload != null) {
            onNavigationUpdated(currentPayload, latestNavActive)
        }
    }

    private fun handleUnexpectedDisconnect(gatt: BluetoothGatt) {
        closeGattInternal(gatt)
        if (userInitiatedDisconnect) {
            _status.value = BleStatus.Disconnected
            return
        }
        _status.value = BleStatus.Disconnected
        scheduleReconnectIfAllowed()
    }

    private fun scheduleReconnectIfAllowed() {
        val ctx = appContext ?: return
        if (userInitiatedDisconnect) return
        if (!PermissionHelper.hasBlePermissions(ctx) || !isBluetoothEnabled(ctx)) return

        val saved = NavPreferences.getLastBleDevice(ctx) ?: return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            _status.value = BleStatus.Disconnected
            return
        }

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(RECONNECT_INTERVAL_MS)
            if (userInitiatedDisconnect || isConnectedOrConnecting()) return@launch
            if (!PermissionHelper.hasBlePermissions(ctx) || !isBluetoothEnabled(ctx)) return@launch
            reconnectAttempts += 1
            connectToAddress(saved.first, saved.second)
        }
    }

    private fun cancelReconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal(updateStatusToDisconnected: Boolean) {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        firstMatchJob?.cancel()
        firstMatchJob = null

        val callback = scanCallback
        scanCallback = null

        val ctx = appContext
        if (callback != null && ctx != null && PermissionHelper.hasBlePermissions(ctx)) {
            runCatching { getAdapter(ctx)?.bluetoothLeScanner?.stopScan(callback) }
        }

        if (updateStatusToDisconnected && _status.value is BleStatus.Scanning) {
            _status.value = BleStatus.Disconnected
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal(specificGatt: BluetoothGatt? = null) {
        mtuTimeoutJob?.cancel()
        mtuTimeoutJob = null
        throttledSendJob?.cancel()
        throttledSendJob = null
        stopHeartbeat()

        isLinkReady = false
        rxCharacteristic = null
        chunkWriteAck?.complete(false)
        chunkWriteAck = null

        val gattToClose = specificGatt ?: bluetoothGatt
        if (specificGatt == null || bluetoothGatt === specificGatt) {
            bluetoothGatt = null
        }

        gattToClose?.let { gatt ->
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    private fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }
}
