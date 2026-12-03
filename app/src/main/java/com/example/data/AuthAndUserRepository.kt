package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AccountStatus
import com.example.model.AvailabilityStatus
import com.example.model.SoundToneType
import com.example.model.UnitGroup
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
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

class AuthAndUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authenticated user required.")

    fun isCurrentBootstrappedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
    }

    fun observeCurrentUser(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeDirectoryUsers(viewerUid: String, isBootstrappedAdmin: Boolean): Flow<List<UserProfile>> = flow {
        if (viewerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users"
        val query = if (isBootstrappedAdmin) {
            db.collection("users")
        } else {
            db.collection("users").whereArrayContains("directoryViewerUids", viewerUid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == viewerUid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun registerUser(
        firstName: String,
        lastName: String,
        phoneNumber: String,
        phoneVerified: Boolean,
        termsVersion: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val user = auth.currentUser!!
            val bootstrap = isCurrentBootstrappedAdmin()
            val role = if (bootstrap) UserRole.SUPER_ADMIN.name else UserRole.PERSONNEL.name
            val status = if (bootstrap) AccountStatus.ACTIVE.name else AccountStatus.PENDING_APPROVAL.name
            val email = user.email.orEmpty().ifBlank { "$uid@civilprotection.local" }

            val payload = mapOf(
                "userId" to uid,
                "firstName" to firstName.trim().take(60),
                "lastName" to lastName.trim().take(60),
                "email" to email.take(150),
                "phoneNumber" to phoneNumber.trim().take(30),
                "phoneVerified" to phoneVerified,
                "role" to role,
                "status" to status,
                "termsVersion" to termsVersion.take(30),
                "termsAcceptedAt" to FieldValue.serverTimestamp(),
                "membershipUnitIds" to emptyList<String>(),
                "subscriptionUnitIds" to emptyList<String>(),
                "mandatoryUnitIds" to emptyList<String>(),
                "currentDutyUnitId" to "",
                "availabilityStatus" to AvailabilityStatus.AVAILABLE.name,
                "canMultiUnit" to bootstrap,
                "canTargetUsers" to bootstrap,
                "canModifyAlerts" to bootstrap,
                "canCancelAlerts" to bootstrap,
                "directoryViewerUids" to if (bootstrap) listOf(uid) else emptyList(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).set(payload).await()

            if (bootstrap) {
                db.collection("admins").document(uid).set(
                    mapOf(
                        "userId" to uid,
                        "email" to email.take(150),
                        "grantedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                seedInitialOperationalDefaults(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureBootstrappedAdminSetup(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!isCurrentBootstrappedAdmin()) return Result.success(Unit)
        return try {
            val email = auth.currentUser?.email.orEmpty()
            val adminDoc = db.collection("admins").document(uid).get().await()
            if (!adminDoc.exists()) {
                db.collection("admins").document(uid).set(
                    mapOf(
                        "userId" to uid,
                        "email" to email.take(150),
                        "grantedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            seedInitialOperationalDefaults(uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admins/$uid")
            Result.failure(e)
        }
    }

    private suspend fun seedInitialOperationalDefaults(adminUid: String) {
        val existingSounds = db.collection("soundProfiles").limit(1).get().await()
        if (existingSounds.isEmpty) {
            val sounds = listOf(
                Triple("snd_fire", "Sirène Incendie", SoundToneType.SIREN_FIRE.name) to "Two-tone fire siren with heavy vibration",
                Triple("snd_ambulance", "Pulse Ambulance", SoundToneType.PULSE_AMBULANCE.name) to "Rapid medical dispatch dual-pulse",
                Triple("snd_command", "Carillon Commandement", SoundToneType.CHIME_COMMAND.name) to "Command priority three-tone chime",
                Triple("snd_test", "Tonalité Test", SoundToneType.TEST_TONE.name) to "Non-emergency drill verification tone"
            )
            sounds.forEach { (triple, desc) ->
                val (id, name, tone) = triple
                db.collection("soundProfiles").document(id).set(
                    mapOf(
                        "name" to name,
                        "description" to desc,
                        "toneType" to tone,
                        "active" to true,
                        "vibrationPattern" to "0,350,150,350",
                        "repeatCount" to if (id == "snd_test") 1 else 3,
                        "authorizedUids" to listOf(adminUid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        val existingUnits = db.collection("units").limit(1).get().await()
        if (existingUnits.isEmpty) {
            data class SeedUnit(
                val id: String,
                val name: String,
                val code: String,
                val group: String,
                val order: Int,
                val color: String,
                val soundId: String
            )
            val initialUnits = listOf(
                SeedUnit("unit_cce", "CCE", "CCE", UnitGroup.FIRE_RESPONSE.name, 1, "#D32F2F", "snd_fire"),
                SeedUnit("unit_ccf", "CCF", "CCF", UnitGroup.FIRE_RESPONSE.name, 2, "#C62828", "snd_fire"),
                SeedUnit("unit_vpi", "VPI", "VPI", UnitGroup.FIRE_RESPONSE.name, 3, "#E65100", "snd_fire"),
                SeedUnit("unit_amb_1", "Premier départ", "AMB 1", UnitGroup.AMBULANCE_RESPONSE.name, 4, "#059669", "snd_ambulance"),
                SeedUnit("unit_amb_2", "Deuxième départ", "AMB 2", UnitGroup.AMBULANCE_RESPONSE.name, 5, "#0D9488", "snd_ambulance"),
                SeedUnit("unit_amb_3", "Troisième départ", "AMB 3", UnitGroup.AMBULANCE_RESPONSE.name, 6, "#1D4ED8", "snd_ambulance")
            )
            initialUnits.forEach { u ->
                db.collection("units").document(u.id).set(
                    mapOf(
                        "name" to u.name,
                        "code" to u.code,
                        "group" to u.group,
                        "sortOrder" to u.order,
                        "active" to true,
                        "archived" to false,
                        "colorHex" to u.color,
                        "soundId" to u.soundId,
                        "mandatory" to false,
                        "authorizedUids" to listOf(adminUid),
                        "createdByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        val settingsDoc = db.collection("systemSettings").document("global").get().await()
        if (!settingsDoc.exists()) {
            db.collection("systemSettings").document("global").set(
                mapOf(
                    "audioRetentionDays" to 30,
                    "duplicateWindowSeconds" to 120,
                    "termsVersion" to "MA-2026.1",
                    "privacyPolicyVersion" to "MA-2026.1",
                    "requireOtpVerification" to true,
                    "authorizedUids" to listOf(adminUid),
                    "updatedByUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updatePersonalSubscriptionsAndAvailability(
        uid: String,
        subscriptionUnitIds: List<String>,
        availability: AvailabilityStatus
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val current = requireUserId()
            check(current == uid) { "Cannot edit another user's subscriptions" }
            db.collection("users").document(uid).update(
                mapOf(
                    "subscriptionUnitIds" to subscriptionUnitIds.distinct().take(50),
                    "availabilityStatus" to availability.name,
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

    suspend fun adminUpdateUser(
        actorUid: String,
        actorName: String,
        target: UserProfile,
        newFirstName: String,
        newLastName: String,
        newPhone: String,
        newRole: UserRole,
        newStatus: AccountStatus,
        membershipUnitIds: List<String>,
        mandatoryUnitIds: List<String>,
        currentDutyUnitId: String,
        canMultiUnit: Boolean,
        canTargetUsers: Boolean,
        canModifyAlerts: Boolean,
        canCancelAlerts: Boolean,
        allAdminAndDispatcherUids: List<String>
    ): Result<Unit> {
        val path = "users/${target.userId}"
        return try {
            requireUserId()
            val viewerUids = (allAdminAndDispatcherUids + listOf(actorUid) +
                if (newRole != UserRole.PERSONNEL) listOf(target.userId) else emptyList()
            ).distinct().take(50)

            val mergedSubs = (target.subscriptionUnitIds + mandatoryUnitIds).distinct().take(50)

            db.collection("users").document(target.userId).update(
                mapOf(
                    "firstName" to newFirstName.trim().take(60),
                    "lastName" to newLastName.trim().take(60),
                    "phoneNumber" to newPhone.trim().take(30),
                    "role" to newRole.name,
                    "status" to newStatus.name,
                    "membershipUnitIds" to membershipUnitIds.distinct().take(50),
                    "subscriptionUnitIds" to mergedSubs,
                    "mandatoryUnitIds" to mandatoryUnitIds.distinct().take(50),
                    "currentDutyUnitId" to currentDutyUnitId,
                    "canMultiUnit" to canMultiUnit,
                    "canTargetUsers" to canTargetUsers,
                    "canModifyAlerts" to canModifyAlerts,
                    "canCancelAlerts" to canCancelAlerts,
                    "directoryViewerUids" to viewerUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (newRole == UserRole.ADMIN || newRole == UserRole.SUPER_ADMIN) {
                db.collection("admins").document(target.userId).set(
                    mapOf(
                        "userId" to target.userId,
                        "email" to target.email.take(150),
                        "grantedBy" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val adminRef = db.collection("admins").document(target.userId)
                if (adminRef.get().await().exists()) {
                    adminRef.delete().await()
                }
            }

            if (newStatus == AccountStatus.ACTIVE) {
                grantUserOrganizationReadAccess(target.userId)
            }

            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(120),
                    "action" to "ADMIN_UPDATE_USER",
                    "targetId" to target.userId,
                    "details" to "Role=${newRole.name}, Status=${newStatus.name}, Duty=$currentDutyUnitId",
                    "viewerUids" to viewerUids,
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun adminDeleteUser(actorUid: String, actorName: String, targetUid: String, adminUids: List<String>): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            db.collection("users").document(targetUid).delete().await()
            val adminDoc = db.collection("admins").document(targetUid).get().await()
            if (adminDoc.exists()) {
                db.collection("admins").document(targetUid).delete().await()
            }
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to actorName.take(120),
                    "action" to "DELETE_USER",
                    "targetId" to targetUid,
                    "details" to "Account permanently deleted by administrator",
                    "viewerUids" to (adminUids + actorUid).distinct().take(50),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun grantUserOrganizationReadAccess(uid: String) {
        val units = db.collection("units").get().await()
        for (doc in units.documents) {
            doc.reference.update(
                mapOf(
                    "authorizedUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val sounds = db.collection("soundProfiles").get().await()
        for (doc in sounds.documents) {
            doc.reference.update(
                mapOf(
                    "authorizedUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        val settingsRef = db.collection("systemSettings").document("global")
        if (settingsRef.get().await().exists()) {
            settingsRef.update(
                mapOf(
                    "authorizedUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "hicham.bennouna@usmba.ac.ma"
    }
}
