package com.example.prod.Models

import android.util.Log
//import androidx.room.PrimaryKey
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.IgnoreExtraProperties
import com.google.firebase.database.PropertyName

// Note: No changes were needed here, just adding imports.
// Your existing models are well-structured for this purpose.

data class AuthRequest(
    val username: String,
    val password: String
)

data class AuthResponse(
    val success: Boolean,
    val message: String? = null,
    val user: User? = null,
    val code: Int = -1
)

@IgnoreExtraProperties
data class ChatRoom(
    val members: Map<String, Boolean> = emptyMap(),
    val messages: Map<String, Message> = emptyMap(),
    val lastMessage: String = "",
    val lastMessageSender: String = "",
    val lastMessageTime: Long = 0,
    val secure: Boolean = false,
) {
    companion object {
        fun fromSnapshot(snapshot: DataSnapshot): ChatRoom? {
            return try {
                snapshot.getValue(ChatRoom::class.java)
            } catch (e: Exception) {
                Log.e("ChatRoom", "❌ Failed to parse room ${snapshot.key}: ${e.message}")
                null
            }
        }
    }
}

@IgnoreExtraProperties
data class Message(
    var roomId: String = "", // 🔥 Added with default value

//    @PrimaryKey(autoGenerate = true)
    var localId: Int = 0, // Room's internal primary key
    var id: String = "",
    var text: String = "",
    var sender: String = "",
    var timestamp: Long = 0L,
    var message_type: String = "message",  // "message" || "call" || "event"
    var firebase_key: String? = null,
    var call_key: String? = null,
    @get:PropertyName("isEncrypted")
    @set:PropertyName("isEncrypted")
    var isEncrypted: Boolean = false,
    @get:PropertyName("isDecrypted")
    @set:PropertyName("isDecrypted")
    var isDecrypted: Boolean = false
)

@IgnoreExtraProperties
data class User(
    var uid: String = "",
    var name: String = "",
    val avatarUrl: String? = null,
    var online: Boolean = false,
    var lastSeen: Long? = null,
    var rooms: Map<String, Boolean> = emptyMap(),
    var callInfo: CallInfo? = null, // Changed to nullable for presence check
) {
    companion object {
        fun fromSnapshot(snapshot: DataSnapshot): User? {
             try {

                var user : User? =snapshot.getValue(User::class.java)
                 user?.uid=snapshot.key?:""
                 user?.name=snapshot.key?:""
                 return user


            } catch (e: Exception) {
                Log.e("User", "❌ Failed to parse user ${snapshot.key}: ${e.message}")
               return null
            }
        }
    }
}
@IgnoreExtraProperties
data class CallInfo(
    val callKey: String = "",
    val type: String = "",
    val role: String = "",
    val from: String = "",
    val to: String = ""
) {
    companion object {
        fun fromSnapshot(snapshot: DataSnapshot): CallInfo? {
            return try {
                snapshot.getValue(CallInfo::class.java)
            } catch (e: Exception) {
                Log.e("CallInfo", "❌ Failed to parse call info ${snapshot.key}: ${e.message}")
                null
            }
        }
    }
}



// ... (other models remain the same) ...

@IgnoreExtraProperties
data class Call(
    val callId: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val key: String = "",

    val callerSdp: SessionDescriptionData? = null,
    val calleeSdp: SessionDescriptionData? = null,
    // FIX: Separated ICE candidates for caller and callee to prevent race conditions
    val callerIceCandidates: MutableMap<String, IceCandidateData> = mutableMapOf(),
    val calleeIceCandidates: MutableMap<String, IceCandidateData> = mutableMapOf(),
    val status: CallStatus = CallStatus.RINGING,
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        fun fromSnapshot(snapshot: DataSnapshot): Call? {
            return try {
                snapshot.getValue(Call::class.java)
            } catch (e: Exception) {
                Log.e("Call", "❌ Failed to parse call ${snapshot.key}: ${e.message}")
                null
            }
        }
    }
}

// ... (rest of the models file is the same) ...

enum class CallStatus {
    ONGOING,
    RINGING,
    ACCEPTED,
    REJECTED,
    ENDED,
    MISSED
}

@IgnoreExtraProperties
data class SessionDescriptionData(
    val type: String = "",
    val description: String = ""
)

@IgnoreExtraProperties
data class IceCandidateData(
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = ""
)