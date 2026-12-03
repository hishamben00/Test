package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertDispatchRepository
import com.example.data.AuthAndUserRepository
import com.example.data.OperationsRepository
import com.example.model.AccountStatus
import com.example.model.AlertEvent
import com.example.model.AlertMessageType
import com.example.model.AlertRecipient
import com.example.model.AlertStatus
import com.example.model.AudioAttachment
import com.example.model.AuditLog
import com.example.model.AvailabilityStatus
import com.example.model.DeviceHealth
import com.example.model.DutyAssignment
import com.example.model.DutyStatus
import com.example.model.EmergencyAlert
import com.example.model.InterventionUnit
import com.example.model.ShiftWindow
import com.example.model.SoundProfile
import com.example.model.SoundToneType
import com.example.model.SystemSettings
import com.example.model.UiState
import com.example.model.UnitGroup
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.service.AlertSoundPlayer
import com.example.service.AlertSoundService
import com.example.service.GeminiTranscriptionService
import com.example.service.NotificationHelper
import com.example.service.RecordedVoiceNote
import com.example.service.VoiceAudioManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WorkspaceMode {
    PERSONNEL,
    DISPATCHER,
    ADMIN
}

data class PendingAudioRetry(
    val alert: EmergencyAlert,
    val note: RecordedVoiceNote,
    val useAiTranscription: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class SmartPagerViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val userRepo: AuthAndUserRepository,
    private val opsRepo: OperationsRepository,
    private val alertRepo: AlertDispatchRepository,
    val audioManager: VoiceAudioManager = VoiceAudioManager(appContext),
    private val transcriptionService: GeminiTranscriptionService = GeminiTranscriptionService()
) : ViewModel() {

    private val isBootstrappedAdmin = userRepo.isCurrentBootstrappedAdmin()

    private val _selectedWorkspace = MutableStateFlow<WorkspaceMode?>(null)
    val selectedWorkspace: StateFlow<WorkspaceMode?> = _selectedWorkspace.asStateFlow()

    private val _testModeActive = MutableStateFlow(false)
    val testModeActive: StateFlow<Boolean> = _testModeActive.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isOnline = MutableStateFlow(checkNetworkOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _clockText = MutableStateFlow(formatClockNow())
    val clockText: StateFlow<String> = _clockText.asStateFlow()

    private val _selectedAlertId = MutableStateFlow<String?>(null)
    val selectedAlertId: StateFlow<String?> = _selectedAlertId.asStateFlow()

    private val _pendingAudioRetry = MutableStateFlow<PendingAudioRetry?>(null)
    val pendingAudioRetry: StateFlow<PendingAudioRetry?> = _pendingAudioRetry.asStateFlow()

    private val _aiTranscribing = MutableStateFlow(false)
    val aiTranscribing: StateFlow<Boolean> = _aiTranscribing.asStateFlow()

    private val seenIncomingAlertIds = mutableSetOf<String>()
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    val currentUserState: StateFlow<UiState<UserProfile?>> = userRepo.observeCurrentUser(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile -> UiState.Success(profile) }
        .catch { error -> emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load profile"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val activeProfileFlow = currentUserState.map { (it as? UiState.Success)?.data }

    val unitsState: StateFlow<UiState<List<InterventionUnit>>> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                opsRepo.observeUnits(currentUserId, isBootstrappedAdmin)
                    .map<List<InterventionUnit>, UiState<List<InterventionUnit>>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(unwrapFirestoreMessage(it, "Failed to load units"))) }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val soundProfiles: StateFlow<List<SoundProfile>> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                opsRepo.observeSoundProfiles(currentUserId, isBootstrappedAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val systemSettings: StateFlow<SystemSettings> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                opsRepo.observeSystemSettings(currentUserId, isBootstrappedAdmin)
                    .catch { emit(SystemSettings()) }
            } else flowOf(SystemSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SystemSettings())

    val directoryUsers: StateFlow<List<UserProfile>> = activeProfileFlow
        .flatMapLatest { profile ->
            val canViewDir = profile != null &&
                profile.accountStatus == AccountStatus.ACTIVE &&
                profile.userRole != UserRole.PERSONNEL
            if (canViewDir) {
                userRepo.observeDirectoryUsers(currentUserId, isBootstrappedAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val alertsState: StateFlow<UiState<List<EmergencyAlert>>> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                alertRepo.observeAlerts(currentUserId, isBootstrappedAdmin)
                    .map<List<EmergencyAlert>, UiState<List<EmergencyAlert>>> { UiState.Success(it) }
                    .catch { emit(UiState.Error(unwrapFirestoreMessage(it, "Failed to load alerts"))) }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val dutyAssignments: StateFlow<List<DutyAssignment>> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                opsRepo.observeDutyAssignments(
                    currentUserId,
                    isBootstrappedAdmin,
                    profile.userRole != UserRole.PERSONNEL
                ).catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val devicesHealth: StateFlow<List<DeviceHealth>> = activeProfileFlow
        .flatMapLatest { profile ->
            if (profile != null) {
                val isAdmin = profile.userRole == UserRole.ADMIN || profile.userRole == UserRole.SUPER_ADMIN
                opsRepo.observeDevices(currentUserId, isBootstrappedAdmin, isAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLog>> = activeProfileFlow
        .flatMapLatest { profile ->
            val isAdmin = profile != null &&
                profile.accountStatus == AccountStatus.ACTIVE &&
                (profile.userRole == UserRole.ADMIN || profile.userRole == UserRole.SUPER_ADMIN)
            if (isAdmin) {
                opsRepo.observeAuditLogs(currentUserId, isBootstrappedAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedAlertRecipients: StateFlow<List<AlertRecipient>> = combine(
        _selectedAlertId,
        activeProfileFlow
    ) { alertId, profile -> alertId to profile }
        .flatMapLatest { (alertId, profile) ->
            if (!alertId.isNullOrBlank() && profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                alertRepo.observeAlertRecipients(
                    alertId = alertId,
                    uid = currentUserId,
                    isBootstrappedAdmin = isBootstrappedAdmin,
                    isAdminOrDispatcher = profile.userRole != UserRole.PERSONNEL
                ).catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedAlertEvents: StateFlow<List<AlertEvent>> = combine(
        _selectedAlertId,
        activeProfileFlow
    ) { alertId, profile -> alertId to profile }
        .flatMapLatest { (alertId, profile) ->
            if (!alertId.isNullOrBlank() && profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                alertRepo.observeAlertEvents(alertId, currentUserId, isBootstrappedAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedAlertAudio: StateFlow<List<AudioAttachment>> = combine(
        _selectedAlertId,
        activeProfileFlow
    ) { alertId, profile -> alertId to profile }
        .flatMapLatest { (alertId, profile) ->
            if (!alertId.isNullOrBlank() && profile != null && profile.accountStatus == AccountStatus.ACTIVE) {
                alertRepo.observeAudioAttachments(alertId, currentUserId, isBootstrappedAdmin)
                    .catch { emit(emptyList()) }
            } else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        startClockTicker()
        registerNetworkMonitor()
        observeBootstrapAndDeviceHeartbeat()
        observeIncomingAlertsForLocalAlarm()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                _clockText.value = formatClockNow()
                delay(15_000L)
            }
        }
    }

    private fun registerNetworkMonitor() {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { _isOnline.value = true }
                override fun onLost(network: Network) { _isOnline.value = checkNetworkOnline() }
            }
            connectivityCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (e: Exception) {
            Log.w(TAG, "Network callback unavailable: ${e.message}")
        }
    }

    private fun checkNetworkOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun observeBootstrapAndDeviceHeartbeat() {
        viewModelScope.launch {
            var bootstrapped = false
            activeProfileFlow.collect { profile ->
                if (profile != null) {
                    if (_selectedWorkspace.value == null) {
                        _selectedWorkspace.value = when (profile.userRole) {
                            UserRole.SUPER_ADMIN, UserRole.ADMIN -> WorkspaceMode.ADMIN
                            UserRole.DISPATCHER -> WorkspaceMode.DISPATCHER
                            UserRole.PERSONNEL -> WorkspaceMode.PERSONNEL
                        }
                    }
                    if (!bootstrapped && isBootstrappedAdmin) {
                        bootstrapped = true
                        userRepo.ensureBootstrappedAdminSetup()
                    }
                    val adminIds = directoryUsers.value
                        .filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }
                        .map { it.userId }
                    opsRepo.reportDeviceHealth(appContext, currentUserId, profile.fullName, adminIds)
                }
            }
        }
    }

    private fun observeIncomingAlertsForLocalAlarm() {
        viewModelScope.launch {
            combine(alertsState, activeProfileFlow, unitsState, soundProfiles) { aState, profile, uState, sounds ->
                Quad(aState, profile, uState, sounds)
            }.collect { (aState, profile, uState, sounds) ->
                val alerts = (aState as? UiState.Success)?.data ?: return@collect
                if (profile == null || profile.accountStatus != AccountStatus.ACTIVE) return@collect
                val units = (uState as? UiState.Success)?.data ?: emptyList()

                if (seenIncomingAlertIds.isEmpty()) {
                    // Seed already-known historical alerts on initial attach unless very recent (<20s)
                    val now = System.currentTimeMillis()
                    alerts.forEach { alert ->
                        val ageMs = now - (alert.createdAt?.toDate()?.time ?: 0L)
                        if (ageMs > 20_000L) {
                            seenIncomingAlertIds.add(alert.id)
                        }
                    }
                }

                val freshTargeted = alerts.firstOrNull { alert ->
                    alert.id !in seenIncomingAlertIds &&
                        alert.statusEnum == AlertStatus.ACTIVE &&
                        currentUserId in alert.targetedUserIds &&
                        alert.createdByUid != currentUserId
                }

                if (freshTargeted != null) {
                    seenIncomingAlertIds.add(freshTargeted.id)
                    val unit = units.firstOrNull { it.id == freshTargeted.primaryUnitId }
                    val sound = sounds.firstOrNull { it.id == freshTargeted.soundId }
                    NotificationHelper.postEmergencyNotification(
                        context = appContext,
                        alert = freshTargeted,
                        unitGroup = unit?.unitGroup ?: UnitGroup.FIRE_RESPONSE
                    )
                    if (sound == null || sound.active) {
                        AlertSoundService.startAlertAlarm(
                            context = appContext,
                            alertId = freshTargeted.id,
                            title = if (freshTargeted.testMode) "TEST — ${freshTargeted.primaryUnitName}" else "${freshTargeted.messageType} • ${freshTargeted.primaryUnitName}",
                            toneType = if (freshTargeted.testMode) SoundToneType.TEST_TONE else (sound?.tone ?: SoundToneType.SIREN_FIRE),
                            repeatCount = sound?.repeatCount ?: 3
                        )
                    }
                    alertRepo.markDelivered(freshTargeted.id, currentUserId)
                    _selectedAlertId.value = freshTargeted.id
                }
            }
        }
    }

    fun selectWorkspace(mode: WorkspaceMode) {
        _selectedWorkspace.value = mode
    }

    fun setTestMode(enabled: Boolean) {
        _testModeActive.value = enabled
    }

    fun selectAlert(alertId: String?) {
        _selectedAlertId.value = alertId
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun registerProfile(
        firstName: String,
        lastName: String,
        phone: String,
        otpVerified: Boolean,
        termsVersion: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userRepo.registerUser(firstName, lastName, phone, otpVerified, termsVersion)
            _isBusy.value = false
            res.onFailure { _statusMessage.value = it.localizedMessage ?: "Registration failed" }
        }
    }

    fun findRecentDuplicateAlert(unitId: String): EmergencyAlert? {
        val alerts = (alertsState.value as? UiState.Success)?.data ?: return null
        val windowMs = systemSettings.value.duplicateWindowSeconds * 1000L
        val now = System.currentTimeMillis()
        return alerts.firstOrNull { alert ->
            alert.statusEnum != AlertStatus.COMPLETED &&
                alert.statusEnum != AlertStatus.CANCELLED &&
                (alert.primaryUnitId == unitId || unitId in alert.targetUnitIds) &&
                (now - (alert.createdAt?.toDate()?.time ?: 0L)) <= windowMs
        }
    }

    fun dispatchAlert(
        primaryUnit: InterventionUnit,
        targetUnitIds: List<String>,
        explicitUserIds: List<String>?,
        locationAddress: String,
        locationLandmarks: String,
        accessInstructions: String,
        latitude: Double?,
        longitude: Double?,
        additionalInstructions: String,
        recordedVoice: RecordedVoiceNote?,
        useAiTranscription: Boolean,
        overrideTestMode: Boolean? = null
    ) {
        val dispatcher = (currentUserState.value as? UiState.Success)?.data ?: return
        val effectiveTestMode = overrideTestMode ?: _testModeActive.value
        viewModelScope.launch {
            _isBusy.value = true
            val res = alertRepo.dispatchEmergencyAlert(
                dispatcher = dispatcher,
                primaryUnit = primaryUnit,
                targetUnitIds = targetUnitIds,
                allUsers = directoryUsers.value.ifEmpty { listOf(dispatcher) },
                explicitUserIds = explicitUserIds,
                locationAddress = locationAddress,
                locationLandmarks = locationLandmarks,
                accessInstructions = accessInstructions,
                latitude = latitude,
                longitude = longitude,
                additionalInstructions = additionalInstructions,
                hasVoiceAttachment = recordedVoice != null,
                voiceDurationMs = recordedVoice?.durationMs ?: 0L,
                testMode = effectiveTestMode
            )
            _isBusy.value = false

            res.onSuccess { createdAlert ->
                seenIncomingAlertIds.add(createdAlert.id)
                _selectedAlertId.value = createdAlert.id
                _statusMessage.value = if (effectiveTestMode) {
                    "TEST alert dispatched (${createdAlert.targetedUserIds.size} recipients)"
                } else {
                    "Alert dispatched immediately (${createdAlert.targetedUserIds.size} targeted)"
                }
                if (effectiveTestMode) {
                    NotificationHelper.postEmergencyNotification(appContext, createdAlert, primaryUnit.unitGroup)
                }

                // Priority 2: Upload audio + optional Gemini transcription asynchronously AFTER push/alert creation
                if (recordedVoice != null) {
                    uploadAndTranscribeVoice(createdAlert, dispatcher, recordedVoice, useAiTranscription)
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Dispatch failed"
            }
        }
    }

    private fun uploadAndTranscribeVoice(
        alert: EmergencyAlert,
        actor: UserProfile,
        note: RecordedVoiceNote,
        useAiTranscription: Boolean
    ) {
        viewModelScope.launch {
            var transcript: String? = null
            if (useAiTranscription) {
                _aiTranscribing.value = true
                transcriptionService.transcribeVoiceDispatch(note.bytes)
                    .onSuccess { transcript = it }
                    .onFailure { Log.w(TAG, "Optional AI transcription failed: ${it.message}") }
                _aiTranscribing.value = false
            }

            val uploadRes = alertRepo.attachVoiceRecording(
                alert = alert,
                actorUid = currentUserId,
                actorName = actor.fullName,
                audioBase64 = note.base64,
                byteSize = note.bytes.size,
                durationMs = note.durationMs,
                retentionDays = systemSettings.value.audioRetentionDays,
                transcript = transcript
            )
            uploadRes.onSuccess {
                _pendingAudioRetry.value = null
                note.file.delete()
            }.onFailure { err ->
                _pendingAudioRetry.value = PendingAudioRetry(alert, note, useAiTranscription)
                _statusMessage.value = "Audio upload failed (alert remains active): ${err.localizedMessage}"
            }
        }
    }

    fun retryPendingAudioUpload() {
        val retry = _pendingAudioRetry.value ?: return
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        uploadAndTranscribeVoice(retry.alert, actor, retry.note, retry.useAiTranscription)
    }

    fun updateAlertLifecycle(
        alert: EmergencyAlert,
        messageType: AlertMessageType,
        newStatus: AlertStatus,
        newAddress: String,
        newInstructions: String,
        summaryNote: String
    ) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = alertRepo.updateAlertLifecycle(
                alertId = alert.id,
                actor = actor,
                messageType = messageType,
                newStatus = newStatus,
                newAddress = newAddress,
                newInstructions = newInstructions,
                summaryNote = summaryNote,
                authorizedUids = alert.authorizedUids
            )
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = "Alert updated (${messageType.name})" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Conflict or update error" }
        }
    }

    fun stopAlertSound(alertId: String) {
        AlertSoundService.stopAlertAlarm(appContext)
        viewModelScope.launch {
            alertRepo.markSoundStopped(alertId, currentUserId)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun acknowledgeAlert(alert: EmergencyAlert) {
        viewModelScope.launch {
            alertRepo.acknowledgeAlert(alert.id, currentUserId, alert.createdAt)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun previewSound(toneType: SoundToneType) {
        AlertSoundPlayer.playAlertSound(appContext, "preview_${toneType.name}", toneType, repeatCount = 1)
    }

    fun updatePersonalSubscriptions(subIds: List<String>, availability: AvailabilityStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            userRepo.updatePersonalSubscriptionsAndAvailability(currentUserId, subIds, availability)
                .onSuccess { _statusMessage.value = "Subscriptions & availability saved" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update" }
            _isBusy.value = false
        }
    }

    fun requestAvailabilityShift(unit: InterventionUnit, shiftDate: String, shiftWindow: ShiftWindow) {
        val profile = (currentUserState.value as? UiState.Success)?.data ?: return
        val adminIds = directoryUsers.value
            .filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }
            .map { it.userId }
        viewModelScope.launch {
            _isBusy.value = true
            opsRepo.submitDutyOrAvailability(
                actorUid = currentUserId,
                targetUid = currentUserId,
                targetName = profile.fullName,
                unitId = unit.id,
                unitName = unit.name,
                shiftDate = shiftDate,
                shiftWindow = shiftWindow,
                status = DutyStatus.PENDING,
                viewerUids = adminIds
            ).onSuccess { _statusMessage.value = "Shift availability request submitted" }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun adminSaveUser(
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
    ) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val staffIds = directoryUsers.value
            .filter { it.userRole != UserRole.PERSONNEL }
            .map { it.userId }
        viewModelScope.launch {
            _isBusy.value = true
            userRepo.adminUpdateUser(
                actorUid = currentUserId,
                actorName = actor.fullName,
                target = target,
                newFirstName = firstName,
                newLastName = lastName,
                newPhone = phone,
                newRole = role,
                newStatus = status,
                membershipUnitIds = memberships,
                mandatoryUnitIds = mandatoryUnits,
                currentDutyUnitId = dutyUnitId,
                canMultiUnit = canMultiUnit,
                canTargetUsers = canTargetUsers,
                canModifyAlerts = canModifyAlerts,
                canCancelAlerts = canCancelAlerts,
                allAdminAndDispatcherUids = staffIds
            ).onSuccess { _statusMessage.value = "Updated ${target.fullName}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun adminDeleteUser(targetUid: String) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val adminIds = directoryUsers.value
            .filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }
            .map { it.userId }
        viewModelScope.launch {
            _isBusy.value = true
            userRepo.adminDeleteUser(currentUserId, actor.fullName, targetUid, adminIds)
                .onSuccess { _statusMessage.value = "Account deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun adminSaveUnit(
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
    ) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val activeUserIds = directoryUsers.value.filter { it.accountStatus == AccountStatus.ACTIVE }.map { it.userId }
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            _isBusy.value = true
            opsRepo.saveUnit(
                actorUid = currentUserId,
                actorName = actor.fullName,
                unitId = unitId,
                name = name,
                code = code,
                group = group,
                sortOrder = sortOrder,
                active = active,
                archived = archived,
                colorHex = colorHex,
                soundId = soundId,
                mandatory = mandatory,
                authorizedUids = activeUserIds,
                adminUids = adminIds
            ).onSuccess { _statusMessage.value = "Unit saved" }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun adminDeleteUnit(unitId: String) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            opsRepo.deleteUnit(currentUserId, actor.fullName, unitId, adminIds)
                .onSuccess { _statusMessage.value = "Unit deleted" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun adminCreateSound(name: String, description: String, toneType: SoundToneType, repeatCount: Int) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val activeUserIds = directoryUsers.value.filter { it.accountStatus == AccountStatus.ACTIVE }.map { it.userId }
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            opsRepo.createSoundProfile(currentUserId, actor.fullName, name, description, toneType, repeatCount, activeUserIds, adminIds)
                .onSuccess { _statusMessage.value = "Sound profile added" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun adminAssignDuty(target: UserProfile, unit: InterventionUnit, shiftDate: String, window: ShiftWindow) {
        val staffIds = directoryUsers.value.filter { it.userRole != UserRole.PERSONNEL }.map { it.userId }
        viewModelScope.launch {
            opsRepo.submitDutyOrAvailability(
                actorUid = currentUserId,
                targetUid = target.userId,
                targetName = target.fullName,
                unitId = unit.id,
                unitName = unit.name,
                shiftDate = shiftDate,
                shiftWindow = window,
                status = DutyStatus.ACTIVE,
                viewerUids = staffIds
            ).onSuccess { _statusMessage.value = "Duty assigned to ${target.fullName}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun adminReviewDuty(assignment: DutyAssignment, status: DutyStatus) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            opsRepo.reviewDutyAssignment(currentUserId, actor.fullName, assignment, status, adminIds)
                .onSuccess { _statusMessage.value = "Duty ${status.name}" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun adminUpdateSettings(retentionDays: Int, dupWindowSec: Int, requireOtp: Boolean) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        val activeUserIds = directoryUsers.value.filter { it.accountStatus == AccountStatus.ACTIVE }.map { it.userId }
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            opsRepo.updateSystemSettings(
                actorUid = currentUserId,
                actorName = actor.fullName,
                audioRetentionDays = retentionDays,
                duplicateWindowSeconds = dupWindowSec,
                requireOtpVerification = requireOtp,
                authorizedUids = activeUserIds,
                adminUids = adminIds
            ).onSuccess { _statusMessage.value = "Operational settings saved" }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun refreshDeviceHealth() {
        val profile = (currentUserState.value as? UiState.Success)?.data ?: return
        val adminIds = directoryUsers.value.filter { it.userRole == UserRole.ADMIN || it.userRole == UserRole.SUPER_ADMIN }.map { it.userId }
        viewModelScope.launch {
            opsRepo.reportDeviceHealth(appContext, currentUserId, profile.fullName, adminIds)
                .onSuccess { _statusMessage.value = "Device health heartbeat synced" }
        }
    }

    fun runComprehensiveTestDrill(unit: InterventionUnit) {
        val actor = (currentUserState.value as? UiState.Success)?.data ?: return
        dispatchAlert(
            primaryUnit = unit,
            targetUnitIds = listOf(unit.id),
            explicitUserIds = listOf(currentUserId),
            locationAddress = "TEST DRILL — Station Command Yard",
            locationLandmarks = "Training Tower B",
            accessInstructions = "Drill verification only — do not mobilize vehicles",
            latitude = 34.0331,
            longitude = -5.0003,
            additionalInstructions = "Automated Test Mode verification for push, sound (${unit.soundId}), acknowledgment, and device health.",
            recordedVoice = null,
            useAiTranscription = false,
            overrideTestMode = true
        )
        AlertSoundService.startAlertAlarm(
            context = appContext,
            alertId = "test_drill_${System.currentTimeMillis()}",
            title = "TEST — NOT A REAL EMERGENCY [${unit.name}]",
            toneType = SoundToneType.TEST_TONE,
            repeatCount = 1
        )
        viewModelScope.launch {
            opsRepo.writeAuditLog(
                actorUid = currentUserId,
                actorName = actor.fullName,
                action = "TEST_DRILL_EXECUTED",
                targetId = unit.id,
                details = "Test notification, sound, and device health drill executed",
                viewerUids = listOf(currentUserId)
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioManager.release()
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            connectivityCallback?.let { cm?.unregisterNetworkCallback(it) }
        } catch (_: Exception) {
        }
    }

    private fun unwrapFirestoreMessage(error: Throwable, fallback: String): String {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        return fsErr?.message ?: error.localizedMessage ?: fallback
    }

    private fun formatClockNow(): String =
        SimpleDateFormat("EEE dd MMM • HH:mm", Locale.getDefault()).format(Date())

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        private const val TAG = "SmartPagerVM"
    }
}
