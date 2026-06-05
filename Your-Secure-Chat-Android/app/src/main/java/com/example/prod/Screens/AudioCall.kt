package com.example.prod

import android.Manifest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import com.example.prod.Controllers.CallManager
import com.example.prod.Models.Call
import com.example.prod.Models.CallStatus
import com.google.android.material.button.MaterialButton
import com.google.firebase.database.*
import org.webrtc.*
import pub.devrel.easypermissions.AfterPermissionGranted
import pub.devrel.easypermissions.EasyPermissions

class AudioCallActivity : AppCompatActivity(), WebRtcClient.WebRtcClientListener {
    // UI references
    private lateinit var contactNameText: TextView
    private lateinit var durationText: TextView
    private lateinit var statusText: TextView
    private lateinit var statusIndicator: View // Restored
    private lateinit var callControls: CardView
    private lateinit var muteButton: MaterialButton
    private lateinit var speakerButton: MaterialButton
    private lateinit var endCallButton: MaterialButton
    private lateinit var incomingCallControls: LinearLayout
    private lateinit var acceptButton: MaterialButton
    private lateinit var declineButton: MaterialButton
    private lateinit var minimizeButton: MaterialButton
    private lateinit var voiceChangerButton: MaterialButton
    // WebRTC & Data State
    private lateinit var webRtcClient: WebRtcClient
    private lateinit var eglBase: EglBase
    private val dbRef = FirebaseDatabase.getInstance().reference
    private var isConnected = false
    private var isIncoming = false
    private var duration = 0
    private lateinit var callId: String
    private lateinit var myId: String
    private lateinit var role: String
    private var call: Call? = null

    private var isHangupDone = false

    private val handler = Handler(Looper.getMainLooper())
    private val durationRunnable = object : Runnable {
        override fun run() {
            duration++
            updateDuration()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_audio_call)

        initViews() // Must be first

        if (!initData()) return

        setupListeners()
        requestPermissions()
    }


    private fun initData(): Boolean {
        callId = intent.getStringExtra("CALL_ID") ?: ""
        val userId = intent.getStringExtra("USER_ID") ?: "Unknown"
        role = intent.getStringExtra("ROLE") ?: "caller"
        myId = intent.getStringExtra("MY_ID") ?: ""

        if (myId.isEmpty()) {
            Toast.makeText(this, "User ID missing", Toast.LENGTH_SHORT).show()
//            finish()
            return false
        }

        isIncoming = role == "callee"
        contactNameText.text = userId
        updateCallStatusUI()
        return true
    }

    private fun initViews() {
        contactNameText = findViewById(R.id.contact_name)
        durationText = findViewById(R.id.duration_text)
        statusText = findViewById(R.id.status_text)
        statusIndicator = findViewById(R.id.status_indicator) // Now exists in XML

        incomingCallControls = findViewById(R.id.incoming_call_controls)
        acceptButton = findViewById(R.id.accept_button)
        declineButton = findViewById(R.id.decline_button)

        callControls = findViewById(R.id.call_controls)
        muteButton = findViewById(R.id.mute_button)
        speakerButton = findViewById(R.id.speaker_button)
        endCallButton = findViewById(R.id.end_call_button)

        minimizeButton = findViewById(R.id.minimize_button)
        voiceChangerButton = findViewById(R.id.voice_changer_button)
        minimizeButton.visibility= View.INVISIBLE
        voiceChangerButton.visibility= View.INVISIBLE
    }

    @AfterPermissionGranted(123)
    private fun requestPermissions() {
        val perms = arrayOf(Manifest.permission.RECORD_AUDIO)
        if (EasyPermissions.hasPermissions(this, *perms)) {
            initializeWebRTC()
            startCallListener()
        } else {
            EasyPermissions.requestPermissions(this, "Audio access is required", 123, *perms)
        }
    }

