package com.example.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.LocalStrings
import com.example.model.AccountStatus
import com.example.model.AlertStatus
import com.example.model.AudioStatus
import com.example.model.AuditLog
import com.example.model.DeviceHealth
import com.example.model.DutyAssignment
import com.example.model.DutyStatus
import com.example.model.EmergencyAlert
import com.example.model.InterventionUnit
import com.example.model.ShiftWindow
import com.example.model.SoundProfile
import com.example.model.SoundToneType
import com.example.model.SystemSettings
import com.example.model.UnitGroup
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.components.AlertSummaryCard
import com.example.ui.components.formatTimestamp
import com.example.ui.components.parseUnitColor
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.OperationalEmerald
import com.example.ui.theme.TestModeBannerBg
import com.example.ui.theme.TestModeBannerText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val UnitColorPresets = listOf(
    "#D32F2F",
    "#C62828",
    "#E65100",
    "#059669",
    "#0D9488",
    "#1D4ED8",
    "#7C3AED",
    "#475569"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminWorkspace(
    currentUser: UserProfile,
    users: List<UserProfile>,
    units: List<InterventionUnit>,
    soundProfiles: List<SoundProfile>,
    alerts: List<EmergencyAlert>,
    dutyAssignments: List<DutyAssignment>,
    devices: List<DeviceHealth>,
    auditLogs: List<AuditLog>,
    systemSettings: SystemSettings,
    testModeActive: Boolean,
    isWideScreen: Boolean,
    onSelectAlert: (EmergencyAlert) -> Unit,
    onSaveUser: (
        target: UserProfile,
        firstName: String,
        lastName: String,
        phone: String,
        role: UserRole,
        status: AccountStatus,
        memberships: List<String>,
        mandatoryUnits: List<String>,
        dutyUnitId: String,
        canMultiUnit: Boolean,
        canTargetUsers: Boolean,
        canModifyAlerts: Boolean,
        canCancelAlerts: Boolean
    ) -> Unit,
    onDeleteUser: (String) -> Unit,
    onSaveUnit: (
        unitId: String?,
        name: String,
        code: String,
        group: UnitGroup,
        sortOrder: Int,
        active: Boolean,
        archived: Boolean,
        colorHex: String,
        soundId: String,
        mandatory: Boolean
    ) -> Unit,
    onDeleteUnit: (String) -> Unit,
    onCreateSound: (name: String, description: String, tone: SoundToneType, repeatCount: Int) -> Unit,
    onPreviewSound: (SoundToneType) -> Unit,
    onAssignDuty: (UserProfile, InterventionUnit, String, ShiftWindow) -> Unit,
    onReviewDuty: (DutyAssignment, DutyStatus) -> Unit,
    onRefreshDeviceHealth: () -> Unit,
    onUpdateSettings: (retentionDays: Int, dupWindowSec: Int, requireOtp: Boolean) -> Unit,
    onToggleTestMode: (Boolean) -> Unit,
    onRunTestDrill: (InterventionUnit) -> Unit
) {
    val strings = LocalStrings.current
    var adminTab by remember { mutableIntStateOf(0) }

    val tabTitles = listOf(
        strings.adminOverview,
        strings.adminUsers,
        strings.adminUnits,
        strings.adminShifts,
        strings.adminHealth,
        strings.adminAudit,
        strings.adminTestMode
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = adminTab,
            edgePadding = 12.dp
        ) {
            tabTitles.forEachIndexed { idx, title ->
                Tab(
                    selected = adminTab == idx,
                    onClick = { adminTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_$idx")
                )
            }
        }

        when (adminTab) {
            0 -> AdminOverviewTab(
                users = users,
                units = units,
                alerts = alerts,
                isWideScreen = isWideScreen,
                onOpenUsersTab = { adminTab = 1 },
                onSelectAlert = onSelectAlert,
                onQuickApprove = { user ->
                    onSaveUser(
                        user,
                        user.firstName,
                        user.lastName,
                        user.phoneNumber,
                        user.userRole,
                        AccountStatus.ACTIVE,
                        user.membershipUnitIds,
                        user.mandatoryUnitIds,
                        user.currentDutyUnitId,
                        user.canMultiUnit,
                        user.canTargetUsers,
                        user.canModifyAlerts,
                        user.canCancelAlerts
                    )
                }
            )
            1 -> AdminUsersTab(
                currentUser = currentUser,
                users = users,
                units = units,
                onSaveUser = onSaveUser,
                onDeleteUser = onDeleteUser
            )
            2 -> AdminUnitsAndSoundsTab(
                units = units,
                soundProfiles = soundProfiles,
                onSaveUnit = onSaveUnit,
                onDeleteUnit = onDeleteUnit,
                onCreateSound = onCreateSound,
                onPreviewSound = onPreviewSound
            )
            3 -> AdminShiftsTab(
                users = users,
                units = units,
                dutyAssignments = dutyAssignments,
                onAssignDuty = onAssignDuty,
                onReviewDuty = onReviewDuty
            )
            4 -> AdminDevicesTab(
                devices = devices,
                onRefreshDeviceHealth = onRefreshDeviceHealth
            )
            5 -> AdminAuditAndSettingsTab(
                systemSettings = systemSettings,
                auditLogs = auditLogs,
                onUpdateSettings = onUpdateSettings
            )
            6 -> AdminTestModeTab(
                units = units,
                testModeActive = testModeActive,
                onToggleTestMode = onToggleTestMode,
                onRunTestDrill = onRunTestDrill
            )
        }
    }
}

@Composable
private fun AdminOverviewTab(
    users: List<UserProfile>,
    units: List<InterventionUnit>,
    alerts: List<EmergencyAlert>,
    isWideScreen: Boolean,
    onOpenUsersTab: () -> Unit,
    onSelectAlert: (EmergencyAlert) -> Unit,
    onQuickApprove: (UserProfile) -> Unit
) {
    val strings = LocalStrings.current
    val activeUsers = users.count { it.accountStatus == AccountStatus.ACTIVE }
    val pendingUsers = remember(users) { users.filter { it.accountStatus == AccountStatus.PENDING_APPROVAL } }
    val activeUnits = units.count { it.active && !it.archived }
    val activeAlerts = remember(alerts) {
        alerts.filter { it.statusEnum == AlertStatus.ACTIVE || it.statusEnum == AlertStatus.MODIFIED }
    }
    val voiceAlertsCount = remember(alerts) { alerts.count { it.audioStatusEnum != AudioStatus.NONE } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            val kpis = listOf(
                Triple(strings.activeEmployees, activeUsers.toString(), OperationalEmerald),
                Triple(strings.pendingApprovals, pendingUsers.size.toString(), EmergencyAmber),
                Triple(strings.activeUnitsCount, activeUnits.toString(), MaterialTheme.colorScheme.secondary),
                Triple(strings.activeAlertsCount, activeAlerts.size.toString(), EmergencyRed)
            )
            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    kpis.forEach { (label, value, color) ->
                        KpiMetricCard(label = label, value = value, accent = color, modifier = Modifier.weight(1f))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(kpis[0].first, kpis[0].second, kpis[0].third, Modifier.weight(1f))
                        KpiMetricCard(kpis[1].first, kpis[1].second, kpis[1].third, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(kpis[2].first, kpis[2].second, kpis[2].third, Modifier.weight(1f))
                        KpiMetricCard(kpis[3].first, kpis[3].second, kpis[3].third, Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Operational Reporting & Statistics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Total Recorded Alerts: ${alerts.size} • Live: ${activeAlerts.size} • With Voice Dispatch: $voiceAlertsCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Tap any alert below to inspect live delivery & acknowledgment tracking per responder.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        if (pendingUsers.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.pendingApprovals} (${pendingUsers.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            TextButton(onClick = onOpenUsersTab) { Text("Manage All") }
                        }
                        pendingUsers.take(5).forEach { pending ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pending.fullName, fontWeight = FontWeight.SemiBold)
                                    Text("${pending.phoneNumber} • ${pending.email}", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    onClick = { onQuickApprove(pending) },
                                    colors = ButtonDefaults.buttonColors(containerColor = OperationalEmerald),
                                    modifier = Modifier.testTag("quick_approve_${pending.userId}")
                                ) {
                                    Text(strings.approveAccount)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("${strings.activeInterventions} (${activeAlerts.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (activeAlerts.isEmpty()) {
            item {
                Text(strings.noActiveAlerts, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(activeAlerts, key = { it.id }) { alert ->
                AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
            }
        }

        if (alerts.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("${strings.recentHistory} (${alerts.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(alerts.take(20), key = { "hist_${it.id}" }) { alert ->
                AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminUsersTab(
    currentUser: UserProfile,
    users: List<UserProfile>,
    units: List<InterventionUnit>,
    onSaveUser: (
        target: UserProfile,
        firstName: String,
        lastName: String,
        phone: String,
        role: UserRole,
        status: AccountStatus,
        memberships: List<String>,
        mandatoryUnits: List<String>,
        dutyUnitId: String,
        canMultiUnit: Boolean,
        canTargetUsers: Boolean,
        canModifyAlerts: Boolean,
        canCancelAlerts: Boolean
    ) -> Unit,
    onDeleteUser: (String) -> Unit
) {
    val strings = LocalStrings.current
    var filterStatus by remember { mutableStateOf<AccountStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var editingUser by remember { mutableStateOf<UserProfile?>(null) }

    val filteredUsers = remember(users, filterStatus, searchQuery) {
        users.filter { user ->
            val matchesStatus = filterStatus == null || user.accountStatus == filterStatus
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                user.fullName.lowercase().contains(q) ||
                user.email.lowercase().contains(q) ||
                user.phoneNumber.lowercase().contains(q)
            matchesStatus && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search name, phone, or email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_user_search")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = filterStatus == null,
                    onClick = { filterStatus = null },
                    label = { Text("All (${users.size})") }
                )
                AccountStatus.entries.forEach { st ->
                    val count = users.count { it.accountStatus == st }
                    FilterChip(
                        selected = filterStatus == st,
                        onClick = { filterStatus = st },
                        label = { Text("${st.name} ($count)") }
                    )
                }
            }
        }

        items(filteredUsers, key = { it.userId }) { user ->
            val statusColor = when (user.accountStatus) {
                AccountStatus.ACTIVE -> OperationalEmerald
                AccountStatus.PENDING_APPROVAL -> EmergencyAmber
                AccountStatus.SUSPENDED, AccountStatus.BLOCKED -> EmergencyRed
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_user_card_${user.userId}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${user.phoneNumber} • ${user.email}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = user.status,
                                color = statusColor,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Role: ${user.role} • Memberships: ${user.membershipUnitIds.size} • Mandatory: ${user.mandatoryUnitIds.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Terms accepted: ${user.termsVersion} (${formatTimestamp(user.termsAcceptedAt)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (user.accountStatus == AccountStatus.PENDING_APPROVAL) {
                            Button(
                                onClick = {
                                    onSaveUser(
                                        user, user.firstName, user.lastName, user.phoneNumber,
                                        user.userRole, AccountStatus.ACTIVE, user.membershipUnitIds,
                                        user.mandatoryUnitIds, user.currentDutyUnitId, user.canMultiUnit,
                                        user.canTargetUsers, user.canModifyAlerts, user.canCancelAlerts
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = OperationalEmerald),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.approveAccount)
                            }
                        } else if (user.accountStatus == AccountStatus.ACTIVE && user.userId != currentUser.userId) {
                            OutlinedButton(
                                onClick = {
                                    onSaveUser(
                                        user, user.firstName, user.lastName, user.phoneNumber,
                                        user.userRole, AccountStatus.SUSPENDED, user.membershipUnitIds,
                                        user.mandatoryUnitIds, user.currentDutyUnitId, user.canMultiUnit,
                                        user.canTargetUsers, user.canModifyAlerts, user.canCancelAlerts
                                    )
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text(strings.suspendAccount)
                            }
                        }
                        OutlinedButton(
                            onClick = { editingUser = user },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("edit_user_${user.userId}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Configure")
                        }
                    }
                }
            }
        }
    }

    val targetEdit = editingUser
    if (targetEdit != null) {
        UserEditorDialog(
            isSelf = targetEdit.userId == currentUser.userId,
            target = targetEdit,
            units = units,
            onSave = { fn, ln, phone, role, status, memberships, mandatory, dutyId, multi, tgtUsers, modAlert, cancelAlert ->
                onSaveUser(
                    targetEdit, fn, ln, phone, role, status,
                    memberships, mandatory, dutyId, multi, tgtUsers, modAlert, cancelAlert
                )
                editingUser = null
            },
            onDelete = {
                onDeleteUser(targetEdit.userId)
                editingUser = null
            },
            onDismiss = { editingUser = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserEditorDialog(
    isSelf: Boolean,
    target: UserProfile,
    units: List<InterventionUnit>,
    onSave: (
        fn: String,
        ln: String,
        phone: String,
        role: UserRole,
        status: AccountStatus,
        memberships: List<String>,
        mandatory: List<String>,
        dutyId: String,
        multi: Boolean,
        tgtUsers: Boolean,
        modAlert: Boolean,
        cancelAlert: Boolean
    ) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var firstName by remember { mutableStateOf(target.firstName) }
    var lastName by remember { mutableStateOf(target.lastName) }
    var phone by remember { mutableStateOf(target.phoneNumber) }
    var role by remember { mutableStateOf(target.userRole) }
    var status by remember { mutableStateOf(target.accountStatus) }
    val memberships = remember { mutableStateListOf<String>().apply { addAll(target.membershipUnitIds) } }
    val mandatoryUnits = remember { mutableStateListOf<String>().apply { addAll(target.mandatoryUnitIds) } }
    var dutyUnitId by remember { mutableStateOf(target.currentDutyUnitId) }
    var canMulti by remember { mutableStateOf(target.canMultiUnit) }
    var canTargetUsers by remember { mutableStateOf(target.canTargetUsers) }
    var canModify by remember { mutableStateOf(target.canModifyAlerts) }
    var canCancel by remember { mutableStateOf(target.canCancelAlerts) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage ${target.fullName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = firstName, onValueChange = { firstName = it }, label = { Text(strings.firstName) }, singleLine = true)
                OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text(strings.lastName) }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneNumber) }, singleLine = true)

                Text("Role", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UserRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { if (!isSelf || r == UserRole.SUPER_ADMIN || r == UserRole.ADMIN) role = r },
                            label = { Text(r.name) }
                        )
                    }
                }

                Text("Account Status", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { if (!isSelf) status = st },
                            label = { Text(st.name) }
                        )
                    }
                }

                if (role == UserRole.DISPATCHER || role == UserRole.ADMIN || role == UserRole.SUPER_ADMIN) {
                    HorizontalDivider()
                    Text("Dispatcher Permissions", style = MaterialTheme.typography.labelLarge)
                    PermissionToggleRow("Send multi-unit alerts", canMulti) { canMulti = it }
                    PermissionToggleRow("Target specific users", canTargetUsers) { canTargetUsers = it }
                    PermissionToggleRow("Modify active alerts", canModify) { canModify = it }
                    PermissionToggleRow("Cancel active alerts", canCancel) { canCancel = it }
                }

                if (units.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Administrative Unit Memberships", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        units.forEach { u ->
                            val sel = u.id in memberships
                            FilterChip(
                                selected = sel,
                                onClick = { if (sel) memberships.remove(u.id) else memberships.add(u.id) },
                                label = { Text(u.name) }
                            )
                        }
                    }

                    Text("Mandatory Alert Units (Locked)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        units.forEach { u ->
                            val sel = u.id in mandatoryUnits
                            FilterChip(
                                selected = sel,
                                onClick = { if (sel) mandatoryUnits.remove(u.id) else mandatoryUnits.add(u.id) },
                                label = { Text(u.name) }
                            )
                        }
                    }

                    Text("Daily Duty Unit Override", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = dutyUnitId.isBlank(),
                            onClick = { dutyUnitId = "" },
                            label = { Text("None") }
                        )
                        units.forEach { u ->
                            FilterChip(
                                selected = dutyUnitId == u.id,
                                onClick = { dutyUnitId = u.id },
                                label = { Text(u.name) }
                            )
                        }
                    }
                }

                if (!isSelf) {
                    HorizontalDivider()
                    if (!confirmDelete) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmergencyRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Account Permanently")
                        }
                    } else {
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Confirm Permanent Account Deletion")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        firstName, lastName, phone, role, status,
                        memberships.toList(), mandatoryUnits.toList(), dutyUnitId,
                        canMulti, canTargetUsers, canModify, canCancel
                    )
                },
                modifier = Modifier.testTag("save_user_dialog_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun PermissionToggleRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Checkbox(checked = checked, onCheckedChange = onChanged)
    }
}

@Composable
private fun AdminUnitsAndSoundsTab(
    units: List<InterventionUnit>,
    soundProfiles: List<SoundProfile>,
    onSaveUnit: (
        unitId: String?,
        name: String,
        code: String,
        group: UnitGroup,
        sortOrder: Int,
        active: Boolean,
        archived: Boolean,
        colorHex: String,
        soundId: String,
        mandatory: Boolean
    ) -> Unit,
    onDeleteUnit: (String) -> Unit,
    onCreateSound: (name: String, description: String, tone: SoundToneType, repeatCount: Int) -> Unit,
    onPreviewSound: (SoundToneType) -> Unit
) {
    val strings = LocalStrings.current
    var editingUnit by remember { mutableStateOf<InterventionUnit?>(null) }
    var showCreateUnit by remember { mutableStateOf(false) }
    var showCreateSound by remember { mutableStateOf(false) }

    val sortedUnits = remember(units) { units.sortedBy { it.sortOrder } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Intervention Units (${sortedUnits.size})", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { showCreateUnit = true },
                    modifier = Modifier.testTag("admin_add_unit_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.addUnit)
                }
            }
        }

        items(sortedUnits, key = { it.id }) { unit ->
            val color = parseUnitColor(unit.colorHex)
            val soundName = soundProfiles.firstOrNull { it.id == unit.soundId }?.name ?: unit.soundId
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp, 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(color)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${unit.name} (${unit.code})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${unit.group} • #${unit.sortOrder} • Sound: $soundName",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = buildString {
                                append(if (unit.active && !unit.archived) "ACTIVE" else if (unit.archived) "ARCHIVED" else "DISABLED")
                                if (unit.mandatory) append(" • MANDATORY")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unit.active && !unit.archived) OperationalEmerald else EmergencyAmber
                        )
                    }
                    IconButton(onClick = {
                        onSaveUnit(
                            unit.id, unit.name, unit.code, unit.unitGroup,
                            (unit.sortOrder - 1).coerceAtLeast(0),
                            unit.active, unit.archived, unit.colorHex, unit.soundId, unit.mandatory
                        )
                    }) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move Up")
                    }
                    IconButton(onClick = {
                        onSaveUnit(
                            unit.id, unit.name, unit.code, unit.unitGroup,
                            unit.sortOrder + 1,
                            unit.active, unit.archived, unit.colorHex, unit.soundId, unit.mandatory
                        )
                    }) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move Down")
                    }
                    IconButton(onClick = { editingUnit = unit }, modifier = Modifier.testTag("edit_unit_${unit.id}")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit Unit")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notification Sound Profiles (${soundProfiles.size})", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { showCreateSound = true },
                    modifier = Modifier.testTag("admin_add_sound_btn")
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("New Sound")
                }
            }
        }

        items(soundProfiles, key = { it.id }) { sound ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sound.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("${sound.toneType} • Repeats: ${sound.repeatCount}", style = MaterialTheme.typography.labelMedium)
                        if (sound.description.isNotBlank()) {
                            Text(sound.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(
                        onClick = { onPreviewSound(sound.tone) },
                        modifier = Modifier.testTag("preview_sound_${sound.id}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Preview Tone", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    if (showCreateUnit || editingUnit != null) {
        val initial = editingUnit
        UnitEditorDialog(
            initial = initial,
            soundProfiles = soundProfiles,
            nextSortOrder = (units.maxOfOrNull { it.sortOrder } ?: 0) + 1,
            onSave = { name, code, group, order, active, archived, colorHex, soundId, mandatory ->
                onSaveUnit(initial?.id, name, code, group, order, active, archived, colorHex, soundId, mandatory)
                showCreateUnit = false
                editingUnit = null
            },
            onDelete = {
                initial?.let { onDeleteUnit(it.id) }
                editingUnit = null
            },
            onDismiss = {
                showCreateUnit = false
                editingUnit = null
            }
        )
    }

    if (showCreateSound) {
        CreateSoundDialog(
            onCreate = { name, desc, tone, repeat ->
                onCreateSound(name, desc, tone, repeat)
                showCreateSound = false
            },
            onDismiss = { showCreateSound = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitEditorDialog(
    initial: InterventionUnit?,
    soundProfiles: List<SoundProfile>,
    nextSortOrder: Int,
    onSave: (
        name: String,
        code: String,
        group: UnitGroup,
        sortOrder: Int,
        active: Boolean,
        archived: Boolean,
        colorHex: String,
        soundId: String,
        mandatory: Boolean
    ) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var group by remember { mutableStateOf(initial?.unitGroup ?: UnitGroup.FIRE_RESPONSE) }
    var sortOrderText by remember { mutableStateOf((initial?.sortOrder ?: nextSortOrder).toString()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var archived by remember { mutableStateOf(initial?.archived ?: false) }
    var mandatory by remember { mutableStateOf(initial?.mandatory ?: false) }
    var colorHex by remember { mutableStateOf(initial?.colorHex ?: "#D32F2F") }
    var soundId by remember { mutableStateOf(initial?.soundId ?: (soundProfiles.firstOrNull()?.id ?: "snd_fire")) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) strings.addUnit else "Edit ${initial.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Unit Name") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Short Code (e.g. CCE)") }, singleLine = true)
                OutlinedTextField(
                    value = sortOrderText,
                    onValueChange = { sortOrderText = it.filter(Char::isDigit) },
                    label = { Text("Display Order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )

                Text("Category Group", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UnitGroup.entries.forEach { g ->
                        FilterChip(
                            selected = group == g,
                            onClick = { group = g },
                            label = { Text(g.name) }
                        )
                    }
                }

                Text("Unit Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnitColorPresets.forEach { hex ->
                        val selected = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseUnitColor(hex))
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                if (soundProfiles.isNotEmpty()) {
                    Text("Notification Sound", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        soundProfiles.forEach { sp ->
                            FilterChip(
                                selected = soundId == sp.id,
                                onClick = { soundId = sp.id },
                                label = { Text(sp.name) }
                            )
                        }
                    }
                }

                PermissionToggleRow("Active on dispatch board", active) { active = it }
                PermissionToggleRow("Archived (hidden)", archived) { archived = it }
                PermissionToggleRow("Mandatory subscription for all responders", mandatory) { mandatory = it }

                if (initial != null) {
                    HorizontalDivider()
                    if (!confirmDelete) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmergencyRed),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Delete Unit") }
                    } else {
                        Button(
                            onClick = onDelete,
                            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Confirm Delete Unit") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val order = sortOrderText.toIntOrNull() ?: nextSortOrder
                    onSave(
                        name.trim(),
                        code.trim().ifBlank { name.trim().take(6).uppercase(Locale.US) },
                        group,
                        order,
                        active,
                        archived,
                        colorHex,
                        soundId,
                        mandatory
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateSoundDialog(
    onCreate: (name: String, description: String, tone: SoundToneType, repeatCount: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var tone by remember { mutableStateOf(SoundToneType.URGENT_BELL) }
    var repeatCountText by remember { mutableStateOf("3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Sound Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Sound Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                OutlinedTextField(
                    value = repeatCountText,
                    onValueChange = { repeatCountText = it.filter(Char::isDigit) },
                    label = { Text("Repeat Count (1–20)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text("Tone Synthesis Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SoundToneType.entries.forEach { t ->
                        FilterChip(selected = tone == t, onClick = { tone = t }, label = { Text(t.name) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(name.trim(), desc.trim(), tone, (repeatCountText.toIntOrNull() ?: 3).coerceIn(1, 20))
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminShiftsTab(
    users: List<UserProfile>,
    units: List<InterventionUnit>,
    dutyAssignments: List<DutyAssignment>,
    onAssignDuty: (UserProfile, InterventionUnit, String, ShiftWindow) -> Unit,
    onReviewDuty: (DutyAssignment, DutyStatus) -> Unit
) {
    val activeUsers = remember(users) { users.filter { it.accountStatus == AccountStatus.ACTIVE } }
    val activeUnits = remember(units) { units.filter { it.active && !it.archived }.sortedBy { it.sortOrder } }
    var selectedUser by remember(activeUsers) { mutableStateOf(activeUsers.firstOrNull()) }
    var selectedUnit by remember(activeUnits) { mutableStateOf(activeUnits.firstOrNull()) }
    var shiftDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var shiftWindow by remember { mutableStateOf(ShiftWindow.DAY_08_20) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        if (activeUsers.isNotEmpty() && activeUnits.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Assign Daily Operational Duty", style = MaterialTheme.typography.titleMedium)
                        Text("Select Responder", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeUsers.take(12).forEach { u ->
                                FilterChip(
                                    selected = selectedUser?.userId == u.userId,
                                    onClick = { selectedUser = u },
                                    label = { Text(u.fullName) }
                                )
                            }
                        }
                        Text("Select Duty Unit", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeUnits.forEach { u ->
                                FilterChip(
                                    selected = selectedUnit?.id == u.id,
                                    onClick = { selectedUnit = u },
                                    label = { Text(u.name) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = shiftDate,
                            onValueChange = { shiftDate = it },
                            label = { Text("Shift Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShiftWindow.entries.forEach { w ->
                                FilterChip(selected = shiftWindow == w, onClick = { shiftWindow = w }, label = { Text(w.name) })
                            }
                        }
                        Button(
                            onClick = {
                                val u = selectedUser
                                val unit = selectedUnit
                                if (u != null && unit != null) {
                                    onAssignDuty(u, unit, shiftDate, shiftWindow)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_assign_duty_btn")
                        ) {
                            Icon(Icons.Filled.EventAvailable, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Assign Operational Duty")
                        }
                    }
                }
            }
        }

        item {
            Text("Duty Roster & Availability Requests (${dutyAssignments.size})", style = MaterialTheme.typography.titleMedium)
        }
        items(dutyAssignments, key = { it.id }) { duty ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${duty.userName} • ${duty.unitName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${duty.shiftDate} (${duty.shiftWindow})", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = duty.status,
                            style = MaterialTheme.typography.labelLarge,
                            color = when (duty.dutyStatus) {
                                DutyStatus.ACTIVE, DutyStatus.APPROVED -> OperationalEmerald
                                DutyStatus.PENDING -> EmergencyAmber
                                DutyStatus.REJECTED -> EmergencyRed
                            }
                        )
                    }
                    if (duty.dutyStatus == DutyStatus.PENDING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onReviewDuty(duty, DutyStatus.APPROVED) },
                                colors = ButtonDefaults.buttonColors(containerColor = OperationalEmerald),
                                modifier = Modifier.weight(1f)
                            ) { Text("Approve") }
                            OutlinedButton(
                                onClick = { onReviewDuty(duty, DutyStatus.REJECTED) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Reject") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminDevicesTab(
    devices: List<DeviceHealth>,
    onRefreshDeviceHealth: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Device Health Monitoring (${devices.size})", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onRefreshDeviceHealth) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Sync Self")
                }
            }
        }
        items(devices, key = { it.id }) { dev ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dev.userName.ifBlank { dev.userId }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${dev.platform} v${dev.appVersion}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    Text("Model: ${dev.deviceModel}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Registration: ${dev.registrationStatus} • Notification: ${dev.notificationStatus} • Token: ${dev.tokenStatus}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (dev.notificationStatus == "GRANTED") OperationalEmerald else EmergencyAmber
                    )
                    Text("Last Activity: ${formatTimestamp(dev.lastActivityAt)}", style = MaterialTheme.typography.labelSmall)
                    if (!dev.lastError.isNullOrBlank()) {
                        Text("Last Error: ${dev.lastError}", style = MaterialTheme.typography.labelSmall, color = EmergencyRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAuditAndSettingsTab(
    systemSettings: SystemSettings,
    auditLogs: List<AuditLog>,
    onUpdateSettings: (retentionDays: Int, dupWindowSec: Int, requireOtp: Boolean) -> Unit
) {
    var retentionText by remember(systemSettings.audioRetentionDays) { mutableStateOf(systemSettings.audioRetentionDays.toString()) }
    var dupWindowText by remember(systemSettings.duplicateWindowSeconds) { mutableStateOf(systemSettings.duplicateWindowSeconds.toString()) }
    var requireOtp by remember(systemSettings.requireOtpVerification) { mutableStateOf(systemSettings.requireOtpVerification) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Operational Settings", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedTextField(
                        value = retentionText,
                        onValueChange = { retentionText = it.filter(Char::isDigit) },
                        label = { Text("Voice audio retention (days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dupWindowText,
                        onValueChange = { dupWindowText = it.filter(Char::isDigit) },
                        label = { Text("Duplicate alert protection window (seconds)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    PermissionToggleRow("Require OTP phone verification", requireOtp) { requireOtp = it }
                    Button(
                        onClick = {
                            onUpdateSettings(
                                retentionText.toIntOrNull() ?: 30,
                                dupWindowText.toIntOrNull() ?: 120,
                                requireOtp
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_system_settings_btn")
                    ) {
                        Text("Save Operational Settings")
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.History, contentDescription = null)
                Text("Immutable Security & Operational Audit Log (${auditLogs.size})", style = MaterialTheme.typography.titleMedium)
            }
        }

        items(auditLogs, key = { it.id }) { log ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(log.action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall)
                    }
                    Text("${log.actorName} -> ${log.targetId}", style = MaterialTheme.typography.labelMedium)
                    if (log.details.isNotBlank()) {
                        Text(log.details, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminTestModeTab(
    units: List<InterventionUnit>,
    testModeActive: Boolean,
    onToggleTestMode: (Boolean) -> Unit,
    onRunTestDrill: (InterventionUnit) -> Unit
) {
    val strings = LocalStrings.current
    val activeUnits = remember(units) { units.filter { it.active && !it.archived }.sortedBy { it.sortOrder } }
    var selectedUnit by remember(activeUnits) { mutableStateOf(activeUnits.firstOrNull()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(color = TestModeBannerBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = TestModeBannerText)
                Text(
                    text = strings.testModeBadge,
                    style = MaterialTheme.typography.titleMedium,
                    color = TestModeBannerText,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Card(shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Global Test Mode", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "When enabled, all dispatches are stamped as TEST drills with clear visual banners.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = testModeActive,
                        onCheckedChange = onToggleTestMode,
                        modifier = Modifier.testTag("admin_test_mode_switch")
                    )
                }
            }
        }

        if (activeUnits.isNotEmpty()) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Science, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("System Verification Drill", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Tests notification channel delivery, audible test tone playback, alert logging, and device health heartbeat without mobilizing units.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeUnits.forEach { u ->
                            FilterChip(
                                selected = selectedUnit?.id == u.id,
                                onClick = { selectedUnit = u },
                                label = { Text(u.name) }
                            )
                        }
                    }
                    Button(
                        onClick = { selectedUnit?.let(onRunTestDrill) },
                        colors = ButtonDefaults.buttonColors(containerColor = TestModeBannerBg, contentColor = TestModeBannerText),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("run_test_drill_btn")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.runTestDrill, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
