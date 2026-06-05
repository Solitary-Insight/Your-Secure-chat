package com.example.prod.Controllers.Chat

import android.util.Log
import com.example.prod.Models.User
import com.google.firebase.database.*

object PresenceHandler {

    private var username: String =""

    private var userRef: DatabaseReference? = null
    private val connectedRef = FirebaseDatabase.getInstance().getReference(".info/connected")



    private val offlineStatus = mapOf(
        "online" to false,

        "lastSeen" to ServerValue.TIMESTAMP,
        "callStatus" to "idle",
        "callWith" to null
    )

    private val onlineStatus = mapOf(
        "online" to true,
        "name" to username,
        "lastSeen" to ServerValue.TIMESTAMP
    )

    /**
     * Initialize presence handler for this user
     */
    fun init(usernme: String) {
        if (isInitialized()) {
            Log.w("PresenceHandler", "Already initialized")
            return
        }

        username =usernme
        userRef = FirebaseDatabase.getInstance()
            .getReference("chats/users")
            .child(usernme)

        setupPresence()
    }

    /**
     * Setup automatic presence tracking
     */
    private fun setupPresence() {
        connectedRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) ?: false
                if (connected) {
                    // Schedule automatic offline when connection drops
                    userRef?.onDisconnect()?.updateChildren(offlineStatus)
                    // Mark as online now
                    goOnline()
                    Log.d("PresenceHandler", "✅ User marked online")
                } else {
                    Log.d("PresenceHandler", "⏳ Waiting for Firebase to mark offline...")
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("PresenceHandler", "Presence listener cancelled: ${error.message}")
            }
        })
    }

    /**
     * Explicit manual controls
     */
    fun goOffline() {
        userRef?.updateChildren(offlineStatus)
        Log.d("PresenceHandler", "🚪 User manually set offline")
    }

    fun goOnline() {
        userRef?.updateChildren(onlineStatus)
        Log.d("PresenceHandler", "🌐 User manually set online")
    }



    fun isInitialized(): Boolean = userRef != null
}
