package com.example.prod

import android.Manifest
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Models.Call
import com.example.prod.Models.CallStatus
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.database.*
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoTrack
import pub.devrel.easypermissions.AfterPermissionGranted
import pub.devrel.easypermissions.EasyPermissions

class VideoCallActivity : AppCompatActivity(), WebRtcClient.WebRtcClientListener {

    // ... (Views and State properties are the same) ...
    private lateinit var contactNameText: TextView
    private lateinit var durationText: TextView
    private lateinit var statusText: TextView
    private lateinit var incomingCallControls: LinearLayout
    private lateinit var acceptButton: MaterialButton
    private lateinit var declineButton: MaterialButton
    private lateinit var callControls: CardView
    private lateinit var muteButton: MaterialButton
    private lateinit var videoToggleButton: MaterialButton
    private lateinit var speakerButton: MaterialButton
    private lateinit var endCallButton: MaterialButton
    private lateinit var localView: SurfaceViewRenderer
    private lateinit var remoteView: SurfaceViewRenderer
    private lateinit var contactInfoContainer: LinearLayout

    private lateinit var logRecyclerView: RecyclerView

    private var isHangingUp = false // Flag to prevent multiple triggers
    private var isConnected = false
    private var isIncoming = false
    private var duration = 0
    private var isMuted = false
    private var isVideoOn = true
    private var isSpeakerOn = false
    private lateinit var callId: String
    private lateinit var myId: String
    private var call: Call? = null
    private var encryptionKey: String =""



    private val logs = mutableListOf<String>()
    private lateinit var logAdapter: LogAdapter

    private lateinit var audioManager: AudioManager


    private lateinit var webRtcClient: WebRtcClient
    private lateinit var eglBase: EglBase
    private val dbRef = FirebaseDatabase.getInstance().reference
    private var callNodeListener: ValueEventListener? = null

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
        setContentView(R.layout.activity_video_call)

