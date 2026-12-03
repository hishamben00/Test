package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class UserRole {
    SUPER_ADMIN, ADMIN, DISPATCHER, PERSONNEL;
    companion object {
        fun fromRaw(raw: String?): UserRole = entries.firstOrNull { it.name == raw } ?: PERSONNEL
    }
}

enum class AccountStatus {
    PENDING_APPROVAL, ACTIVE, SUSPENDED, BLOCKED;
    companion object {
        fun fromRaw(raw: String?): AccountStatus = entries.firstOrNull { it.name == raw } ?: PENDING_APPROVAL
    }
}

enum class AvailabilityStatus {
    AVAILABLE, ON_DUTY, BUSY, OFF_DUTY;
    companion object {
        fun fromRaw(raw: String?): AvailabilityStatus = entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class UnitGroup {
    FIRE_RESPONSE, AMBULANCE_RESPONSE, CUSTOM;
    companion object {
        fun fromRaw(raw: String?): UnitGroup = entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class SoundToneType {
    SIREN_FIRE, PULSE_AMBULANCE, CHIME_COMMAND, URGENT_BELL, TEST_TONE, CUSTOM_PATTERN;
    companion object {
        fun fromRaw(raw: String?): SoundToneType = entries.firstOrNull { it.name == raw } ?: SIREN_FIRE
    }
}

enum class ShiftWindow {
    DAY_08_20, NIGHT_20_08, FULL_24H;
    companion object {
        fun fromRaw(raw: String?): ShiftWindow = entries.firstOrNull { it.name == raw } ?: DAY_08_20
    }
}

enum class DutyStatus {
    PENDING, APPROVED, REJECTED, ACTIVE;
    companion object {
        fun fromRaw(raw: String?): DutyStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AlertMessageType {
    ALERTE, MODIFICATION, ANNULATION, INFORMATION, FIN_INTERVENTION;
    companion object {
        fun fromRaw(raw: String?): AlertMessageType = entries.firstOrNull { it.name == raw } ?: ALERTE
    }
}

enum class AlertStatus {
    ACTIVE, MODIFIED, CANCELLED, COMPLETED;
    companion object {
        fun fromRaw(raw: String?): AlertStatus = entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class AudioStatus {
    NONE, UPLOADING, ATTACHED, FAILED;
    companion object {
        fun fromRaw(raw: String?): AudioStatus = entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class DeliveryStatus {
    PENDING, DELIVERED, UNCONFIRMED, FAILED;
    companion object {
        fun fromRaw(raw: String?): DeliveryStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AlertEventType {
    ALERTE, MODIFICATION, ANNULATION, INFORMATION, FIN_INTERVENTION, AUDIO_ATTACHED, AUDIO_FAILED;
    companion object {
        fun fromRaw(raw: String?): AlertEventType = entries.firstOrNull { it.name == raw } ?: ALERTE
    }
}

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
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val phoneVerified: Boolean = false,
    val role: String = UserRole.PERSONNEL.name,
    val status: String = AccountStatus.PENDING_APPROVAL.name,
    val termsVersion: String = "MA-2026.1",
    val termsAcceptedAt: Timestamp? = null,
    val membershipUnitIds: List<String> = emptyList(),
    val subscriptionUnitIds: List<String> = emptyList(),
    val mandatoryUnitIds: List<String> = emptyList(),
    val currentDutyUnitId: String = "",
    val availabilityStatus: String = AvailabilityStatus.AVAILABLE.name,
    val canMultiUnit: Boolean = false,
    val canTargetUsers: Boolean = false,
    val canModifyAlerts: Boolean = false,
    val canCancelAlerts: Boolean = false,
    val directoryViewerUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val fullName: String get() = "$firstName $lastName".trim().ifEmpty { email }
    val userRole: UserRole get() = UserRole.fromRaw(role)
    val accountStatus: AccountStatus get() = AccountStatus.fromRaw(status)
    val availability: AvailabilityStatus get() = AvailabilityStatus.fromRaw(availabilityStatus)

    fun effectiveSubscribedUnitIds(): Set<String> =
        (subscriptionUnitIds + mandatoryUnitIds + listOfNotNull(currentDutyUnitId.takeIf { it.isNotBlank() })).toSet()
}

@Keep
@IgnoreExtraProperties
data class InterventionUnit(
    @DocumentId val id: String = "",
    val name: String = "",
    val code: String = "",
    val group: String = UnitGroup.FIRE_RESPONSE.name,
    val sortOrder: Int = 0,
    val active: Boolean = true,
    val archived: Boolean = false,
    val colorHex: String = "#D32F2F",
    val soundId: String = "snd_fire",
    val mandatory: Boolean = false,
    val authorizedUids: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val unitGroup: UnitGroup get() = UnitGroup.fromRaw(group)
}

@Keep
@IgnoreExtraProperties
data class SoundProfile(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val toneType: String = SoundToneType.SIREN_FIRE.name,
    val active: Boolean = true,
    val vibrationPattern: String = "0,400,200,400",
    val repeatCount: Int = 3,
    val authorizedUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val tone: SoundToneType get() = SoundToneType.fromRaw(toneType)
}

@Keep
@IgnoreExtraProperties
data class DutyAssignment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val unitId: String = "",
    val unitName: String = "",
    val shiftDate: String = "",
    val shiftWindow: String = ShiftWindow.DAY_08_20.name,
    val status: String = DutyStatus.PENDING.name,
    val assignedByUid: String = "",
    val viewerUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val windowEnum: ShiftWindow get() = ShiftWindow.fromRaw(shiftWindow)
    val dutyStatus: DutyStatus get() = DutyStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class DeviceHealth(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val platform: String = "ANDROID",
    val deviceModel: String = "",
    val appVersion: String = "1.0",
    val registrationStatus: String = "REGISTERED",
    val notificationStatus: String = "UNKNOWN",
    val tokenStatus: String = "ACTIVE",
    val lastError: String? = null,
    val lastActivityAt: Timestamp? = null,
    val viewerUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmergencyAlert(
    @DocumentId val id: String = "",
    val messageType: String = AlertMessageType.ALERTE.name,
    val testMode: Boolean = false,
    val primaryUnitId: String = "",
    val primaryUnitName: String = "",
    val primaryUnitColorHex: String = "#D32F2F",
    val soundId: String = "snd_fire",
    val targetUnitIds: List<String> = emptyList(),
    val targetedUserIds: List<String> = emptyList(),
    val authorizedUids: List<String> = emptyList(),
    val locationAddress: String = "",
    val locationLandmarks: String = "",
    val accessInstructions: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapLink: String = "",
    val additionalInstructions: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val lastModifiedByUid: String = "",
    val lastModifiedByName: String = "",
    val version: Int = 1,
    val audioStatus: String = AudioStatus.NONE.name,
    val audioDurationMs: Long = 0L,
    val audioTranscript: String? = null,
    val transcriptAutoGenerated: Boolean = false,
    val status: String = AlertStatus.ACTIVE.name,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val msgTypeEnum: AlertMessageType get() = AlertMessageType.fromRaw(messageType)
    val statusEnum: AlertStatus get() = AlertStatus.fromRaw(status)
    val audioStatusEnum: AudioStatus get() = AudioStatus.fromRaw(audioStatus)
}

@Keep
@IgnoreExtraProperties
data class AlertRecipient(
    @DocumentId val id: String = "",
    val alertId: String = "",
    val userId: String = "",
    val userName: String = "",
    val unitName: String = "",
    val targeted: Boolean = true,
    val sent: Boolean = true,
    val deliveryStatus: String = DeliveryStatus.PENDING.name,
    val acknowledged: Boolean = false,
    val acknowledgedAt: Timestamp? = null,
    val soundStopped: Boolean = false,
    val soundStoppedAt: Timestamp? = null,
    val responseDelaySeconds: Long? = null,
    val viewerUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val deliveryEnum: DeliveryStatus get() = DeliveryStatus.fromRaw(deliveryStatus)
}

@Keep
@IgnoreExtraProperties
data class AlertEvent(
    @DocumentId val id: String = "",
    val alertId: String = "",
    val eventType: String = AlertEventType.ALERTE.name,
    val actorUid: String = "",
    val actorName: String = "",
    val summary: String = "",
    val authorizedUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AudioAttachment(
    @DocumentId val id: String = "",
    val alertId: String = "",
    val createdByUid: String = "",
    val mimeType: String = "audio/mp4",
    val durationMs: Long = 0L,
    val byteSize: Long = 0L,
    val audioBase64: String = "",
    val uploadStatus: String = "ATTACHED",
    val retentionDays: Int = 30,
    val authorizedUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    val viewerUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemSettings(
    @DocumentId val id: String = "",
    val audioRetentionDays: Int = 30,
    val duplicateWindowSeconds: Int = 120,
    val termsVersion: String = "MA-2026.1",
    val privacyPolicyVersion: String = "MA-2026.1",
    val requireOtpVerification: Boolean = true,
    val authorizedUids: List<String> = emptyList(),
    val updatedByUid: String = "",
    val updatedAt: Timestamp? = null
)

fun serverTs(): Any = FieldValue.serverTimestamp()
