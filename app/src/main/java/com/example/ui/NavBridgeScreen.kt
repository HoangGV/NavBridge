package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ble.BleStatus
import com.example.ble.ScannedBleDevice
import com.example.domain.HighwayDisplayMode
import com.example.domain.ManeuverType
import com.example.domain.NavigationData
import com.example.domain.SignalSource
import com.example.ui.components.LcdMatrixSimulator
import com.example.ui.components.NavBridgeIcons
import com.example.ui.components.PixelArrowGlyph
import com.example.ui.theme.CrispOffWhite
import com.example.ui.theme.DimSlate
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.RecessedSurface
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueContainer
import com.example.ui.theme.RoyalBlueGlow

@Composable
fun NavBridgeScreen(
    uiState: MainUiState,
    onOpenNotificationSettings: () -> Unit,
    onRequestBlePermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onBleActionClick: () -> Unit,
    onConnectDevice: (ScannedBleDevice) -> Unit,
    onSendTestPayload: () -> Unit,
    onSelectHighwayMode: (HighwayDisplayMode) -> Unit,
    onSelectManeuver: (ManeuverType) -> Unit,
    onCycleNextPreset: () -> Unit,
    onSetStandby: () -> Unit,
    onPayloadCopied: () -> Unit,
    onLcdCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val highwayMode = uiState.highwayDisplayMode
    val currentPayload = uiState.navigation.blePayload(highwayMode)
    val currentLcdTwoLine = uiState.navigation.lcdTwoLineText(highwayMode)

    Scaffold(
        containerColor = ObsidianBackground,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Header + Existing "ESP32" Bluetooth Connect Button (reused, no duplicate)
                EditorialHeader(
                    notificationGranted = uiState.notificationAccessGranted,
                    bleStatus = uiState.bleStatus,
                    onNotificationClick = onOpenNotificationSettings,
                    onBleClick = onBleActionClick
                )

                // Permission Helper Card (shown when Maps notification access is missing)
                AnimatedVisibility(
                    visible = !uiState.notificationAccessGranted,
                    enter = fadeIn(tween(200)) + expandVertically(),
                    exit = fadeOut(tween(150)) + shrinkVertically()
                ) {
                    PermissionHelperCard(
                        blePermissionGranted = uiState.blePermissionGranted,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onRequestBlePermissions = onRequestBlePermissions
                    )
                }

                // Section 01: Authentic 16x2 I2C LCD Live Simulator
                LcdPreviewCard(
                    navigation = uiState.navigation,
                    highwayMode = highwayMode
                )

                // Section 02: Raw BLE Payload Inspector + BLE Status + Last Write Time
                PayloadInspectorCard(
                    navigation = uiState.navigation,
                    highwayMode = highwayMode,
                    bleStatus = uiState.bleStatus,
                    lastWriteTime = uiState.lastWriteTime,
                    payloadCopied = uiState.payloadCopied,
                    lcdCopied = uiState.lcdCopied,
                    onCopyPayload = {
                        clipboard.setText(AnnotatedString(currentPayload))
                        onPayloadCopied()
                    },
                    onCopyLcd = {
                        clipboard.setText(AnnotatedString(currentLcdTwoLine))
                        onLcdCopied()
                    }
                )

                // Section 03: Simulate Signal + QL Display Preference (no raw text input box)
                SimulateAndSettingsCard(
                    activeManeuver = uiState.navigation.maneuver,
                    isStandby = uiState.navigation.source == SignalSource.STANDBY,
                    highwayDisplayMode = highwayMode,
                    onSelectManeuver = onSelectManeuver,
                    onCycleNext = onCycleNextPreset,
                    onStandby = onSetStandby,
                    onSelectHighwayMode = onSelectHighwayMode
                )

                // Section 04: KẾT NỐI BLE
                BleConnectionCard(
                    bleStatus = uiState.bleStatus,
                    bluetoothEnabled = uiState.bluetoothEnabled,
                    lastWriteTime = uiState.lastWriteTime,
                    matchedDevices = uiState.matchedDevices,
                    onBleActionClick = onBleActionClick,
                    onRequestEnableBluetooth = onRequestEnableBluetooth,
                    onConnectDevice = onConnectDevice,
                    onSendTestPayload = onSendTestPayload
                )

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun EditorialHeader(
    notificationGranted: Boolean,
    bleStatus: BleStatus,
    onNotificationClick: () -> Unit,
    onBleClick: () -> Unit
) {
    val bleActive = bleStatus is BleStatus.Connected || bleStatus is BleStatus.Scanning || bleStatus is BleStatus.Connecting

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = CrispOffWhite
            )
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = if (notificationGranted) "Maps" else "Access",
                active = notificationGranted,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = stringResource(R.string.cd_notif_icon),
                        tint = if (notificationGranted) RoyalBlueGlow else MutedSlate,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onNotificationClick,
                testTag = "header_maps_access_pill"
            )

            // Reused existing Bluetooth icon button labeled "ESP32"
            StatusPill(
                label = "ESP32",
                active = bleActive,
                icon = {
                    Icon(
                        imageVector = NavBridgeIcons.Bluetooth,
                        contentDescription = stringResource(R.string.cd_ble_status),
                        tint = if (bleActive) RoyalBlueGlow else MutedSlate,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onBleClick,
                testTag = "header_ble_pill"
            )
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    active: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    testTag: String
) {
    val borderColor by animateColorAsState(
        targetValue = if (active) RoyalBlue.copy(alpha = 0.7f) else HairlineBorder,
        animationSpec = tween(200),
        label = "pillBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (active) RoyalBlueContainer.copy(alpha = 0.65f) else ElevatedSurface,
        animationSpec = tween(200),
        label = "pillBg"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) CrispOffWhite else MutedSlate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) RoyalBlue else DimSlate)
        )
    }
}

