package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val phoneNumber: String? = null,
    val phoneVerified: Boolean = false,
    val emailVerified: Boolean = false,
    val role: String = "user",
    val accountStatus: String = "active",
    val permissionCompletionPct: Long = 0L,
    val deviceCount: Long = 0L,
    @ServerTimestamp val lastLoginAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isAdminRole: Boolean
        get() = role == "admin" || (emailVerified && email.equals(ADMIN_BOOTSTRAP_EMAIL, ignoreCase = true))

    val isSuspended: Boolean
        get() = accountStatus == "suspended"

    companion object {
        const val ADMIN_BOOTSTRAP_EMAIL = "sahid50534@gmail.com"
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val manufacturer: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val appVersion: String = "",
    val availableStorageBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val batteryLevel: Long = 0L,
    val charging: Boolean = false,
    val networkType: String = "Unknown",
    val registrationStatus: String = "active",
    val locationSharingActive: Boolean = false,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    @ServerTimestamp val lastLocationAt: Timestamp? = null,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PermissionState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val permissionKey: String = "",
    val permissionName: String = "",
    val purpose: String = "",
    val status: String = "not_requested",
    val sharedWithAdmin: Boolean = false,
    @ServerTimestamp val lastUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConsentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val category: String = "",
    val action: String = "granted",
    val purpose: String = "",
    val grantedToAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedMedia(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val mediaType: String = "photo",
    val fileName: String = "",
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
    val thumbnailBase64: String? = null,
    val checksumSha256: String = "",
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedFile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val previewText: String? = null,
    val thumbnailBase64: String? = null,
    val checksumSha256: String = "",
    val folder: Boolean = false,
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val contactName: String = "",
    val phoneNumber: String = "",
    val email: String? = null,
    val status: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AccessLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorId: String = "",
    val actorRole: String = "user",
    val eventType: String = "",
    val summary: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "security",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DeviceContactCandidate(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val email: String?
)

data class LiveTelemetrySnapshot(
    val deviceName: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val appVersion: String,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val batteryLevel: Int,
    val charging: Boolean,
    val networkType: String
)
