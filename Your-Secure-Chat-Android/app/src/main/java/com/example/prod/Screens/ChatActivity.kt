package com.example.prod

import ChatDBHelper
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Adapters.MessageAdapter
import com.example.prod.Controllers.AudioEffectUtils
import com.example.prod.Controllers.CallManager
import com.example.prod.Controllers.ChatMediaController
import com.example.prod.Models.Call
import com.example.prod.Models.CallInfo
import com.example.prod.Models.CallStatus
import com.example.prod.Models.Message
import com.example.prod.Repos.AuthRepository
import com.example.prod.Sockets.MessagingSocketManager
import com.example.prod.Utils.App
import com.example.prod.Utils.PrefsHelper
import com.example.prod.security.TextualEncryptionManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.Firebase
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.database
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID


class ChatActivity : AppCompatActivity() {

    // Unique request codes
    private val GALLERY_MEDIA_PICK_CODE = 1002
    private val PERMISSION_REQUEST_CODE = 1001
    private val MEDIA_PERMISSION_CODE = 1001
    private val VOICE_PERMISSION_CODE = 1003 // Dedicated code for Audio
    // --- UI Properties ---
    private lateinit var recyclerView: RecyclerView
    private lateinit var messageEditText: EditText
    private lateinit var sendButton: Button
    private lateinit var backButton: ImageButton
    private lateinit var usernameTextView: TextView
    private lateinit var statusTextView: TextView
    private lateinit var encryptionStatusCard: CardView
    private lateinit var encryptionStatusText: TextView
    private lateinit var setKeyButton: Button
    private lateinit var encryptionIcon: ImageView
    private lateinit var lockIcon: ImageView
    private lateinit var callButton: ImageButton
    private lateinit var videoCallButton: ImageButton
    private lateinit var moreOptionsButton: ImageButton
    private lateinit var attachmentButton: ImageButton
    private lateinit var inputLockIcon: ImageView
    private lateinit var headerCard: CardView
    private lateinit var normalInputLayout: LinearLayout
    private lateinit var recordingLayout: LinearLayout
    private lateinit var recordingTimer: TextView
    private lateinit var recordingDot: ImageView
    private lateinit var recordButton: Button

    // --- Media Properties ---
    private var mediaRecorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioFilePath: String = ""
    private var isRecording = false

    // --- Chat Logic Properties ---
    private var FIRST_MESSAGE: String? = null
    private lateinit var dbHelper: ChatDBHelper
    private val messages = mutableListOf<Message>()
    private lateinit var messageAdapter: MessageAdapter
    private var isKeySet = false
    private var encryptionKey = ""
    private var currentUsername = "CurrentUser"
    private lateinit var roomId: String
    private lateinit var partnerUsername: String
    private lateinit var repo: MessageRepository
    private var childListener: ChildEventListener? = null
    private lateinit var socketManager: MessagingSocketManager
    private lateinit var sharedPrefs: SharedPreferences

    // --- Timer Logic ---
    private var secondsElapsed = 0
    private val timerHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            secondsElapsed++
            val mins = secondsElapsed / 60
            val secs = secondsElapsed % 60
            recordingTimer.text = String.format("%02d:%02d", mins, secs)
            recordingDot.visibility = if (recordingDot.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
            timerHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        initializeViews()
        setupChatContext()
        setupRecyclerView()
        setupListeners()
        // --- Initialize Swipe Logic ---
        setupSwipeToDelete()
        InitMessagingSocket()
        handleRemoteMessages()
        loadSavedPreferences()
    }

