package com.example.prod.Controllers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.prod.AudioCallActivity
import com.example.prod.CallActivity
import com.example.prod.Models.CallInfo
import com.example.prod.R
import com.example.prod.VideoCallActivity
import com.google.firebase.database.*

object CallNotificationHandler {

    private const val CHANNEL_ID = "incoming_calls"
    private const val NOTIF_ID = 1001

    private var callInfoListener: ValueEventListener? = null
    private var callInfoRef: DatabaseReference? = null

    /**
     * Start listening for incoming call updates for this user
     */
    fun startListening(context: Context, uid: String) {
        stopListening() // prevent duplicate listeners

        callInfoRef = FirebaseDatabase.getInstance()
            .getReference("chats/users")
            .child(uid)
            .child("callInfo")

        callInfoListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val callInfo = snapshot.getValue(CallInfo::class.java)

                if (callInfo != null && callInfo.callKey.isNotEmpty()) {
                    Log.d("CallNotification", "📞 Incoming call: $callInfo")
                    showNotification(context, callInfo, uid)
                } else {
                    Log.d("CallNotification", "No active call → clearing notif")
                    cancelNotification(context)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("CallNotification", "❌ Listener cancelled: ${error.message}")
            }
        }

        callInfoRef!!.addValueEventListener(callInfoListener!!)
    }

    /**
     * Stop listening for call updates
     */
    fun stopListening() {
        callInfoListener?.let { callInfoRef?.removeEventListener(it) }
        callInfoListener = null
        callInfoRef = null
    }

    /**
     * Show incoming call notification
     */
    private fun showNotification(context: Context, callInfo: CallInfo, uid: String) {
        createChannel(context)

        val intent = if (callInfo.type == "audio") {
            Intent(context, AudioCallActivity::class.java)
        } else {
            Intent(context, VideoCallActivity::class.java)
        }.apply {
            putExtra("CALL_ID", callInfo.callKey)
            putExtra("CALL_TYPE", callInfo.type)
            putExtra("USER_ID", callInfo.from)
            putExtra("MY_ID", callInfo.to)       // **MUST ADD THIS:** Your own user ID

            putExtra("ROLE", callInfo.role)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val requestCode = callInfo.callKey.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_phone)
            .setContentTitle("Incoming ${callInfo.type} Call")
            .setContentText("Tap to answer")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setOngoing(true)
            // For heads-up/fullscreen popup
            .setFullScreenIntent(pendingIntent, true)
            // For handling later taps
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIF_ID, notif)
    }


    /**
     * Cancel active call notification
     */
    private fun cancelNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIF_ID)
    }

    /**
     * Create notification channel (Android 8+)
     */
    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for incoming calls"
                setSound(null, null) // disable default beep, can attach custom ringtone here
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }
}
