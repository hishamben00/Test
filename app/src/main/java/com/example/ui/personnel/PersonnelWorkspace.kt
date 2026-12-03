package com.example.ui.personnel

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LocalStrings
import com.example.model.AlertStatus
import com.example.model.AvailabilityStatus
import com.example.model.DeviceHealth
import com.example.model.DutyAssignment
import com.example.model.EmergencyAlert
import com.example.model.InterventionUnit
import com.example.model.ShiftWindow
import com.example.model.UserProfile
import com.example.service.AlertSoundPlayer
import com.example.service.NotificationHelper
import com.example.ui.components.AlertSummaryCard
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.OperationalEmerald
import com.example.ui.theme.TestModeBannerBg
import com.example.ui.theme.TestModeBannerText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonnelWorkspace(
    currentUser: UserProfile,
    units: List<InterventionUnit>,
    alerts: List<EmergencyAlert>,
    dutyAssignments: List<DutyAssignment>,
    devices: List<DeviceHealth>,
    onSelectAlert: (EmergencyAlert) -> Unit,
    onStopSound: (String) -> Unit,
    onAcknowledge: (EmergencyAlert) -> Unit,
    onUpdateSubscriptions: (List<String>, AvailabilityStatus) -> Unit,
    onRequestShift: (InterventionUnit, String, ShiftWindow) -> Unit,
    onRefreshDeviceHealth: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    val isSoundPlaying by AlertSoundPlayer.isPlaying.collectAsStateWithLifecycle()
    val playingAlertId by AlertSoundPlayer.playingAlertId.collectAsStateWithLifecycle()

    val myActiveAlerts = remember(alerts, currentUser.userId) {
        alerts.filter {
            (it.statusEnum == AlertStatus.ACTIVE || it.statusEnum == AlertStatus.MODIFIED) &&
                currentUser.userId in it.targetedUserIds
        }
    }
    val myPastAlerts = remember(alerts, currentUser.userId) {
        alerts.filter {
            (it.statusEnum == AlertStatus.COMPLETED || it.statusEnum == AlertStatus.CANCELLED) &&
                currentUser.userId in it.targetedUserIds
        }
    }
    val priorityBannerAlert = remember(myActiveAlerts, playingAlertId) {
        myActiveAlerts.firstOrNull { it.id == playingAlertId } ?: myActiveAlerts.firstOrNull()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Urgent Active Alert Banner with independent STOP SOUND & ACKNOWLEDGE
        if (priorityBannerAlert != null) {
            Surface(
                color = if (priorityBannerAlert.testMode) TestModeBannerBg else EmergencyRed,
                modifier = Modifier.fillMaxWidth()
            ) {
                val contentColor = if (priorityBannerAlert.testMode) TestModeBannerText else Color.White
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = contentColor)
                        Text(
                            text = if (priorityBannerAlert.testMode) {
                                "${strings.testModeBadge} • ${priorityBannerAlert.primaryUnitName}"
                            } else {
                                "${priorityBannerAlert.messageType} • ${priorityBannerAlert.primaryUnitName}"
                            },
                            color = contentColor,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = priorityBannerAlert.locationAddress,
                        color = contentColor,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onStopSound(priorityBannerAlert.id) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("banner_stop_sound_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSoundPlaying) strings.stopSound else strings.soundStopped)
                        }
                        Button(
                            onClick = { onAcknowledge(priorityBannerAlert) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OperationalEmerald,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("banner_ack_btn")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.alertAcknowledge)
                        }
                    }
                }
            }
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("${strings.activeInterventions} (${myActiveAlerts.size})") },
                modifier = Modifier.testTag("personnel_tab_alerts")
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text(strings.mySubscriptions) },
                modifier = Modifier.testTag("personnel_tab_units")
            )
            Tab(
                selected = tabIndex == 2,
                onClick = { tabIndex = 2 },
                text = { Text(strings.adminHealth) },
                modifier = Modifier.testTag("personnel_tab_device")
            )
        }

        when (tabIndex) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 14.dp)
                ) {
                    if (myActiveAlerts.isEmpty() && myPastAlerts.isEmpty()) {
                        item {
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Text(
                                    text = strings.noActiveAlerts,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        if (myActiveAlerts.isNotEmpty()) {
                            item { Text(strings.activeInterventions, style = MaterialTheme.typography.titleMedium) }
                            items(myActiveAlerts, key = { it.id }) { alert ->
                                AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
                            }
                        }
                        if (myPastAlerts.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text(strings.recentHistory, style = MaterialTheme.typography.titleMedium)
                            }
                            items(myPastAlerts, key = { it.id }) { alert ->
                                AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
                            }
                        }
                    }
                }
            }
            1 -> {
                val activeUnits = units.filter { it.active && !it.archived }.sortedBy { it.sortOrder }
                val subList = remember(currentUser.subscriptionUnitIds) {
                    mutableStateListOf<String>().apply { addAll(currentUser.subscriptionUnitIds) }
                }
                var availability by remember(currentUser.availabilityStatus) {
                    mutableStateOf(currentUser.availability)
                }
                var selectedShiftUnit by remember(activeUnits) { mutableStateOf(activeUnits.firstOrNull()) }
                var selectedWindow by remember { mutableStateOf(ShiftWindow.DAY_08_20) }
                val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 14.dp)
                ) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(strings.dutyStatusTitle, style = MaterialTheme.typography.titleMedium)
                                val dutyUnitName = activeUnits.firstOrNull { it.id == currentUser.currentDutyUnitId }?.name ?: "None assigned"
                                Text("Assigned Duty Unit: $dutyUnitName", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AvailabilityStatus.entries.forEach { avail ->
                                        FilterChip(
                                            selected = availability == avail,
                                            onClick = { availability = avail },
                                            label = { Text(avail.name) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(strings.mySubscriptions, style = MaterialTheme.typography.titleMedium)
                                activeUnits.forEach { unit ->
                                    val isMandatory = unit.mandatory || unit.id in currentUser.mandatoryUnitIds
                                    val checked = isMandatory || unit.id in subList
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = checked,
                                                enabled = !isMandatory,
                                                onCheckedChange = { c ->
                                                    if (c && unit.id !in subList) subList.add(unit.id)
                                                    else if (!c) subList.remove(unit.id)
                                                }
                                            )
                                            Text(unit.name, style = MaterialTheme.typography.bodyLarge)
                                        }
                                        if (isMandatory) {
                                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(8.dp)) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Text(strings.mandatoryBadge, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onUpdateSubscriptions(subList.toList(), availability) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_subscriptions_btn")
                                ) {
                                    Text("Save Subscriptions & Availability")
                                }
                            }
                        }
                    }

                    if (activeUnits.isNotEmpty()) {
                        item {
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(strings.requestAvailability, style = MaterialTheme.typography.titleMedium)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        activeUnits.forEach { u ->
                                            FilterChip(
                                                selected = selectedShiftUnit?.id == u.id,
                                                onClick = { selectedShiftUnit = u },
                                                label = { Text(u.name) }
                                            )
                                        }
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ShiftWindow.entries.forEach { w ->
                                            FilterChip(
                                                selected = selectedWindow == w,
                                                onClick = { selectedWindow = w },
                                                label = { Text(w.name) }
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            selectedShiftUnit?.let { onRequestShift(it, todayStr, selectedWindow) }
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("request_shift_btn")
                                    ) {
                                        Text("${strings.requestAvailability} ($todayStr)")
                                    }
                                }
                            }
                        }
                    }

                    if (dutyAssignments.isNotEmpty()) {
                        items(dutyAssignments.filter { it.userId == currentUser.userId }, key = { it.id }) { duty ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("${duty.unitName} • ${duty.shiftDate}", fontWeight = FontWeight.SemiBold)
                                        Text(duty.shiftWindow, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(duty.status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                var notifStatus by remember { mutableStateOf(NotificationHelper.getNotificationPermissionStatus(context)) }
                val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    notifStatus = NotificationHelper.getNotificationPermissionStatus(context)
                    onRefreshDeviceHealth()
                }
                val myDevice = devices.firstOrNull { it.userId == currentUser.userId }

                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Device Notification & Connectivity Health", style = MaterialTheme.typography.titleMedium)
                            Text("Notification Permission: $notifStatus", style = MaterialTheme.typography.bodyLarge)
                            Text("Registration: ${myDevice?.registrationStatus ?: "UNVERIFIED"}", style = MaterialTheme.typography.bodyMedium)
                            Text("Token Status: ${myDevice?.tokenStatus ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyMedium)
                            Text("Last Sync: ${formatTimestamp(myDevice?.lastActivityAt)}", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = "Note: Android OS Silent Mode / Do Not Disturb settings may restrict audio regardless of app permissions. ${strings.fallbackChannelNotice}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && notifStatus != "GRANTED") {
                                    Button(
                                        onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.grantPermission)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onRefreshDeviceHealth,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_health_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Diagnostics")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
