package com.example.prod // Your package name

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import com.example.prod.Models.Call
import com.example.prod.Models.CallStatus
import com.example.prod.Models.IceCandidateData
import com.example.prod.Models.SessionDescriptionData
import com.google.firebase.Firebase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.database
import org.webrtc.*
import org.webrtc.PeerConnection.IceServer
import java.lang.IllegalStateException

class CallActivity : ComponentActivity() {

    // Views and WebRTC Objects
    private lateinit var localView: SurfaceViewRenderer
    private lateinit var remoteView: SurfaceViewRenderer
    private lateinit var btnMute: Button
    private lateinit var btnSwitchCamera: Button
    private lateinit var btnHangup: Button

    private var eglBase: EglBase? = EglBase.create()
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localStream: MediaStream? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null

    // Call State
    private var callId: String? = null
    private var currentUserId: String? = null
    private var targetUserId: String? = null
    private var callType: String? = null
    private var isCaller: Boolean = false
    private var isCallEnded = false

    // Firebase
    private val db = Firebase.database
    private val callsRef = db.getReference("chats/calls")
    private var callEventListener: ValueEventListener? = null

    // To prevent race conditions
    private val iceCandidateCache = mutableListOf<IceCandidate>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_call)

        // 1. Permission and Intent validation
        if (!arePermissionsGranted()) {
            Toast.makeText(this, "Camera and Audio permissions are required.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        callId = intent.getStringExtra("CALL_ID")
        currentUserId = intent.getStringExtra("USER_ID")
        callType = intent.getStringExtra("CALL_TYPE")

        if (callId == null || currentUserId == null) {
            Toast.makeText(this, "Error: Call information missing", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        // 2. Initialize Views
        localView = findViewById(R.id.localView)
        remoteView = findViewById(R.id.remoteView)
        btnMute = findViewById(R.id.btnMute)
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera)
        btnHangup = findViewById(R.id.btnHangup)
        btnSwitchCamera.isEnabled = callType == "video"

        // 3. Start WebRTC setup
        initializeWebRTC()
        createPeerConnection()
        setupCallControls()
        listenToCallUpdates()
    }

    private fun arePermissionsGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun initializeWebRTC() {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions()
        )

        val options = PeerConnectionFactory.Options()
        val encoderFactory = DefaultVideoEncoderFactory(eglBase?.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase?.eglBaseContext)

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setOptions(options)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()

        localView.init(eglBase!!.eglBaseContext, null)
        remoteView.init(eglBase!!.eglBaseContext, null)

        startLocalMedia()
    }

    private fun startLocalMedia() {
        val pcf = peerConnectionFactory ?: return

        // Create a media stream for local audio and video
        localStream = pcf.createLocalMediaStream("local_stream")

        // Audio
        val audioSource = pcf.createAudioSource(MediaConstraints())
        localAudioTrack = pcf.createAudioTrack("local_audio_track", audioSource)
        localStream?.addTrack(localAudioTrack)

        // Video (if applicable)
        if (callType == "video") {
            videoCapturer = createCameraCapturer()
            val videoSource = pcf.createVideoSource(videoCapturer!!.isScreencast)
            val surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase!!.eglBaseContext)

            videoCapturer?.initialize(surfaceTextureHelper, applicationContext, videoSource.capturerObserver)
            videoCapturer?.startCapture(1280, 720, 30)

            localVideoTrack = pcf.createVideoTrack("local_video_track", videoSource)
            localVideoTrack?.addSink(localView)
            localStream?.addTrack(localVideoTrack)
            localView.setMirror(true)
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(this)
        val deviceNames = enumerator.deviceNames

        // Try to find the front-facing camera
        for (deviceName in deviceNames) {
            if (enumerator.isFrontFacing(deviceName)) {
                return enumerator.createCapturer(deviceName, null)
            }
        }
        // If not found, fall back to any other camera
        for (deviceName in deviceNames) {
            if (!enumerator.isFrontFacing(deviceName)) {
                return enumerator.createCapturer(deviceName, null)
            }
        }
        return null // No camera available
    }

    private fun createPeerConnection() {
        val iceServers = listOf(IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        peerConnection = peerConnectionFactory?.createPeerConnection(rtcConfig, peerConnectionObserver)

        // Add local tracks to the connection
        localStream?.let { stream ->
            for (track in stream.audioTracks) {
                peerConnection?.addTrack(track, listOf(stream.id))
            }
            for (track in stream.videoTracks) {
                peerConnection?.addTrack(track, listOf(stream.id))
            }
        }
    }

    private fun setupCallControls() {
        btnHangup.setOnClickListener { hangup() }
        btnSwitchCamera.setOnClickListener { videoCapturer?.switchCamera(null) }
        btnMute.setOnClickListener {
            localAudioTrack?.let {
                it.setEnabled(!it.enabled())
                btnMute.text = if (it.enabled()) "Mute" else "Unmute"
            }
        }
    }

    private fun listenToCallUpdates() {
        callEventListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (isCallEnded || !snapshot.exists()) {
                    if (!isCallEnded) hangup()
                    return
                }

                val call = snapshot.getValue(Call::class.java) ?: return

                if (targetUserId == null) {
                    isCaller = call.callerId == currentUserId
                    targetUserId = if (isCaller) call.calleeId else call.callerId
                    if (isCaller) {
                        peerConnection?.createOffer(sdpObserver, MediaConstraints())
                    }
                }

                when (call.status) {
                    CallStatus.ENDED, CallStatus.REJECTED -> {
                        hangup()
                        return
                    }
                    else -> {}
                }

                // Caller logic: Set remote answer
                if (isCaller && call.calleeSdp != null && peerConnection?.remoteDescription == null) {
                    val sdp = SessionDescription(SessionDescription.Type.ANSWER, call.calleeSdp.description)
                    peerConnection?.setRemoteDescription(sdpObserver, sdp)
                }
                // Callee logic: Set remote offer and create answer
                else if (!isCaller && call.callerSdp != null && peerConnection?.remoteDescription == null) {
                    val sdp = SessionDescription(SessionDescription.Type.OFFER, call.callerSdp.description)
                    peerConnection?.setRemoteDescription(sdpObserver, sdp)
                    peerConnection?.createAnswer(sdpObserver, MediaConstraints())
                }

                // Add ICE candidates from the other user
                val otherUserId = if (isCaller) call.calleeId else call.callerId
                snapshot.child("iceCandidates").child(otherUserId).children.forEach { candidateSnapshot ->
                    val candidateData = candidateSnapshot.getValue(IceCandidateData::class.java)
                    candidateData?.let {
                        val iceCandidate = IceCandidate(it.sdpMid, it.sdpMLineIndex, it.candidate)
                        if (peerConnection?.remoteDescription != null) {
                            peerConnection?.addIceCandidate(iceCandidate)
                        } else {
                            iceCandidateCache.add(iceCandidate)
                        }
                    }
                    candidateSnapshot.ref.removeValue() // Clean up processed candidate
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("CallActivity", "Call listener cancelled", error.toException())
                hangup()
            }
        }
        callsRef.child(callId!!).addValueEventListener(callEventListener!!)
    }

    private val peerConnectionObserver = object : PeerConnection.Observer {
        override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(p0: Boolean) {}
        override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
        override fun onDataChannel(p0: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddStream(p0: MediaStream?) {}
        override fun onRemoveStream(p0: MediaStream?) {}

        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track()
            runOnUiThread {
                if (track is VideoTrack) {
                    Log.d("CallActivity", "Remote video track received.")
                    track.addSink(remoteView)
                    remoteView.setMirror(false)
                } else if (track is AudioTrack) {
                    Log.d("CallActivity", "Remote audio track received.")
                }
            }
        }

        override fun onIceCandidate(candidate: IceCandidate?) {
            candidate?.let {
                val candidateData = IceCandidateData(it.sdpMid, it.sdpMLineIndex, it.sdp)
                callsRef.child(callId!!).child("iceCandidates").child(currentUserId!!).push().setValue(candidateData)
            }
        }

        override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
    }

    private val sdpObserver = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {
            peerConnection?.setLocalDescription(this, sdp)
            val sdpData = SessionDescriptionData(sdp?.type?.canonicalForm() ?: "", sdp?.description ?: "")
            if (isCaller) {
                if (peerConnection?.remoteDescription == null) { // This is the Offer
                    callsRef.child(callId!!).child("callerSdp").setValue(sdpData)
                    callsRef.child(callId!!).child("status").setValue(CallStatus.RINGING)
                }
            } else { // This is the Answer
                callsRef.child(callId!!).child("calleeSdp").setValue(sdpData)
                callsRef.child(callId!!).child("status").setValue(CallStatus.ACCEPTED)
            }
        }

        override fun onSetSuccess() {
            Log.d("CallActivity", "SDP set successfully. Processing ${iceCandidateCache.size} cached candidates.")
            iceCandidateCache.forEach { peerConnection?.addIceCandidate(it) }
            iceCandidateCache.clear()
        }

        override fun onCreateFailure(p0: String?) { Log.e("CallActivity", "SDP onCreateFailure: $p0") }
        override fun onSetFailure(p0: String?) { Log.e("CallActivity", "SDP onSetFailure: $p0") }
    }

    private fun hangup() {
        if (isCallEnded) return
        isCallEnded = true
        Log.d("CallActivity", "Hangup initiated.")
        Toast.makeText(this, "Call Ended", Toast.LENGTH_SHORT).show()

        callId?.let {
            callsRef.child(it).child("status").setValue(CallStatus.ENDED)
        }
        cleanup()
        finish()
    }

    private fun cleanup() {
        Log.d("CallActivity", "Cleaning up all WebRTC and view resources.")

        // 1. Stop camera and release capturer
        videoCapturer?.stopCapture()
        videoCapturer = null

        // 2. Release SurfaceViewRenderers
        localView.release()
        remoteView.release()

        // 3. Dispose of local media tracks
        localVideoTrack?.dispose()
        localAudioTrack?.dispose()

        // 4. Close and dispose of the PeerConnection
        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        // 5. Dispose of the PeerConnectionFactory
        peerConnectionFactory?.dispose()
        peerConnectionFactory = null

        // 6. Release the EGL context
        eglBase?.release()
        eglBase = null

        // 7. (Optional but recommended) Clean up user status in Firebase
        currentUserId?.let { db.getReference("users").child(it).child("callInfo").removeValue() }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Final safety net to ensure everything is cleaned up
        callEventListener?.let { callId?.let { id -> callsRef.child(id).removeEventListener(it) } }
        if (!isCallEnded) {
            hangup()
        }
    }
}