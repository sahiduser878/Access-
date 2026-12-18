package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.DeviceTelemetryHelper
import com.example.data.model.DeviceContactCandidate
import com.example.data.model.PermissionCatalog
import com.example.data.model.PermissionMechanism
import com.example.data.model.PermissionSpec
import com.example.data.model.PermissionState
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UiState
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.ContentPreviewDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.PurposeDisclosureDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalCyberColors

private data class PreviewTarget(
    val title: String,
    val subtitle: String,
    val thumbnailBase64: String?,
    val bodyText: String?
)

@Composable
fun PermissionsScreen(
    permissionsState: UiState<List<PermissionState>>,
    mediaState: UiState<List<SharedMedia>>,
    filesState: UiState<List<SharedFile>>,
    contactsState: UiState<List<SharedContact>>,
    contactCandidates: List<DeviceContactCandidate>,
    isBusy: Boolean,
    onRuntimePermissionResult: (String, Boolean) -> Unit,
    onRevokePermission: (String) -> Unit,
    onMediaPicked: (List<Uri>, String, String) -> Unit,
    onRevokeMedia: (String, Boolean) -> Unit,
    onFilePicked: (Uri, Boolean) -> Unit,
    onRevokeFile: (String, Boolean) -> Unit,
    onLoadContacts: () -> Unit,
    onShareContacts: (List<DeviceContactCandidate>) -> Unit,
    onRevokeContact: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val cyber = LocalCyberColors.current

    var selectedSubTab by remember { mutableIntStateOf(0) }
    var pendingDisclosureSpec by remember { mutableStateOf<PermissionSpec?>(null) }
    var pendingRuntimeKey by remember { mutableStateOf<String?>(null) }
    var pendingPhotoPickerKey by remember { mutableStateOf("selected_gallery") }
    var pendingPhotoPickerFallback by remember { mutableStateOf("photo") }
    var previewTarget by remember { mutableStateOf<PreviewTarget?>(null) }

    val permissions = (permissionsState as? UiState.Success)?.data.orEmpty()
    val mediaList = (mediaState as? UiState.Success)?.data.orEmpty()
    val fileList = (filesState as? UiState.Success)?.data.orEmpty()
    val sharedContactsList = (contactsState as? UiState.Success)?.data.orEmpty()

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingRuntimeKey?.let { key ->
            onRuntimePermissionResult(key, granted)
        }
    }

    val locationPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onRuntimePermissionResult("location", granted)
    }

    val multiMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onMediaPicked(uris, pendingPhotoPickerFallback, pendingPhotoPickerKey)
        }
    }

    val safDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onFilePicked(it, false) }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { onFilePicked(it, true) }
    }

    fun openAndroidAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
    }

    fun launchAuthorizedFlow(spec: PermissionSpec) {
        when (spec.mechanism) {
            PermissionMechanism.RUNTIME_PERMISSION -> {
                if (spec.key == "location") {
                    locationPermissionsLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                } else {
                    val perm = spec.manifestPermission
                    if (perm != null) {
                        pendingRuntimeKey = spec.key
                        runtimePermissionLauncher.launch(perm)
                    } else {
                        // Notifications on Android < 13
                        openAndroidAppSettings()
                    }
                }
            }
            PermissionMechanism.PHOTO_PICKER_PHOTOS -> {
                pendingPhotoPickerKey = "photos"
                pendingPhotoPickerFallback = "photo"
                multiMediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            PermissionMechanism.PHOTO_PICKER_VIDEOS -> {
                pendingPhotoPickerKey = "videos"
                pendingPhotoPickerFallback = "video"
                multiMediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            }
            PermissionMechanism.PHOTO_PICKER_MIXED -> {
                pendingPhotoPickerKey = "selected_gallery"
                pendingPhotoPickerFallback = "photo"
                multiMediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            }
            PermissionMechanism.STORAGE_ACCESS_FRAMEWORK -> {
                safDocumentLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        "text/plain",
                        "text/csv",
                        "application/json",
                        "image/*",
                        "*/*"
                    )
                )
            }
        }
    }

    pendingDisclosureSpec?.let { spec ->
        PurposeDisclosureDialog(
            title = spec.title,
            purpose = spec.purpose,
            confirmLabel = if (spec.mechanism == PermissionMechanism.RUNTIME_PERMISSION) "Grant Permission" else "Choose Items",
            onDismiss = { pendingDisclosureSpec = null },
            onConfirm = {
                val target = spec
                pendingDisclosureSpec = null
                launchAuthorizedFlow(target)
            }
        )
    }

    previewTarget?.let { target ->
        ContentPreviewDialog(
            title = target.title,
            subtitle = target.subtitle,
            thumbnailBase64 = target.thumbnailBase64,
            bodyText = target.bodyText,
            onDismiss = { previewTarget = null }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val subTabs = listOf(
            "Permissions (${PermissionCatalog.all.size})",
            "Gallery (${mediaList.count { it.status == "active" }})",
            "Files (${fileList.count { it.status == "active" }})",
            "Contacts (${sharedContactsList.count { it.status == "active" }})"
        )
        ScrollableTabRow(
            selectedTabIndex = selectedSubTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        ) {
            subTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("permissions_subtab_$idx")
                )
            }
        }

        when (selectedSubTab) {
            0 -> PermissionsCatalogList(
                permissions = permissions,
                activeMediaCount = mediaList.count { it.status == "active" },
                activeFileCount = fileList.count { it.status == "active" },
                onRequestGrant = { spec -> pendingDisclosureSpec = spec },
                onOpenSettings = { openAndroidAppSettings() },
                onRevoke = onRevokePermission
            )
            1 -> GalleryVaultList(
                mediaList = mediaList,
                isBusy = isBusy,
                onPickPhotos = {
                    pendingPhotoPickerKey = "photos"
                    pendingPhotoPickerFallback = "photo"
                    multiMediaPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onPickVideos = {
                    pendingPhotoPickerKey = "videos"
                    pendingPhotoPickerFallback = "video"
                    multiMediaPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                onPreview = { item ->
                    previewTarget = PreviewTarget(
                        title = item.fileName,
                        subtitle = "${item.mediaType.uppercase()} · ${DeviceTelemetryHelper.formatBytes(item.sizeBytes)}",
                        thumbnailBase64 = item.thumbnailBase64,
                        bodyText = "SHA-256: ${item.checksumSha256}\nStatus: ${item.status}"
                    )
                },
                onRevoke = onRevokeMedia
            )
            2 -> FilesVaultList(
                fileList = fileList,
                isBusy = isBusy,
                onPickFile = {
                    safDocumentLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            "text/plain",
                            "image/*",
                            "*/*"
                        )
                    )
                },
                onPickFolder = { safFolderLauncher.launch(null) },
                onPreview = { item ->
                    previewTarget = PreviewTarget(
                        title = item.fileName,
                        subtitle = "${item.mimeType} · ${DeviceTelemetryHelper.formatBytes(item.sizeBytes)}",
                        thumbnailBase64 = item.thumbnailBase64,
                        bodyText = item.previewText ?: "Checksum: ${item.checksumSha256}"
                    )
                },
                onRevoke = onRevokeFile
            )
            3 -> ContactsVaultList(
                candidates = contactCandidates,
                sharedContacts = sharedContactsList,
                isBusy = isBusy,
                hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CONTACTS
                ) == PackageManager.PERMISSION_GRANTED,
                onRequestContactsPermission = {
                    pendingDisclosureSpec = PermissionCatalog.all.first { it.key == "contacts" }
                },
                onLoadCandidates = onLoadContacts,
                onShareSelected = onShareContacts,
                onRevoke = onRevokeContact
            )
        }
    }
}