    private fun setupRecyclerView() {
        // 1. Initialize the Adapter with the mutable list and context data
        messageAdapter = MessageAdapter(messages, currentUsername, roomId,baseContext)

        recyclerView.apply {
            // 2. Set the LayoutManager to stack from the end
            layoutManager = LinearLayoutManager(this@ChatActivity).apply {
                stackFromEnd = true
            }

            // 3. Attach the adapter
            adapter = messageAdapter

            // 4. (Optional) Disable blink animations for a smoother feel
            itemAnimator = null
        }

        // 5. Load local history from SQLite/Room
        val localHistory = dbHelper.getMessagesByRoom(roomId)

        if (localHistory.isNotEmpty()) {
            messages.clear()

            localHistory.forEach {
                if (it.message_type == "audio") {
                    // Keep only placeholder for UI
                    it.text = it.text   // keep if you need playback
                }
                messages.add(it)
            }

            messageAdapter.notifyDataSetChanged()
            scrollToBottom()
        }
    }
    private fun initializeViews() {
        recyclerView = findViewById(R.id.messages_recycler_view)
        messageEditText = findViewById(R.id.message_input)
        sendButton = findViewById(R.id.send_button)
        backButton = findViewById(R.id.back_button)
        usernameTextView = findViewById(R.id.username_text)
        statusTextView = findViewById(R.id.status_text)
        encryptionStatusCard = findViewById(R.id.encryption_status_card)
        encryptionStatusText = findViewById(R.id.encryption_status_text)
        setKeyButton = findViewById(R.id.set_key_button)
        encryptionIcon = findViewById(R.id.encryption_icon)
        lockIcon = findViewById(R.id.lock_icon)
        callButton = findViewById(R.id.call_button)
        videoCallButton = findViewById(R.id.video_call_button)
        moreOptionsButton = findViewById(R.id.more_options_button)
        moreOptionsButton.visibility= View.GONE
        attachmentButton = findViewById(R.id.attachment_button)
        inputLockIcon = findViewById(R.id.input_lock_icon)
        headerCard = findViewById(R.id.header_card)
        normalInputLayout = findViewById(R.id.normal_input_layout)
        recordingLayout = findViewById(R.id.recording_layout)
        recordingTimer = findViewById(R.id.recording_timer)
        recordingDot = findViewById(R.id.recording_dot)
        recordButton = findViewById(R.id.record_button)
        sharedPrefs = getSharedPreferences("SecurityPrefs", Context.MODE_PRIVATE)


    }



    private fun loadSavedPreferences() {
        val savedKey = sharedPrefs.getString("default_encryption_key", "")

        if(savedKey!=null && savedKey?.length!=0){
            encryptionKey=savedKey
            encryptionStatusText.text = "End-to-end encryption enabled"
            setKeyButton.text = "Change Key"
            isKeySet=true
        }

    }

    private fun setupChatContext() {
        roomId = intent.getStringExtra("ROOM_ID") ?: ""
        currentUsername = intent.getStringExtra("IAM") ?: "GUEST"
        partnerUsername = intent.getStringExtra("PARTNER_USERNAME") ?: "Unknown"
        FIRST_MESSAGE = intent.getStringExtra("NEW_MESSAGE") ?: null

        listenToPartnerActivity(partnerUsername)
        CallManager.initPartner(partnerUsername)
        dbHelper = ChatDBHelper(this)

        usernameTextView.text = partnerUsername

        updateEncryptionStatus(encryptionKey)
    }

