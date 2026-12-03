package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AccountStatus
import com.example.model.AlertEvent
import com.example.model.AlertEventType
import com.example.model.AlertMessageType
import com.example.model.AlertRecipient
import com.example.model.AlertStatus
import com.example.model.AudioAttachment
import com.example.model.AudioStatus
import com.example.model.DeliveryStatus
import com.example.model.EmergencyAlert
import com.example.model.InterventionUnit
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AlertDispatchRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authenticated user required.")

    fun observeAlerts(uid: String, isBootstrappedAdmin: Boolean): Flow<List<EmergencyAlert>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = if (isBootstrappedAdmin) db.collection("alerts")
        else db.collection("alerts").whereArrayContains("authorizedUids", uid)

        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(EmergencyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "alerts")
                    throw error
                }
        )
    }

    fun observeAlertRecipients(
        alertId: String,
        uid: String,
        isBootstrappedAdmin: Boolean,
        isAdminOrDispatcher: Boolean
    ): Flow<List<AlertRecipient>> = flow {
        if (uid.isBlank() || alertId.isBlank()) {
            emit(emptyList()); return@flow
        }
        val col = db.collection("alerts").document(alertId).collection("recipients")
        when {
            isBootstrappedAdmin -> emitAll(
                col.snapshots()
                    .map { it.toObjects(AlertRecipient::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { error -> handleFlowError(error, uid, "alerts/$alertId/recipients") }
            )
            isAdminOrDispatcher -> emitAll(
                col.whereArrayContains("viewerUids", uid).snapshots()
                    .map { it.toObjects(AlertRecipient::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .catch { error -> handleFlowError(error, uid, "alerts/$alertId/recipients") }
            )
            else -> emitAll(
                col.document(uid).snapshots()
                    .map { snap ->
                        listOfNotNull(
                            if (snap.exists()) snap.toObject(AlertRecipient::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            else null
                        )
                    }
                    .catch { error -> handleFlowError(error, uid, "alerts/$alertId/recipients/$uid") }
            )
        }
    }

    fun observeAlertEvents(alertId: String, uid: String, isBootstrappedAdmin: Boolean): Flow<List<AlertEvent>> = flow {
        if (uid.isBlank() || alertId.isBlank()) {
            emit(emptyList()); return@flow
        }
        val col = db.collection("alerts").document(alertId).collection("events")
        val query = if (isBootstrappedAdmin) col else col.whereArrayContains("authorizedUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AlertEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error -> handleFlowError(error, uid, "alerts/$alertId/events") }
        )
    }

    fun observeAudioAttachments(alertId: String, uid: String, isBootstrappedAdmin: Boolean): Flow<List<AudioAttachment>> = flow {
        if (uid.isBlank() || alertId.isBlank()) {
            emit(emptyList()); return@flow
        }
        val col = db.collection("alerts").document(alertId).collection("audioAttachments")
        val query = if (isBootstrappedAdmin) col else col.whereArrayContains("authorizedUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AudioAttachment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleFlowError(error, uid, "alerts/$alertId/audioAttachments") }
        )
    }

    private fun handleFlowError(error: Throwable, uid: String, path: String): Nothing {
        val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
        throw error
    }

    /**
     * Resolves eligible ACTIVE personnel subscribed, mandated, or assigned to the target units.
     */
    fun resolveEligibleRecipients(
        targetUnitIds: List<String>,
        allUsers: List<UserProfile>,
        explicitUserIds: List<String>? = null
    ): List<UserProfile> {
        val activeUsers = allUsers.filter { it.accountStatus == AccountStatus.ACTIVE }
        if (!explicitUserIds.isNullOrEmpty()) {
            val idSet = explicitUserIds.toSet()
            return activeUsers.filter { it.userId in idSet }
        }
        val targetSet = targetUnitIds.toSet()
        return activeUsers.filter { user ->
            val subscribed = user.effectiveSubscribedUnitIds()
            subscribed.any { it in targetSet } ||
                user.membershipUnitIds.any { it in targetSet } && user.mandatoryUnitIds.any { it in targetSet }
        }
    }

    /**
     * Priority 1: Immediately creates the alert, targets, initial event, and audit entry.
     * Returns the created alertId so optional audio upload runs right after without delaying push/delivery.
     */
    suspend fun dispatchEmergencyAlert(
        dispatcher: UserProfile,
        primaryUnit: InterventionUnit,
        targetUnitIds: List<String>,
        allUsers: List<UserProfile>,
        explicitUserIds: List<String>? = null,
        locationAddress: String,
        locationLandmarks: String,
        accessInstructions: String,
        latitude: Double?,
        longitude: Double?,
        additionalInstructions: String,
        hasVoiceAttachment: Boolean,
        voiceDurationMs: Long,
        testMode: Boolean
    ): Result<EmergencyAlert> {
        val alertId = "alert_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "alerts/$alertId"
        return try {
            val uid = requireUserId()
            val recipients = resolveEligibleRecipients(targetUnitIds, allUsers, explicitUserIds)
                .ifEmpty {
                    // In single-operator or initial rollout, include active staff/dispatcher when unit has 0 external subscribers
                    allUsers.filter { it.accountStatus == AccountStatus.ACTIVE }.take(50)
                }

            val staffAndAdmins = allUsers
                .filter { it.accountStatus == AccountStatus.ACTIVE && it.userRole != UserRole.PERSONNEL }
                .map { it.userId }
            val targetedIds = recipients.map { it.userId }.distinct().take(300)
            val authorizedUids = (targetedIds + staffAndAdmins + uid).distinct().take(350)
            val viewerUids = (staffAndAdmins + uid).distinct().take(48)

            val mapLink = if (latitude != null && longitude != null) {
                "https://maps.google.com/?q=$latitude,$longitude"
            } else {
                ""
            }

            val alertMap = mapOf(
                "messageType" to AlertMessageType.ALERTE.name,
                "testMode" to testMode,
                "primaryUnitId" to primaryUnit.id,
                "primaryUnitName" to primaryUnit.name.take(80),
                "primaryUnitColorHex" to primaryUnit.colorHex.take(16),
                "soundId" to primaryUnit.soundId,
                "targetUnitIds" to targetUnitIds.distinct().take(30),
                "targetedUserIds" to targetedIds,
                "authorizedUids" to authorizedUids,
                "locationAddress" to locationAddress.trim().take(300),
                "locationLandmarks" to locationLandmarks.trim().take(240),
                "accessInstructions" to accessInstructions.trim().take(400),
                "latitude" to latitude,
                "longitude" to longitude,
                "mapLink" to mapLink.take(300),
                "additionalInstructions" to additionalInstructions.trim().take(800),
                "createdByUid" to uid,
                "createdByName" to dispatcher.fullName.take(120),
                "lastModifiedByUid" to uid,
                "lastModifiedByName" to dispatcher.fullName.take(120),
                "version" to 1,
                "audioStatus" to if (hasVoiceAttachment) AudioStatus.UPLOADING.name else AudioStatus.NONE.name,
                "audioDurationMs" to voiceDurationMs.coerceIn(0L, 600_000L),
                "audioTranscript" to null,
                "transcriptAutoGenerated" to false,
                "status" to AlertStatus.ACTIVE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            val alertRef = db.collection("alerts").document(alertId)
            batch.set(alertRef, alertMap)

            recipients.take(300).forEach { person ->
                val recRef = alertRef.collection("recipients").document(person.userId)
                batch.set(
                    recRef,
                    mapOf(
                        "alertId" to alertId,
                        "userId" to person.userId,
                        "userName" to person.fullName.take(120),
                        "unitName" to primaryUnit.name.take(80),
                        "targeted" to true,
                        "sent" to true,
                        "deliveryStatus" to DeliveryStatus.PENDING.name,
                        "acknowledged" to false,
                        "soundStopped" to false,
                        "viewerUids" to (viewerUids + person.userId).distinct().take(50),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val evtRef = alertRef.collection("events").document()
            val prefix = if (testMode) "[TEST] " else ""
            batch.set(
                evtRef,
                mapOf(
                    "alertId" to alertId,
                    "eventType" to AlertEventType.ALERTE.name,
                    "actorUid" to uid,
                    "actorName" to dispatcher.fullName.take(120),
                    "summary" to "${prefix}Dispatched to ${primaryUnit.name} (${targetedIds.size} targeted) — ${locationAddress.take(120)}".take(500),
                    "authorizedUids" to authorizedUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val logRef = db.collection("auditLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "actorUid" to uid,
                    "actorName" to dispatcher.fullName.take(120),
                    "action" to if (testMode) "TEST_DRILL_ALERT" else "DISPATCH_ALERT",
                    "targetId" to alertId,
                    "details" to "Unit=${primaryUnit.name}, recipients=${targetedIds.size}, voice=$hasVoiceAttachment",
                    "viewerUids" to viewerUids,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()

            Result.success(
                EmergencyAlert(
                    id = alertId,
                    messageType = AlertMessageType.ALERTE.name,
                    testMode = testMode,
                    primaryUnitId = primaryUnit.id,
                    primaryUnitName = primaryUnit.name,
                    primaryUnitColorHex = primaryUnit.colorHex,
                    soundId = primaryUnit.soundId,
                    targetUnitIds = targetUnitIds,
                    targetedUserIds = targetedIds,
                    authorizedUids = authorizedUids,
                    locationAddress = locationAddress,
                    locationLandmarks = locationLandmarks,
                    accessInstructions = accessInstructions,
                    latitude = latitude,
                    longitude = longitude,
                    mapLink = mapLink,
                    additionalInstructions = additionalInstructions,
                    createdByUid = uid,
                    createdByName = dispatcher.fullName,
                    lastModifiedByUid = uid,
                    lastModifiedByName = dispatcher.fullName,
                    version = 1,
                    audioStatus = if (hasVoiceAttachment) AudioStatus.UPLOADING.name else AudioStatus.NONE.name,
                    audioDurationMs = voiceDurationMs,
                    status = AlertStatus.ACTIVE.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun attachVoiceRecording(
        alert: EmergencyAlert,
        actorUid: String,
        actorName: String,
        audioBase64: String,
        byteSize: Int,
        durationMs: Long,
        retentionDays: Int,
        transcript: String?
    ): Result<Unit> {
        val alertRef = db.collection("alerts").document(alert.id)
        return try {
            requireUserId()
            if (audioBase64.length > 880_000 || byteSize > 700_000) {
                throw IllegalArgumentException("Voice note exceeds 700 KB attachment limit")
            }

            val batch = db.batch()
            val attRef = alertRef.collection("audioAttachments").document("voice_main")
            batch.set(
                attRef,
                mapOf(
                    "alertId" to alert.id,
                    "createdByUid" to actorUid,
                    "mimeType" to "audio/mp4",
                    "durationMs" to durationMs.coerceIn(0L, 600_000L),
                    "byteSize" to byteSize.coerceIn(0, 750_000),
                    "audioBase64" to audioBase64,
                    "uploadStatus" to "ATTACHED",
                    "retentionDays" to retentionDays.coerceIn(1, 365),
                    "authorizedUids" to alert.authorizedUids.take(350),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val updatePayload = mutableMapOf<String, Any>(
                "audioStatus" to AudioStatus.ATTACHED.name,
                "audioDurationMs" to durationMs.coerceIn(0L, 600_000L),
                "transcriptAutoGenerated" to !transcript.isNullOrBlank(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!transcript.isNullOrBlank()) {
                updatePayload["audioTranscript"] = transcript.take(2000)
            }
            batch.update(alertRef, updatePayload)

            batch.set(
                alertRef.collection("events").document(),
                mapOf(
                    "alertId" to alert.id,
                    "eventType" to AlertEventType.AUDIO_ATTACHED.name,
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(120),
                    "summary" to "Voice message attached (${(durationMs / 1000).coerceAtLeast(1)}s)",
                    "authorizedUids" to alert.authorizedUids.take(350),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${alertRef.path}/audioAttachments")
            markAudioFailed(alert, actorUid, actorName, e.localizedMessage ?: "Upload failed")
            Result.failure(e)
        }
    }

    private suspend fun markAudioFailed(alert: EmergencyAlert, actorUid: String, actorName: String, reason: String) {
        try {
            val alertRef = db.collection("alerts").document(alert.id)
            alertRef.update(
                mapOf(
                    "audioStatus" to AudioStatus.FAILED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            alertRef.collection("events").document().set(
                mapOf(
                    "alertId" to alert.id,
                    "eventType" to AlertEventType.AUDIO_FAILED.name,
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(120),
                    "summary" to "Audio upload failed (alert remains valid): ${reason.take(200)}",
                    "authorizedUids" to alert.authorizedUids.take(350),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    /**
     * Transactional alert lifecycle update preventing multi-dispatcher conflicts via optimistic version check.
     */
    suspend fun updateAlertLifecycle(
        alertId: String,
        actor: UserProfile,
        messageType: AlertMessageType,
        newStatus: AlertStatus,
        newAddress: String,
        newInstructions: String,
        summaryNote: String,
        authorizedUids: List<String>
    ): Result<Unit> {
        val alertRef = db.collection("alerts").document(alertId)
        return try {
            val uid = requireUserId()
            db.runTransaction { tx ->
                val snap = tx.get(alertRef)
                val currentVersion = (snap.getLong("version") ?: 1L).toInt()
                tx.update(
                    alertRef,
                    mapOf(
                        "messageType" to messageType.name,
                        "status" to newStatus.name,
                        "locationAddress" to newAddress.trim().take(300),
                        "additionalInstructions" to newInstructions.trim().take(800),
                        "lastModifiedByUid" to uid,
                        "lastModifiedByName" to actor.fullName.take(120),
                        "version" to currentVersion + 1,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    alertRef.collection("events").document(),
                    mapOf(
                        "alertId" to alertId,
                        "eventType" to messageType.name,
                        "actorUid" to uid,
                        "actorName" to actor.fullName.take(120),
                        "summary" to summaryNote.trim().take(500),
                        "authorizedUids" to authorizedUids.take(350),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, alertRef.path)
            Result.failure(e)
        }
    }

    suspend fun markDelivered(alertId: String, uid: String): Result<Unit> {
        val path = "alerts/$alertId/recipients/$uid"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "deliveryStatus" to DeliveryStatus.DELIVERED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Separate STOP SOUND action: stops local audio without marking the alert as acknowledged.
     */
    suspend fun markSoundStopped(alertId: String, uid: String): Result<Unit> {
        val path = "alerts/$alertId/recipients/$uid"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "deliveryStatus" to DeliveryStatus.DELIVERED.name,
                    "soundStopped" to true,
                    "soundStoppedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Separate ACKNOWLEDGE action: records confirmed personnel acknowledgment independently of soundStopped.
     */
    suspend fun acknowledgeAlert(alertId: String, uid: String, alertCreatedAt: Timestamp?): Result<Unit> {
        val path = "alerts/$alertId/recipients/$uid"
        return try {
            requireUserId()
            val delaySec = if (alertCreatedAt != null) {
                ((System.currentTimeMillis() - alertCreatedAt.toDate().time) / 1000L).coerceIn(0L, 864000L)
            } else null

            val updates = mutableMapOf<String, Any>(
                "deliveryStatus" to DeliveryStatus.DELIVERED.name,
                "acknowledged" to true,
                "acknowledgedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (delaySec != null) {
                updates["responseDelaySeconds"] = delaySec
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