@Composable
private fun PermissionsCatalogList(
    permissions: List<PermissionState>,
    activeMediaCount: Int,
    activeFileCount: Int,
    onRequestGrant: (PermissionSpec) -> Unit,
    onOpenSettings: () -> Unit,
    onRevoke: (String) -> Unit
) {
    val context = LocalContext.current
    val cyber = LocalCyberColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(PermissionCatalog.all, key = { it.key }) { spec ->
            val record = permissions.firstOrNull { it.permissionKey == spec.key }
            val resolvedStatus = PermissionCatalog.resolveSystemStatus(
                context = context,
                spec = spec,
                existingStatus = record?.status,
                activeMediaCount = activeMediaCount,
                activeFileCount = activeFileCount
            )
            val statusColor = when (resolvedStatus) {
                "granted", "picker_only" -> cyber.success
                "denied", "revoked" -> cyber.danger
                else -> cyber.warning
            }
            val statusLabel = when (resolvedStatus) {
                "granted" -> "GRANTED"
                "picker_only" -> "USER SELECTED"
                "denied" -> "DENIED"
                "revoked" -> "REVOKED"
                else -> "NOT GRANTED"
            }

            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = iconForPermission(spec.key),
                            contentDescription = spec.title,
                            tint = cyber.neonAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(spec.title, style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(label = statusLabel, color = statusColor)
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = spec.purpose,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Last update: ${formatTimestamp(record?.lastUpdatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onRequestGrant(spec) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("grant_permission_${spec.key}")
                    ) {
                        Text(
                            text = if (spec.mechanism == PermissionMechanism.RUNTIME_PERMISSION) {
                                if (resolvedStatus == "granted") "Re-Verify" else "Grant"
                            } else {
                                "Select"
                            },
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_settings_${spec.key}")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Open Android Settings", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Settings", maxLines = 1)
                    }
                    if (record?.sharedWithAdmin == true) {
                        IconButton(
                            onClick = { onRevoke(spec.key) },
                            modifier = Modifier.testTag("revoke_permission_${spec.key}")
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = "Revoke sharing", tint = cyber.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryVaultList(
    mediaList: List<SharedMedia>,
    isBusy: Boolean,
    onPickPhotos: () -> Unit,
    onPickVideos: () -> Unit,
    onPreview: (SharedMedia) -> Unit,
    onRevoke: (String, Boolean) -> Unit
) {
    val cyber = LocalCyberColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(contentPadding = 16.dp) {
                Text("Android Photo Picker Vault", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Only photos and videos you explicitly select are uploaded and visible to the administrator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickPhotos,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_photos_button")
                    ) {
                        Icon(Icons.Rounded.Photo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photos")
                    }
                    OutlinedButton(
                        onClick = onPickVideos,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_videos_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Videos")
                    }
                }
            }
        }

        if (mediaList.isEmpty()) {
            item {
                GlassCard(contentPadding = 24.dp) {
                    Text("No media shared yet", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Use Pick Photos or Pick Videos above to approve specific items.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(mediaList, key = { it.id }) { item ->
                val isActive = item.status == "active"
                GlassCard(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onPreview(item) },
                    contentPadding = 12.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Base64ImagePreview(
                            base64 = item.thumbnailBase64,
                            contentDescription = item.fileName,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${item.mediaType.uppercase()} · ${DeviceTelemetryHelper.formatBytes(item.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Uploaded ${formatTimestamp(item.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            StatusPill(
                                label = item.status.uppercase(),
                                color = if (isActive) cyber.success else cyber.danger
                            )
                        }
                        IconButton(onClick = { onRevoke(item.id, !isActive) }) {
                            Icon(
                                imageVector = if (isActive) Icons.Rounded.Block else Icons.Rounded.Delete,
                                contentDescription = if (isActive) "Revoke access" else "Delete copy",
                                tint = cyber.danger
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesVaultList(
    fileList: List<SharedFile>,
    isBusy: Boolean,
    onPickFile: () -> Unit,
    onPickFolder: () -> Unit,
    onPreview: (SharedFile) -> Unit,
    onRevoke: (String, Boolean) -> Unit
) {
    val cyber = LocalCyberColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(contentPadding = 16.dp) {
                Text("Storage Access Framework (SAF)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Share individual PDF, DOCX, TXT, image files or authorized folders with full checksum verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPickFile,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("saf_pick_file_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick File")
                    }
                    OutlinedButton(
                        onClick = onPickFolder,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("saf_pick_folder_button")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Folder")
                    }
                }
            }
        }

        if (fileList.isEmpty()) {
            item {
                GlassCard(contentPadding = 24.dp) {
                    Text("No files shared yet", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Select individual documents or folders above to inspect and upload.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(fileList, key = { it.id }) { file ->
                val isActive = file.status == "active"
                GlassCard(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onPreview(file) },
                    contentPadding = 14.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (file.folder) Icons.Rounded.Folder else Icons.Rounded.Description,
                            contentDescription = null,
                            tint = cyber.purpleAccent,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${DeviceTelemetryHelper.formatBytes(file.sizeBytes)} · ${file.mimeType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Uploaded ${formatTimestamp(file.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            StatusPill(
                                label = file.status.uppercase(),
                                color = if (isActive) cyber.success else cyber.danger
                            )
                        }
                        IconButton(onClick = { onRevoke(file.id, true) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete uploaded file", tint = cyber.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactsVaultList(
    candidates: List<DeviceContactCandidate>,
    sharedContacts: List<SharedContact>,
    isBusy: Boolean,
    hasPermission: Boolean,
    onRequestContactsPermission: () -> Unit,
    onLoadCandidates: () -> Unit,
    onShareSelected: (List<DeviceContactCandidate>) -> Unit,
    onRevoke: (String, Boolean) -> Unit
) {
    val cyber = LocalCyberColors.current
    val checkedMap = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(hasPermission) {
        if (hasPermission && candidates.isEmpty()) {
            onLoadCandidates()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(contentPadding = 16.dp) {
                Text("Selective Contact Sharing", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Only individual contacts you explicitly check and submit will be shared with your administrator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (!hasPermission) {
                    Button(
                        onClick = onRequestContactsPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("request_contacts_permission_button")
                    ) {
                        Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Authorize Contacts Access")
                    }
                } else {
                    val selectedList = candidates.filter { checkedMap[it.id] == true }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onLoadCandidates,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Reload List")
                        }
                        Button(
                            onClick = {
                                onShareSelected(selectedList)
                                checkedMap.clear()
                            },
                            enabled = !isBusy && selectedList.isNotEmpty(),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Share (${selectedList.size})")
                        }
                    }
                }
            }
        }

        if (sharedContacts.isNotEmpty()) {
            item {
                Text("Authorized Contacts (${sharedContacts.size})", style = MaterialTheme.typography.titleSmall)
            }
            items(sharedContacts, key = { it.id }) { contact ->
                GlassCard(contentPadding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.contactName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusPill(
                                label = contact.status.uppercase(),
                                color = if (contact.status == "active") cyber.success else cyber.danger
                            )
                        }
                        IconButton(onClick = { onRevoke(contact.id, true) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Revoke contact", tint = cyber.danger)
                        }
                    }
                }
            }
        }

        if (hasPermission && candidates.isNotEmpty()) {
            item {
                Text("Choose Contacts to Share", style = MaterialTheme.typography.titleSmall)
            }
            items(candidates, key = { it.id }) { candidate ->
                val checked = checkedMap[candidate.id] == true
                GlassCard(
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { checkedMap[candidate.id] = !checked },
                    contentPadding = 10.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { checkedMap[candidate.id] = it }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(candidate.name, style = MaterialTheme.typography.titleSmall)
                            Text(candidate.phoneNumber, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun iconForPermission(key: String): ImageVector = when (key) {
    "camera" -> Icons.Rounded.CameraAlt
    "microphone" -> Icons.Rounded.Mic
    "photos" -> Icons.Rounded.Photo
    "videos" -> Icons.Rounded.Videocam
    "selected_gallery" -> Icons.Rounded.PhotoLibrary
    "files_documents" -> Icons.Rounded.Folder
    "contacts" -> Icons.Rounded.Contacts
    "location" -> Icons.Rounded.LocationOn
    "notifications" -> Icons.Rounded.Notifications
    else -> Icons.Rounded.CameraAlt
}
