package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccessLog
import com.example.data.model.DeviceRecord
import com.example.data.model.PermissionState
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.SecurityScoreRing
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalCyberColors
import com.example.ui.viewmodel.MainTab

@Composable
fun HomeScreen(
    userProfileState: UiState<UserProfile?>,
    devicesState: UiState<List<DeviceRecord>>,
    permissionsState: UiState<List<PermissionState>>,
    mediaState: UiState<List<SharedMedia>>,
    filesState: UiState<List<SharedFile>>,
    contactsState: UiState<List<SharedContact>>,
    logsState: UiState<List<AccessLog>>,
    currentDeviceId: String,
    isBusy: Boolean,
    onNavigateTab: (MainTab) -> Unit,
    onOpenAdminConsole: () -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onRevokeAllSharing: () -> Unit
) {
    val cyber = LocalCyberColors.current
    var showRevokeAllConfirm by remember { mutableStateOf(false) }

    val profile = (userProfileState as? UiState.Success)?.data
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val currentDevice = devices.firstOrNull { it.id == currentDeviceId } ?: devices.firstOrNull()
    val permissions = (permissionsState as? UiState.Success)?.data.orEmpty()
    val activeMedia = (mediaState as? UiState.Success)?.data.orEmpty().filter { it.status == "active" }
    val activeFiles = (filesState as? UiState.Success)?.data.orEmpty().filter { it.status == "active" }
    val activeContacts = (contactsState as? UiState.Success)?.data.orEmpty().filter { it.status == "active" }
    val recentLogs = (logsState as? UiState.Success)?.data.orEmpty().take(5)

    val grantedCount = permissions.count { it.status == "granted" || it.status == "picker_only" }
    val completionPct = if (permissions.isNotEmpty()) {
        ((grantedCount * 100f) / permissions.size).toInt()
    } else {
        (profile?.permissionCompletionPct ?: 0L).toInt()
    }

    if (showRevokeAllConfirm) {
        AlertDialog(
            onDismissRequest = { showRevokeAllConfirm = false },
            title = { Text("Revoke All Sharing?") },
            text = {
                Text("This immediately revokes all shared media, files, contacts, stops location sharing, and logs a consent withdrawal record.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRevokeAllConfirm = false
                        onRevokeAllSharing()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cyber.danger),
                    modifier = Modifier.testTag("confirm_revoke_all_button")
                ) {
                    Text("Revoke All")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRevokeAllConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Welcome Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_shield_1797602854473),
                    contentDescription = "Command dashboard backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.55f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (profile?.isSuspended == true) "ACCOUNT SUSPENDED" else "SESSION VERIFIED",
                            color = if (profile?.isSuspended == true) cyber.danger else cyber.success
                        )
                        if (profile?.isAdminRole == true) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = cyber.purpleAccent.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onOpenAdminConsole() }
                                    .testTag("home_admin_console_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.AdminPanelSettings,
                                        contentDescription = "Open Admin Console",
                                        tint = cyber.neonAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Admin",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cyber.neonAccent
                                    )
                                }
                            }
                        }
                    }

                    Column {
                        Text(
                            text = "Welcome, ${profile?.displayName ?: "Operator"}",
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = profile?.email ?: "Loading verified profile...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Suspended account alert
        if (profile?.isSuspended == true) {
            item {
                GlassCard(contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = cyber.danger)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Your account is currently suspended by an administrator. You may still revoke existing shares or export data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cyber.danger
                        )
                    }
                }
            }
        }

        // Permission Completion & Connected Device Overview
        item {
            GlassCard(contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SecurityScoreRing(percentage = completionPct)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Consent Posture",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "$grantedCount of ${permissions.size.coerceAtLeast(9)} permissions active",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = cyber.neonAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = currentDevice?.deviceName ?: "Registering device...",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StatusPill(
                            label = if (currentDevice?.registrationStatus == "active") "DEVICE CONNECTED" else "DISCONNECTED",
                            color = if (currentDevice?.registrationStatus == "active") cyber.success else cyber.warning
                        )
                    }
                }
            }
        }

        // 2x2 Sharing Status Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "Gallery Media",
                        value = if (activeMedia.isEmpty()) "Not Shared" else "${activeMedia.size} item(s)",
                        accent = if (activeMedia.isNotEmpty()) cyber.neonAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onNavigateTab(MainTab.PERMISSIONS) }
                    )
                    StatusGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Folder,
                        title = "Files & Docs",
                        value = if (activeFiles.isEmpty()) "Not Shared" else "${activeFiles.size} file(s)",
                        accent = if (activeFiles.isNotEmpty()) cyber.purpleAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onNavigateTab(MainTab.PERMISSIONS) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Contacts,
                        title = "Contacts",
                        value = if (activeContacts.isEmpty()) "Not Shared" else "${activeContacts.size} approved",
                        accent = if (activeContacts.isNotEmpty()) cyber.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onNavigateTab(MainTab.PERMISSIONS) }
                    )
                    StatusGridTile(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.LocationOn,
                        title = "Location",
                        value = if (currentDevice?.locationSharingActive == true) "Sharing Live" else "Paused",
                        accent = if (currentDevice?.locationSharingActive == true) cyber.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onNavigateTab(MainTab.DEVICES) }
                    )
                }
            }
        }

        // Security Posture Card
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = cyber.neonAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Security Status", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (profile?.phoneVerified == true) "2FA PHONE VERIFIED" else "GOOGLE 2SV",
                        color = if (profile?.phoneVerified == true) cyber.success else cyber.neonAccent
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SecurityStat("Email", if (profile?.emailVerified == true) "Verified" else "Pending")
                    SecurityStat("Phone OTP", if (profile?.phoneVerified == true) "Verified" else "Optional")
                    SecurityStat("Devices", "${devices.size}")
                    SecurityStat("Transport", "TLS 1.3")
                }
            }
        }

        // Quick Control Actions: Disconnect Device & Revoke All Sharing
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        currentDevice?.let { onDisconnectDevice(it.id) }
                    },
                    enabled = !isBusy && currentDevice != null && currentDevice.registrationStatus == "active",
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_disconnect_device_button")
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Disconnect", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { showRevokeAllConfirm = true },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = cyber.danger),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_revoke_all_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Revoke All", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Recent Activity
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Activity", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = cyber.neonAccent,
                        modifier = Modifier
                            .clickable { onNavigateTab(MainTab.ACTIVITY) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (recentLogs.isEmpty()) {
                    Text(
                        text = "No activity recorded yet. Grant permissions or share approved items to populate your audit ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentLogs.forEach { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(cyber.neonAccent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = cyber.neonAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${log.eventType} · ${formatTimestamp(log.createdAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusGridTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    accent: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SecurityStat(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}
