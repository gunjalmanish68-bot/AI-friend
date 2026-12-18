package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AllowlistRule
import com.example.data.model.CommandHistoryEntry
import com.example.data.model.ScheduledOrder
import com.example.data.model.ThreatLog
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ZyroRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun unwrapAndLogStreamError(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(userId: String, displayName: String, email: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.ifBlank { "Commander" }.take(120)
                val safeEmail = email.take(200)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "alwaysOnService" to false,
                    "wakeWordEnabled" to false,
                    "ttsEnabled" to true,
                    "continuousGuardEnabled" to true,
                    "vaultHasPassphrase" to false,
                    "vaultPassphraseHash" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error -> unwrapAndLogStreamError(error, uid, path) }
        )
    }

    suspend fun updatePreferences(
        userId: String,
        alwaysOnService: Boolean,
        wakeWordEnabled: Boolean,
        ttsEnabled: Boolean,
        continuousGuardEnabled: Boolean
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "alwaysOnService" to alwaysOnService,
                    "wakeWordEnabled" to wakeWordEnabled,
                    "ttsEnabled" to ttsEnabled,
                    "continuousGuardEnabled" to continuousGuardEnabled,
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

    suspend fun updateVaultPassphrase(
        userId: String,
        hasPassphrase: Boolean,
        passphraseHash: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "vaultHasPassphrase" to hasPassphrase,
                    "vaultPassphraseHash" to passphraseHash.take(128),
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

    fun observeScheduledOrders(userId: String): Flow<List<ScheduledOrder>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/scheduledOrders"
        emitAll(
            db.collection("users").document(uid).collection("scheduledOrders")
                .orderBy("triggerAtMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ScheduledOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> unwrapAndLogStreamError(error, uid, path) }
        )
    }

    suspend fun addScheduledOrder(order: ScheduledOrder): Result<String> {
        val uid = auth.currentUser?.uid
        val basePath = "users/${uid ?: "unauth"}/scheduledOrders"
        return try {
            val verifiedUid = requireUserId()
            val docRef = if (order.id.isNotBlank() && order.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                db.collection("users").document(verifiedUid).collection("scheduledOrders").document(order.id)
            } else {
                db.collection("users").document(verifiedUid).collection("scheduledOrders").document()
            }
            val validActionType = if (order.actionType in listOf("CALL", "SMS", "REMINDER", "OPEN_APP", "ALARM", "OTHER")) {
                order.actionType
            } else "REMINDER"
            val validStatus = if (order.status in listOf("PENDING", "TRIGGERED", "COMPLETED", "CANCELLED")) {
                order.status
            } else "PENDING"
            val payload = mapOf(
                "userId" to verifiedUid,
                "actionType" to validActionType,
                "targetName" to order.targetName.take(120),
                "targetContact" to order.targetContact.take(120).ifBlank { null },
                "messageBody" to order.messageBody.take(500).ifBlank { null },
                "commandText" to order.commandText.ifBlank { order.targetName.ifBlank { "Scheduled Order" } }.take(500),
                "triggerAtMillis" to order.triggerAtMillis.coerceAtLeast(1L),
                "status" to validStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun updateScheduledOrderStatus(orderId: String, status: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/scheduledOrders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank())
            val safeStatus = if (status in listOf("PENDING", "TRIGGERED", "COMPLETED", "CANCELLED")) status else "COMPLETED"
            db.collection("users").document(uid).collection("scheduledOrders").document(orderId)
                .update(
                    mapOf(
                        "status" to safeStatus,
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

    suspend fun deleteScheduledOrder(orderId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/scheduledOrders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank())
            db.collection("users").document(uid).collection("scheduledOrders").document(orderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeCommandHistory(userId: String): Flow<List<CommandHistoryEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/commandHistory"
        emitAll(
            db.collection("users").document(uid).collection("commandHistory")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CommandHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> unwrapAndLogStreamError(error, uid, path) }
        )
    }

    suspend fun addCommandHistory(entry: CommandHistoryEntry): Result<String> {
        val basePath = "users/${auth.currentUser?.uid ?: "unauth"}/commandHistory"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("commandHistory").document()
            val safeStatus = if (entry.status in listOf("EXECUTED", "SCHEDULED", "FAILED", "INFO")) entry.status else "INFO"
            val payload = mapOf(
                "userId" to uid,
                "prompt" to entry.prompt.ifBlank { "Voice command" }.take(1000),
                "reply" to entry.reply.take(4000),
                "actionType" to entry.actionType.ifBlank { "AI_ANSWER" }.take(40),
                "actionTarget" to entry.actionTarget.take(200).ifBlank { null },
                "status" to safeStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun deleteCommandHistoryEntry(entryId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/commandHistory/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank())
            db.collection("users").document(uid).collection("commandHistory").document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCommandHistory(): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/commandHistory"
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid).collection("commandHistory").get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeAllowlistRules(userId: String): Flow<List<AllowlistRule>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/allowlistRules"
        emitAll(
            db.collection("users").document(uid).collection("allowlistRules")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AllowlistRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> unwrapAndLogStreamError(error, uid, path) }
        )
    }

    suspend fun addAllowlistRule(ruleType: String, pattern: String, label: String): Result<String> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/allowlistRules"
        return try {
            val uid = requireUserId()
            val trimmed = pattern.trim().take(200)
            require(trimmed.isNotEmpty()) { "Allowlist pattern must not be empty" }
            val safeType = if (ruleType in listOf("PACKAGE", "KEYWORD", "PHONE", "THREAT_ID")) ruleType else "KEYWORD"
            val docRef = db.collection("users").document(uid).collection("allowlistRules").document()
            val payload = mapOf(
                "userId" to uid,
                "ruleType" to safeType,
                "pattern" to trimmed,
                "label" to label.trim().take(200).ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllowlistRule(ruleId: String): Result<Unit> {
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/allowlistRules/$ruleId"
        return try {
            val uid = requireUserId()
            require(ruleId.isNotBlank())
            db.collection("users").document(uid).collection("allowlistRules").document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeThreatLogs(userId: String): Flow<List<ThreatLog>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/threatLogs"
        emitAll(
            db.collection("users").document(uid).collection("threatLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ThreatLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> unwrapAndLogStreamError(error, uid, path) }
        )
    }

    suspend fun upsertThreatLog(
        threatId: String,
        title: String,
        category: String,
        severity: String,
        target: String,
        details: String,
        status: String
    ): Result<Unit> {
        val safeId = threatId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "threat_${System.currentTimeMillis()}" }
        val path = "users/${auth.currentUser?.uid ?: "unauth"}/threatLogs/$safeId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("threatLogs").document(safeId)
            val snap = docRef.get().await()
            val safeSeverity = if (severity in listOf("LOW", "MEDIUM", "HIGH", "CRITICAL")) severity else "MEDIUM"
            val safeStatus = if (status in listOf("ACTIVE", "IGNORED", "RESOLVED")) status else "ACTIVE"
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "title" to title.ifBlank { "Security Alert" }.take(160),
                    "category" to category.ifBlank { "SYSTEM" }.take(60),
                    "severity" to safeSeverity,
                    "target" to target.take(240),
                    "details" to details.take(1000),
                    "status" to safeStatus,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "status" to safeStatus,
                        "details" to details.take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
