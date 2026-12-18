package com.example.data.model

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

enum class PermissionMechanism {
    RUNTIME_PERMISSION,
    PHOTO_PICKER_PHOTOS,
    PHOTO_PICKER_VIDEOS,
    PHOTO_PICKER_MIXED,
    STORAGE_ACCESS_FRAMEWORK
}

data class PermissionSpec(
    val key: String,
    val title: String,
    val purpose: String,
    val manifestPermission: String? = null,
    val mechanism: PermissionMechanism = PermissionMechanism.RUNTIME_PERMISSION
)

object PermissionCatalog {
    val all: List<PermissionSpec> = listOf(
        PermissionSpec(
            key = "camera",
            title = "Camera",
            purpose = "Allows you to verify physical security badges or capture on-demand verification photos only when you open the camera.",
            manifestPermission = Manifest.permission.CAMERA,
            mechanism = PermissionMechanism.RUNTIME_PERMISSION
        ),
        PermissionSpec(
            key = "microphone",
            title = "Microphone",
            purpose = "Used strictly during user-initiated audio verification checks. Never recorded silently or in the background.",
            manifestPermission = Manifest.permission.RECORD_AUDIO,
            mechanism = PermissionMechanism.RUNTIME_PERMISSION
        ),
        PermissionSpec(
            key = "photos",
            title = "Photos",
            purpose = "Uses the privacy-preserving Android Photo Picker so you choose specific photos to share without granting broad gallery access.",
            mechanism = PermissionMechanism.PHOTO_PICKER_PHOTOS
        ),
        PermissionSpec(
            key = "videos",
            title = "Videos",
            purpose = "Uses the Android Photo Picker to let you explicitly select individual video clips to share with your administrator.",
            mechanism = PermissionMechanism.PHOTO_PICKER_VIDEOS
        ),
        PermissionSpec(
            key = "selected_gallery",
            title = "Selected Gallery Media",
            purpose = "Allows multi-selecting approved photos and videos via Android Photo Picker; you can revoke shared copies anytime.",
            mechanism = PermissionMechanism.PHOTO_PICKER_MIXED
        ),
        PermissionSpec(
            key = "files_documents",
            title = "Files and Documents",
            purpose = "Uses Android Storage Access Framework (SAF) so you explicitly select individual PDF, DOCX, TXT files or approved folders.",
            mechanism = PermissionMechanism.STORAGE_ACCESS_FRAMEWORK
        ),
        PermissionSpec(
            key = "contacts",
            title = "Contacts",
            purpose = "Allows you to pick specific trusted contacts to share with your organization. Unselected contacts are never uploaded.",
            manifestPermission = Manifest.permission.READ_CONTACTS,
            mechanism = PermissionMechanism.RUNTIME_PERMISSION
        ),
        PermissionSpec(
            key = "location",
            title = "Location",
            purpose = "Shares your approximate or precise while-in-use location only while you actively enable Location Sharing.",
            manifestPermission = Manifest.permission.ACCESS_FINE_LOCATION,
            mechanism = PermissionMechanism.RUNTIME_PERMISSION
        ),
        PermissionSpec(
            key = "notifications",
            title = "Notifications",
            purpose = "Delivers real-time security alerts for new device logins, permission changes, and administrator revocations.",
            manifestPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.POST_NOTIFICATIONS
            } else {
                null
            },
            mechanism = PermissionMechanism.RUNTIME_PERMISSION
        )
    )

    fun resolveSystemStatus(
        context: Context,
        spec: PermissionSpec,
        existingStatus: String?,
        activeMediaCount: Int,
        activeFileCount: Int
    ): String {
        return when (spec.mechanism) {
            PermissionMechanism.RUNTIME_PERMISSION -> {
                if (spec.key == "notifications" && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    if (NotificationManagerCompat.from(context).areNotificationsEnabled()) "granted" else "denied"
                } else if (spec.key == "location") {
                    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (fine || coarse) "granted" else if (existingStatus == "denied") "denied" else "not_requested"
                } else {
                    val perm = spec.manifestPermission ?: return existingStatus ?: "not_requested"
                    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                        "granted"
                    } else if (existingStatus == "denied" || existingStatus == "revoked") {
                        existingStatus
                    } else {
                        "not_requested"
                    }
                }
            }
            PermissionMechanism.PHOTO_PICKER_PHOTOS,
            PermissionMechanism.PHOTO_PICKER_VIDEOS,
            PermissionMechanism.PHOTO_PICKER_MIXED -> {
                if (activeMediaCount > 0) "picker_only" else if (existingStatus == "revoked") "revoked" else "not_requested"
            }
            PermissionMechanism.STORAGE_ACCESS_FRAMEWORK -> {
                if (activeFileCount > 0) "picker_only" else if (existingStatus == "revoked") "revoked" else "not_requested"
            }
        }
    }
}