        initViews()
        if (!initData()) { // Check if data is valid
            finish()
            return
        }
        setupListeners()
        requestPermissions()
    }

    private fun initData(): Boolean {
        callId = intent.getStringExtra("CALL_ID") ?: ""
        val userId = intent.getStringExtra("USER_ID") ?: "Unknown"
        val role = intent.getStringExtra("ROLE") ?: "caller"
        myId = intent.getStringExtra("MY_ID") ?: ""



        // FIX: Validate that MY_ID was passed correctly. This is crucial.
        if (myId.isEmpty()) {
            Toast.makeText(this, "My user ID is missing. Cannot start call.", Toast.LENGTH_LONG).show()
            Log.e("VideoCallActivity", "MY_ID is not passed in the intent extras!")
            return false
        }

        isIncoming = role == "callee"
        isConnected = false
        contactNameText.text = userId
        updateCallStatusUI()
        return true
    }


    private fun showSimpleKeyDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_key_simple, null)
        val input = dialogView.findViewById<EditText>(R.id.simple_key_input)
        val btnSet = dialogView.findViewById<Button>(R.id.btn_set_key)
        val btnSkip = dialogView.findViewById<Button>(R.id.btn_skip_key)

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .setBackground(ColorDrawable(Color.TRANSPARENT))
            .setCancelable(false) // Force a choice
            .create()

        btnSet.setOnClickListener {
            val key = input.text.toString().trim()
            if (key.isNotEmpty()) {
                // Just update local variable.
                // The processStream function will now see that encryptionKey == currentCallKey
                encryptionKey = key

                acceptCall()
                dialog.dismiss()
            } else {
                input.error = "Key required"
            }
        }

        btnSkip.setOnClickListener {
            // encryptionKey remains ""
            // Because "" != currentCallKey, the video will stay distorted
            acceptCall()
            dialog.dismiss()
        }

        dialog.show()
    }


    private fun acceptCall() {
        statusText.text = "Connecting..."
        incomingCallControls.visibility = View.GONE
        callControls.visibility = View.VISIBLE
        webRtcClient.createAnswer()
    }
    private fun setupListeners() {

        acceptButton.setOnClickListener {
            // FIX: Provide immediate UI feedback when the call is accepted
          showSimpleKeyDialog()
        }
        // ... (other listeners are the same) ...
        declineButton.setOnClickListener {
            dbRef.child("chats/calls/$callId/status").setValue(CallStatus.REJECTED)
        }

        muteButton.setOnClickListener {
            isMuted = !isMuted
            webRtcClient.toggleAudio(!isMuted)
            muteButton.setIconResource(if (isMuted) R.drawable.ic_mic_off else R.drawable.ic_mic)
        }

        videoToggleButton.setOnClickListener {
            isVideoOn = !isVideoOn
            webRtcClient.toggleVideo(isVideoOn)
            localView.isVisible = isVideoOn
            videoToggleButton.setIconResource(if (isVideoOn) R.drawable.ic_video else R.drawable.ic_video_off)
        }

        speakerButton.setOnClickListener { /* Add speakerphone logic here */
            speakerButton.setOnClickListener {
                isSpeakerOn = !isSpeakerOn
                audioManager.isSpeakerphoneOn = isSpeakerOn
                Toast.makeText(this, if (isSpeakerOn) "Speaker On" else "Speaker Off", Toast.LENGTH_SHORT).show()
//                speakerButton.setIconResource(if (isSpeakerOn) R.drawable.ic_speaker_on else R.drawable.ic_speaker_off)
            }

        }

        endCallButton.setOnClickListener {
            dbRef.child("chats/calls/$callId/status").setValue(CallStatus.ENDED)
        }


        dbRef.child("chats/calls/$callId").addValueEventListener(
            object : ValueEventListener{
                override fun onDataChange(snapshot: DataSnapshot) {
                  if(!snapshot.exists()){
                      Toast.makeText(baseContext, "Call Disconnected", Toast.LENGTH_SHORT).show()
                  }
                }

                override fun onCancelled(error: DatabaseError) {
                    TODO("Not yet implemented")
                }

            }
        )
    }



    private fun initializeWebRTC() {
        eglBase = EglBase.create()
        localView.init(eglBase.eglBaseContext, null)
        remoteView.init(eglBase.eglBaseContext, null)
        localView.setZOrderMediaOverlay(true)
        localView.setMirror(true)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = false // default to earpiece

        // Pass the validated myId to the client
        webRtcClient = WebRtcClient(application, eglBase, dbRef, callId, myId, this)
        webRtcClient.initPeerConnection()
        webRtcClient.startLocalVideoCapture(localView)

        if (!isIncoming) { // Role is "caller"
            webRtcClient.createOffer()
        }
    }

    private fun updateCallStatusUI() {
        if (isConnected) {
            statusText.text = "" // Duration text is now the main status
            durationText.visibility = View.VISIBLE
            incomingCallControls.visibility = View.GONE
            callControls.visibility = View.VISIBLE
        } else {
            statusText.text = if (isIncoming) "Incoming Call" else "Calling..."
            incomingCallControls.visibility = if (isIncoming) View.VISIBLE else View.GONE
            // Caller sees controls immediately, callee sees them after accepting
            callControls.visibility = if (isIncoming) View.GONE else View.VISIBLE
        }
    }

    // ... (All other methods like requestPermissions, initViews, startCallListener, etc., remain unchanged) ...
    @AfterPermissionGranted(RC_CALL)
    private fun requestPermissions() {
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (EasyPermissions.hasPermissions(this, *perms)) {
            initializeWebRTC()
            startCallListener()
        } else {
            EasyPermissions.requestPermissions(
                this,
                "This app needs access to your camera and mic for video calls",
                RC_CALL,
                *perms
            )
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        EasyPermissions.onRequestPermissionsResult(requestCode, permissions, grantResults, this)
    }

    private fun initViews() {
        contactNameText = findViewById(R.id.contact_name)
        durationText = findViewById(R.id.duration_text)
        statusText = findViewById(R.id.status_text)
        localView = findViewById(R.id.local_view)
        remoteView = findViewById(R.id.remote_view)
        incomingCallControls = findViewById(R.id.incoming_call_controls)
        acceptButton = findViewById(R.id.accept_button)
        declineButton = findViewById(R.id.decline_button)
        callControls = findViewById(R.id.call_controls)
        muteButton = findViewById(R.id.mute_button)
        videoToggleButton = findViewById(R.id.video_toggle_button)
        speakerButton = findViewById(R.id.speaker_button)
        endCallButton = findViewById(R.id.end_call_button)
        contactInfoContainer = findViewById(R.id.contact_info_container)
        logRecyclerView = findViewById(R.id.logRecyclerView)
        logRecyclerView.visibility= View.GONE

        logAdapter = LogAdapter(logs)
        logRecyclerView.layoutManager = LinearLayoutManager(this)
        logRecyclerView.adapter = logAdapter
    }

    private fun startCallListener() {
        val callRef = dbRef.child("chats/calls/$callId")
        callNodeListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    Toast.makeText(baseContext, "Call ended", Toast.LENGTH_SHORT).show()
                    hangup(false)
                    return
                }
                call = Call.fromSnapshot(snapshot)
                handleCallStatus(call?.status)
            }
            override fun onCancelled(error: DatabaseError) {
                hangup(false)
            }
        }
        callRef.addValueEventListener(callNodeListener!!)
    }

    private fun handleCallStatus(status: CallStatus?) {
        if (status == CallStatus.REJECTED || status == CallStatus.ENDED || status == CallStatus.MISSED) {
            hangup(false)
        }
    }

    private fun updateDuration() {
        val mins = duration / 60
        val secs = duration % 60
        durationText.text = String.format("%02d:%02d", mins, secs)
    }

    private fun hangup(updateNode: Boolean) {
        if (isHangingUp) return
        isHangingUp = true

        handler.removeCallbacks(durationRunnable)

        // 1. First, stop the renderers from receiving more frames
        try {
            localView.clearImage()
            remoteView.clearImage()

            // Use a small delay or check before release to ensure no frames are mid-processing
            localView.release()
            remoteView.release()
        } catch (e: Exception) {
            Log.e("HANGUP", "Error releasing views: ${e.message}")
        }

        // 2. Close WebRTC Client
        if (::webRtcClient.isInitialized) {
            webRtcClient.close()
        }

        // 3. Cleanup Firebase listeners BEFORE removing data
        callNodeListener?.let {
            dbRef.child("chats/calls/$callId").removeEventListener(it)
            callNodeListener = null
        }

        if (updateNode) {
            dbRef.child("chats/calls/$callId").removeValue()
        }

        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        hangup(false)
    }

    override fun onRemoteStreamAdded(videoTrack: VideoTrack) {
        runOnUiThread {
            remoteView.visibility = View.VISIBLE
            contactInfoContainer.visibility = View.GONE
        }

        videoTrack.addSink { frame ->
            // Check if we are in the middle of hanging up
            if (isHangingUp || isFinishing) return@addSink

            frame.retain()
            try {
                if (isIncoming) {
                    val processedFrame = webRtcClient.processStream(frame, encryptionKey)

                    // IMPORTANT: Wrap in try-catch because the surface might disappear
                    // between the check above and this call
                    remoteView.onFrame(processedFrame)

                    if (processedFrame != frame) processedFrame.release()
                } else {
                    remoteView.onFrame(frame)
                }
            } catch (e: Exception) {
                Log.e("HANGUP", "Frame processing error: ${e.message}")
            } finally {
                frame.release()
            }
        }
    }
    override fun onConnectionStateChanged(state: PeerConnection.IceConnectionState?) {
        runOnUiThread {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED -> {
                    isConnected = true
                    updateCallStatusUI()
                    handler.post(durationRunnable)
                }
                PeerConnection.IceConnectionState.CLOSED,
                PeerConnection.IceConnectionState.FAILED,
                PeerConnection.IceConnectionState.DISCONNECTED -> {
                    hangup(false)
                }
                else -> {}
            }
        }
    }

    companion object { private const val RC_CALL = 111 }
}