package com.example.prod

import android.util.Log
import com.google.firebase.database.*

class RoomRepository(private val username: String) {

    private val roomsRef = FirebaseDatabase.getInstance()
        .getReference("chats/users/$username/rooms")

    private var roomsListener: ChildEventListener? = null

    // Load all current rooms as Map<String, Boolean>
    fun loadUserRooms(
        onSuccess: (Map<String, Boolean>) -> Unit,
        onError: (String) -> Unit
    ) {
        roomsRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, Boolean>()
                for (child in snapshot.children) {
                    val value = child.getValue(Boolean::class.java) ?: false
                    child.key?.let { map[it] = value }
                }
                onSuccess(map)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        })
    }

    // 🔥 Listen for rooms being added or removed in real-time
    fun listenUserRooms(
        onRoomAdded: (roomId: String) -> Unit,
        onRoomRemoved: (roomId: String) -> Unit,
        onError: (String) -> Unit
    ) {
        roomsListener = roomsRef.addChildEventListener(object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                snapshot.key?.let { onRoomAdded(it) }
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                snapshot.key?.let { onRoomRemoved(it) }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                // Room's boolean value changed (true/false), usually can be ignored
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        })
    }

    fun stopListening() {
        roomsListener?.let { roomsRef.removeEventListener(it) }
    }

    // ✅ Add a room to user
    fun addRoom(roomId: String, onComplete: (Boolean) -> Unit) {
        roomsRef.child(roomId).setValue(true)
            .addOnCompleteListener { task -> onComplete(task.isSuccessful) }
    }

    // ✅ Remove a room from user
    fun removeRoom(roomId: String, onComplete: (Boolean) -> Unit) {
        roomsRef.child(roomId).removeValue()
            .addOnCompleteListener { task -> onComplete(task.isSuccessful) }
    }
}
