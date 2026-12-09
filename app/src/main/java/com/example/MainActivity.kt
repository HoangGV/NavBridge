package com.example

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ble.BleLink
import com.example.ble.BleStatus
import com.example.service.PermissionHelper
import com.example.ui.MainViewModel
import com.example.ui.NavBridgeScreen
import com.example.ui.theme.NavBridgeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            NavBridgeTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var pendingScanAfterGrant by remember { mutableStateOf(false) }

                // Re-check Notification Access & Bluetooth state whenever returning from Settings
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshPermissions()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val enableBluetoothLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    viewModel.refreshPermissions()
                    if (BleLink.isBluetoothEnabled(context) && pendingScanAfterGrant) {
                        pendingScanAfterGrant = false
                        viewModel.startBleScan()
                    }
                }

                val blePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.refreshPermissions()
                    if (PermissionHelper.hasBlePermissions(context) && pendingScanAfterGrant) {
                        if (BleLink.isBluetoothEnabled(context)) {
                            pendingScanAfterGrant = false
                            viewModel.startBleScan()
                        } else {
                            runCatching {
                                enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            }
                        }
                    } else {
                        pendingScanAfterGrant = false
                    }
                }

                val requestEnableBluetooth: () -> Unit = {
                    if (!PermissionHelper.hasBlePermissions(context)) {
                        pendingScanAfterGrant = false
                        blePermissionLauncher.launch(PermissionHelper.requiredBlePermissions())
                    } else {
                        runCatching {
                            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        }
                    }
                }

                val handleBleActionClick: () -> Unit = {
                    when (uiState.bleStatus) {
                        is BleStatus.Connected, is BleStatus.Connecting -> {
                            viewModel.disconnectBle()
                        }
                        is BleStatus.Scanning -> {
                            viewModel.stopBleScan()
                        }
                        is BleStatus.Disconnected, is BleStatus.Error -> {
                            if (!PermissionHelper.hasBlePermissions(context)) {
                                pendingScanAfterGrant = true
                                blePermissionLauncher.launch(PermissionHelper.requiredBlePermissions())
                            } else if (!BleLink.isBluetoothEnabled(context)) {
                                pendingScanAfterGrant = true
                                runCatching {
                                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                }
                            } else {
                                viewModel.startBleScan()
                            }
                        }
                    }
                }

                NavBridgeScreen(
                    uiState = uiState,
                    onOpenNotificationSettings = {
                        PermissionHelper.openNotificationListenerSettings(context)
                    },
                    onRequestBlePermissions = {
                        pendingScanAfterGrant = false
                        blePermissionLauncher.launch(PermissionHelper.requiredBlePermissions())
                    },
                    onRequestEnableBluetooth = requestEnableBluetooth,
                    onBleActionClick = handleBleActionClick,
                    onConnectDevice = { device -> viewModel.connectToDevice(device) },
                    onSendTestPayload = { viewModel.sendTestPayload() },
                    onSelectHighwayMode = { mode -> viewModel.setHighwayDisplayMode(mode) },
                    onSelectManeuver = { maneuver -> viewModel.selectManeuverPreset(maneuver) },
                    onCycleNextPreset = { viewModel.cycleNextPreset() },
                    onSetStandby = { viewModel.setStandby() },
                    onPayloadCopied = { viewModel.onPayloadCopied() },
                    onLcdCopied = { viewModel.onLcdCopied() }
                )
            }
        }
    }
}
