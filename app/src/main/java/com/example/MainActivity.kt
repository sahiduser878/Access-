package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.AccessControlRepository
import com.example.data.firebase.AuthManager
import com.example.data.firebase.authStateFlow
import com.example.data.local.PreferencesManager
import com.example.data.model.UiState
import com.example.ui.components.CyberBackgroundContainer
import com.example.ui.components.SessionLockOverlay
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AccessControlProTheme
import com.example.ui.theme.LocalCyberColors
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.MainTab
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AccessControlAppRoot()
        }
    }
}

@Composable
fun AccessControlAppRoot() {
    val context = LocalContext.current
    val prefs = remember(context) { PreferencesManager(context.applicationContext) }
    val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = com.example.ui.theme.ThemeMode.DARK)
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    AccessControlProTheme(themeMode = themeMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            val uid = user.uid
            key(uid) {
                AuthenticatedAppShell(currentUserId = uid)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(
                    repository = AccessControlRepository(db),
                    prefs = PreferencesManager(app),
                    currentUserId = currentUserId,
                    appContext = app
                )
            }
        }
    )

    val activeTab by mainViewModel.activeTab.collectAsStateWithLifecycle()
    val isAdminConsoleOpen by mainViewModel.isAdminConsoleOpen.collectAsStateWithLifecycle()
    val userProfileState by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val devicesState by mainViewModel.devices.collectAsStateWithLifecycle()
    val permissionsState by mainViewModel.permissions.collectAsStateWithLifecycle()
    val consentsState by mainViewModel.consents.collectAsStateWithLifecycle()
    val mediaState by mainViewModel.sharedMedia.collectAsStateWithLifecycle()
    val filesState by mainViewModel.sharedFiles.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.sharedContacts.collectAsStateWithLifecycle()
    val logsState by mainViewModel.accessLogs.collectAsStateWithLifecycle()
    val notificationsState by mainViewModel.notifications.collectAsStateWithLifecycle()
    val currentDeviceId by mainViewModel.currentDeviceId.collectAsStateWithLifecycle()
    val liveTelemetry by mainViewModel.liveTelemetry.collectAsStateWithLifecycle()
    val isBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()
    val feedbackMessage by mainViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val contactCandidates by mainViewModel.contactCandidates.collectAsStateWithLifecycle()
    val isSessionLocked by mainViewModel.isSessionLocked.collectAsStateWithLifecycle()
    val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
    val sessionTimeoutMinutes by mainViewModel.sessionTimeoutMinutes.collectAsStateWithLifecycle()
    val otpState by mainViewModel.otpState.collectAsStateWithLifecycle()

    val profile = (userProfileState as? UiState.Success)?.data
    val unreadNotificationsCount = (notificationsState as? UiState.Success)?.data?.count { !it.read } ?: 0
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let {
            snackbarHostState.showSnackbar(it)
            mainViewModel.clearFeedback()
        }
    }

    if (isAdminConsoleOpen && profile?.isAdminRole == true) {
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$currentUserId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    AdminViewModel(AccessControlRepository(db), currentUserId)
                }
            }
        )
        AdminDashboardScreen(
            viewModel = adminViewModel,
            onExitAdmin = { mainViewModel.setAdminConsoleOpen(false) }
        )
        return
    }

    val cyber = LocalCyberColors.current
    val signOutAction: () -> Unit = {
        AuthManager.signOut(credentialManager, scope)
    }

    CyberBackgroundContainer {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = cyber.neonAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (activeTab == MainTab.HOME) stringResource(R.string.app_name) else activeTab.label,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                        },
                        actions = {
                            if (profile?.isAdminRole == true) {
                                IconButton(
                                    onClick = { mainViewModel.setAdminConsoleOpen(true) },
                                    modifier = Modifier.testTag("topbar_admin_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.AdminPanelSettings,
                                        contentDescription = stringResource(R.string.admin_console),
                                        tint = cyber.purpleAccent
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { mainViewModel.selectTab(tab) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            unreadCount = if (tab == MainTab.ACTIVITY) unreadNotificationsCount else 0
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { mainViewModel.selectTab(tab) },
                                    icon = {
                                        TabIconWithBadge(
                                            tab = tab,
                                            selected = selected,
                                            unreadCount = if (tab == MainTab.ACTIVITY) unreadNotificationsCount else 0
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_tab_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                            AnimatedContent(targetState = activeTab, label = "tab_transition") { tab ->
                                when (tab) {
                                    MainTab.HOME -> HomeScreen(
                                        userProfileState = userProfileState,
                                        devicesState = devicesState,
                                        permissionsState = permissionsState,
                                        mediaState = mediaState,
                                        filesState = filesState,
                                        contactsState = contactsState,
                                        logsState = logsState,
                                        currentDeviceId = currentDeviceId,
                                        isBusy = isBusy,
                                        onNavigateTab = mainViewModel::selectTab,
                                        onOpenAdminConsole = { mainViewModel.setAdminConsoleOpen(true) },
                                        onDisconnectDevice = { devId -> mainViewModel.toggleDeviceConnection(devId, false) },
                                        onRevokeAllSharing = mainViewModel::revokeAllSharing
                                    )
                                    MainTab.DEVICES -> DevicesScreen(
                                        devicesState = devicesState,
                                        currentDeviceId = currentDeviceId,
                                        liveTelemetry = liveTelemetry,
                                        isBusy = isBusy,
                                        onRefreshTelemetry = mainViewModel::refreshTelemetry,
                                        onToggleConnection = mainViewModel::toggleDeviceConnection,
                                        onLocationPermissionResult = { granted ->
                                            mainViewModel.onRuntimePermissionResult("location", granted)
                                        },
                                        onToggleLocationSharing = mainViewModel::toggleLocationSharing
                                    )
                                    MainTab.PERMISSIONS -> PermissionsScreen(
                                        permissionsState = permissionsState,
                                        mediaState = mediaState,
                                        filesState = filesState,
                                        contactsState = contactsState,
                                        contactCandidates = contactCandidates,
                                        isBusy = isBusy,
                                        onRuntimePermissionResult = mainViewModel::onRuntimePermissionResult,
                                        onRevokePermission = mainViewModel::revokePermissionSharing,
                                        onMediaPicked = mainViewModel::handleSelectedMedia,
                                        onRevokeMedia = mainViewModel::revokeMediaItem,
                                        onFilePicked = mainViewModel::handleSelectedFile,
                                        onRevokeFile = mainViewModel::revokeFileItem,
                                        onLoadContacts = mainViewModel::loadContactsFromDevice,
                                        onShareContacts = mainViewModel::shareSelectedContacts,
                                        onRevokeContact = mainViewModel::revokeContactItem
                                    )
                                    MainTab.ACTIVITY -> ActivityScreen(
                                        notificationsState = notificationsState,
                                        consentsState = consentsState,
                                        logsState = logsState,
                                        onMarkNotificationRead = mainViewModel::markNotificationRead
                                    )
                                    MainTab.SETTINGS -> SettingsScreen(
                                        userProfileState = userProfileState,
                                        currentUserId = currentUserId,
                                        themeMode = themeMode,
                                        sessionTimeoutMinutes = sessionTimeoutMinutes,
                                        otpState = otpState,
                                        isBusy = isBusy,
                                        onSelectTheme = mainViewModel::setThemeMode,
                                        onSelectSessionTimeout = mainViewModel::setSessionTimeoutMinutes,
                                        onLockNow = mainViewModel::lockSessionNow,
                                        onPhoneInputChange = mainViewModel::updatePhoneInput,
                                        onOtpCodeChange = mainViewModel::updateOtpCodeInput,
                                        onSendOtp = mainViewModel::sendPhoneOtp,
                                        onVerifyOtp = mainViewModel::verifyPhoneOtpCode,
                                        onExportData = mainViewModel::exportUserData,
                                        onWithdrawAllConsents = mainViewModel::revokeAllSharing,
                                        onDeleteAccount = {
                                            mainViewModel.deleteAccount(onDeleted = signOutAction)
                                        },
                                        onOpenAdminConsole = { mainViewModel.setAdminConsoleOpen(true) },
                                        onSignOut = signOutAction
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isSessionLocked) {
                SessionLockOverlay(
                    userEmail = profile?.email ?: Firebase.auth.currentUser?.email ?: "",
                    onUnlock = mainViewModel::unlockSession,
                    onSignOut = signOutAction
                )
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainTab,
    selected: Boolean,
    unreadCount: Int
) {
    val icon = when (tab) {
        MainTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        MainTab.DEVICES -> if (selected) Icons.Rounded.Devices else Icons.Outlined.Devices
        MainTab.PERMISSIONS -> if (selected) Icons.Rounded.Security else Icons.Outlined.Security
        MainTab.ACTIVITY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
        MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    }
    if (unreadCount > 0) {
        BadgedBox(badge = { Badge { Text(unreadCount.coerceAtMost(99).toString()) } }) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
