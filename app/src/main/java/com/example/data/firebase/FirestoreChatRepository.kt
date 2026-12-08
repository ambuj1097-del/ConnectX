package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.CallDirection
import com.example.data.local.MessageStatus
import com.example.data.local.MessageType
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

class FirestoreChatRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun deriveConnectCode(uid: String): String {
        val clean = uid.filter { it.isLetterOrDigit() }.uppercase()
        return "CX${clean.take(6).padEnd(6, 'X')}"
    }

    suspend fun ensureUserBootstrapped(): Result<FirestoreUserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("User is not signed in."))
        val uid = user.uid
        val userPath = "users/$uid"
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "ConnectX User").take(80)
            val connectCode = snap.getString("connectCode")?.takeIf { it.isNotBlank() }
                ?: deriveConnectCode(uid)

            if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to displayName,
                    "phoneNumber" to (user.phoneNumber ?: ""),
                    "about" to "Available on ConnectX",
                    "connectCode" to connectCode,
                    "online" to true,
                    "lastSeenMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            } else {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val inviteRef = db.collection("invites").document(connectCode)
            val inviteSnap = inviteRef.get().await()
            val colors = listOf(0xFF10B981L, 0xFF0EA5E9L, 0xFF8B5CF6L, 0xFFF59E0BL, 0xFF14B8A6L)
            val avatarColor = colors[(uid.hashCode() and 0x7fffffff) % colors.size]
            if (!inviteSnap.exists()) {
                val invitePayload = mapOf(
                    "uid" to uid,
                    "displayName" to (snap.getString("displayName") ?: displayName),
                    "connectCode" to connectCode,
                    "about" to (snap.getString("about") ?: "Available on ConnectX"),
                    "avatarColorHex" to avatarColor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                inviteRef.set(invitePayload).await()
            }

            val updatedSnap = userRef.get().await()
            val profile = updatedSnap.toObject(
                FirestoreUserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: FirestoreUserProfile(id = uid, uid = uid, displayName = displayName, connectCode = connectCode)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    fun observeMyProfile(uid: String): Flow<FirestoreUserProfile?> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(FirestoreUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateMyProfile(
        uid: String,
        connectCode: String,
        displayName: String,
        phoneNumber: String,
        about: String
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val cleanName = displayName.trim().take(80).ifEmpty { "ConnectX User" }
            val cleanPhone = phoneNumber.trim().take(32)
            val cleanAbout = about.trim().take(200)

            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "phoneNumber" to cleanPhone,
                    "about" to cleanAbout,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (connectCode.isNotBlank()) {
                db.collection("invites").document(connectCode).update(
                    mapOf(
                        "displayName" to cleanName,
                        "about" to cleanAbout,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(uid: String, online: Boolean): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = auth.currentUser?.uid ?: return Result.success(Unit)
            if (currentUid != uid) return Result.success(Unit)
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeenMillis" to System.currentTimeMillis(),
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

    fun observeContacts(uid: String): Flow<List<FirestoreContact>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addContactByCode(uid: String, rawCode: String): Result<FirestoreContact> {
        val code = rawCode.trim().uppercase()
        if (code.length < 4 || !code.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid ConnectX Code (e.g. CXABC123)."))
        }
        val invitePath = "invites/$code"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val inviteSnap = db.collection("invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No ConnectX user found with code $code."))
            }
            val entry = inviteSnap.toObject(
                FirestoreInviteEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Invalid invite entry."))

            if (entry.uid == uid) {
                return Result.failure(IllegalArgumentException("You cannot add yourself as a contact."))
            }

            val contactRef = db.collection("users").document(uid).collection("contacts").document(entry.uid)
            val payload = mapOf(
                "uid" to entry.uid,
                "displayName" to entry.displayName.take(80),
                "connectCode" to entry.connectCode,
                "about" to entry.about.take(200),
                "avatarColorHex" to entry.avatarColorHex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            contactRef.set(payload).await()
            Result.success(
                FirestoreContact(
                    id = entry.uid,
                    uid = entry.uid,
                    displayName = entry.displayName,
                    connectCode = entry.connectCode,
                    about = entry.about,
                    avatarColorHex = entry.avatarColorHex
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, invitePath)
            Result.failure(e)
        }
    }

    suspend fun removeContact(uid: String, contactUid: String): Result<Unit> {
        val path = "users/$uid/contacts/$contactUid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            db.collection("users").document(uid).collection("contacts").document(contactUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeChats(uid: String): Flow<List<FirestoreChat>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChat(chatId: String, uid: String): Flow<FirestoreChat?> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snap ->
                    snap.toObject(FirestoreChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(uid: String, myName: String, contact: FirestoreContact): Result<String> {
        val sorted = listOf(uid, contact.uid).sorted()
        val chatId = "dm_${sorted[0]}_${sorted[1]}"
        val path = "chats/$chatId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val chatRef = db.collection("chats").document(chatId)
            val snap = try {
                chatRef.get().await()
            } catch (_: FirebaseFirestoreException) {
                // Rule `allow get` checks `resource.data.memberUids` which denies if doc doesn't exist yet
                null
            }
            if (snap == null || !snap.exists()) {
                val payload = mapOf(
                    "title" to contact.displayName.take(100),
                    "groupChat" to false,
                    "memberUids" to sorted,
                    "participantNames" to mapOf(
                        uid to myName.ifBlank { "ConnectX User" }.take(80),
                        contact.uid to contact.displayName.take(80)
                    ),
                    "lastMessagePreview" to "Tap to start messaging",
                    "lastMessageSenderId" to uid,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        uid: String,
        myName: String,
        title: String,
        members: List<FirestoreContact>
    ): Result<String> {
        val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "chats/$chatId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val cleanTitle = title.trim().take(100).ifEmpty { "ConnectX Group" }
            val memberUids = (listOf(uid) + members.map { it.uid }).distinct().take(25)
            val participantNames = buildMap {
                put(uid, myName.ifBlank { "ConnectX User" }.take(80))
                members.forEach { put(it.uid, it.displayName.take(80)) }
            }
            val payload = mapOf(
                "title" to cleanTitle,
                "groupChat" to true,
                "memberUids" to memberUids,
                "participantNames" to participantNames,
                "lastMessagePreview" to "Group created",
                "lastMessageSenderId" to uid,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("chats").document(chatId).set(payload).await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChat(chatId: String, uid: String): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            db.collection("chats").document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<FirestoreMessage>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { (it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun sendMessage(
        chatId: String,
        uid: String,
        senderName: String,
        memberUids: List<String>,
        type: MessageType,
        textContent: String,
        mediaUrl: String? = null,
        fileName: String? = null,
        fileSizeBytes: Long = 0L,
        voiceDurationSec: Long = 0L
    ): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document()
        val path = msgRef.path
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val cleanText = textContent.trim().take(4000)
            val cleanSender = senderName.trim().ifEmpty { "ConnectX User" }.take(80)

            val payload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to cleanSender,
                "memberUids" to memberUids,
                "type" to type.name,
                "textContent" to cleanText,
                "mediaUrl" to mediaUrl?.take(2000),
                "fileName" to fileName?.take(260),
                "fileSizeBytes" to fileSizeBytes.coerceAtLeast(0L),
                "voiceDurationSec" to voiceDurationSec.coerceIn(0L, 3600L),
                "status" to MessageStatus.SENT.name,
                "readByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(payload).await()

            val preview = when (type) {
                MessageType.TEXT -> cleanText.take(500)
                MessageType.IMAGE -> "Photo: ${fileName ?: "Image"}".take(500)
                MessageType.VIDEO -> "Video: ${fileName ?: "Clip"}".take(500)
                MessageType.DOCUMENT -> "Document: ${fileName ?: "File"}".take(500)
                MessageType.VOICE -> "Voice note (${voiceDurationSec}s)"
            }
            db.collection("chats").document(chatId).update(
                mapOf(
                    "lastMessagePreview" to preview,
                    "lastMessageSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesReceived(
        chatId: String,
        uid: String,
        messages: List<FirestoreMessage>,
        markAsRead: Boolean
    ): Result<Unit> {
        val targetStatus = if (markAsRead) MessageStatus.READ.name else MessageStatus.DELIVERED.name
        return try {
            val currentUid = auth.currentUser?.uid ?: return Result.success(Unit)
            if (currentUid != uid) return Result.success(Unit)
            val toUpdate = messages.filter { msg ->
                msg.senderId != uid && (
                    (markAsRead && msg.status != MessageStatus.READ.name) ||
                        (!markAsRead && msg.status == MessageStatus.SENT.name)
                    )
            }
            toUpdate.forEach { msg ->
                if (msg.id.isNotBlank()) {
                    db.collection("chats").document(chatId)
                        .collection("messages").document(msg.id)
                        .update(
                            mapOf(
                                "status" to targetStatus,
                                "readByUids" to (msg.readByUids + uid).distinct(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    fun observeCallLogs(uid: String): Flow<List<FirestoreCallLog>> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val path = "users/$uid/call_logs"
        emitAll(
            db.collection("users").document(uid).collection("call_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FirestoreCallLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun logCall(
        uid: String,
        contactId: String,
        contactName: String,
        videoCall: Boolean,
        direction: CallDirection,
        durationSec: Int
    ): Result<Unit> {
        val ref = db.collection("users").document(uid).collection("call_logs").document()
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            ref.set(
                mapOf(
                    "contactId" to contactId.take(128),
                    "contactName" to contactName.trim().ifEmpty { "Unknown" }.take(80),
                    "videoCall" to videoCall,
                    "direction" to direction.name,
                    "durationSec" to durationSec.coerceIn(0, 86400),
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

    suspend fun clearCallLogs(uid: String): Result<Unit> {
        val path = "users/$uid/call_logs"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid)
            val snap = db.collection("users").document(uid).collection("call_logs").get().await()
            snap.documents.forEach { it.reference.delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, operationType, path)
        }
    }
}
