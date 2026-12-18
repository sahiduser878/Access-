package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.DeviceTelemetryHelper
import com.example.data.model.DeviceRecord
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.PermissionCatalog
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.PurposeDisclosureDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalCyberColors

@Composable
fun DevicesScreen(
    devicesState: UiState<List<DeviceRecord>>,
    currentDeviceId: String,
    liveTelemetry: LiveTelemetrySnapshot,
    isBusy: Boolean,
    onRefreshTelemetry: () -> Unit,
    onToggleConnection: (String, Boolean) -> Unit,
    onLocationPermissionResult: (Boolean) -> Unit,
    onToggleLocationSharing: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val cyber = LocalCyberColors.current
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val currentDevice = devices.firstOrNull { it.id == currentDeviceId }

    var showLocationDisclosure by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onLocationPermissionResult(granted)
        if (granted) {
            onToggleLocationSharing(true)
        }
    }

    if (showLocationDisclosure) {
        val locSpec = PermissionCatalog.all.first { it.key == "location" }
        PurposeDisclosureDialog(
            title = "While-In-Use Location",
            purpose = locSpec.purpose,
            confirmLabel = "Grant & Share Location",
            onDismiss = { showLocationDisclosure = false },
            onConfirm = {
                showLocationDisclosure = false
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                )
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Device Telemetry Card
        item {
            GlassCard(contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = cyber.neonAccent)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(liveTelemetry.deviceName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "ID: ${currentDeviceId.ifBlank { "Assigning..." }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshTelemetry,
                        modifier = Modifier.testTag("refresh_telemetry_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = cyber.neonAccent)
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        label = if (currentDevice?.registrationStatus == "disconnected") "DISCONNECTED" else "REGISTERED",
                        color = if (currentDevice?.registrationStatus == "disconnected") cyber.warning else cyber.success
                    )
                    StatusPill(
                        label = liveTelemetry.networkType.uppercase(),
                        color = if (liveTelemetry.networkType == "Offline") cyber.danger else cyber.neonAccent
                    )
                }

                Spacer(Modifier.height(14.dp))
                TelemetryRow("Manufacturer", liveTelemetry.manufacturer)
                TelemetryRow("Model", liveTelemetry.model)
                TelemetryRow("Android OS", liveTelemetry.androidVersion)
                TelemetryRow("App Version", "v${liveTelemetry.appVersion}")
                TelemetryRow("Last Active", formatTimestamp(currentDevice?.lastActiveAt))

                Spacer(Modifier.height(12.dp))
                // Storage Progress Bar
                val usedBytes = (liveTelemetry.totalStorageBytes - liveTelemetry.availableStorageBytes).coerceAtLeast(0L)
                val storageProgress = if (liveTelemetry.totalStorageBytes > 0L) {
                    (usedBytes.toFloat() / liveTelemetry.totalStorageBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = cyber.purpleAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Available Storage", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = "${DeviceTelemetryHelper.formatBytes(liveTelemetry.availableStorageBytes)} free",
                        style = MaterialTheme.typography.labelMedium,
                        color = cyber.neonAccent
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { storageProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = cyber.neonAccent,
                    trackColor = MaterialTheme.colorScheme.outlineVariant
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (liveTelemetry.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                            contentDescription = null,
                            tint = if (liveTelemetry.batteryLevel > 20) cyber.success else cyber.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Battery: ${liveTelemetry.batteryLevel}% ${if (liveTelemetry.charging) "(Charging)" else ""}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = cyber.neonAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(liveTelemetry.networkType, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Location Sharing Card (While-In-Use Consent)
        item {
            val isSharingLocation = currentDevice?.locationSharingActive == true
            val hasLocPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

            GlassCard(contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = cyber.warning)
                        Spacer(Modifier.width(8.dp))
                        Text("Location Access", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (isSharingLocation) "SHARING LIVE" else "PAUSED",
                        color = if (isSharingLocation) cyber.success else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "While-in-use location is off by default. Location is fetched and shared only when you press Start Sharing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (currentDevice?.lastLatitude != null && currentDevice.lastLongitude != null) {
                    Spacer(Modifier.height(10.dp))
                    GlassCard(contentPadding = 12.dp) {
                        Text("Last Shared Location", style = MaterialTheme.typography.labelMedium, color = cyber.neonAccent)
                        Text(
                            text = "${"%.5f".format(currentDevice.lastLatitude)}, ${"%.5f".format(currentDevice.lastLongitude)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Updated: ${formatTimestamp(currentDevice.lastLocationAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (isSharingLocation) {
                            onToggleLocationSharing(false)
                        } else if (hasLocPermission) {
                            onToggleLocationSharing(true)
                        } else {
                            showLocationDisclosure = true
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSharingLocation) cyber.danger else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("toggle_location_sharing_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isSharingLocation) "Stop Location Sharing" else "Start Location Sharing")
                }
            }
        }

        // Connected Devices List (Multi-Device Support)
        item {
            Text(
                text = "Registered Devices (${devices.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(devices, key = { it.id }) { device ->
            val isActive = device.registrationStatus == "active"
            GlassCard(contentPadding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.deviceName + if (device.id == currentDeviceId) " (This Device)" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${device.androidVersion} · Battery ${device.batteryLevel}% · ${device.networkType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Last active: ${formatTimestamp(device.lastActiveAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleConnection(device.id, !isActive) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isActive) Icons.Rounded.LinkOff else Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isActive) "Disconnect" else "Reconnect")
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}
