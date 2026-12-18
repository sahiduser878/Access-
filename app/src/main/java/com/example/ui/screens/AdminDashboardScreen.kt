package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DeviceTelemetryHelper
import com.example.data.model.AccessLog
import com.example.data.model.ConsentRecord
import com.example.data.model.DeviceRecord
import com.example.data.model.PermissionState
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.ContentPreviewDialog
import com.example.ui.components.CyberBackgroundContainer
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalCyberColors
import com.example.ui.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: AdminViewModel,
    onExitAdmin: () -> Unit
) {
    val cyber = LocalCyberColors.current
    val usersState by viewModel.allUsers.collectAsStateWithLifecycle()
    val devicesState by viewModel.allDevices.collectAsStateWithLifecycle()
    val permsState by viewModel.allPermissions.collectAsStateWithLifecycle()
    val consentsState by viewModel.allConsents.collectAsStateWithLifecycle()
    val mediaState by viewModel.allMedia.collectAsStateWithLifecycle()
    val filesState by viewModel.allFiles.collectAsStateWithLifecycle()
    val contactsState by viewModel.allContacts.collectAsStateWithLifecycle()
    val logsState by viewModel.allAccessLogs.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedUserId by viewModel.selectedUserId.collectAsStateWithLifecycle()
    val adminMessage by viewModel.adminMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(adminMessage) {
        adminMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    BackHandler {
        if (selectedUserId != null) {
            viewModel.selectUser(null)
        } else {
            onExitAdmin()
        }
    }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val perms = (permsState as? UiState.Success)?.data.orEmpty()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val media = (mediaState as? UiState.Success)?.data.orEmpty()
    val files = (filesState as? UiState.Success)?.data.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()

    val selectedUser = users.firstOrNull { it.userId == selectedUserId }

    CyberBackgroundContainer {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (selectedUser != null) viewModel.selectUser(null) else onExitAdmin()
                            },
                            modifier = Modifier.testTag("admin_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = cyber.purpleAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = selectedUser?.displayName ?: "Admin Oversight",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (selectedUser == null) {
                AdminOverviewBody(
                    modifier = Modifier.padding(innerPadding),
                    users = users,
                    devices = devices,
                    perms = perms,
                    media = media,
                    files = files,
                    contacts = contacts,
                    logs = logs,
                    searchQuery = searchQuery,
                    onSearchChange = viewModel::setSearchQuery,
                    onSelectUser = { viewModel.selectUser(it.userId) }
                )
            } else {
                AdminUserDetailBody(
                    modifier = Modifier.padding(innerPadding),
                    user = selectedUser,
                    devices = devices.filter { it.userId == selectedUser.userId },
                    perms = perms.filter { it.userId == selectedUser.userId },
                    consents = consents.filter { it.userId == selectedUser.userId },
                    media = media.filter { it.userId == selectedUser.userId },
                    files = files.filter { it.userId == selectedUser.userId },
                    contacts = contacts.filter { it.userId == selectedUser.userId },
                    logs = logs.filter { it.userId == selectedUser.userId },
                    onToggleSuspend = { viewModel.toggleUserSuspension(selectedUser) },
                    onDisconnectDevice = { devId -> viewModel.disconnectDevice(selectedUser.userId, devId) },
                    onRevokePermission = viewModel::revokePermission,
                    onRemoveMedia = viewModel::removeSharedMedia,
                    onRemoveFile = viewModel::removeSharedFile,
                    onRemoveContact = viewModel::removeSharedContact
                )
            }
        }
    }
}

