package com.example.prod

import android.app.Application
import android.util.Log
import com.example.prod.Models.Call
import com.example.prod.Models.CallStatus
import com.example.prod.Models.IceCandidateData
import com.example.prod.Models.SessionDescriptionData
import com.google.firebase.database.*
import org.webrtc.*
import org.webrtc.MediaStreamTrack.MediaType
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class WebRtcClient(
    private val application: Application,
    private val eglBase: EglBase,
    private val dbRef: DatabaseReference,
    private val callId: String,
    private val myId: String,
    private val listener: WebRtcClientListener
) {
    private val TAG = "WebRtcClient"
    private val peerConnectionFactory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null

    private var localVideoSource: VideoSource? = null
    private var localAudioSource: AudioSource? = null

    private var remoteAudioTrack: AudioTrack? = null // Add this variable
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null

    private var encryptedVideoSource: VideoSource? = null
    private var encryptedVideoTrack: VideoTrack? = null

    private var videoCapturer: CameraVideoCapturer? = null
    private var callListener: ValueEventListener? = null
    private var iceCandidateListener: ChildEventListener? = null

    private var myIceCandidatesPath: String = ""
    private var peerIceCandidatesPath: String = ""
     var currentCallKey: String = ""

    init {

//        val adm = JavaAudioDeviceModule.builder(application)
//            // JUGAAR: Force a frequency mismatch
//            // High pitched (Chipmunk Robot): Set rate high (e.g., 96000)
//            // Deep pitched (Giant Robot): Set rate low (e.g., 16000)
//            .setOutputSampleRate(16000)
//            .createAudioDeviceModule()



        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(application)
                .createInitializationOptions()
        )
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)

            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        listenForKey()
        // 1. Setup Video Source and Track
        localVideoSource = peerConnectionFactory.createVideoSource(false)
        localVideoTrack = peerConnectionFactory.createVideoTrack("local_video", localVideoSource)

        // 2. Setup Audio Source and Track
        localAudioSource = peerConnectionFactory.createAudioSource(MediaConstraints())
        localAudioTrack = peerConnectionFactory.createAudioTrack("local_audio", localAudioSource)

        encryptedVideoSource = peerConnectionFactory.createVideoSource(false)
        encryptedVideoTrack = peerConnectionFactory.createVideoTrack("encrypted_video", encryptedVideoSource)
        setupCallListener()
    }


    // Call this in your init {} block
    private fun listenForKey() {
        dbRef.child("chats/calls/$callId/key").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                currentCallKey = snapshot.getValue(String::class.java) ?: ""
                Log.d(TAG, "Call Key Sync: $currentCallKey")
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }



    fun initPeerConnection() {
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = peerConnectionFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate?.let {
                    val candidateData = IceCandidateData(it.sdpMid, it.sdpMLineIndex, it.sdp)
                    dbRef.child("chats/calls/$callId/$myIceCandidatesPath").push().setValue(candidateData)
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                transceiver?.receiver?.track()?.let {
                    if (it is VideoTrack) listener.onRemoteStreamAdded(it)
                }
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                listener.onConnectionStateChanged(state)
            }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onAddStream(p0: MediaStream?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onDataChannel(p0: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onConnectionChange(p0: PeerConnection.PeerConnectionState?) {}
            })

        // 🔥 FIX: Now that peerConnection is initialized, we add the tracks
//        localVideoTrack?.let { peerConnection?.addTrack(it) }
//        localAudioTrack?.let { peerConnection?.addTrack(it) }
        // Send the ENCRYPTED track to the peer
        encryptedVideoTrack?.let { peerConnection?.addTrack(it) }
        localAudioTrack?.let { peerConnection?.addTrack(it) }
    }

    fun startLocalVideoCapture(localRenderer: SurfaceViewRenderer) {
        val enumerator = Camera2Enumerator(application)
        val deviceName = enumerator.deviceNames.find { enumerator.isFrontFacing(it) } ?: enumerator.deviceNames.firstOrNull()

        if (deviceName != null) {
            videoCapturer = enumerator.createCapturer(deviceName, null)
            videoCapturer?.initialize(
                SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext),
                application,
                localVideoSource?.capturerObserver
            )
            videoCapturer?.startCapture(1280, 720, 30)

            // Local Preview (Clean)
            localVideoTrack?.addSink(localRenderer)

            // Send to Peer (Clean)
            localVideoTrack?.addSink { frame ->
                encryptedVideoSource?.capturerObserver?.onFrameCaptured(frame)
            }
        }
    }



    private fun setupCallListener() {
        val callRef = dbRef.child("chats/calls").child(callId)
        callListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val call = snapshot.getValue(Call::class.java) ?: return
                val isCaller = myId == call.callerId

                myIceCandidatesPath = if (isCaller) "callerIceCandidates" else "calleeIceCandidates"
                peerIceCandidatesPath =
                    if (isCaller) "calleeIceCandidates" else "callerIceCandidates"

                listenForIceCandidates()

                // Handle Offer
                if (call.callerSdp != null && !isCaller && peerConnection?.remoteDescription == null) {
                    val sdp = SessionDescription(
                        SessionDescription.Type.OFFER,
                        call.callerSdp.description
                    )
                    peerConnection?.setRemoteDescription(SdpObserverAdapter(), sdp)
                }

                // Handle Answer
                if (call.calleeSdp != null && isCaller && peerConnection?.remoteDescription == null) {
                    val sdp = SessionDescription(
                        SessionDescription.Type.ANSWER,
                        call.calleeSdp.description
                    )
                    peerConnection?.setRemoteDescription(SdpObserverAdapter(), sdp)
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        callRef.addValueEventListener(callListener!!)
    }

    fun createOffer() {
        peerConnection?.createOffer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                peerConnection?.setLocalDescription(SdpObserverAdapter(), sdp)
                val offerData =
                    SessionDescriptionData(sdp?.type?.canonicalForm() ?: "", sdp?.description ?: "")
                dbRef.child("chats/calls/$callId/callerSdp").setValue(offerData)
            }
        }, MediaConstraints())
    }

    fun createAnswer() {
        peerConnection?.createAnswer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                peerConnection?.setLocalDescription(SdpObserverAdapter(), sdp)
                val answerData =
                    SessionDescriptionData(sdp?.type?.canonicalForm() ?: "", sdp?.description ?: "")
                dbRef.child("chats/calls/$callId/calleeSdp").setValue(answerData)
                dbRef.child("chats/calls/$callId/status").setValue(CallStatus.ONGOING)
            }
        }, MediaConstraints())
    }

    private fun listenForIceCandidates() {
        if (peerIceCandidatesPath.isEmpty() || iceCandidateListener != null) return
        val iceRef = dbRef.child("chats/calls/$callId/$peerIceCandidatesPath")
        iceCandidateListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, p1: String?) {
                snapshot.getValue(IceCandidateData::class.java)?.let {
                    val candidate = IceCandidate(it.sdpMid, it.sdpMLineIndex, it.candidate)
                    peerConnection?.addIceCandidate(candidate)
                }
            }

            override fun onChildChanged(p0: DataSnapshot, p1: String?) {}
            override fun onChildRemoved(p0: DataSnapshot) {}
            override fun onChildMoved(p0: DataSnapshot, p1: String?) {}
            override fun onCancelled(p0: DatabaseError) {}
        }
        iceRef.addChildEventListener(iceCandidateListener!!)
    }



    fun toggleAudio(enable: Boolean) {
        localAudioTrack?.setEnabled(enable)
    }

    fun toggleVideo(enable: Boolean) {
        localVideoTrack?.setEnabled(enable)
    }

    fun close() {
        videoCapturer?.stopCapture()
        videoCapturer?.dispose()
        peerConnection?.close()
    }

    interface WebRtcClientListener {
        fun onRemoteStreamAdded(videoTrack: VideoTrack)
        fun onConnectionStateChanged(state: PeerConnection.IceConnectionState?)
    }

    open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.e("SDP", "Create Fail: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.e("SDP", "Set Fail: $error")
        }
    }



    // In your WebRtcClient or Activity

    fun processStream(frame: VideoFrame, enteredKey: String): VideoFrame {
        // 1. If the key entered by the user DOES NOT match the key in Firebase
        // OR if the user hasn't entered a key yet...
        Log.d("MIMIC",enteredKey+"----"+currentCallKey)
        if (enteredKey.trim() != currentCallKey.trim()) {
            toggleAudio(false)
            // We distort the frame to "hide" the video.
            // We use a fallback string "lock" if the input is totally empty.
            val distortionSalt = if (enteredKey.isEmpty()) "lock" else enteredKey
            return transform(frame, distortionSalt)
        }

        // 2. If the keys MATCH exactly, return the original clean frame
        return frame
    }

    fun transform(frame: VideoFrame, key: String): VideoFrame {
        val ascii = key.map { it.code }
        if (ascii.isEmpty()) return frame

        val i420 = frame.buffer.toI420() ?: return frame
        val width = i420.width
        val height = i420.height
        val random = Random(key.hashCode().toLong())

        // 1. MACROBLOCK SHUFFLE (Y Plane)
        // We treat the image as 16x16 blocks and swap them or offset them
        val blockSize = 16
        val yBuffer = i420.dataY
        val yStride = i420.strideY
        val tempRow = ByteArray(width)

        for (y in 0 until height step blockSize) {
            val rowKey = ascii[y % ascii.size]

            // Horizontal Jitter: Shift the entire 16-pixel high band
            val horizontalShift = (rowKey * 31) % width

            for (blockY in 0 until blockSize) {
                val currentY = y + blockY
                if (currentY >= height) break

                yBuffer.position(currentY * yStride)
                yBuffer.get(tempRow, 0, width)

                val scrambledRow = ByteArray(width)
                for (x in 0 until width) {
                    // Total randomization:
                    // Mix the shift, the key, and a pseudo-random bit per pixel
                    val newX = (x + horizontalShift + random.nextInt(4)) % width
                    val pixel = tempRow[x].toInt()

                    // Bitwise destruction: Keep only the most significant bits to create "blocks"
                    val encrypted = (pixel xor rowKey) xor random.nextInt(256)
                    scrambledRow[newX] = (encrypted and 0xF0).toByte() // High-contrast pixelation
                }

                yBuffer.position(currentY * yStride)
                yBuffer.put(scrambledRow, 0, width)
            }
        }

        // 2. CHROMA DESTRUCTION (U & V Planes)
        // Completely desync colors to create "static" rainbow noise
        val uvSize = (width / 2) * (height / 2)
        for (i in 0 until uvSize) {
            // Replace actual color with high-frequency key-based noise
            val noiseU = (random.nextInt(256) xor ascii[i % ascii.size]).toByte()
            val noiseV = (random.nextInt(256) xor ascii[(i + 1) % ascii.size]).toByte()

            i420.dataU.put(i, noiseU)
            i420.dataV.put(i, noiseV)
        }

        i420.dataY.rewind()
        i420.dataU.rewind()
        i420.dataV.rewind()

        return VideoFrame(i420, frame.rotation, frame.timestampNs)
    }

    fun applyOTP(frame: VideoFrame, otpKey: ByteArray): VideoFrame {
        val i420 = frame.buffer.toI420() ?: return frame

        // 1. Encrypt Y Plane (Luminance)
        val yBuffer = i420.dataY
        val ySize = i420.width * i420.height
        for (i in 0 until ySize) {
            if (i < otpKey.size) {
                val original = yBuffer.get(i).toInt()
                val keyByte = otpKey[i].toInt()
                yBuffer.put(i, (original xor keyByte).toByte())
            }
        }

        // 2. Encrypt U and V Planes (Chroma)
        val uvSize = (i420.width / 2) * (i420.height / 2)
        val uOffset = ySize // Start reading key from where Y left off

        for (i in 0 until uvSize) {
            if ((uOffset + i) < otpKey.size) {
                val u = i420.dataU.get(i).toInt()
                val v = i420.dataV.get(i).toInt()
                val keyByte = otpKey[uOffset + i].toInt()

                i420.dataU.put(i, (u xor keyByte).toByte())
                i420.dataV.put(i, (v xor keyByte.inv()).toByte())
            }
        }

        yBuffer.rewind()
        i420.dataU.rewind()
        i420.dataV.rewind()

        return VideoFrame(i420, frame.rotation, frame.timestampNs)
    }

    /**
     * Helper to generate a random key for the OTP.
     * The size should be (Width * Height) * 1.5 for YUV420.
     */
    fun generateSecureOTPKey(width: Int, height: Int): ByteArray {
        val size = (width * height * 3) / 2
        val key = ByteArray(size)
        SecureRandom().nextBytes(key)
        return key
    }




}