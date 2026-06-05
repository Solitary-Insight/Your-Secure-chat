package com.example.prod

import android.util.Log
import com.example.prod.Models.User
import com.google.firebase.database.*

class UserRepository(private val userId: String) {

    private val dbRef: DatabaseReference =
        FirebaseDatabase.getInstance()
            .getReference("chats/users")
            .child(userId)

    private var valueListener: ValueEventListener? = null

    /**
     * 🔹 Load user data once (for initial load)
     */
    fun loadUserOnce(
        onUserLoaded: (User?) -> Unit,
        onError: (String) -> Unit
    ) {
        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val user = User.fromSnapshot(snapshot)
                onUserLoaded(user)
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        })
    }

    /**
     * 🔹 Listen for any user attribute changes (online/offline, avatar, rooms, etc.)
     */
    fun listenUserChanges(
        onUserUpdated: (User) -> Unit,
        onUserDeleted: () -> Unit,
        onError: (String) -> Unit
    ) {
        valueListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    onUserDeleted()
                    return
                }

                val user = User.fromSnapshot(snapshot)
                if (user != null) {
                    try {
                        onUserUpdated(user)

                    }catch (e: Exception){
                        Log.d("CRASH-NEW-CHAT",e.toString())
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                onError(error.message)
            }
        }

        dbRef.addValueEventListener(valueListener as ValueEventListener)
    }

    fun removeListeners() {
        valueListener?.let { dbRef.removeEventListener(it) }
    }
}
