package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AccessControlRepository
import com.example.data.model.AccessLog
import com.example.data.model.ConsentRecord
import com.example.data.model.DeviceRecord
import com.example.data.model.PermissionState
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val repository: AccessControlRepository,
    adminUid: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedUserId = MutableStateFlow<String?>(null)
    val selectedUserId: StateFlow<String?> = _selectedUserId.asStateFlow()

    private val _adminMessage = MutableStateFlow<String?>(null)
    val adminMessage: StateFlow<String?> = _adminMessage.asStateFlow()

    val allUsers: StateFlow<UiState<List<UserProfile>>> =
        repository.observeAllUsers(adminUid).toAdminStateFlow("allUsers")

    val allDevices: StateFlow<UiState<List<DeviceRecord>>> =
        repository.observeAllDevices(adminUid).toAdminStateFlow("allDevices")

    val allPermissions: StateFlow<UiState<List<PermissionState>>> =
        repository.observeAllPermissions(adminUid).toAdminStateFlow("allPermissions")

    val allConsents: StateFlow<UiState<List<ConsentRecord>>> =
        repository.observeAllConsents(adminUid).toAdminStateFlow("allConsents")

    val allMedia: StateFlow<UiState<List<SharedMedia>>> =
        repository.observeAllMedia(adminUid).toAdminStateFlow("allMedia")

    val allFiles: StateFlow<UiState<List<SharedFile>>> =
        repository.observeAllFiles(adminUid).toAdminStateFlow("allFiles")

    val allContacts: StateFlow<UiState<List<SharedContact>>> =
        repository.observeAllContacts(adminUid).toAdminStateFlow("allContacts")

    val allAccessLogs: StateFlow<UiState<List<AccessLog>>> =
        repository.observeAllAccessLogs(adminUid).toAdminStateFlow("allAccessLogs")

    private fun <T> Flow<T>.toAdminStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("AdminViewModel", "Admin stream error ($tag)", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectUser(userId: String?) {
        _selectedUserId.value = userId
    }

    fun clearMessage() {
        _adminMessage.value = null
    }

    fun toggleUserSuspension(user: UserProfile) {
        viewModelScope.launch {
            val suspend = !user.isSuspended
            repository.adminSetAccountSuspended(user.userId, suspend)
                .onSuccess {
                    _adminMessage.value = if (suspend) {
                        "Suspended ${user.displayName}"
                    } else {
                        "Reactivated ${user.displayName}"
                    }
                }
                .onFailure { _adminMessage.value = "Action failed: ${it.localizedMessage}" }
        }
    }

    fun disconnectDevice(targetUserId: String, deviceId: String) {
        viewModelScope.launch {
            repository.adminDisconnectDevice(targetUserId, deviceId)
                .onSuccess { _adminMessage.value = "Device disconnected" }
                .onFailure { _adminMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun revokePermission(permission: PermissionState) {
        viewModelScope.launch {
            repository.adminRevokePermission(permission)
                .onSuccess { _adminMessage.value = "Revoked ${permission.permissionName} sharing" }
                .onFailure { _adminMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun removeSharedMedia(media: SharedMedia) {
        viewModelScope.launch {
            repository.adminRemoveSharedMedia(media)
                .onSuccess { _adminMessage.value = "Removed media copy ${media.fileName}" }
                .onFailure { _adminMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun removeSharedFile(file: SharedFile) {
        viewModelScope.launch {
            repository.adminRemoveSharedFile(file)
                .onSuccess { _adminMessage.value = "Removed file copy ${file.fileName}" }
                .onFailure { _adminMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun removeSharedContact(contact: SharedContact) {
        viewModelScope.launch {
            repository.adminRemoveSharedContact(contact)
                .onSuccess { _adminMessage.value = "Removed contact ${contact.contactName}" }
                .onFailure { _adminMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }
}