    private fun listenToPartnerActivity(username: String) {
        val userRepo = UserRepository(username)
        userRepo.listenUserChanges(
            onUserUpdated = { user ->
                statusTextView.text = if (user.online) "Online" else "last seen at ${App.formatTimestamp(user.lastSeen!!.toLong())}"
            },
            onUserDeleted = { statusTextView.text = "User Deleted" },
            onError = { Log.e("UserRepo", "Error: $it") }
        )
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun setupRecordTouchListener() {
        recordButton.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    if (!hasVoicePermissions()) {
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(android.Manifest.permission.RECORD_AUDIO),
                            VOICE_PERMISSION_CODE
                        )
                        return@setOnTouchListener false // Block the touch until permission is granted
                    }
                    normalInputLayout.visibility = View.GONE
                    recordingLayout.visibility = View.VISIBLE
                    headerCard.visibility = View.GONE
                    v.animate().scaleX(1.4f).scaleY(1.4f).setDuration(200).start()

                    secondsElapsed = 0
                    timerHandler.postDelayed(timerRunnable, 1000)
                    startAudioRecording()
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    timerHandler.removeCallbacks(timerRunnable)
                    stopRecordingOnly()

                    if (event.x < -200) {
                        java.io.File(audioFilePath).delete()
                        Toast.makeText(this, "Cancelled", Toast.LENGTH_SHORT).show()
                    } else {
                        showVoiceReviewDialog(audioFilePath)
                    }

                    normalInputLayout.visibility = View.VISIBLE
                    recordingLayout.visibility = View.GONE
                    headerCard.visibility = View.VISIBLE
                    if (!isKeySet) encryptionStatusCard.visibility = View.VISIBLE
                    v.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
                    true
                }
                else -> false
            }
        }
    }

    private fun startAudioRecording() {
        audioFilePath = "${externalCacheDir?.absolutePath}/recording_${System.currentTimeMillis()}.mp3"
        mediaRecorder = MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(audioFilePath)
            try {
                prepare()
                start()
                isRecording = true
            } catch (e: Exception) { Log.e("AudioRecord", "Failed: ${e.message}") }
        }
    }

    private fun stopRecordingOnly() {
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            isRecording = false
        } catch (e: Exception) { Log.e("AudioRecord", "Stop error") }
    }


    private fun sendVoiceMessage(path: String, encrypt: Boolean, effectName: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val file = java.io.File(path)
            if (!file.exists()) return@launch

            // 1. Convert audio file to Base64
            val audioBytes = file.readBytes()
            var audioString = android.util.Base64.encodeToString(audioBytes, android.util.Base64.DEFAULT)

            // 2. Encrypt if security key is set
            if (encrypt && isKeySet) {
                audioString = TextualEncryptionManager.encrypt(audioString, encryptionKey)
            }

            // 3. TAGGING SYSTEM: Format as "audio|effect" (e.g., "audio|robot")
            // This is the critical part that tells the receiver which effect to use.
            val taggedType = "audio|$effectName"

            val voiceMsg = Message(
                roomId = roomId,
                id = UUID.randomUUID().toString(),
                text = audioString,
                sender = currentUsername,
                timestamp = System.currentTimeMillis(),
                isEncrypted = encrypt && isKeySet,
                message_type = taggedType // Effect sent as metadata here
            )

            withContext(Dispatchers.Main) {
                // 4. Send via Socket and Save locally
                socketManager.sendMessage(roomId, partnerUsername, voiceMsg)
                dbHelper.saveMessage(voiceMsg)

                // 5. Update UI
                messages.add(voiceMsg)
                messageAdapter.notifyItemInserted(messages.size - 1)
                scrollToBottom()
            }
        }
    }
    private fun showVoiceReviewDialog(path: String) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_voice_review, null)
        val dialog = MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialog_Rounded)
            .setView(dialogView)
            .setCancelable(false)
            .create()
        val playBtn = dialogView.findViewById<ImageView>(R.id.btn_play_preview)
        val progressBar = dialogView.findViewById<ProgressBar>(R.id.playback_progress)
        val chipGroup = dialogView.findViewById<com.google.android.material.chip.ChipGroup>(R.id.filter_chip_group)
        val btnSend = dialogView.findViewById<Button>(R.id.btn_send_voice)
        val btnDiscard = dialogView.findViewById<Button>(R.id.btn_discard)
        val enc_tv = dialogView.findViewById<TextView>(R.id.tv_enc_text)
        val encryptSwitch = dialogView.findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.switch_encrypt_voice)

        if (!isKeySet) {
            encryptSwitch.isChecked = false
            encryptSwitch.isEnabled = false // User cannot toggle it
            // Optional: Add a helper toast or text to explain why
            encryptSwitch.alpha = 0.5f // Make it look faded/disabled
            encryptSwitch.text = "Encryption (Set key first)"
        } else {
            encryptSwitch.isChecked = true
            encryptSwitch.isEnabled = true
            encryptSwitch.text = "Encrypt Voice Message"
            encryptSwitch.alpha = 1.0f
        }
        chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                // Stop any current playback to prevent overlapping
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
                playBtn.setImageResource(R.drawable.play_button)
                progressBar.progress = 0

                val effectName = when (checkedIds.first()) {
                    R.id.chip_robot -> "Robot"
                    R.id.chip_high -> "High Pitch"
                    else -> "Normal"
                }
                Toast.makeText(this, "Applying $effectName effect...", Toast.LENGTH_SHORT).show()
            }
        }

        val progressHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val updateProgressTask = object : Runnable {
            override fun run() {
                mediaPlayer?.let {
                    if (it.isPlaying) {
                        progressBar.progress = it.currentPosition
                        progressHandler.postDelayed(this, 100)
                    } else if (it.currentPosition >= it.duration - 100) {
                        playBtn.setImageResource(R.drawable.play_button)
                        progressBar.progress = 0
                    }
                }
            }
        }

        playBtn.setOnClickListener {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
                playBtn.setImageResource(R.drawable.play_button)
            } else {
                playWithProfessionalEffects(path, chipGroup.checkedChipId)
                progressBar.max = mediaPlayer?.duration ?: 0
                playBtn.setImageResource(R.drawable.pause_button)
                progressHandler.post(updateProgressTask)
            }
        }

        btnDiscard.setOnClickListener {
            mediaPlayer?.release()
            mediaPlayer = null
            java.io.File(path).delete()
            dialog.dismiss()
        }

        btnSend.setOnClickListener {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null

            // Convert the Chip ID to a shared string tag
            val effectTag = when (chipGroup.checkedChipId) {
                R.id.chip_robot -> "robot"
                R.id.chip_high -> "high"
                else -> "none"
            }

            // Pass the tag to the sender function
            sendVoiceMessage(audioFilePath, encryptSwitch.isChecked, effectTag)
            dialog.dismiss()
        }


        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
    }
    private fun playWithProfessionalEffects(path: String, chipId: Int) {
        // CRITICAL: Always release before creating a new instance
        mediaPlayer?.stop()
        mediaPlayer?.release()
        mediaPlayer = null

        mediaPlayer = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                // Map chip ID to string name
                val effectName = when (chipId) {
                    R.id.chip_robot -> "robot"
                    R.id.chip_high -> "high"
                    else -> "none"
                }
                playbackParams = AudioEffectUtils.applyEffect(PlaybackParams(), effectName)
            }
            start()
        }
    }

    private fun setupSwipeToDelete() {
        val swipeHandler = object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
            0,
            androidx.recyclerview.widget.ItemTouchHelper.LEFT // Only swipe to left
        ) {
            override fun onMove(
                rv: RecyclerView,
                vh: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val messageToDelete = messages[position]

                // 1. Remove from Firebase
                if (messageToDelete.firebase_key != null) {
                    val roomsRef = com.google.firebase.database.FirebaseDatabase.getInstance()
                        .getReference("chats/rooms/${roomId}/messages")
                    com.example.prod.FirebaseHelper<Message>(roomsRef, Message::class.java)
                        .delete(messageToDelete.firebase_key!!, onComplete = {})
                }

                // 2. Remove from Local SQLite Database
                lifecycleScope.launch(Dispatchers.IO) {
                    dbHelper.deleteMessage(messageToDelete.id)
                }

                // 3. Update the UI list and Adapter
                messages.removeAt(position)
                messageAdapter.notifyItemRemoved(position)

                Toast.makeText(this@ChatActivity, "Message deleted", Toast.LENGTH_SHORT).show()
            }
        }

        val itemTouchHelper = androidx.recyclerview.widget.ItemTouchHelper(swipeHandler)
        itemTouchHelper.attachToRecyclerView(recyclerView)
    }

    private fun InitMessagingSocket() {
        socketManager = MessagingSocketManager(PrefsHelper().getUserName(baseContext).toString(), baseContext)
        socketManager.onConnected = { socketManager.joinRoom(roomId) }
        socketManager.onMessageReceived = { msg ->
            runOnUiThread {
                Log.d("MESSAGE-RECEIVED",msg.toString())
                if (msg.message_type == "audio") {
                    // Replace large base64 with placeholder
                    msg.text = msg.text  // keep internally if needed
                }

                msg.roomId = roomId
                dbHelper.saveMessage(msg)
                messages.add(msg)
                messageAdapter.notifyItemInserted(messages.size - 1)
                scrollToBottom()
            }
        }
        socketManager.connect()
    }

    private fun handleRemoteMessages() {
        repo = MessageRepository(roomId)
        childListener = repo.listenMessages(
            onAdded = { msg, id ->
                msg.firebase_key = id
                if (!msg.sender.equals(currentUsername) || messages.none { it.id == msg.id }) {
                    messages.add(msg)
                    messageAdapter.notifyItemInserted(messages.size - 1)
                    scrollToBottom()
                }
            },
            onChanged = { msg, id ->
                val idx = messages.indexOfFirst { it.id == id }
                if (idx != -1) { messages[idx] = msg; messageAdapter.notifyItemChanged(idx) }
            },
            onRemoved = { id ->
                val idx = messages.indexOfFirst { it.id == id }
                if (idx != -1) { messages.removeAt(idx); messageAdapter.notifyItemRemoved(idx) }
            },
            onMoved = { msg, id -> /* not needed in chat usually */ },
            onError = { err -> Log.e("ChatActivity", "Listen error: $err") }
        )
    }

    private fun updateEncryptionStatus(key: String) {
        if (key.isNotEmpty()) messageAdapter.setDecryptionKey(encryptionKey)
        if (isKeySet) {
            encryptionStatusCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green_transparent))
            encryptionStatusText.text = "End-to-end encryption enabled"
            setKeyButton.text = "Change Key"
        }
    }

    private fun showKeySetupDialog() {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_key_setup, null)
        val keyInput = dialogView.findViewById<EditText>(R.id.key_input)
        val submitButton = dialogView.findViewById<Button>(R.id.submit_button)
        val dialog = MaterialAlertDialogBuilder(this).setView(dialogView).setBackground(ContextCompat.getDrawable(this, android.R.color.transparent)).create()

        val closeButton = dialogView.findViewById<ImageButton>(R.id.close_button)
        val toggleVisibilityButton = dialogView.findViewById<ImageButton>(R.id.toggle_visibility_button)
        val generateKeyButton = dialogView.findViewById<Button>(R.id.generate_key_button)
        val cancelButton = dialogView.findViewById<Button>(R.id.cancel_button)
        var showKey = false


        if (isKeySet) keyInput.setText(encryptionKey)
        closeButton.setOnClickListener { dialog.dismiss() }
        cancelButton.setOnClickListener { dialog.dismiss() }
        toggleVisibilityButton.setOnClickListener {
            showKey = !showKey
            keyInput.inputType = if (showKey) {
                android.text.InputType.TYPE_CLASS_TEXT
            } else {
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            toggleVisibilityButton.setImageResource(
                if (showKey) R.drawable.ic_eye_off else R.drawable.ic_eye
            )
            keyInput.setSelection(keyInput.text.length)
        }

        generateKeyButton.setOnClickListener {
            val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
            val result = (1..16).map { chars.random() }.joinToString("")
            keyInput.setText(result)
        }
        submitButton.setOnClickListener {
            val key = keyInput.text.toString().trim()
            if (key.isNotEmpty()) {
                encryptionKey = key
                isKeySet = true
                messages.forEach { it.isDecrypted = false }
                updateEncryptionStatus(key)
                messageAdapter.notifyDataSetChanged()
                dialog.dismiss()
            }
        }
        dialog.show()
    }


    private fun startCall(type: String) {
        val currentUser = CallManager.CurrentUser
        val partnerUser = CallManager.PartnerUser

        if (currentUser == null) {
            Toast.makeText(this, "Current user is null", Toast.LENGTH_SHORT).show()
            return
        }
        if (partnerUser == null) {
            Toast.makeText(this, "Partner user is null", Toast.LENGTH_SHORT).show()
            return
        }

        // Prevent calling if partner is busy || bypassing
//        if (partnerUser.callInfo != null || false) {
//            Toast.makeText(this, "Partner busy in another call", Toast.LENGTH_SHORT).show()
//            return
//        }

        // Firebase references
        val db = Firebase.database
        val callsRef = db.getReference("chats/calls")

        val callerId = currentUser.uid
        val calleeId = partnerUser.uid
        val callId = callsRef.push().key ?: return

        // Build call data
        val callInfoCaller = CallInfo(callId, type, role = "caller", from = callerId , to = calleeId)
        val callInfoCallee = CallInfo(callId, type,role="callee" , from = callerId , to = calleeId)
        val newCall = Call(
            callId = callId,
            callerId = callerId,
            key = encryptionKey,
            calleeId = calleeId,
            status = CallStatus.RINGING
        )

        // Updates for both users + calls
        val updates = mapOf<String, Any?>(
            "chats/users/$callerId/callInfo" to callInfoCaller,
            "chats/users/$calleeId/callInfo" to callInfoCallee,
            "chats/calls/$callId" to newCall
        )

        db.reference.updateChildren(updates).addOnSuccessListener {
            Log.d("CALL_START", "✅ Call started with $calleeId [$type]")

            // Save attributes locally (optional)
            PrefsHelper().saveCallAttributes(
                context = baseContext,
                caller = callerId,
                callee = calleeId,
                chatroomKey = callId
            )

            // Launch correct call activity
            val intent = if (type == "audio") {
                Intent(this, AudioCallActivity::class.java)
            } else {
                Intent(this, VideoCallActivity::class.java)
            }
            intent.putExtra("CALL_ID", callId)
            intent.putExtra("CALL_TYPE", type)
            intent.putExtra("USER_ID", calleeId)
            intent.putExtra("ROLE", "caller")
            intent.putExtra("MY_ID", callerId)


            startActivity(intent)

        }.addOnFailureListener {
            Toast.makeText(this, "❌ Failed to place the call", Toast.LENGTH_SHORT).show()
            Log.e("CALL_START", "Failed: ${it.message}")
        }
    }


    private fun setupListeners() {
        backButton.setOnClickListener { finish() }
        sendButton.setOnClickListener { handleTextSend() }
        setKeyButton.setOnClickListener { showKeySetupDialog() }
        callButton.setOnClickListener { startCall("audio") }
        videoCallButton.setOnClickListener { startCall("video") }
        messageEditText.addTextChangedListener {
            val hasText = it.toString().trim().isNotEmpty()
            sendButton.visibility = if (hasText) View.VISIBLE else View.GONE
            recordButton.visibility = if (hasText) View.GONE else View.VISIBLE
        }
        attachmentButton.setOnClickListener { startMediaPickerProcess() }
        setupRecordTouchListener()
    }

    private fun handleTextSend() {
        var text = messageEditText.text.toString().trim()
        if (text.isNotEmpty()) {
            val isEnc = isKeySet
            if (isEnc) text = TextualEncryptionManager.encrypt(text, encryptionKey)
            val msg = Message(
                roomId=roomId,
                id = UUID.randomUUID().toString(),
                text = text,
                message_type = "message",
                sender = currentUsername,
                timestamp = System.currentTimeMillis(),
                isEncrypted = isEnc,
                isDecrypted = false
            )
            socketManager.sendMessage(roomId, partnerUsername, msg)
            lifecycleScope.launch(Dispatchers.IO) { dbHelper.saveMessage(msg) }
            messages.add(msg)
            messageAdapter.notifyItemInserted(messages.size - 1)
            messageEditText.text.clear()
            scrollToBottom()
        }
    }

    private fun scrollToBottom() { if (messages.isNotEmpty()) recyclerView.scrollToPosition(messages.size - 1) }


    /**
     * Step 1: Entry point to check permissions before opening gallery
     */
    private fun startMediaPickerProcess() {
        if (hasRequiredPermissions()) {
            openGallery()
        } else {
            requestRequiredPermissions()
        }
    }

    /**
     * Step 2: Open Gallery for a SINGLE Image or Video
     */
    private fun openGallery() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            val mimeTypes = arrayOf("image/*", "video/*")
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) // Strictly single selection
        }
        startActivityForResult(Intent.createChooser(intent, "Select Media"), GALLERY_MEDIA_PICK_CODE)
    }

    /**
     * Step 3: Check permissions based on Android Version
     */
    private fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val imagePerm =
                ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_MEDIA_IMAGES)
            val videoPerm =
                ContextCompat.checkSelfPermission(this,android.Manifest.permission.READ_MEDIA_VIDEO)
            imagePerm == PackageManager.PERMISSION_GRANTED && videoPerm == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Step 4: Request permissions dynamically
     */
    private fun requestRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO),
                PERMISSION_REQUEST_CODE
            )
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE),
                PERMISSION_REQUEST_CODE
            )
        }
    }

    /**
     * Step 5: Handle Permission Results
     */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        val isGranted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED

        when (requestCode) {
            MEDIA_PERMISSION_CODE -> {
                if (isGranted) openGallery()
                else Toast.makeText(this, "Gallery permission denied", Toast.LENGTH_SHORT).show()
            }
            VOICE_PERMISSION_CODE -> {
                if (isGranted) {
                    Toast.makeText(this, "Microphone access granted! Hold to record.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Voice recording requires microphone access", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }


    // Check specifically for Microphone
    private fun hasVoicePermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    /**
     * Step 6: Handle Gallery Selection Result
     */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == GALLERY_MEDIA_PICK_CODE && resultCode == RESULT_OK) {
            val selectedUri: Uri? = data?.data
            if (selectedUri != null) {
                handleSelectedMedia(selectedUri)
            }
        }
    }

    /**
     * Final Step: Process the selected Uri
     */
    private fun handleSelectedMedia(uri: Uri) {
        val mimeType = contentResolver.getType(uri) ?: ""
        val isImage = mimeType.startsWith("image")
        val isVideo = mimeType.startsWith("video")

        // Inflate the preview dialog
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_media_preview, null)
        val dialog = MaterialAlertDialogBuilder(this, R.style.MaterialAlertDialog_Rounded)
            .setView(dialogView)
            .setCancelable(false)
            .create()

        // Find Views in Dialog
        val imagePreview = dialogView.findViewById<ImageView>(R.id.img_preview)
        val videoPreview = dialogView.findViewById<android.widget.VideoView>(R.id.video_preview)
        val videoPlayIcon = dialogView.findViewById<ImageView>(R.id.video_play_icon)
        val btnSend = dialogView.findViewById<Button>(R.id.btn_send_media)
        val btnDiscard = dialogView.findViewById<Button>(R.id.btn_discard_media)
        val encryptSwitch = dialogView.findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.switch_encrypt_media)

        // 1. Setup Visibility & Content based on Type
        if (isImage) {
            imagePreview.visibility = View.VISIBLE
            videoPreview.visibility = View.GONE
            videoPlayIcon.visibility = View.GONE
            imagePreview.setImageURI(uri)
        } else {
            imagePreview.visibility = View.GONE
            videoPreview.visibility = View.VISIBLE
            videoPlayIcon.visibility = View.VISIBLE
            videoPreview.setVideoURI(uri)

            videoPlayIcon.setOnClickListener {
                videoPlayIcon.visibility = View.GONE
                videoPreview.start()
            }
            videoPreview.setOnCompletionListener { videoPlayIcon.visibility = View.VISIBLE }
        }

        // 2. Setup Encryption Switch (Matching your Voice logic)
        if (!isKeySet) {
            encryptSwitch.isChecked = false
            encryptSwitch.isEnabled = false
            encryptSwitch.alpha = 0.5f
            encryptSwitch.text = "Encryption (Set key first)"
        } else {
            encryptSwitch.isChecked = true
            encryptSwitch.isEnabled = true
            encryptSwitch.text = "Encrypt Media"
        }

        // 3. Button Listeners
        btnDiscard.setOnClickListener { dialog.dismiss() }

        btnSend.setOnClickListener {
            dialog.dismiss()
            val typeTag = if (isImage) "image" else "video"
            processAndSendMedia(uri, typeTag, encryptSwitch.isChecked)
        }

        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
    }



    /**
     * Heavy processing moved to a separate function to keep the UI clean
     */
    private fun processAndSendMedia(uri: Uri, type: String, encrypt: Boolean) {
        // Ensure you use the correct Repository class
        val mediaRepo = AuthRepository(this)

        lifecycleScope.launch {
            Toast.makeText(this@ChatActivity, "Encrypting & Uploading...", Toast.LENGTH_SHORT).show()

            // 1. Upload the file (Encrypted inside the repo)
            val serverUrl = mediaRepo.uploadEncryptedFileLocally(uri, encrypt && isKeySet, encryptionKey)

            if (serverUrl != null) {
                // 2. The 'text' now stores the URL of the encrypted file
                val mediaMsg = Message(
                    roomId = roomId,
                    id = UUID.randomUUID().toString(),
                    text = serverUrl,
                    message_type = type, // "image", "video", or "audio"
                    sender = currentUsername,
                    timestamp = System.currentTimeMillis(),
                    isEncrypted = encrypt && isKeySet,
                    isDecrypted = false
                )

                // 3. Send and Save
                socketManager.sendMessage(roomId, partnerUsername, mediaMsg)
                dbHelper.saveMessage(mediaMsg)

                messages.add(mediaMsg)
                messageAdapter.notifyItemInserted(messages.size - 1)
                scrollToBottom()
            } else {
                Toast.makeText(this@ChatActivity, "Upload Failed", Toast.LENGTH_SHORT).show()
            }
        }
    }


    private fun showSettingsDialog() {
        AlertDialog.Builder(this)
            .setTitle("Permission Required")
            .setMessage("Gallery access is permanently disabled. Please enable it in Settings.")
            .setPositiveButton("Settings") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    val uri = Uri.fromParts("package", packageName, null)
                    data = uri
                }
                startActivity(intent)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }




    override fun onDestroy() {
        super.onDestroy()
        socketManager.disconnect()
        mediaPlayer?.release()
        ChatMediaController.stopAll { }

    }

    override fun onBackPressed() {
        CallManager.removePartner()
        super.onBackPressed()
        ChatMediaController.stopAll { }

    }

    override fun onPause() {
        super.onPause()
        // Optional: Stop all if user leaves app or gets a call
        ChatMediaController.stopAll { messageAdapter.notifyDataSetChanged() }
    }








}