    private fun initializeWebRTC() {
        eglBase = EglBase.create()

        // Pass "null" for video-related sinks since this is audio only
        webRtcClient = WebRtcClient(application, eglBase, dbRef, callId, myId, this)
        webRtcClient.initPeerConnection()

        // NOTICE: We do NOT call startLocalVideoCapture(localView) here.
        // WebRTC will only capture audio by default if no video track is added.

        if (role == "caller") {
            webRtcClient.createOffer()
        }
    }
    private fun setupListeners() {
        acceptButton.setOnClickListener {
            if (::webRtcClient.isInitialized) {
                webRtcClient.createAnswer()
                statusText.text = "Connecting..."
            }
        }

        declineButton.setOnClickListener {
            // Send rejection to Firebase
            dbRef.child("chats/calls/$callId/status").setValue("REJECTED")
            finish()
        }

        muteButton.setOnClickListener {
            CallManager.toogleMic()
            val isMicOff = CallManager.MIC_OFF

            if (::webRtcClient.isInitialized) {
                webRtcClient.toggleAudio(!isMicOff)
            }

            muteButton.setIconResource(if (isMicOff) R.drawable.ic_mic_off else R.drawable.ic_mic)
        }

        speakerButton.setOnClickListener {
            CallManager.toogleSpeaker()
            speakerButton.setIconResource(
                if (CallManager.SPEAKER_ON) R.drawable.ic_volume_2 else R.drawable.ic_volume_x
            )
        }

        endCallButton.setOnClickListener {
            hangup(true)
        }

        minimizeButton.setOnClickListener {
            // Your minimize logic
        }
    }

    private fun startCallListener() {
        dbRef.child("chats/calls/$callId").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    // Inform the user before closing
                    Toast.makeText(this@AudioCallActivity, "Call no longer exists", Toast.LENGTH_SHORT).show()
                    hangup(false)
                    return
                }

                // Get status safely as a String to avoid Enum mapping issues
                val status = snapshot.child("status").getValue(String::class.java)
                if (status == "REJECTED" || status == "ENDED") {
                    hangup(false)
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    // WebRtcClient Callbacks
    override fun onConnectionStateChanged(state: PeerConnection.IceConnectionState?) {
        runOnUiThread {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED -> {
                    isConnected = true
                    updateCallStatusUI()
                }
                // Use the guard here too
                PeerConnection.IceConnectionState.CLOSED,
                PeerConnection.IceConnectionState.FAILED,
                PeerConnection.IceConnectionState.DISCONNECTED -> {
                    if (!isHangupDone) hangup(false)
                }
                else -> {}
            }
        }
    }
    override fun onRemoteStreamAdded(videoTrack: VideoTrack) {
        // No action needed for audio calls
    }



    private fun updateCallStatusUI() {
        runOnUiThread {
            if (isConnected) {
                statusText.text = "Connected"
                statusIndicator.setBackgroundResource(R.drawable.circle_green)
                durationText.visibility = View.VISIBLE
                incomingCallControls.visibility = View.GONE
                callControls.visibility = View.VISIBLE
            } else {
                statusText.text = if (isIncoming) "Incoming Audio Call" else "Calling..."
                statusIndicator.setBackgroundResource(R.drawable.circle_yellow)
                incomingCallControls.visibility = if (isIncoming) View.VISIBLE else View.GONE
                callControls.visibility = if (isIncoming) View.GONE else View.VISIBLE
            }
        }
    }

    private fun updateDuration() {
        val mins = duration / 60
        val secs = duration % 60
        durationText.text = String.format("%02d:%02d", mins, secs)
    }


    private fun hangup(updateNode: Boolean) {
        // 2. Guard: If we already hung up, don't do it again!
        if (isHangupDone) return
        isHangupDone = true

        handler.removeCallbacks(durationRunnable)

        // 3. Use try-catch or null checks for WebRTC objects
        try {
            if (::webRtcClient.isInitialized) {
                webRtcClient.close()
            }
            if (::eglBase.isInitialized) {
                // This is where it was crashing
                eglBase.release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (updateNode) {
            dbRef.child("chats/calls/$callId/status").setValue(CallStatus.ENDED)
        }

        // Ensure we are on the main thread to finish the activity
        if (!isFinishing) {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        hangup(false)
    }
}