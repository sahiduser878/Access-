package com.example.ui.viewmodel

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AccessControlRepository
import com.example.data.firebase.AuthManager
import com.example.data.local.DeviceTelemetryHelper
import com.example.data.local.MediaFileHelper
import com.example.data.local.PreferencesManager
import com.example.data.model.AccessLog
import com.example.data.model.ConsentRecord
import com.example.data.model.DeviceContactCandidate
import com.example.data.model.DeviceRecord
import com.example.data.model.LiveTelemetrySnapshot
import com.example.data.model.PermissionCatalog
import com.example.data.model.PermissionState
import com.example.data.model.SecurityNotification
import com.example.data.model.SharedContact
import com.example.data.model.SharedFile
import com.example.data.model.SharedMedia
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class MainTab(val route: String, val label: String) {
    HOME("home", "Home"),
    DEVICES("devices", "Devices"),
    PERMISSIONS("permissions", "Permissions"),
    ACTIVITY("activity", "Activity"),
    SETTINGS("settings", "Settings")
}

data class PhoneOtpUiState(
    val phoneNumberInput: String = "",
    val verificationId: String? = null,
    val resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    val otpCodeInput: String = "",
    val secondsRemaining: Int = 0,
    val isSending: Boolean = false,
    val isVerifying: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MainViewModel(
    private val repository: AccessControlRepository,
    private val prefs: PreferencesManager,
    val currentUserId: String,
    appContext: Context
) : ViewModel() {

    private val appCtx = appContext.applicationContext

    private val _activeTab = MutableStateFlow(MainTab.HOME)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _isAdminConsoleOpen = MutableStateFlow(false)
    val isAdminConsoleOpen: StateFlow<Boolean> = _isAdminConsoleOpen.asStateFlow()

    private val _currentDeviceId = MutableStateFlow("")
    val currentDeviceId: StateFlow<String> = _currentDeviceId.asStateFlow()

    private val _liveTelemetry = MutableStateFlow(DeviceTelemetryHelper.collectSnapshot(appCtx))
    val liveTelemetry: StateFlow<LiveTelemetrySnapshot> = _liveTelemetry.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _contactCandidates = MutableStateFlow<List<DeviceContactCandidate>>(emptyList())
    val contactCandidates: StateFlow<List<DeviceContactCandidate>> = _contactCandidates.asStateFlow()

    private val _isSessionLocked = MutableStateFlow(false)
    val isSessionLocked: StateFlow<Boolean> = _isSessionLocked.asStateFlow()

    private val _otpState = MutableStateFlow(PhoneOtpUiState())
    val otpState: StateFlow<PhoneOtpUiState> = _otpState.asStateFlow()

    private var otpTimerJob: Job? = null

    val themeMode: StateFlow<ThemeMode> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.DARK)

    val sessionTimeoutMinutes: StateFlow<Int> = prefs.sessionTimeoutMinutesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 30)

    val otpLockoutUntilMs: StateFlow<Long> = prefs.otpLockoutUntilMsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .toUiStateFlow("userProfile")

    val devices: StateFlow<UiState<List<DeviceRecord>>> = repository.observeUserDevices(currentUserId)
        .toUiStateFlow("devices")

    val permissions: StateFlow<UiState<List<PermissionState>>> = repository.observeUserPermissions(currentUserId)
        .toUiStateFlow("permissions")

    val consents: StateFlow<UiState<List<ConsentRecord>>> = repository.observeUserConsents(currentUserId)
        .toUiStateFlow("consents")

    val sharedMedia: StateFlow<UiState<List<SharedMedia>>> = repository.observeUserMedia(currentUserId)
        .toUiStateFlow("sharedMedia")

    val sharedFiles: StateFlow<UiState<List<SharedFile>>> = repository.observeUserFiles(currentUserId)
        .toUiStateFlow("sharedFiles")

    val sharedContacts: StateFlow<UiState<List<SharedContact>>> = repository.observeUserContacts(currentUserId)
        .toUiStateFlow("sharedContacts")

    val accessLogs: StateFlow<UiState<List<AccessLog>>> = repository.observeUserAccessLogs(currentUserId)
        .toUiStateFlow("accessLogs")

    val notifications: StateFlow<UiState<List<SecurityNotification>>> = repository.observeUserNotifications(currentUserId)
        .toUiStateFlow("notifications")

    init {
        viewModelScope.launch {
            val expired = prefs.isSessionExpired()
            if (expired) {
                _isSessionLocked.value = true
            }
            prefs.recordSessionActivity()

            val devId = prefs.getOrCreateDeviceId()
            _currentDeviceId.value = devId
            val telemetry = DeviceTelemetryHelper.collectSnapshot(appCtx)
            _liveTelemetry.value = telemetry

            repository.bootstrapSession(devId, telemetry, appCtx)
                .onFailure { err ->
                    _feedbackMessage.value = "Sync warning: ${err.localizedMessage ?: "Offline mode"}"
                }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("MainViewModel", "Error observing $tag", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
        touchSessionActivity()
    }

    fun setAdminConsoleOpen(open: Boolean) {
        _isAdminConsoleOpen.value = open
        touchSessionActivity()
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(msg: String) {
        _feedbackMessage.value = msg
    }

    fun touchSessionActivity() {
        viewModelScope.launch { prefs.recordSessionActivity() }
    }

    fun unlockSession() {
        _isSessionLocked.value = false
        touchSessionActivity()
    }

    fun lockSessionNow() {
        _isSessionLocked.value = true
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setSessionTimeoutMinutes(minutes: Int) {
        viewModelScope.launch {
            prefs.setSessionTimeoutMinutes(minutes)
            _feedbackMessage.value = if (minutes == 0) "Auto-lock disabled" else "Session timeout set to $minutes min"
        }
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            val telemetry = DeviceTelemetryHelper.collectSnapshot(appCtx)
            _liveTelemetry.value = telemetry
            repository.refreshDeviceTelemetry(devId, telemetry)
                .onSuccess { _feedbackMessage.value = "Device telemetry synced" }
                .onFailure { _feedbackMessage.value = "Telemetry update failed: ${it.localizedMessage}" }
        }
    }

    fun onRuntimePermissionResult(permissionKey: String, granted: Boolean) {
        viewModelScope.launch {
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            val spec = PermissionCatalog.all.firstOrNull { it.key == permissionKey } ?: return@launch
            val status = if (granted) "granted" else "denied"
            repository.updatePermissionStatus(
                deviceId = devId,
                permissionKey = permissionKey,
                newStatus = status,
                sharedWithAdmin = granted,
                purpose = spec.purpose
            ).onSuccess {
                val msg = if (granted) "${spec.title} access granted" else "${spec.title} permission denied"
                _feedbackMessage.value = msg
                MediaFileHelper.showSecurityNotification(appCtx, "Permission Updated", msg)
                if (permissionKey == "contacts" && granted) {
                    loadContactsFromDevice()
                }
            }.onFailure {
                _feedbackMessage.value = "Could not save permission state: ${it.localizedMessage}"
            }
        }
    }

    fun revokePermissionSharing(permissionKey: String) {
        viewModelScope.launch {
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            val spec = PermissionCatalog.all.firstOrNull { it.key == permissionKey } ?: return@launch
            repository.updatePermissionStatus(
                deviceId = devId,
                permissionKey = permissionKey,
                newStatus = "revoked",
                sharedWithAdmin = false,
                purpose = spec.purpose
            ).onSuccess {
                _feedbackMessage.value = "${spec.title} sharing revoked"
            }.onFailure {
                _feedbackMessage.value = "Failed to revoke: ${it.localizedMessage}"
            }
        }
    }

    fun handleSelectedMedia(uris: List<Uri>, fallbackMediaType: String, permissionKey: String = "selected_gallery") {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            var uploadedCount = 0
            for (uri in uris) {
                val payload = MediaFileHelper.extractMediaPayload(appCtx, uri, fallbackMediaType)
                repository.uploadSharedMedia(devId, payload)
                    .onSuccess { uploadedCount++ }
                    .onFailure { _feedbackMessage.value = "Upload failed: ${it.localizedMessage}" }
            }
            if (uploadedCount > 0) {
                val spec = PermissionCatalog.all.firstOrNull { it.key == permissionKey }
                repository.updatePermissionStatus(
                    deviceId = devId,
                    permissionKey = permissionKey,
                    newStatus = "picker_only",
                    sharedWithAdmin = true,
                    purpose = spec?.purpose ?: "Selected via Android Photo Picker"
                )
                _feedbackMessage.value = "Shared $uploadedCount media item(s) securely"
            }
            _isBusy.value = false
        }
    }

    fun revokeMediaItem(mediaId: String, deleteRecord: Boolean) {
        viewModelScope.launch {
            repository.revokeSharedMedia(mediaId, deleteRecord)
                .onSuccess { _feedbackMessage.value = if (deleteRecord) "Media copy deleted" else "Media sharing revoked" }
                .onFailure { _feedbackMessage.value = "Action failed: ${it.localizedMessage}" }
        }
    }

    fun handleSelectedFile(uri: Uri, isFolder: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            val payload = MediaFileHelper.extractFilePayload(appCtx, uri, isFolder)
            repository.uploadSharedFile(devId, payload)
                .onSuccess {
                    val spec = PermissionCatalog.all.firstOrNull { it.key == "files_documents" }
                    repository.updatePermissionStatus(
                        deviceId = devId,
                        permissionKey = "files_documents",
                        newStatus = "picker_only",
                        sharedWithAdmin = true,
                        purpose = spec?.purpose ?: "Selected via Storage Access Framework"
                    )
                    _feedbackMessage.value = "Shared ${payload.fileName}"
                }
                .onFailure { _feedbackMessage.value = "File share failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun revokeFileItem(fileId: String, deleteRecord: Boolean) {
        viewModelScope.launch {
            repository.revokeSharedFile(fileId, deleteRecord)
                .onSuccess { _feedbackMessage.value = if (deleteRecord) "Uploaded file deleted" else "File access revoked" }
                .onFailure { _feedbackMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun loadContactsFromDevice() {
        viewModelScope.launch {
            _isBusy.value = true
            _contactCandidates.value = MediaFileHelper.loadDeviceContacts(appCtx)
            _isBusy.value = false
        }
    }

    fun shareSelectedContacts(selected: List<DeviceContactCandidate>) {
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            repository.uploadSharedContacts(devId, selected)
                .onSuccess { _feedbackMessage.value = "Shared ${selected.size} approved contact(s)" }
                .onFailure { _feedbackMessage.value = "Contact share failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun revokeContactItem(contactId: String, deleteRecord: Boolean) {
        viewModelScope.launch {
            repository.revokeSharedContact(contactId, deleteRecord)
                .onSuccess { _feedbackMessage.value = "Contact access revoked" }
                .onFailure { _feedbackMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun toggleLocationSharing(enable: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            if (enable) {
                val coords = MediaFileHelper.fetchCurrentLocation(appCtx)
                if (coords != null) {
                    repository.updateLocationSharing(devId, true, coords.first, coords.second)
                        .onSuccess { _feedbackMessage.value = "Location shared (${"%.4f".format(coords.first)}, ${"%.4f".format(coords.second)})" }
                        .onFailure { _feedbackMessage.value = "Location sync failed: ${it.localizedMessage}" }
                } else {
                    _feedbackMessage.value = "Unable to acquire GPS fix. Ensure Location Services & permission are enabled."
                }
            } else {
                repository.updateLocationSharing(devId, false)
                    .onSuccess { _feedbackMessage.value = "Location sharing stopped" }
                    .onFailure { _feedbackMessage.value = "Failed: ${it.localizedMessage}" }
            }
            _isBusy.value = false
        }
    }

    fun toggleDeviceConnection(deviceId: String, connect: Boolean) {
        viewModelScope.launch {
            repository.setDeviceConnectionStatus(deviceId, connect)
                .onSuccess { _feedbackMessage.value = if (connect) "Device reconnected" else "Device disconnected" }
                .onFailure { _feedbackMessage.value = "Failed: ${it.localizedMessage}" }
        }
    }

    fun revokeAllSharing() {
        viewModelScope.launch {
            _isBusy.value = true
            val devId = _currentDeviceId.value.ifBlank { prefs.getOrCreateDeviceId() }
            repository.revokeAllSharing(devId)
                .onSuccess {
                    _feedbackMessage.value = "All sharing & consents withdrawn"
                    MediaFileHelper.showSecurityNotification(
                        appCtx,
                        "All Sharing Revoked",
                        "Media, files, contacts, and location streams have been revoked."
                    )
                }
                .onFailure { _feedbackMessage.value = "Revoke failed: ${it.localizedMessage}" }
            _isBusy.value = false
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch { repository.markNotificationRead(notificationId) }
    }

    fun exportUserData() {
        val profile = (userProfile.value as? UiState.Success)?.data
        val devs = (devices.value as? UiState.Success)?.data.orEmpty()
        val perms = (permissions.value as? UiState.Success)?.data.orEmpty()
        val cons = (consents.value as? UiState.Success)?.data.orEmpty()
        val med = (sharedMedia.value as? UiState.Success)?.data.orEmpty()
        val fls = (sharedFiles.value as? UiState.Success)?.data.orEmpty()
        val cnts = (sharedContacts.value as? UiState.Success)?.data.orEmpty()
        val lgs = (accessLogs.value as? UiState.Success)?.data.orEmpty()
        val json = repository.buildExportJson(profile, devs, perms, cons, med, fls, cnts, lgs)
        MediaFileHelper.shareExportJson(appCtx, json)
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteAccountAndData()
                .onSuccess {
                    _feedbackMessage.value = "Account and cloud records deleted"
                    onDeleted()
                }
                .onFailure {
                    _feedbackMessage.value = "Account deletion requires recent sign-in: ${it.localizedMessage}"
                }
            _isBusy.value = false
        }
    }

    // --- PHONE OTP VERIFICATION ---

    fun updatePhoneInput(value: String) {
        _otpState.value = _otpState.value.copy(phoneNumberInput = value, errorMessage = null)
    }

    fun updateOtpCodeInput(value: String) {
        _otpState.value = _otpState.value.copy(otpCodeInput = value.filter { it.isDigit() }.take(6), errorMessage = null)
    }

    fun sendPhoneOtp(activity: Activity, isResend: Boolean = false) {
        val phone = _otpState.value.phoneNumberInput.trim()
        if (!phone.startsWith("+") || phone.length < 8) {
            _otpState.value = _otpState.value.copy(errorMessage = "Enter phone in international format (e.g. +15551234567)")
            return
        }
        val lockoutUntil = otpLockoutUntilMs.value
        if (System.currentTimeMillis() < lockoutUntil) {
            val mins = ((lockoutUntil - System.currentTimeMillis()) / 60_000L) + 1
            _otpState.value = _otpState.value.copy(errorMessage = "Rate limit active. Try again in $mins minute(s).")
            return
        }

        _otpState.value = _otpState.value.copy(isSending = true, errorMessage = null, statusMessage = null)
        AuthManager.sendPhoneOtp(
            activity = activity,
            phoneNumberE164 = phone,
            resendToken = if (isResend) _otpState.value.resendToken else null,
            onVerificationCompleted = { credential ->
                viewModelScope.launch {
                    try {
                        Firebase.auth.currentUser?.linkWithCredential(credential)?.await()
                        prefs.resetOtpRateLimit()
                        repository.markPhoneVerified(phone)
                        _otpState.value = PhoneOtpUiState(statusMessage = "Phone verified automatically via Play Services")
                    } catch (e: Exception) {
                        _otpState.value = _otpState.value.copy(
                            isSending = false,
                            errorMessage = e.localizedMessage ?: "Verification failed"
                        )
                    }
                }
            },
            onCodeSent = { verificationId, token ->
                _otpState.value = _otpState.value.copy(
                    verificationId = verificationId,
                    resendToken = token,
                    isSending = false,
                    secondsRemaining = 60,
                    statusMessage = "OTP sent to $phone. Expires in 60s."
                )
                startOtpCountdown()
            },
            onFailed = { message ->
                _otpState.value = _otpState.value.copy(isSending = false, errorMessage = message)
            }
        )
    }

    fun verifyPhoneOtpCode() {
        val state = _otpState.value
        val verificationId = state.verificationId ?: run {
            _otpState.value = state.copy(errorMessage = "Request an OTP code first")
            return
        }
        if (state.secondsRemaining <= 0) {
            _otpState.value = state.copy(errorMessage = "OTP expired. Please resend a new code.")
            return
        }
        if (state.otpCodeInput.length < 6) {
            _otpState.value = state.copy(errorMessage = "Enter the 6-digit verification code")
            return
        }
        viewModelScope.launch {
            val lockoutUntil = otpLockoutUntilMs.value
            if (System.currentTimeMillis() < lockoutUntil) {
                _otpState.value = _otpState.value.copy(errorMessage = "Too many failed attempts. Please wait before retrying.")
                return@launch
            }
            _otpState.value = _otpState.value.copy(isVerifying = true, errorMessage = null)
            try {
                val credential = PhoneAuthProvider.getCredential(verificationId, state.otpCodeInput)
                Firebase.auth.currentUser?.linkWithCredential(credential)?.await()
                prefs.resetOtpRateLimit()
                repository.markPhoneVerified(state.phoneNumberInput.trim())
                otpTimerJob?.cancel()
                _otpState.value = PhoneOtpUiState(statusMessage = "Phone number verified & linked!")
                _feedbackMessage.value = "Phone OTP verified"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val lockedUntil = prefs.recordOtpFailure()
                val msg = if (lockedUntil > 0L) {
                    "Too many failed attempts. OTP verification locked for 5 minutes."
                } else {
                    e.localizedMessage ?: "Invalid OTP code"
                }
                _otpState.value = _otpState.value.copy(isVerifying = false, errorMessage = msg)
            }
        }
    }

    private fun startOtpCountdown() {
        otpTimerJob?.cancel()
        otpTimerJob = viewModelScope.launch {
            while (_otpState.value.secondsRemaining > 0) {
                delay(1000L)
                _otpState.value = _otpState.value.copy(secondsRemaining = (_otpState.value.secondsRemaining - 1).coerceAtLeast(0))
            }
        }
    }
}
