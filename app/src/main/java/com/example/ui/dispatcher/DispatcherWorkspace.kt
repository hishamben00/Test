package com.example.ui.dispatcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LocalStrings
import com.example.model.AccountStatus
import com.example.model.AlertStatus
import com.example.model.EmergencyAlert
import com.example.model.InterventionUnit
import com.example.model.UnitGroup
import com.example.model.UserProfile
import com.example.service.RecordedVoiceNote
import com.example.service.VoiceAudioManager
import com.example.ui.components.AlertSummaryCard
import com.example.ui.components.parseUnitColor
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.OperationalEmerald
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DispatcherWorkspace(
    currentUser: UserProfile,
    units: List<InterventionUnit>,
    alerts: List<EmergencyAlert>,
    directoryUsers: List<UserProfile>,
    clockText: String,
    isOnline: Boolean,
    audioManager: VoiceAudioManager,
    findDuplicateAlert: (String) -> EmergencyAlert?,
    onDispatchAlert: (
        primaryUnit: InterventionUnit,
        targetUnitIds: List<String>,
        explicitUserIds: List<String>?,
        address: String,
        landmarks: String,
        access: String,
        lat: Double?,
        lng: Double?,
        instructions: String,
        voice: RecordedVoiceNote?,
        useAiTranscript: Boolean
    ) -> Unit,
    onSelectAlert: (EmergencyAlert) -> Unit,
    isWideScreen: Boolean
) {
    val strings = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    val activeUnits = remember(units) { units.filter { it.active && !it.archived }.sortedBy { it.sortOrder } }
    val activeAlerts = remember(alerts) {
        alerts.filter { it.statusEnum == AlertStatus.ACTIVE || it.statusEnum == AlertStatus.MODIFIED }
    }
    val historyAlerts = remember(alerts) {
        alerts.filter { it.statusEnum == AlertStatus.COMPLETED || it.statusEnum == AlertStatus.CANCELLED }.take(15)
    }

    var standardAlertUnit by remember { mutableStateOf<InterventionUnit?>(null) }
    var voiceDispatchUnit by remember { mutableStateOf<InterventionUnit?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Command Header Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.dispatchTitle, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${currentUser.fullName} • $clockText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = if (isOnline) OperationalEmerald.copy(alpha = 0.16f) else EmergencyRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = if (isOnline) OperationalEmerald else EmergencyRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isOnline) strings.networkOnline else strings.networkOffline,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOnline) OperationalEmerald else EmergencyRed
                        )
                    }
                }
            }
        }

        // Short Press vs Long Press Instruction Bar
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    text = strings.dispatchHint,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.Mic, contentDescription = strings.longPressLabel, tint = MaterialTheme.colorScheme.primary)
            }
        }

        if (isWideScreen) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.weight(1.2f)) {
                    UnitButtonGrid(
                        units = activeUnits,
                        onShortPress = { standardAlertUnit = it },
                        onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            voiceDispatchUnit = it
                        }
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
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
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("${strings.recentHistory} (${historyAlerts.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    if (historyAlerts.isEmpty()) {
                        item {
                            Text(strings.noHistoryYet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        items(historyAlerts, key = { it.id }) { alert ->
                            AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                item {
                    val rows = (activeUnits.size + 1) / 2
                    val gridHeight = (rows * 124).coerceAtLeast(130).dp
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height(gridHeight),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        userScrollEnabled = false
                    ) {
                        items(activeUnits, key = { it.id }) { unit ->
                            DispatcherUnitPad(
                                unit = unit,
                                onShortPress = { standardAlertUnit = unit },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    voiceDispatchUnit = unit
                                }
                            )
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

                item {
                    Spacer(Modifier.height(4.dp))
                    Text("${strings.recentHistory} (${historyAlerts.size})", style = MaterialTheme.typography.titleMedium)
                }
                if (historyAlerts.isEmpty()) {
                    item {
                        Text(strings.noHistoryYet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(historyAlerts, key = { it.id }) { alert ->
                        AlertSummaryCard(alert = alert, myRecipient = null, onClick = { onSelectAlert(alert) })
                    }
                }
            }
        }
    }

    val stdUnit = standardAlertUnit
    if (stdUnit != null) {
        DispatchComposerSheet(
            primaryUnit = stdUnit,
            allActiveUnits = activeUnits,
            currentUser = currentUser,
            directoryUsers = directoryUsers,
            isVoiceMode = false,
            audioManager = audioManager,
            findDuplicateAlert = findDuplicateAlert,
            onConfirmDispatch = { unitIds, userIds, addr, landmarks, access, lat, lng, instr, voice, useAi ->
                onDispatchAlert(stdUnit, unitIds, userIds, addr, landmarks, access, lat, lng, instr, voice, useAi)
                standardAlertUnit = null
            },
            onDismiss = { standardAlertUnit = null }
        )
    }

    val vUnit = voiceDispatchUnit
    if (vUnit != null) {
        DispatchComposerSheet(
            primaryUnit = vUnit,
            allActiveUnits = activeUnits,
            currentUser = currentUser,
            directoryUsers = directoryUsers,
            isVoiceMode = true,
            audioManager = audioManager,
            findDuplicateAlert = findDuplicateAlert,
            onConfirmDispatch = { unitIds, userIds, addr, landmarks, access, lat, lng, instr, voice, useAi ->
                onDispatchAlert(vUnit, unitIds, userIds, addr, landmarks, access, lat, lng, instr, voice, useAi)
                voiceDispatchUnit = null
            },
            onDismiss = {
                audioManager.discardRecording()
                audioManager.stopPlayback()
                voiceDispatchUnit = null
            }
        )
    }
}

@Composable
private fun UnitButtonGrid(
    units: List<InterventionUnit>,
    onShortPress: (InterventionUnit) -> Unit,
    onLongPress: (InterventionUnit) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(units, key = { it.id }) { unit ->
            DispatcherUnitPad(
                unit = unit,
                onShortPress = { onShortPress(unit) },
                onLongPress = { onLongPress(unit) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DispatcherUnitPad(
    unit: InterventionUnit,
    onShortPress: () -> Unit,
    onLongPress: () -> Unit
) {
    val strings = LocalStrings.current
    val unitColor = parseUnitColor(unit.colorHex)
    val icon = when (unit.unitGroup) {
        UnitGroup.FIRE_RESPONSE -> Icons.Filled.LocalFireDepartment
        UnitGroup.AMBULANCE_RESPONSE -> Icons.Filled.MedicalServices
        UnitGroup.CUSTOM -> Icons.Filled.AddAlert
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = unitColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onShortPress,
                onLongClick = onLongPress,
                onLongClickLabel = strings.longPressLabel
            )
            .testTag("unit_pad_${unit.code}")
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = unit.name, tint = Color.White, modifier = Modifier.size(26.dp))
                Surface(color = Color.Black.copy(alpha = 0.25f), shape = CircleShape) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = strings.longPressLabel,
                        tint = Color.White,
                        modifier = Modifier.padding(6.dp).size(16.dp)
                    )
                }
            }
            Column {
                Text(
                    text = unit.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = unit.group.replace("_", " "),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DispatchComposerSheet(
    primaryUnit: InterventionUnit,
    allActiveUnits: List<InterventionUnit>,
    currentUser: UserProfile,
    directoryUsers: List<UserProfile>,
    isVoiceMode: Boolean,
    audioManager: VoiceAudioManager,
    findDuplicateAlert: (String) -> EmergencyAlert?,
    onConfirmDispatch: (
        targetUnitIds: List<String>,
        explicitUserIds: List<String>?,
        address: String,
        landmarks: String,
        access: String,
        lat: Double?,
        lng: Double?,
        instructions: String,
        voice: RecordedVoiceNote?,
        useAiTranscript: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current

    var address by remember { mutableStateOf("") }
    var landmarks by remember { mutableStateOf("") }
    var access by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var lat by remember { mutableStateOf<Double?>(null) }
    var lng by remember { mutableStateOf<Double?>(null) }
    var useAiTranscript by remember { mutableStateOf(true) }

    val selectedUnitIds = remember { mutableStateListOf(primaryUnit.id) }
    val selectedExplicitUsers = remember { mutableStateListOf<String>() }
    var recordedNote by remember { mutableStateOf<RecordedVoiceNote?>(null) }
    var duplicateToConfirm by remember { mutableStateOf<EmergencyAlert?>(null) }
    var micError by remember { mutableStateOf<String?>(null) }

    val isRecording by audioManager.isRecording.collectAsStateWithLifecycle()
    val recDurationMs by audioManager.recordingDurationMs.collectAsStateWithLifecycle()
    val amplitude by audioManager.amplitudeLevel.collectAsStateWithLifecycle()
    val isPlayingPreview by audioManager.isPlaying.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
        if (!granted) micError = strings.micPermissionRequired
    }

    val gpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            captureIncidentLocation(context)?.let { (la, lo) ->
                lat = la
                lng = lo
            }
        }
    }

    fun attemptSend() {
        val dup = findDuplicateAlert(primaryUnit.id)
        if (dup != null && duplicateToConfirm == null) {
            duplicateToConfirm = dup
            return
        }
        onConfirmDispatch(
            selectedUnitIds.toList(),
            selectedExplicitUsers.toList().takeIf { it.isNotEmpty() },
            address,
            landmarks,
            access,
            lat,
            lng,
            instructions,
            recordedNote,
            useAiTranscript
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isVoiceMode) "${strings.voiceStudioTitle} • ${primaryUnit.name}" else "${strings.sendAlertNow} • ${primaryUnit.name}",
                style = MaterialTheme.typography.headlineSmall
            )

            // Voice Studio Section
            if (isVoiceMode) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!micError.isNullOrBlank()) {
                            Text(micError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!hasMicPermission) {
                            Button(
                                onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                modifier = Modifier.fillMaxWidth().testTag("grant_mic_btn")
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(strings.grantPermission)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", (recDurationMs / 1000) / 60, (recDurationMs / 1000) % 60),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = if (isRecording) EmergencyRed else MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!isRecording && recordedNote == null) {
                                        Button(
                                            onClick = {
                                                micError = null
                                                audioManager.startRecording().onFailure { micError = it.localizedMessage }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                                            modifier = Modifier.testTag("start_record_btn")
                                        ) {
                                            Icon(Icons.Filled.Mic, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.startRecording)
                                        }
                                    } else if (isRecording) {
                                        Button(
                                            onClick = { recordedNote = audioManager.stopRecording() },
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                            modifier = Modifier.testTag("stop_record_btn")
                                        ) {
                                            Icon(Icons.Filled.Stop, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.stopRecording)
                                        }
                                    } else if (recordedNote != null) {
                                        IconButton(
                                            onClick = {
                                                recordedNote?.let { audioManager.togglePlayFile("preview", it.file) }
                                            },
                                            modifier = Modifier.testTag("preview_record_btn")
                                        ) {
                                            Icon(
                                                imageVector = if (isPlayingPreview) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = strings.previewAudio
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                audioManager.discardRecording()
                                                recordedNote = null
                                            },
                                            modifier = Modifier.testTag("delete_record_btn")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = strings.reRecord)
                                        }
                                    }
                                }
                            }
                            if (isRecording) {
                                LinearProgressIndicator(progress = { amplitude }, modifier = Modifier.fillMaxWidth())
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Gemini AI Auto-Transcription (optional)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = useAiTranscript, onCheckedChange = { useAiTranscript = it })
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(strings.manualAddress) },
                modifier = Modifier.fillMaxWidth().testTag("dispatch_address_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                            captureIncidentLocation(context)?.let { (la, lo) ->
                                lat = la; lng = lo
                            }
                        } else {
                            gpsLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    },
                    modifier = Modifier.testTag("capture_gps_btn")
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.useCurrentGps)
                }
                if (lat != null && lng != null) {
                    Text(
                        text = String.format(Locale.US, "%.4f, %.4f", lat, lng),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Text(
                text = strings.gpsLocationNotice,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = landmarks,
                onValueChange = { landmarks = it },
                label = { Text(strings.landmarks) },
                modifier = Modifier.fillMaxWidth().testTag("dispatch_landmarks_input")
            )
            OutlinedTextField(
                value = access,
                onValueChange = { access = it },
                label = { Text(strings.accessInstructions) },
                modifier = Modifier.fillMaxWidth().testTag("dispatch_access_input")
            )
            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                label = { Text(strings.additionalInstructions) },
                modifier = Modifier.fillMaxWidth().testTag("dispatch_instructions_input")
            )

            if (currentUser.canMultiUnit || currentUser.userRole.name.contains("ADMIN")) {
                Text(strings.targetUnits, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allActiveUnits.forEach { u ->
                        val checked = u.id in selectedUnitIds
                        FilterChip(
                            selected = checked,
                            onClick = {
                                if (u.id != primaryUnit.id) {
                                    if (checked) selectedUnitIds.remove(u.id) else selectedUnitIds.add(u.id)
                                }
                            },
                            label = { Text(u.name) }
                        )
                    }
                }
            }

            if (currentUser.canTargetUsers || currentUser.userRole.name.contains("ADMIN")) {
                val activeStaff = directoryUsers.filter { it.accountStatus == AccountStatus.ACTIVE }
                if (activeStaff.isNotEmpty()) {
                    Text("Optional Specific Personnel Override (${selectedExplicitUsers.size} selected)", style = MaterialTheme.typography.labelLarge)
                    activeStaff.take(8).forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = person.userId in selectedExplicitUsers,
                                onCheckedChange = { chk ->
                                    if (chk) selectedExplicitUsers.add(person.userId) else selectedExplicitUsers.remove(person.userId)
                                }
                            )
                            Text(person.fullName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Button(
                onClick = { attemptSend() },
                enabled = address.isNotBlank() && !isRecording && (!isVoiceMode || recordedNote != null),
                colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("confirm_dispatch_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isVoiceMode) strings.confirmSendVoice else strings.sendAlertNow)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val dup = duplicateToConfirm
    if (dup != null) {
        AlertDialog(
            onDismissRequest = { duplicateToConfirm = null },
            title = { Text(strings.duplicateWarningTitle) },
            text = { Text("${strings.duplicateWarningBody}\n\n(${dup.primaryUnitName}: ${dup.locationAddress})") },
            confirmButton = {
                Button(
                    onClick = {
                        duplicateToConfirm = null
                        onConfirmDispatch(
                            selectedUnitIds.toList(),
                            selectedExplicitUsers.toList().takeIf { it.isNotEmpty() },
                            address,
                            landmarks,
                            access,
                            lat,
                            lng,
                            instructions,
                            recordedNote,
                            useAiTranscript
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
                    modifier = Modifier.testTag("duplicate_confirm_send_btn")
                ) { Text(strings.sendAnyway) }
            },
            dismissButton = {
                TextButton(onClick = { duplicateToConfirm = null }) { Text(strings.cancel) }
            }
        )
    }
}

@SuppressLint("MissingPermission")
private fun captureIncidentLocation(context: Context): Pair<Double, Double>? {
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        if (loc != null) loc.latitude to loc.longitude else null
    } catch (_: Exception) {
        null
    }
}
