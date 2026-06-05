package com.example.prod.Controllers

import android.content.Context
import android.util.Log
import com.example.prod.Models.User
import com.example.prod.Models.CallInfo
import com.google.firebase.database.*

object CallManager {

    private const val LOG_TAG = "INSIGHT_CALL_MANAGER"

    var CurrentUser: User? = null
        private set

    var PartnerUser: User? = null
        private set

    var MIC_OFF=false
    var CAMERA_OFF=false
    var CAMERA_SWITCHED=false
    var SPEAKER_ON=false

    fun toogleMic() {
        MIC_OFF=!MIC_OFF
    }
    fun toogleCamera() {
        CAMERA_OFF=!CAMERA_OFF
    }

    fun switchCAMERA() {
        CAMERA_SWITCHED=!CAMERA_SWITCHED
    }
    fun toogleSpeaker() {
        SPEAKER_ON=!SPEAKER_ON
    }


    private val baseUsersRef = FirebaseDatabase.getInstance().getReference("chats/users")

    private var currentUserListener: ValueEventListener? = null
    private var partnerUserListener: ValueEventListener? = null

    private var callInfoListener: ValueEventListener? = null
    private var callInfoRef: DatabaseReference? = null

    /**
     * Initialize CallManager for current user
     */
    fun init(context: Context, currUserId: String) {
        Log.d(LOG_TAG, "Initializing for user: $currUserId")

        // Attach user listener
        if (currentUserListener == null) {
            currentUserListener = createUserListener(isCurrent = true)
            baseUsersRef.child(currUserId).addValueEventListener(currentUserListener!!)
        }

        // Attach callInfo listener → notifications
        startListeningCallInfo(context, currUserId)
    }

    /**
     * Listen for partner changes
     */
    fun initPartner(partnerId: String) {
        Log.d(LOG_TAG, "Listening partner: $partnerId")

        if (partnerUserListener == null) {
            partnerUserListener = createUserListener(isCurrent = false)
            baseUsersRef.child(partnerId).addValueEventListener(partnerUserListener!!)
        }
    }

    /**
     * Stop listening to partner
     */
    fun removePartner() {
        PartnerUser?.let {
            partnerUserListener?.let { listener ->
                baseUsersRef.child(it.uid).removeEventListener(listener)
            }
        }
        PartnerUser = null
        partnerUserListener = null
    }

    /**
     * Logout user → cleanup listeners
     */
    fun logout(context: Context) {
        CurrentUser?.let {
            currentUserListener?.let { listener ->
                baseUsersRef.child(it.uid).removeEventListener(listener)
            }
        }
        stopListeningCallInfo(context)

        CurrentUser = null
        currentUserListener = null

        Log.d(LOG_TAG, "✅ Logged out & listeners removed")
    }

    // ------------------------------
    // Internal helpers
    // ------------------------------

    private fun createUserListener(isCurrent: Boolean): ValueEventListener {
        return object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val user = User.fromSnapshot(snapshot)
                if (user != null) {
                    if (isCurrent) {
                        CurrentUser = user
                        Log.d(LOG_TAG, "🔹 CurrentUser updated: ${user}")
                    } else {
                        PartnerUser = user
                        Log.d(LOG_TAG, "🔹 PartnerUser updated: ${user}")
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(LOG_TAG, "❌ User listener cancelled: ${error.message}")
            }
        }
    }

    // ------------------------------
    // CallInfo listener + notifications
    // ------------------------------

    private fun startListeningCallInfo(context: Context, uid: String) {
        stopListeningCallInfo(context) // avoid duplicates

        callInfoRef = baseUsersRef.child(uid).child("callInfo")
        callInfoListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val callInfo = CallInfo.fromSnapshot(snapshot)
                if (callInfo != null && callInfo.callKey.isNotEmpty() && callInfo.role=="callee") {
                    Log.d(LOG_TAG, "📞 Incoming call detected → $callInfo")
                    CallNotificationHandler.startListening(context, uid) // show notif
                } else {
                    Log.d(LOG_TAG, "No active call")
                    CallNotificationHandler.stopListening()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(LOG_TAG, "❌ CallInfo listener cancelled: ${error.message}")
            }
        }
        callInfoRef!!.addValueEventListener(callInfoListener!!)
    }

    private fun stopListeningCallInfo(context: Context) {
        callInfoListener?.let { callInfoRef?.removeEventListener(it) }
        callInfoListener = null
        callInfoRef = null

        CallNotificationHandler.stopListening()
    }
}