@Composable
private fun PermissionHelperCard(
    blePermissionGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onRequestBlePermissions: () -> Unit
) {
    EditorialCard(modifier = Modifier.testTag("permission_helper_card")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Notifications,
                contentDescription = null,
                tint = RoyalBlueGlow,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.perm_banner_title),
                style = MaterialTheme.typography.titleMedium,
                color = CrispOffWhite
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.perm_offline_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlate
        )

        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onOpenNotificationSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalBlue,
                    contentColor = CrispOffWhite
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("grant_notification_access_button")
            ) {
                Text(
                    text = stringResource(R.string.perm_notif_action),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!blePermissionGranted) {
                OutlinedButton(
                    onClick = onRequestBlePermissions,
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("grant_ble_permission_button")
                ) {
                    Icon(
                        imageVector = NavBridgeIcons.Bluetooth,
                        contentDescription = null,
                        tint = CrispOffWhite,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.perm_ble_action),
                        style = MaterialTheme.typography.labelLarge,
                        color = CrispOffWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun LcdPreviewCard(
    navigation: NavigationData,
    highwayMode: HighwayDisplayMode
) {
    val isLive = navigation.source == SignalSource.LIVE_MAPS
    val isActive = navigation.source != SignalSource.STANDBY
    val row1 = navigation.lcdRow1
    val row2 = navigation.lcdRow2(highwayMode)

    val sourceLabel = when (navigation.source) {
        SignalSource.LIVE_MAPS -> stringResource(R.string.source_live)
        SignalSource.SIMULATED -> stringResource(R.string.source_simulated)
        SignalSource.STANDBY -> stringResource(R.string.source_standby)
    }

    EditorialCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.section_lcd_title),
                style = MaterialTheme.typography.titleSmall,
                color = MutedSlate
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isLive) RoyalBlue else RecessedSurface)
                    .border(
                        width = 1.dp,
                        color = if (isLive) RoyalBlue else HairlineBorder,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (isLive) CrispOffWhite else if (isActive) RoyalBlueGlow else DimSlate)
                )
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLive) CrispOffWhite else MutedSlate
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        LcdMatrixSimulator(
            row1 = row1,
            row2 = row2,
            isActive = isActive
        )

        Spacer(Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            val rawSummary = when {
                navigation.source == SignalSource.STANDBY -> "Waiting for com.google.android.apps.maps"
                navigation.rawText.isNotBlank() -> "${navigation.rawTitle} · ${navigation.rawText}"
                navigation.rawTitle.isNotBlank() -> navigation.rawTitle
                else -> navigation.streetName
            }

            Text(
                text = rawSummary,
                style = MaterialTheme.typography.bodySmall,
                color = DimSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(12.dp))

            Text(
                text = stringResource(R.string.lcd_chars_format, row1.length, row2.length),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
        }
    }
}

