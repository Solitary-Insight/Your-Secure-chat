// Controllers/Chat/RoomManager.kt
package com.example.prod.Controllers.Chat

import android.util.Log
import com.example.prod.Models.ChatRoom
import com.example.prod.Models.Message
import com.google.firebase.database.*

object RoomManager {

    private val db = FirebaseDatabase.getInstance().reference
    private val activeRoomListeners = mutableMapOf<String, ValueEventListener>()
    private var userRoomsListener: ChildEventListener? = null

    fun init() {
        Log.d("RoomManager", "RoomManager initialized ✅")
    }

    // -------------------------------------------------------------------------
    // CREATE ROOM
    // -------------------------------------------------------------------------
    fun createRoom(
        user1: String,
        user2: String,
        initialMessage: String,
        secure: Boolean = false,
        onComplete: (Boolean, String?) -> Unit
    ) {
        val roomId = generateRoomId(user1, user2)
        val timestamp = System.currentTimeMillis()

        val messageId = db.child("chats/messages/$roomId").push().key ?: return

        val message = Message(
            id = messageId,
            sender = user1,
            text = initialMessage,
            timestamp = timestamp

        )

        val room = ChatRoom(
            members = mapOf(user1 to true, user2 to true),
            messages = mapOf(messageId to message),

            lastMessage = initialMessage,
            lastMessageSender = user1,
            lastMessageTime = timestamp,
            secure = secure
        )

        val updates = hashMapOf<String, Any>(
            "chats/rooms/$roomId" to room,
            "chats/users/$user1/rooms/$roomId" to true,
            "chats/users/$user2/rooms/$roomId" to true,
            "chats/messages/$roomId/$messageId" to message
        )

        db.updateChildren(updates).addOnCompleteListener { task ->
            if (task.isSuccessful) {
                Log.d("RoomManager", "✅ Room $roomId created with initial message")
                onComplete(true, roomId)
            } else {
                Log.e("RoomManager", "❌ Failed: ${task.exception?.message}")
                onComplete(false, null)
            }
        }
    }
    // Inside RoomManager.kt
    fun deleteRoomForUser(userId: String, roomId: String, onComplete: (Boolean) -> Unit) {
        val userRoomRef = FirebaseDatabase.getInstance()
            .getReference("chats/users/$userId/rooms/$roomId")

        userRoomRef.removeValue().addOnCompleteListener { task ->
            onComplete(task.isSuccessful)
        }
    }
//______________________________
fun listenUserRooms(
    userId: String,
    onInitialLoad: (Map<String, ChatRoom>) -> Unit,
    onRoomAdded: (roomId: String, room: ChatRoom) -> Unit,
    onRoomRemoved: (roomId: String) -> Unit,
    onRoomUpdated: (roomId: String, room: ChatRoom) -> Unit,
    onError: (String) -> Unit
) {
    clearAllRoomListeners()

    val userRoomsRef = db.child("chats/users/$userId/rooms")
    userRoomsListener?.let { userRoomsRef.removeEventListener(it) }

    val currentRooms = mutableMapOf<String, ChatRoom>()
    var initialLoaded = false

    // -------------------------------------------------------------------------
    // Initial load
    // -------------------------------------------------------------------------
    userRoomsRef.addListenerForSingleValueEvent(object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            if (!snapshot.exists()) {
                onInitialLoad(emptyMap())
                initialLoaded = true
                return
            }

            val roomIds = snapshot.children.mapNotNull { it.key }
            if (roomIds.isEmpty()) {
                onInitialLoad(emptyMap())
                initialLoaded = true
                return
            }

            var remaining = roomIds.size
            roomIds.forEach { roomId ->
                db.child("chats/rooms/$roomId")
                    .addListenerForSingleValueEvent(object : ValueEventListener {
                        override fun onDataChange(roomSnap: DataSnapshot) {
                            val room = ChatRoom.fromSnapshot(roomSnap)
                            if (room != null) {
                                currentRooms[roomId] = room
                            } else {
                                Log.e("RoomManager", "❌ Failed to parse room $roomId")
                            }
                            remaining--
                            if (remaining == 0) {
                                onInitialLoad(currentRooms.toMap())
                                initialLoaded = true
                            }
                        }

                        override fun onCancelled(error: DatabaseError) {
                            onError(error.message)
                        }
                    })
            }
        }

        override fun onCancelled(error: DatabaseError) {
            onError(error.message)
        }
    })

    // -------------------------------------------------------------------------
    // Live updates
    // -------------------------------------------------------------------------
    userRoomsListener = userRoomsRef.addChildEventListener(object : ChildEventListener {
        override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
            val roomId = snapshot.key ?: return
            listenSingleRoom(roomId) { room ->
                if (room != null) {
                    currentRooms[roomId] = room
                    if (initialLoaded) onRoomAdded(roomId, room)
                } else {
                    Log.e("RoomManager", "⚠️ Room added but parse failed: $roomId")
                }
            }
        }

        override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
            val roomId = snapshot.key ?: return
            listenSingleRoom(roomId) { room ->
                if (room != null) {
                    currentRooms[roomId] = room
                    if (initialLoaded) onRoomUpdated(roomId, room)
                } else {
                    Log.e("RoomManager", "⚠️ Room updated but parse failed: $roomId")
                }
            }
        }

        override fun onChildRemoved(snapshot: DataSnapshot) {
            val roomId = snapshot.key ?: return
            currentRooms.remove(roomId)
            if (initialLoaded) {
                onRoomRemoved(roomId)
            }
            removeRoomListener(roomId)
        }

        override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
        override fun onCancelled(error: DatabaseError) {
            onError(error.message)
        }
    })
}

    // -------------------------------------------------------------------------
    // INTERNAL HELPERS
    // -------------------------------------------------------------------------
    private fun listenSingleRoom(roomId: String, onUpdated: (ChatRoom?) -> Unit) {
        val ref = db.child("chats/rooms/$roomId")

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val room = snapshot.getValue(ChatRoom::class.java)
                Log.d("RoomManager", "🔄 Room $roomId updated: $room")
                onUpdated(room)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("RoomManager", "❌ Error in room $roomId: ${error.message}")
            }
        }

        ref.addValueEventListener(listener)
        activeRoomListeners[roomId] = listener
    }

    fun removeRoomListener(roomId: String) {
        activeRoomListeners[roomId]?.let { listener ->
            db.child("chats/rooms/$roomId").removeEventListener(listener)
            activeRoomListeners.remove(roomId)
        }
    }

    fun clearAllRoomListeners() {
        activeRoomListeners.forEach { (roomId, listener) ->
            db.child("chats/rooms/$roomId").removeEventListener(listener)
        }
        activeRoomListeners.clear()
    }

    fun stopUserRoomsListener(userId: String) {
        val userRoomsRef = db.child("chats/users/$userId/rooms")
        userRoomsListener?.let { userRoomsRef.removeEventListener(it) }
        userRoomsListener = null
    }

    private fun generateRoomId(u1: String, u2: String): String {
        return listOf(u1, u2).sorted().joinToString("-")
    }
}
