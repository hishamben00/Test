package com.example.data

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AuditLog
import com.example.model.DeviceHealth
import com.example.model.DutyAssignment
import com.example.model.DutyStatus
import com.example.model.InterventionUnit
import com.example.model.ShiftWindow
import com.example.model.SoundProfile
import com.example.model.SoundToneType
import com.example.model.SystemSettings
import com.example.model.UnitGroup
import com.example.service.NotificationHelper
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

class OperationsRepository(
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

    fun observeUnits(uid: String, isBootstrappedAdmin: Boolean): Flow<List<InterventionUnit>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = if (isBootstrappedAdmin) db.collection("units")
        else db.collection("units").whereArrayContains("authorizedUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(InterventionUnit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "units")
                    throw error
                }
        )
    }

    fun observeSoundProfiles(uid: String, isBootstrappedAdmin: Boolean): Flow<List<SoundProfile>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = if (isBootstrappedAdmin) db.collection("soundProfiles")
        else db.collection("soundProfiles").whereArrayContains("authorizedUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(SoundProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "soundProfiles")
                    throw error
                }
        )
    }

    fun observeDutyAssignments(
        uid: String,
        isBootstrappedAdmin: Boolean,
        isAdminOrDispatcher: Boolean
    ): Flow<List<DutyAssignment>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = when {
            isBootstrappedAdmin -> db.collection("dutyAssignments")
            isAdminOrDispatcher -> db.collection("dutyAssignments").whereArrayContains("viewerUids", uid)
            else -> db.collection("dutyAssignments").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(DutyAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "dutyAssignments")
                    throw error
                }
        )
    }

    fun observeDevices(
        uid: String,
        isBootstrappedAdmin: Boolean,
        isAdmin: Boolean
    ): Flow<List<DeviceHealth>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = when {
            isBootstrappedAdmin -> db.collection("devices")
            isAdmin -> db.collection("devices").whereArrayContains("viewerUids", uid)
            else -> db.collection("devices").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(DeviceHealth::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActivityAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "devices")
                    throw error
                }
        )
    }

    fun observeAuditLogs(uid: String, isBootstrappedAdmin: Boolean): Flow<List<AuditLog>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        val query = if (isBootstrappedAdmin) db.collection("auditLogs")
        else db.collection("auditLogs").whereArrayContains("viewerUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "auditLogs")
                    throw error
                }
        )
    }

    fun observeSystemSettings(uid: String, isBootstrappedAdmin: Boolean): Flow<SystemSettings> = flow {
        if (uid.isBlank()) {
            emit(SystemSettings()); return@flow
        }
        val query = if (isBootstrappedAdmin) db.collection("systemSettings")
        else db.collection("systemSettings").whereArrayContains("authorizedUids", uid)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull() ?: SystemSettings()
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "systemSettings")
                    throw error
                }
        )
    }

    suspend fun saveUnit(
        actorUid: String,
        actorName: String,
        unitId: String?,
        name: String,
        code: String,
        group: UnitGroup,
        sortOrder: Int,
        active: Boolean,
        archived: Boolean,
        colorHex: String,
        soundId: String,
        mandatory: Boolean,
        authorizedUids: List<String>,
        adminUids: List<String>
    ): Result<Unit> {
        val docRef = if (unitId.isNullOrBlank()) db.collection("units").document() else db.collection("units").document(unitId)
        return try {
            requireUserId()
            val allAuth = (authorizedUids + actorUid).distinct().take(500)
            if (unitId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "name" to name.trim().take(80),
                        "code" to code.trim().take(24),
                        "group" to group.name,
                        "sortOrder" to sortOrder.coerceIn(0, 1000),
                        "active" to active,
                        "archived" to archived,
                        "colorHex" to colorHex.take(16),
                        "soundId" to soundId.take(128),
                        "mandatory" to mandatory,
                        "authorizedUids" to allAuth,
                        "createdByUid" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name.trim().take(80),
                        "code" to code.trim().take(24),
                        "group" to group.name,
                        "sortOrder" to sortOrder.coerceIn(0, 1000),
                        "active" to active,
                        "archived" to archived,
                        "colorHex" to colorHex.take(16),
                        "soundId" to soundId.take(128),
                        "mandatory" to mandatory,
                        "authorizedUids" to allAuth,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog(
                actorUid = actorUid,
                actorName = actorName,
                action = if (unitId.isNullOrBlank()) "CREATE_UNIT" else "UPDATE_UNIT",
                targetId = docRef.id,
                details = "Unit=$name ($code), active=$active, sound=$soundId",
                viewerUids = adminUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteUnit(actorUid: String, actorName: String, unitId: String, adminUids: List<String>): Result<Unit> {
        val path = "units/$unitId"
        return try {
            requireUserId()
            db.collection("units").document(unitId).delete().await()
            writeAuditLog(actorUid, actorName, "DELETE_UNIT", unitId, "Unit deleted", adminUids)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createSoundProfile(
        actorUid: String,
        actorName: String,
        name: String,
        description: String,
        toneType: SoundToneType,
        repeatCount: Int,
        authorizedUids: List<String>,
        adminUids: List<String>
    ): Result<Unit> {
        val docRef = db.collection("soundProfiles").document()
        return try {
            requireUserId()
            docRef.set(
                mapOf(
                    "name" to name.trim().take(80),
                    "description" to description.trim().take(240),
                    "toneType" to toneType.name,
                    "active" to true,
                    "vibrationPattern" to "0,350,150,350",
                    "repeatCount" to repeatCount.coerceIn(1, 20),
                    "authorizedUids" to (authorizedUids + actorUid).distinct().take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(actorUid, actorName, "CREATE_SOUND", docRef.id, "Sound=$name (${toneType.name})", adminUids)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitDutyOrAvailability(
        actorUid: String,
        targetUid: String,
        targetName: String,
        unitId: String,
        unitName: String,
        shiftDate: String,
        shiftWindow: ShiftWindow,
        status: DutyStatus,
        viewerUids: List<String>
    ): Result<Unit> {
        val docRef = db.collection("dutyAssignments").document()
        return try {
            requireUserId()
            docRef.set(
                mapOf(
                    "userId" to targetUid,
                    "userName" to targetName.take(120),
                    "unitId" to unitId,
                    "unitName" to unitName.take(80),
                    "shiftDate" to shiftDate.take(20),
                    "shiftWindow" to shiftWindow.name,
                    "status" to status.name,
                    "assignedByUid" to actorUid,
                    "viewerUids" to (viewerUids + targetUid + actorUid).distinct().take(50),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewDutyAssignment(
        actorUid: String,
        actorName: String,
        assignment: DutyAssignment,
        newStatus: DutyStatus,
        adminUids: List<String>
    ): Result<Unit> {
        val path = "dutyAssignments/${assignment.id}"
        return try {
            requireUserId()
            db.collection("dutyAssignments").document(assignment.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "assignedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (newStatus == DutyStatus.APPROVED || newStatus == DutyStatus.ACTIVE) {
                db.collection("users").document(assignment.userId).update(
                    mapOf(
                        "currentDutyUnitId" to assignment.unitId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog(actorUid, actorName, "REVIEW_DUTY", assignment.id, "${assignment.userName} -> ${newStatus.name}", adminUids)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportDeviceHealth(
        context: Context,
        uid: String,
        userName: String,
        adminUids: List<String>,
        lastError: String? = null
    ): Result<Unit> {
        val deviceId = "android_$uid"
        val path = "devices/$deviceId"
        return try {
            requireUserId()
            val notifStatus = NotificationHelper.getNotificationPermissionStatus(context)
            val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(100)
            val docRef = db.collection("devices").document(deviceId)
            val existing = docRef.get().await()
            val viewers = (adminUids + uid).distinct().take(50)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "userName" to userName.take(120),
                    "platform" to "ANDROID",
                    "deviceModel" to model,
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "registrationStatus" to "REGISTERED",
                    "notificationStatus" to notifStatus,
                    "tokenStatus" to "ACTIVE",
                    "lastError" to lastError?.take(300),
                    "lastActivityAt" to FieldValue.serverTimestamp(),
                    "viewerUids" to viewers,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "userName" to userName.take(120),
                    "deviceModel" to model,
                    "appVersion" to BuildConfig.VERSION_NAME,
                    "notificationStatus" to notifStatus,
                    "lastActivityAt" to FieldValue.serverTimestamp(),
                    "viewerUids" to viewers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!lastError.isNullOrBlank()) {
                    updates["lastError"] = lastError.take(300)
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSystemSettings(
        actorUid: String,
        actorName: String,
        audioRetentionDays: Int,
        duplicateWindowSeconds: Int,
        requireOtpVerification: Boolean,
        authorizedUids: List<String>,
        adminUids: List<String>
    ): Result<Unit> {
        val path = "systemSettings/global"
        return try {
            requireUserId()
            db.collection("systemSettings").document("global").set(
                mapOf(
                    "audioRetentionDays" to audioRetentionDays.coerceIn(1, 365),
                    "duplicateWindowSeconds" to duplicateWindowSeconds.coerceIn(10, 3600),
                    "termsVersion" to "MA-2026.1",
                    "privacyPolicyVersion" to "MA-2026.1",
                    "requireOtpVerification" to requireOtpVerification,
                    "authorizedUids" to (authorizedUids + actorUid).distinct().take(500),
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actorUid, actorName, "UPDATE_SETTINGS", "global",
                "retention=${audioRetentionDays}d, dupWindow=${duplicateWindowSeconds}s", adminUids
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun writeAuditLog(
        actorUid: String,
        actorName: String,
        action: String,
        targetId: String,
        details: String,
        viewerUids: List<String>
    ) {
        try {
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(120),
                    "action" to action.take(80),
                    "targetId" to targetId.take(128),
                    "details" to details.take(500),
                    "viewerUids" to (viewerUids + actorUid).distinct().take(50),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "auditLogs")
        }
    }
}