@Composable
private fun PayloadInspectorCard(
    navigation: NavigationData,
    highwayMode: HighwayDisplayMode,
    bleStatus: BleStatus,
    lastWriteTime: String?,
    payloadCopied: Boolean,
    lcdCopied: Boolean,
    onCopyPayload: () -> Unit,
    onCopyLcd: () -> Unit
) {
    val payload = navigation.blePayload(highwayMode)
    val wireBytes = navigation.wireByteCount(highwayMode)
    val isConnected = bleStatus is BleStatus.Connected

    EditorialCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.section_payload_title),
                style = MaterialTheme.typography.titleSmall,
                color = MutedSlate
            )

            Text(
                text = stringResource(R.string.payload_bytes_format, wireBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
        }

        Spacer(Modifier.height(10.dp))

        // Monospace Raw BLE Payload Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(RecessedSurface)
                .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("ble_payload_code_box")
        ) {
            SelectionContainer {
                Text(
                    text = payload,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = CrispOffWhite,
                    modifier = Modifier.testTag("ble_payload_text")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // BLE Status + Last Successful Write Time (Section 02 requirement)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = bleStatus.statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isConnected) RoyalBlueGlow else MutedSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("payload_ble_status_text")
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (lastWriteTime != null) {
                    stringResource(R.string.ble_last_write_format, lastWriteTime)
                } else {
                    stringResource(R.string.ble_last_write_none)
                },
                style = MaterialTheme.typography.labelSmall,
                color = DimSlate,
                modifier = Modifier.testTag("payload_last_write_time")
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onCopyPayload,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalBlue,
                    contentColor = CrispOffWhite
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("copy_payload_button")
            ) {
                Icon(
                    imageVector = if (payloadCopied) Icons.Rounded.Check else NavBridgeIcons.Copy,
                    contentDescription = stringResource(R.string.cd_copy_payload),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (payloadCopied) R.string.btn_copied else R.string.btn_copy_payload),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onCopyLcd,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (lcdCopied) RoyalBlue else HairlineBorder
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("copy_lcd_button")
            ) {
                if (lcdCopied) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.cd_copy_lcd),
                        tint = RoyalBlueGlow,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(if (lcdCopied) R.string.btn_copied_lcd else R.string.btn_copy_lcd),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (lcdCopied) RoyalBlueGlow else CrispOffWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimulateAndSettingsCard(
    activeManeuver: ManeuverType,
    isStandby: Boolean,
    highwayDisplayMode: HighwayDisplayMode,
    onSelectManeuver: (ManeuverType) -> Unit,
    onCycleNext: () -> Unit,
    onStandby: () -> Unit,
    onSelectHighwayMode: (HighwayDisplayMode) -> Unit
) {
    val row1Maneuvers = listOf(ManeuverType.TURN_LEFT, ManeuverType.TURN_RIGHT, ManeuverType.ROUNDABOUT)
    val row2Maneuvers = listOf(ManeuverType.GO_STRAIGHT, ManeuverType.BEAR_LEFT, ManeuverType.BEAR_RIGHT)

    EditorialCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.section_sim_title),
                style = MaterialTheme.typography.titleSmall,
                color = MutedSlate
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactTextAction(
                    label = stringResource(R.string.btn_clear_sim),
                    highlighted = false,
                    onClick = onStandby,
                    testTag = "sim_standby_button"
                )
                CompactTextAction(
                    label = stringResource(R.string.btn_cycle_next),
                    highlighted = true,
                    trailingArrow = true,
                    onClick = onCycleNext,
                    testTag = "sim_cycle_next_button"
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 2x3 Standardized Maneuver Selector Grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row1Maneuvers.forEach { maneuver ->
                    ManeuverTile(
                        maneuver = maneuver,
                        selected = !isStandby && activeManeuver == maneuver,
                        onClick = { onSelectManeuver(maneuver) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                row2Maneuvers.forEach { maneuver ->
                    ManeuverTile(
                        maneuver = maneuver,
                        selected = !isStandby && activeManeuver == maneuver,
                        onClick = { onSelectManeuver(maneuver) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
        Spacer(Modifier.height(12.dp))

        // Highway QL Display Preference Setting
        Text(
            text = stringResource(R.string.ql_setting_label),
            style = MaterialTheme.typography.bodySmall,
            color = MutedSlate
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            HighwayModeOption(
                label = stringResource(R.string.ql_mode_street),
                selected = highwayDisplayMode == HighwayDisplayMode.STREET_NAME,
                onClick = { onSelectHighwayMode(HighwayDisplayMode.STREET_NAME) },
                testTag = "ql_mode_street_button",
                modifier = Modifier.weight(1.3f)
            )
            HighwayModeOption(
                label = stringResource(R.string.ql_mode_code),
                selected = highwayDisplayMode == HighwayDisplayMode.HIGHWAY_CODE,
                onClick = { onSelectHighwayMode(HighwayDisplayMode.HIGHWAY_CODE) },
                testTag = "ql_mode_code_button",
                modifier = Modifier.weight(0.9f)
            )
        }
    }
}

@Composable
private fun HighwayModeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) RoyalBlue else HairlineBorder,
        animationSpec = tween(160),
        label = "qlOptionBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) RoyalBlueContainer.copy(alpha = 0.7f) else RecessedSurface,
        animationSpec = tween(160),
        label = "qlOptionBg"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) CrispOffWhite else MutedSlate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BleConnectionCard(
    bleStatus: BleStatus,
    bluetoothEnabled: Boolean,
    lastWriteTime: String?,
    matchedDevices: List<ScannedBleDevice>,
    onBleActionClick: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onConnectDevice: (ScannedBleDevice) -> Unit,
    onSendTestPayload: () -> Unit
) {
    val isConnected = bleStatus is BleStatus.Connected
    val isConnecting = bleStatus is BleStatus.Connecting
    val isScanning = bleStatus is BleStatus.Scanning

    val primaryButtonLabel = when (bleStatus) {
        is BleStatus.Connected, is BleStatus.Connecting -> stringResource(R.string.ble_btn_disconnect)
        is BleStatus.Scanning -> stringResource(R.string.ble_btn_stop_scan)
        is BleStatus.Disconnected, is BleStatus.Error -> stringResource(R.string.ble_btn_scan_connect)
    }

    EditorialCard(modifier = Modifier.testTag("ble_connection_section")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.section_ble_title),
                style = MaterialTheme.typography.titleSmall,
                color = MutedSlate
            )

            if (isScanning || isConnecting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = RoyalBlue,
                    strokeWidth = 2.dp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Status row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(RecessedSurface)
                .border(
                    width = 1.dp,
                    color = if (isConnected) RoyalBlue.copy(alpha = 0.65f) else HairlineBorder,
                    shape = RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (bleStatus) {
                                is BleStatus.Connected -> RoyalBlue
                                is BleStatus.Scanning, is BleStatus.Connecting -> RoyalBlueGlow
                                else -> DimSlate
                            }
                        )
                )
                Text(
                    text = bleStatus.statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CrispOffWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("section04_ble_status_text")
                )
            }

            if (lastWriteTime != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = lastWriteTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = DimSlate
                )
            }
        }

        // System Bluetooth enable button if Bluetooth is OFF
        if (!bluetoothEnabled) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onRequestEnableBluetooth,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("enable_bluetooth_button")
            ) {
                Text(
                    text = stringResource(R.string.ble_btn_enable_bt),
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalBlueGlow
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Connect / Disconnect + GỬI THỬ Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onBleActionClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected || isConnecting || isScanning) RecessedSurface else RoyalBlue,
                    contentColor = CrispOffWhite
                ),
                border = if (isConnected || isConnecting || isScanning) BorderStroke(1.dp, HairlineBorder) else null,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("ble_connect_toggle_button")
            ) {
                Icon(
                    imageVector = NavBridgeIcons.Bluetooth,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = primaryButtonLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onSendTestPayload,
                enabled = isConnected,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isConnected) RoyalBlue else HairlineBorder
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(0.8f)
                    .heightIn(min = 48.dp)
                    .testTag("ble_test_send_button")
            ) {
                Text(
                    text = stringResource(R.string.ble_btn_test_send),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isConnected) CrispOffWhite else DimSlate
                )
            }
        }

        // Simple selectable text list when multiple ESP32 devices match
        if (matchedDevices.size > 1) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.ble_pick_device_label),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                matchedDevices.forEach { device ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(RecessedSurface)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                            .clickable { onConnectDevice(device) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("ble_device_option_${device.address}")
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CrispOffWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = device.address,
                                style = MaterialTheme.typography.labelSmall,
                                color = DimSlate
                            )
                        }
                        Text(
                            text = "${device.rssi} dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSlate
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.ble_esp32_hint),
            style = MaterialTheme.typography.bodySmall,
            color = DimSlate
        )
    }
}

@Composable
private fun ManeuverTile(
    maneuver: ManeuverType,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) RoyalBlue else HairlineBorder,
        animationSpec = tween(160),
        label = "tileBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) RoyalBlueContainer.copy(alpha = 0.7f) else RecessedSurface,
        animationSpec = tween(160),
        label = "tileBg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag("sim_maneuver_${maneuver.iconCode.lowercase()}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PixelArrowGlyph(
                maneuver = maneuver,
                pixelOnColor = if (selected) CrispOffWhite else RoyalBlueGlow,
                modifier = Modifier.height(16.dp)
            )
            Text(
                text = maneuver.iconCode,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) RoyalBlueGlow else DimSlate
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = maneuver.shortLabel,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) CrispOffWhite else MutedSlate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactTextAction(
    label: String,
    highlighted: Boolean,
    trailingArrow: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) RoyalBlueContainer.copy(alpha = 0.65f) else RecessedSurface)
            .border(
                width = 1.dp,
                color = if (highlighted) RoyalBlue.copy(alpha = 0.65f) else HairlineBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlighted) CrispOffWhite else MutedSlate
        )
        if (trailingArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.cd_cycle_maneuver),
                tint = RoyalBlueGlow,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EditorialCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ElevatedSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        content()
    }
}