@Composable
private fun AdminOverviewBody(
    modifier: Modifier = Modifier,
    users: List<UserProfile>,
    devices: List<DeviceRecord>,
    perms: List<PermissionState>,
    media: List<SharedMedia>,
    files: List<SharedFile>,
    contacts: List<SharedContact>,
    logs: List<AccessLog>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit
) {
    val cyber = LocalCyberColors.current
    val activeDevicesCount = devices.count { it.registrationStatus == "active" }
    val grantedPermsCount = perms.count { it.status == "granted" || it.status == "picker_only" }
    val activeSharesCount = media.count { it.status == "active" } +
        files.count { it.status == "active" } +
        contacts.count { it.status == "active" }

    val filteredUsers = users.filter {
        searchQuery.isBlank() ||
            it.displayName.contains(searchQuery, ignoreCase = true) ||
            it.email.contains(searchQuery, ignoreCase = true)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // KPI Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Group,
                        label = "Registered Users",
                        value = "${users.size}",
                        color = cyber.neonAccent
                    )
                    AdminKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Devices,
                        label = "Active Devices",
                        value = "$activeDevicesCount",
                        color = cyber.success
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdminKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.CheckCircle,
                        label = "Granted Perms",
                        value = "$grantedPermsCount",
                        color = cyber.purpleAccent
                    )
                    AdminKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.AdminPanelSettings,
                        label = "Shared Items",
                        value = "$activeSharesCount",
                        color = cyber.warning
                    )
                }
            }
        }

        // Non-bypass privacy notice
        item {
            GlassCard(contentPadding = 12.dp) {
                Text(
                    text = "Consented Oversight Only: Administrators can inspect user-approved data, revoke sharing, remove copies, or suspend accounts—never silently activate permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                label = { Text("Search users by name or email") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_user_search")
            )
        }

        item {
            Text("Registered Users (${filteredUsers.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(filteredUsers, key = { it.userId }) { user ->
            val userDevices = devices.count { it.userId == user.userId && it.registrationStatus == "active" }
            GlassCard(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onSelectUser(user) }
                    .testTag("admin_user_card_${user.userId}"),
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$userDevices active device(s) · ${user.permissionCompletionPct}% consent",
                            style = MaterialTheme.typography.labelSmall,
                            color = cyber.neonAccent
                        )
                    }
                    StatusPill(
                        label = user.accountStatus.uppercase(),
                        color = if (user.isSuspended) cyber.danger else cyber.success
                    )
                }
            }
        }

        item {
            Text("Latest Fleet Audit Logs (${logs.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(logs.take(10), key = { it.id }) { log ->
            GlassCard(contentPadding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(log.summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AdminUserDetailBody(
    modifier: Modifier = Modifier,
    user: UserProfile,
    devices: List<DeviceRecord>,
    perms: List<PermissionState>,
    consents: List<ConsentRecord>,
    media: List<SharedMedia>,
    files: List<SharedFile>,
    contacts: List<SharedContact>,
    logs: List<AccessLog>,
    onToggleSuspend: () -> Unit,
    onDisconnectDevice: (String) -> Unit,
    onRevokePermission: (PermissionState) -> Unit,
    onRemoveMedia: (SharedMedia) -> Unit,
    onRemoveFile: (SharedFile) -> Unit,
    onRemoveContact: (SharedContact) -> Unit
) {
    val cyber = LocalCyberColors.current
    var detailTab by remember { mutableIntStateOf(0) }
    var previewMedia by remember { mutableStateOf<SharedMedia?>(null) }
    var previewFile by remember { mutableStateOf<SharedFile?>(null) }

    previewMedia?.let { item ->
        ContentPreviewDialog(
            title = item.fileName,
            subtitle = "${item.mediaType.uppercase()} · ${DeviceTelemetryHelper.formatBytes(item.sizeBytes)}",
            thumbnailBase64 = item.thumbnailBase64,
            bodyText = "SHA-256: ${item.checksumSha256}\nStatus: ${item.status}",
            onDismiss = { previewMedia = null }
        )
    }

    previewFile?.let { file ->
        ContentPreviewDialog(
            title = file.fileName,
            subtitle = "${file.mimeType} · ${DeviceTelemetryHelper.formatBytes(file.sizeBytes)}",
            thumbnailBase64 = file.thumbnailBase64,
            bodyText = file.previewText ?: "Checksum: ${file.checksumSha256}",
            onDismiss = { previewFile = null }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Profile Header & Suspend button
        GlassCard(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            contentPadding = 14.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("UID: ${user.userId}", style = MaterialTheme.typography.labelSmall, color = cyber.neonAccent)
                }
                Button(
                    onClick = onToggleSuspend,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (user.isSuspended) cyber.success else cyber.danger
                    ),
                    modifier = Modifier.height(48.dp).testTag("admin_suspend_user_button")
                ) {
                    Icon(Icons.Rounded.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (user.isSuspended) "Reactivate" else "Suspend")
                }
            }
        }

        val tabs = listOf(
            "Devices (${devices.size})",
            "Media (${media.size})",
            "Files (${files.size})",
            "Contacts (${contacts.size})",
            "Perms (${perms.size})",
            "History (${consents.size + logs.size})"
        )
        ScrollableTabRow(selectedTabIndex = detailTab, edgePadding = 12.dp, containerColor = Color.Transparent) {
            tabs.forEachIndexed { idx, label ->
                Tab(selected = detailTab == idx, onClick = { detailTab = idx }, text = { Text(label) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (detailTab) {
                0 -> items(devices, key = { it.id }) { d ->
                    GlassCard(contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.deviceName, style = MaterialTheme.typography.titleSmall)
                                Text("${d.androidVersion} · ${d.networkType} · ${d.batteryLevel}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (d.locationSharingActive && d.lastLatitude != null && d.lastLongitude != null) {
                                    Text(
                                        text = "Location: ${"%.4f".format(d.lastLatitude)}, ${"%.4f".format(d.lastLongitude)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cyber.warning
                                    )
                                }
                            }
                            if (d.registrationStatus == "active") {
                                OutlinedButton(
                                    onClick = { onDisconnectDevice(d.id) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Disconnect")
                                }
                            } else {
                                StatusPill("DISCONNECTED", cyber.warning)
                            }
                        }
                    }
                }
                1 -> items(media, key = { it.id }) { m ->
                    GlassCard(
                        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { previewMedia = m },
                        contentPadding = 12.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Base64ImagePreview(
                                base64 = m.thumbnailBase64,
                                contentDescription = m.fileName,
                                modifier = Modifier.size(56.dp).clip(MaterialTheme.shapes.small)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${m.mediaType} · ${DeviceTelemetryHelper.formatBytes(m.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                                StatusPill(m.status.uppercase(), if (m.status == "active") cyber.success else cyber.danger)
                            }
                            if (m.status == "active") {
                                IconButton(onClick = { onRemoveMedia(m) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove media copy", tint = cyber.danger)
                                }
                            }
                        }
                    }
                }
                2 -> items(files, key = { it.id }) { f ->
                    GlassCard(
                        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable { previewFile = f },
                        contentPadding = 12.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.fileName, style = MaterialTheme.typography.titleSmall)
                                Text("${f.mimeType} · ${DeviceTelemetryHelper.formatBytes(f.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                                StatusPill(f.status.uppercase(), if (f.status == "active") cyber.success else cyber.danger)
                            }
                            if (f.status == "active") {
                                IconButton(onClick = { onRemoveFile(f) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove file copy", tint = cyber.danger)
                                }
                            }
                        }
                    }
                }
                3 -> items(contacts, key = { it.id }) { c ->
                    GlassCard(contentPadding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.contactName, style = MaterialTheme.typography.titleSmall)
                                Text(c.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusPill(c.status.uppercase(), if (c.status == "active") cyber.success else cyber.danger)
                            }
                            if (c.status == "active") {
                                IconButton(onClick = { onRemoveContact(c) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove contact", tint = cyber.danger)
                                }
                            }
                        }
                    }
                }
                4 -> items(perms, key = { it.id }) { p ->
                    GlassCard(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.permissionName, style = MaterialTheme.typography.titleSmall)
                                Text("Status: ${p.status}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Updated: ${formatTimestamp(p.lastUpdatedAt)}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (p.sharedWithAdmin) {
                                OutlinedButton(
                                    onClick = { onRevokePermission(p) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = cyber.danger)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revoke", color = cyber.danger)
                                }
                            }
                        }
                    }
                }
                else -> {
                    items(consents, key = { "c_${it.id}" }) { c ->
                        GlassCard(contentPadding = 12.dp) {
                            Text("Consent: ${c.category} (${c.action})", style = MaterialTheme.typography.titleSmall)
                            Text(c.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimestamp(c.createdAt), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    items(logs, key = { "l_${it.id}" }) { l ->
                        GlassCard(contentPadding = 12.dp) {
                            Text("${l.eventType}: ${l.summary}", style = MaterialTheme.typography.titleSmall)
                            Text(l.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatTimestamp(l.createdAt), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminKpiCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    color: Color
) {
    GlassCard(modifier = modifier, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
    }
}
