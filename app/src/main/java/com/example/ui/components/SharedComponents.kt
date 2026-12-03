package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.LocalStrings
import com.example.core.ThemeMode
import com.example.model.AlertEvent
import com.example.model.AlertMessageType
import com.example.model.AlertRecipient
import com.example.model.AlertStatus
import com.example.model.AudioAttachment
import com.example.model.AudioStatus
import com.example.model.EmergencyAlert
import com.example.model.UserProfile
import com.example.service.VoiceAudioManager
import com.example.ui.theme.EmergencyAmber
import com.example.ui.theme.EmergencyRed
import com.example.ui.theme.OperationalEmerald
import com.example.ui.theme.TestModeBannerBg
import com.example.ui.theme.TestModeBannerText
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

fun parseUnitColor(hex: String, fallback: Color = EmergencyRed): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun formatTimestamp(ts: Timestamp?): String {
    if (ts == null) return "—"
    return SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(ts.toDate())
}

@Composable
fun TestModeTopBanner(modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    Surface(
        color = TestModeBannerBg,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = TestModeBannerText)
            Text(
                text = strings.testModeActiveBanner,
                style = MaterialTheme.typography.labelLarge,
                color = TestModeBannerText,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AlertSummaryCard(
    alert: EmergencyAlert,
    myRecipient: AlertRecipient?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val unitColor = parseUnitColor(alert.primaryUnitColorHex)
    val badgeBg by animateColorAsState(
        targetValue = when (alert.msgTypeEnum) {
            AlertMessageType.ALERTE -> unitColor
            AlertMessageType.MODIFICATION -> EmergencyAmber
            AlertMessageType.ANNULATION -> MaterialTheme.colorScheme.outline
            AlertMessageType.INFORMATION -> MaterialTheme.colorScheme.secondary
            AlertMessageType.FIN_INTERVENTION -> OperationalEmerald
        },
        label = "alertBadgeBg"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("alert_card_${alert.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (alert.testMode) {
                Surface(
                    color = TestModeBannerBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = strings.testModeBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = TestModeBannerText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "${alert.messageType} • ${alert.primaryUnitName}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (alert.audioStatusEnum != AudioStatus.NONE) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = strings.audioAttached,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = formatTimestamp(alert.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = unitColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = alert.locationAddress,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            if (alert.additionalInstructions.isNotBlank()) {
                Text(
                    text = alert.additionalInstructions,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${alert.createdByName} • v${alert.version} • ${alert.targetedUserIds.size} targeted",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (myRecipient != null) {
                    Surface(
                        color = if (myRecipient.acknowledged) OperationalEmerald.copy(alpha = 0.16f)
                        else EmergencyRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (myRecipient.acknowledged) strings.alertAcknowledged else strings.alertAcknowledge,
                            color = if (myRecipient.acknowledged) OperationalEmerald else EmergencyRed,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceAttachmentPlayerCard(
    alert: EmergencyAlert,
    attachments: List<AudioAttachment>,
    audioManager: VoiceAudioManager,
    canRetryUpload: Boolean,
    onRetryUpload: () -> Unit
) {
    val strings = LocalStrings.current
    val isPlaying by audioManager.isPlaying.collectAsStateWithLifecycle()
    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    val progress by audioManager.playbackProgress.collectAsStateWithLifecycle()
    val mainAudio = attachments.firstOrNull()
    val activeHere = isPlaying && playingKey == alert.id

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (alert.audioStatusEnum) {
                AudioStatus.UPLOADING -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(strings.uploadingAudio, style = MaterialTheme.typography.labelLarge)
                    }
                }
                AudioStatus.FAILED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.audioFailed,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        if (canRetryUpload) {
                            TextButton(onClick = onRetryUpload, modifier = Modifier.testTag("retry_audio_btn")) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.retryAudioUpload)
                            }
                        }
                    }
                }
                AudioStatus.ATTACHED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (mainAudio != null && mainAudio.audioBase64.isNotBlank()) {
                                    audioManager.togglePlayBase64(alert.id, mainAudio.audioBase64)
                                }
                            },
                            enabled = mainAudio != null && mainAudio.audioBase64.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("play_voice_attachment_btn")
                        ) {
                            Icon(
                                imageVector = if (activeHere) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (activeHere) strings.pauseAudio else strings.previewAudio,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.audioAttached} • ${(alert.audioDurationMs / 1000).coerceAtLeast(1)}s",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { if (activeHere) progress else 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (!alert.audioTranscript.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "\"${alert.audioTranscript}\"",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                if (alert.transcriptAutoGenerated) {
                                    Text(
                                        text = strings.autoTranscriptNotice,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }
                }
                AudioStatus.NONE -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertDetailSheet(
    alert: EmergencyAlert,
    currentUser: UserProfile,
    recipients: List<AlertRecipient>,
    events: List<AlertEvent>,
    audioAttachments: List<AudioAttachment>,
    audioManager: VoiceAudioManager,
    canRetryAudio: Boolean,
    onRetryAudio: () -> Unit,
    onStopSound: () -> Unit,
    onAcknowledge: () -> Unit,
    onLifecycleAction: (AlertMessageType, AlertStatus, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val myRec = recipients.firstOrNull { it.userId == currentUser.userId }
    val isStaff = currentUser.userRole.name != "PERSONNEL"
    var showModifyDialog by remember { mutableStateOf<AlertMessageType?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (alert.testMode) {
                Surface(color = TestModeBannerBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings.testModeBadge,
                        style = MaterialTheme.typography.labelLarge,
                        color = TestModeBannerText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${alert.messageType} • ${alert.primaryUnitName}",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "${formatTimestamp(alert.createdAt)} • ${alert.createdByName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_alert_detail_btn")) {
                    Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                }
            }

            // Independent STOP SOUND & ACKNOWLEDGE actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onStopSound,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("detail_stop_sound_btn")
                ) {
                    Icon(
                        imageVector = if (myRec?.soundStopped == true) Icons.Filled.NotificationsOff else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (myRec?.soundStopped == true) strings.soundStopped else strings.stopSound)
                }

                Button(
                    onClick = onAcknowledge,
                    enabled = myRec?.acknowledged != true,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (myRec?.acknowledged == true) OperationalEmerald else EmergencyRed
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("detail_acknowledge_btn")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (myRec?.acknowledged == true) strings.alertAcknowledged else strings.alertAcknowledge)
                }
            }

            // Incident Location
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.incidentLocation, style = MaterialTheme.typography.labelLarge)
                    Text(alert.locationAddress, style = MaterialTheme.typography.titleMedium)
                    if (alert.locationLandmarks.isNotBlank()) {
                        Text("${strings.landmarks}: ${alert.locationLandmarks}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (alert.accessInstructions.isNotBlank()) {
                        Text("${strings.accessInstructions}: ${alert.accessInstructions}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (alert.additionalInstructions.isNotBlank()) {
                        Text("${strings.additionalInstructions}: ${alert.additionalInstructions}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (alert.mapLink.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(alert.mapLink))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.testTag("open_in_maps_btn")
                        ) {
                            Icon(Icons.Filled.Map, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.openInMaps)
                        }
                    }
                }
            }

            if (alert.audioStatusEnum != AudioStatus.NONE) {
                VoiceAttachmentPlayerCard(
                    alert = alert,
                    attachments = audioAttachments,
                    audioManager = audioManager,
                    canRetryUpload = canRetryAudio,
                    onRetryUpload = onRetryAudio
                )
            }

            // Dispatcher / Admin Lifecycle Controls
            if (isStaff && alert.statusEnum != AlertStatus.COMPLETED && alert.statusEnum != AlertStatus.CANCELLED) {
                Text("Lifecycle Actions (v${alert.version})", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentUser.canModifyAlerts || currentUser.userRole.name.contains("ADMIN")) {
                        OutlinedButton(
                            onClick = { showModifyDialog = AlertMessageType.MODIFICATION },
                            modifier = Modifier.weight(1f).testTag("btn_modify_alert")
                        ) { Text("MODIF") }
                        OutlinedButton(
                            onClick = { showModifyDialog = AlertMessageType.INFORMATION },
                            modifier = Modifier.weight(1f).testTag("btn_info_alert")
                        ) { Text("INFO") }
                    }
                    if (currentUser.canCancelAlerts || currentUser.userRole.name.contains("ADMIN")) {
                        OutlinedButton(
                            onClick = {
                                onLifecycleAction(
                                    AlertMessageType.ANNULATION,
                                    AlertStatus.CANCELLED,
                                    alert.locationAddress,
                                    alert.additionalInstructions,
                                    "Alert cancelled by ${currentUser.fullName}"
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("btn_cancel_alert")
                        ) { Text("ANNUL") }
                    }
                    Button(
                        onClick = {
                            onLifecycleAction(
                                AlertMessageType.FIN_INTERVENTION,
                                AlertStatus.COMPLETED,
                                alert.locationAddress,
                                alert.additionalInstructions,
                                "Intervention completed by ${currentUser.fullName}"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = OperationalEmerald),
                        modifier = Modifier.weight(1f).testTag("btn_complete_alert")
                    ) { Text("FIN") }
                }
            }

            // Live Personnel Status Table for Dispatcher & Admin
            if (isStaff && recipients.isNotEmpty()) {
                val ackCount = recipients.count { it.acknowledged }
                val deliveredCount = recipients.count { it.deliveryEnum.name == "DELIVERED" }
                val unconfirmedCount = recipients.count { it.deliveryEnum.name == "PENDING" || it.deliveryEnum.name == "UNCONFIRMED" }
                HorizontalDivider()
                Text(
                    text = "Live Personnel Status • Targeted: ${recipients.size} | Delivered: $deliveredCount | Ack: $ackCount | Unconfirmed: $unconfirmedCount",
                    style = MaterialTheme.typography.titleMedium
                )
                if (unconfirmedCount > 0) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = strings.fallbackChannelNotice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                recipients.forEach { rec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.3f)) {
                            Text(rec.userName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(rec.deliveryStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = if (rec.acknowledged) "Ack ✓ (${rec.responseDelaySeconds ?: 0}s)" else "Ack: No",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (rec.acknowledged) OperationalEmerald else EmergencyRed,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (rec.soundStopped) "Sound: Off" else "Sound: Active",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }

            // Chronological Intervention Timeline
            if (events.isNotEmpty()) {
                HorizontalDivider()
                Text("Chronological History", style = MaterialTheme.typography.titleMedium)
                events.forEach { evt ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatTimestamp(evt.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${evt.eventType} • ${evt.actorName}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(evt.summary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    val pendingMsgType = showModifyDialog
    if (pendingMsgType != null) {
        var editAddress by remember { mutableStateOf(alert.locationAddress) }
        var editInstructions by remember { mutableStateOf(alert.additionalInstructions) }
        AlertDialog(
            onDismissRequest = { showModifyDialog = null },
            title = { Text("${pendingMsgType.name} • ${alert.primaryUnitName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editAddress,
                        onValueChange = { editAddress = it },
                        label = { Text(strings.manualAddress) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editInstructions,
                        onValueChange = { editInstructions = it },
                        label = { Text(strings.additionalInstructions) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onLifecycleAction(
                            pendingMsgType,
                            if (pendingMsgType == AlertMessageType.MODIFICATION) AlertStatus.MODIFIED else alert.statusEnum,
                            editAddress,
                            editInstructions,
                            "${pendingMsgType.name} by ${currentUser.fullName}: $editInstructions"
                        )
                        showModifyDialog = null
                    }
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showModifyDialog = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun SettingsDialog(
    currentLanguage: AppLanguage,
    currentTheme: ThemeMode,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.settingsTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = lang == currentLanguage,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.displayName) }
                        )
                    }
                }
                Text(strings.themeLabel, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> strings.themeSystem
                            ThemeMode.LIGHT -> strings.themeLight
                            ThemeMode.DARK -> strings.themeDark
                        }
                        FilterChip(
                            selected = mode == currentTheme,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(label) }
                        )
                    }
                }
                Text(strings.termsSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        },
        dismissButton = {
            OutlinedButton(onClick = { onDismiss(); onSignOut() }, modifier = Modifier.testTag("settings_sign_out_btn")) {
                Text(strings.signOut)
            }
        }
    )
}
