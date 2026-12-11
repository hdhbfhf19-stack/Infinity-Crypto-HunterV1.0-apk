package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.model.CryptoCoin
import com.example.model.LiveScanResult
import com.example.model.MiningPoolConfig
import com.example.model.PoolProvider
import com.example.model.ScanStatus
import com.example.model.WalletInvestigation
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class CryptoFirestoreRepository(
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

    fun observeInvestigations(userId: String): Flow<List<WalletInvestigation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid/investigations"
        emitAll(
            db.collection("users").document(uid).collection("investigations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WalletInvestigation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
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
        )
    }

    suspend fun saveInvestigation(result: LiveScanResult): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/investigations"
        return try {
            val uid = requireUserId()
            val sanitizedAddress = result.address.trim().take(128)
            require(sanitizedAddress.length >= 10) { "Wallet address length invalid for persistence." }
            val coin = CryptoCoin.fromSymbol(result.coin.symbol)
            val safeStatus = ScanStatus.fromName(result.status.name).name
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document()
            docPath = docRef.path

            val hashes = result.transactions
                .map { it.txHash.trim() }
                .filter { it.isNotEmpty() && it.length <= 128 }
                .take(20)

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "address" to sanitizedAddress,
                "blockchain" to coin.symbol,
                "networkLabel" to result.networkLabel.take(64).ifBlank { coin.defaultNetwork },
                "balanceCoin" to result.balanceCoin.coerceAtLeast(0.0),
                "usdValue" to result.usdValue.coerceAtLeast(0.0),
                "receivedTotalCoin" to result.receivedTotalCoin.coerceAtLeast(0.0),
                "spentTotalCoin" to result.spentTotalCoin.coerceAtLeast(0.0),
                "feesPaidCoin" to result.feesPaidCoin.coerceAtLeast(0.0),
                "txCount" to result.txCount.coerceAtLeast(0L),
                "recentTxHashes" to hashes,
                "status" to safeStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            result.notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let {
                payload["notes"] = it
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateInvestigationNotes(
        userId: String,
        investigationId: String,
        notes: String
    ): Result<Unit> {
        var docPath = "users/$userId/investigations/$investigationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(investigationId.isNotBlank()) { "Investigation ID must not be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document(investigationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "notes" to notes.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInvestigation(userId: String, investigationId: String): Result<Unit> {
        var docPath = "users/$userId/investigations/$investigationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(investigationId.isNotBlank()) { "Investigation ID must not be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document(investigationId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeMiningConfigs(userId: String): Flow<List<MiningPoolConfig>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid/miningConfigs"
        emitAll(
            db.collection("users").document(uid).collection("miningConfigs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MiningPoolConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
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
        )
    }

    suspend fun saveMiningConfig(config: MiningPoolConfig): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/miningConfigs"
        return try {
            val uid = requireUserId()
            val safeProvider = PoolProvider.fromName(config.poolProvider).name
            val safeCoin = CryptoCoin.fromSymbol(config.coinSymbol).symbol
            val safeLabel = config.label.trim().take(80).ifBlank { "Authorized Pool" }
            val safeUrl = config.endpointUrl.trim().take(300)
            require(safeUrl.length >= 8) { "Pool or miner endpoint URL is too short." }
            val safeWorker = config.workerOrAddress.trim().take(128)
            val safeInterval = config.pollingIntervalSec.coerceIn(5L, 3600L)

            val docRef = if (config.id.isNotBlank()) {
                db.collection("users").document(uid).collection("miningConfigs").document(config.id)
            } else {
                db.collection("users").document(uid).collection("miningConfigs").document()
            }
            docPath = docRef.path

            if (config.id.isNotBlank()) {
                docRef.update(
                    mapOf(
                        "poolProvider" to safeProvider,
                        "label" to safeLabel,
                        "endpointUrl" to safeUrl,
                        "workerOrAddress" to safeWorker,
                        "coinSymbol" to safeCoin,
                        "pollingIntervalSec" to safeInterval,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "poolProvider" to safeProvider,
                        "label" to safeLabel,
                        "endpointUrl" to safeUrl,
                        "workerOrAddress" to safeWorker,
                        "coinSymbol" to safeCoin,
                        "pollingIntervalSec" to safeInterval,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMiningConfig(userId: String, configId: String): Result<Unit> {
        var docPath = "users/$userId/miningConfigs/$configId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(configId.isNotBlank()) { "Config ID must not be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("miningConfigs").document(configId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(userId: String, active: Boolean): Result<Unit> {
        var docPath = "presence/$userId"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            if (uid != userId) return Result.success(Unit)
            val docRef = db.collection("presence").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "active" to active,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "active" to active,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeOnlineUserCount(): Flow<Int> = flow {
        val uid = requireUserId()
        val path = "presence"
        emitAll(
            db.collection("presence")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    val cutoffMs = System.currentTimeMillis() - 15 * 60 * 1000L
                    snapshot.documents.count { doc ->
                        val ts = doc.getTimestamp(
                            "lastSeen",
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        val ms = ts?.toDate()?.time ?: 0L
                        ms >= cutoffMs
                    }.coerceAtLeast(1)
                }
                .catch { error ->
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
        )
    }
}
