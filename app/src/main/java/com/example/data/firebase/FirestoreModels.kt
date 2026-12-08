package com.example.data.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val about: String = "Available on ConnectX",
    val connectCode: String = "",
    val avatarUrl: String? = null,
    val online: Boolean = true,
    val lastSeenMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreInviteEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val connectCode: String = "",
    val about: String = "Available on ConnectX",
    val avatarColorHex: Long = 0xFF10B981L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreContact(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val connectCode: String = "",
    val about: String = "Available on ConnectX",
    val avatarColorHex: Long = 0xFF10B981L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreChat(
    @DocumentId val id: String = "",
    val title: String = "",
    val groupChat: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val lastMessagePreview: String = "",
    val lastMessageSenderId: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayTitleFor(currentUid: String): String {
        if (groupChat) return title
        val peerEntry = participantNames.entries.firstOrNull { it.key != currentUid }
        return peerEntry?.value?.takeIf { it.isNotBlank() } ?: title
    }

    fun peerUidFor(currentUid: String): String? {
        if (groupChat) return null
        return memberUids.firstOrNull { it != currentUid }
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = "TEXT",
    val textContent: String = "",
    val mediaUrl: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val voiceDurationSec: Long = 0L,
    val status: String = "SENT",
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreCallLog(
    @DocumentId val id: String = "",
    val contactId: String = "",
    val contactName: String = "",
    val videoCall: Boolean = false,
    val direction: String = "OUTGOING",
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreCall(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val memberUids: List<String> = emptyList(),
    val videoCall: Boolean = false,
    val status: String = "RINGING",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreIceCandidate(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
