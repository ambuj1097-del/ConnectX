package com.example.data.firebase

import android.content.Context
import com.example.R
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

class FirestoreCallSignalingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before signaling calls.")

    suspend fun createOutgoingCall(
        callerId: String,
        callerName: String,
        calleeId: String,
        calleeName: String,
        videoCall: Boolean,
        offerSdp: String
    ): Result<String> {
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "calls/$callId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == callerId)
            val payload = mapOf(
                "callerId" to callerId,
                "callerName" to callerName.trim().ifEmpty { "ConnectX User" }.take(80),
                "calleeId" to calleeId,
                "calleeName" to calleeName.trim().ifEmpty { "Contact" }.take(80),
                "memberUids" to listOf(callerId, calleeId),
                "videoCall" to videoCall,
                "status" to "RINGING",
                "offerSdp" to offerSdp.take(30000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeIncomingCalls(uid: String): Flow<List<FirestoreCall>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(FirestoreCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { call ->
                            call.calleeId == uid &&
                                call.status == "RINGING" &&
                                (now - (call.createdAt?.toDate()?.time ?: now)) < 90_000L
                        }
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCall(callId: String, uid: String): Flow<FirestoreCall?> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    snap.toObject(FirestoreCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun acceptCall(callId: String, answerSdp: String): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to "ACCEPTED",
                    "answerSdp" to answerSdp.take(30000),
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

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Terminal-state updates after call already ended can be ignored cleanly
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendIceCandidate(
        callId: String,
        senderId: String,
        memberUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val ref = db.collection("calls").document(callId).collection("candidates").document()
        return try {
            val currentUid = requireUserId()
            check(currentUid == senderId)
            ref.set(
                mapOf(
                    "senderId" to senderId,
                    "memberUids" to memberUids,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                    "candidate" to candidate.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeRemoteIceCandidates(callId: String, myUid: String): Flow<List<FirestoreIceCandidate>> = flow {
        val currentUid = requireUserId()
        check(currentUid == myUid)
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("memberUids", myUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreIceCandidate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.senderId != myUid }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == myUid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }
}
