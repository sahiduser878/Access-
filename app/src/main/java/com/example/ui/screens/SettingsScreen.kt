package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.firebase.findActivity
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalCyberColors
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.PhoneOtpUiState

@Composable
fun SettingsScreen(
    userProfileState: UiState<UserProfile?>,
    currentUserId: String,
    themeMode: ThemeMode,
    sessionTimeoutMinutes: Int,
    otpState: PhoneOtpUiState,
    isBusy: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectSessionTimeout: (Int) -> Unit,
    onLockNow: () -> Unit,
    onPhoneInputChange: (String) -> Unit,
    onOtpCodeChange: (String) -> Unit,
    onSendOtp: (android.app.Activity, Boolean) -> Unit,
    onVerifyOtp: () -> Unit,
    onExportData: () -> Unit,
    onWithdrawAllConsents: () -> Unit,
    onDeleteAccount: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val cyber = LocalCyberColors.current
    val profile = (userProfileState as? UiState.Success)?.data

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showWithdrawConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account & Data?") },
            text = {
                Text("This permanently deletes your profile, registered devices, consent history, shared media, files, contacts, and logs.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cyber.danger),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showWithdrawConfirm) {
        AlertDialog(
            onDismissRequest = { showWithdrawConfirm = false },
            title = { Text("Withdraw All Consents?") },
            text = { Text("All shared items and active permissions will be revoked across your devices.") },
            confirmButton = {
                Button(
                    onClick = {
                        showWithdrawConfirm = false
                        onWithdrawAllConsents()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cyber.danger)
                ) {
                    Text("Withdraw All")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showWithdrawConfirm = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile & Identity Card
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = cyber.neonAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Identity & Role", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                Text(profile?.displayName ?: "Authenticated User", style = MaterialTheme.typography.titleLarge)
                Text(profile?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "UID: $currentUserId",
                    style = MaterialTheme.typography.labelSmall,
                    color = cyber.neonAccent
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        label = if (profile?.emailVerified == true) "EMAIL VERIFIED" else "EMAIL PENDING",
                        color = if (profile?.emailVerified == true) cyber.success else cyber.warning
                    )
                    StatusPill(
                        label = if (profile?.isAdminRole == true) "ADMIN ROLE" else "STANDARD USER",
                        color = if (profile?.isAdminRole == true) cyber.purpleAccent else cyber.neonAccent
                    )
                }
                if (profile?.isAdminRole == true) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenAdminConsole,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_open_admin_button")
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Admin Dashboard")
                    }
                }
            }
        }

        // Firebase Phone OTP Verification Card
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sms, contentDescription = null, tint = cyber.purpleAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Phone OTP Verification", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (profile?.phoneVerified == true) "VERIFIED" else "UNVERIFIED",
                        color = if (profile?.phoneVerified == true) cyber.success else cyber.warning
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (profile?.phoneVerified == true) {
                        "Verified number: ${profile.phoneNumber ?: "Linked"}. Re-verify below to update."
                    } else {
                        "Verify a phone number using official Firebase SMS OTP (no SMS interception)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = otpState.phoneNumberInput,
                    onValueChange = onPhoneInputChange,
                    label = { Text("Phone Number (+15551234567)") },
                    leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("otp_phone_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { context.findActivity()?.let { onSendOtp(it, false) } },
                        enabled = !otpState.isSending,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("send_otp_button")
                    ) {
                        if (otpState.isSending) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (otpState.verificationId == null) "Send OTP" else "Resend (${otpState.secondsRemaining}s)")
                        }
                    }
                    if (otpState.verificationId != null && otpState.secondsRemaining == 0) {
                        OutlinedButton(
                            onClick = { context.findActivity()?.let { onSendOtp(it, true) } },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Resend")
                        }
                    }
                }

                if (otpState.verificationId != null) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = otpState.otpCodeInput,
                        onValueChange = onOtpCodeChange,
                        label = { Text("6-Digit OTP (${otpState.secondsRemaining}s left)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onVerifyOtp,
                        enabled = !otpState.isVerifying,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_otp_button")
                    ) {
                        Text(if (otpState.isVerifying) "Verifying..." else "Verify OTP Code")
                    }
                }

                otpState.statusMessage?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = cyber.success)
                }
                otpState.errorMessage?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = cyber.danger)
                }
            }
        }

        // Session Expiration & Lock Card
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = cyber.neonAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Session Expiration", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Automatically lock session controls after inactivity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15 to "15m", 30 to "30m", 60 to "60m", 0 to "Off").forEach { (mins, label) ->
                        FilterChip(
                            selected = sessionTimeoutMinutes == mins,
                            onClick = { onSelectSessionTimeout(mins) },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onLockNow,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("lock_session_now_button")
                ) {
                    Text("Lock Session Now")
                }
            }
        }

        // Theme Selector
        item {
            GlassCard(contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = cyber.purpleAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("Appearance Mode", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Data Rights, Consent Withdrawal, Account Deletion & Sign Out
        item {
            GlassCard(contentPadding = 16.dp) {
                Text("Privacy & Account Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onExportData,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_data_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export My Data (JSON)")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showWithdrawConfirm = true },
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = cyber.warning),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("withdraw_consents_button")
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Withdraw All Consents")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = cyber.danger),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_account_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete Account & Cloud Data")
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}
