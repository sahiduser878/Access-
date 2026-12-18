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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AccessLog
import com.example.data.model.ConsentRecord
import com.example.data.model.SecurityNotification
import com.example.data.model.UiState
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalCyberColors

@Composable
fun ActivityScreen(
    notificationsState: UiState<List<SecurityNotification>>,
    consentsState: UiState<List<ConsentRecord>>,
    logsState: UiState<List<AccessLog>>,
    onMarkNotificationRead: (String) -> Unit
) {
    val cyber = LocalCyberColors.current
    var filterIndex by remember { mutableIntStateOf(0) }
    val filters = listOf("Alerts", "Consents", "Audit Logs")

    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val consents = (consentsState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filters.indices.toList()) { idx ->
                val badgeCount = when (idx) {
                    0 -> notifications.count { !it.read }
                    1 -> consents.size
                    else -> logs.size
                }
                FilterChip(
                    selected = filterIndex == idx,
                    onClick = { filterIndex = idx },
                    label = { Text("${filters[idx]} ($badgeCount)") },
                    modifier = Modifier.testTag("activity_filter_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (filterIndex) {
                0 -> {
                    if (notifications.isEmpty()) {
                        item {
                            EmptyActivityCard("No security notifications yet.")
                        }
                    } else {
                        items(notifications, key = { it.id }) { item ->
                            GlassCard(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            tint = if (item.read) MaterialTheme.colorScheme.onSurfaceVariant else cyber.neonAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (!item.read) {
                                        IconButton(onClick = { onMarkNotificationRead(item.id) }) {
                                            Icon(Icons.Rounded.DoneAll, contentDescription = "Mark as read", tint = cyber.success)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(item.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(label = item.category.uppercase(), color = cyber.purpleAccent)
                                    Text(formatTimestamp(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (consents.isEmpty()) {
                        item { EmptyActivityCard("No consent records yet.") }
                    } else {
                        items(consents, key = { it.id }) { consent ->
                            val isGranted = consent.action == "granted"
                            GlassCard(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = if (isGranted) cyber.success else cyber.danger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(consent.category, style = MaterialTheme.typography.titleSmall)
                                    }
                                    StatusPill(
                                        label = consent.action.uppercase(),
                                        color = if (isGranted) cyber.success else cyber.danger
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(consent.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Device: ${consent.deviceId} · ${formatTimestamp(consent.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (logs.isEmpty()) {
                        item { EmptyActivityCard("No access logs recorded yet.") }
                    } else {
                        items(logs, key = { it.id }) { log ->
                            GlassCard(contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = cyber.neonAccent, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(log.summary, style = MaterialTheme.typography.titleSmall)
                                    }
                                    StatusPill(
                                        label = log.actorRole.uppercase(),
                                        color = if (log.actorRole == "admin") cyber.purpleAccent else cyber.neonAccent
                                    )
                                }
                                if (log.details.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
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

@Composable
private fun EmptyActivityCard(message: String) {
    GlassCard(contentPadding = 24.dp) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
