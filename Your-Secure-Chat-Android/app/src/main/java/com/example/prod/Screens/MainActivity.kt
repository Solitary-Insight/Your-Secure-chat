package com.example.prod // Your package name

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Models.Call
import com.example.prod.Models.CallInfo
import com.example.prod.Models.CallStatus
import com.example.prod.Models.User
import com.google.firebase.Firebase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.database

class MainActivity : ComponentActivity() {

    private lateinit var etUsername: EditText
    private lateinit var btnLogin: Button
    private lateinit var tvStatus: TextView
    private lateinit var rvUsers: RecyclerView

    private lateinit var userAdapter: UserAdapter

    private var currentUsername: String? = null
    private val db = Firebase.database
    private val usersRef = db.getReference("chats/users")
    private val callsRef = db.getReference("chats/calls")

    private var userValueListener: ValueEventListener? = null
    private var incomingCallListener: ValueEventListener? = null

    // --- NEW: To manage the incoming call dialog and its listener ---
    private var incomingCallDialog: AlertDialog? = null
    private var callStatusListener: ValueEventListener? = null

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms.entries.all { it.value }
        if (!granted) {
            Toast.makeText(this, "Camera/audio permissions required for calls", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Request permissions early
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }

        etUsername = findViewById(R.id.etUsername)
        btnLogin = findViewById(R.id.btnLogin)
        tvStatus = findViewById(R.id.tvStatus)
        rvUsers = findViewById(R.id.rvUsers)

        setupRecyclerView()

        btnLogin.setOnClickListener {
            val username = etUsername.text.toString().trim()
            if (username.isNotEmpty()) {
                login(username)
            } else {
                Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupRecyclerView() {
        userAdapter = UserAdapter { user, type ->
            // On Call button clicked
            initiateCall(user, type)
        }
        rvUsers.layoutManager = LinearLayoutManager(this)
        rvUsers.adapter = userAdapter
    }

    private fun login(username: String) {
        currentUsername = username
        val user = User(uid = username, name = username, online = true)

        // Set user data and online status
        usersRef.child(username).setValue(user)
        usersRef.child(username).onDisconnect().updateChildren(mapOf("online" to false, "lastSeen" to System.currentTimeMillis()))

        tvStatus.text = "Logged in as: $username"
        etUsername.isEnabled = false
        btnLogin.isEnabled = false

        listenForUsers()
        listenForIncomingCall()
    }

    private fun listenForUsers() {
        userValueListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    userAdapter.updateUsers(emptyList())
                    return
                }
                val allUsers = snapshot.children.mapNotNull { it.getValue(User::class.java) }
                val otherUsers = allUsers.filter { it.uid != currentUsername }
                runOnUiThread {
                    userAdapter.updateUsers(otherUsers)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                Log.e("MainActivity", "Failed to read users.", error.toException())
            }
        }
        usersRef.addValueEventListener(userValueListener!!)
    }

    private fun listenForIncomingCall() {
        incomingCallListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val user = snapshot.getValue(User::class.java)
                // If callInfo is set and dialog isn't already showing, there's an incoming call
                if (user?.callInfo != null && incomingCallDialog?.isShowing != true) {
                    showIncomingCallDialog(user.callInfo!!)
                }
            }
            override fun onCancelled(error: DatabaseError) {
                Log.e("MainActivity", "Call listener cancelled.", error.toException())
            }
        }
        usersRef.child(currentUsername!!).addValueEventListener(incomingCallListener!!)
    }

    // --- MODIFIED: This function now listens to the call state ---
    private fun showIncomingCallDialog(callInfo: CallInfo) {
        // Remove any previous listener to be safe
        callStatusListener?.let { callsRef.child(callInfo.callKey).removeEventListener(it) }

        callStatusListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val call = snapshot.getValue(Call::class.java)
                // If call is ended, rejected, or doesn't exist, dismiss the dialog
                if (call == null || call.status == CallStatus.ENDED || call.status == CallStatus.REJECTED) {
                    incomingCallDialog?.dismiss()
                    // Clean up the callInfo on the user node if the call was cancelled remotely
                    usersRef.child(currentUsername!!).child("callInfo").removeValue()
                    // Remove the listener as it's no longer needed
                    callsRef.child(callInfo.callKey).removeEventListener(this)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("MainActivity", "Call status listener cancelled.", error.toException())
            }
        }

        // Attach the listener to the specific call object in Firebase
        callsRef.child(callInfo.callKey).addValueEventListener(callStatusListener!!)

        callsRef.child(callInfo.callKey).get().addOnSuccessListener { snapshot ->
            val call = snapshot.getValue(Call::class.java)
            if (call != null) {
                incomingCallDialog = AlertDialog.Builder(this)
                    .setTitle("Incoming Call")
                    .setMessage("Call from ${call.callerId}")
                    .setPositiveButton("Accept") { _, _ ->
                        acceptCall(callInfo)
                    }
                    .setNegativeButton("Reject") { _, _ ->
                        rejectCall(callInfo)
                    }
                    .setCancelable(false)
                    .setOnDismissListener {
                        // When dialog is dismissed (by any means), remove the listener
                        callStatusListener?.let {
                            callsRef.child(callInfo.callKey).removeEventListener(it)
                        }
                        incomingCallDialog = null
                    }
                    .show()
            }
        }
    }

    private fun acceptCall(callInfo: CallInfo) {
        callsRef.child(callInfo.callKey).child("status").setValue(CallStatus.ACCEPTED)
            .addOnSuccessListener {
                val intent = Intent(this, CallActivity::class.java)
                intent.putExtra("CALL_ID", callInfo.callKey)
                intent.putExtra("CALL_TYPE", callInfo.type)
                intent.putExtra("USER_ID", currentUsername)
                startActivity(intent)
            }
    }

    // --- MODIFIED: Fixed bug from "callKey" to "callInfo" ---
    private fun rejectCall(callInfo: CallInfo) {
        callsRef.child(callInfo.callKey).child("status").setValue(CallStatus.REJECTED)
        usersRef.child(currentUsername!!).child("callInfo").removeValue()
    }

    private fun initiateCall(targetUser: User, type: String) {
        val callerId = currentUsername ?: return
        val calleeId = targetUser.uid
        val callId = callsRef.push().key ?: return

        val newCall = Call(
            callId = callId,
            callerId = callerId,
            calleeId = calleeId,
            status = CallStatus.RINGING
        )

        callsRef.child(callId).setValue(newCall).addOnSuccessListener {
            val callInfoCaller = CallInfo(callId, type, role = "caller")
            val callInfoCallee = CallInfo(callId, type,role="callee")
            usersRef.child(callerId).child("callInfo").setValue(callInfoCaller)
            usersRef.child(calleeId).child("callInfo").setValue(callInfoCallee)

            val intent = Intent(this, CallActivity::class.java)
            intent.putExtra("CALL_ID", callId)
            intent.putExtra("CALL_TYPE", type)
            intent.putExtra("USER_ID", callerId)
            startActivity(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        userValueListener?.let { usersRef.removeEventListener(it) }
        incomingCallListener?.let { currentUsername?.let { name -> usersRef.child(name).removeEventListener(it) } }
        currentUsername?.let {
            usersRef.child(it).updateChildren(mapOf("online" to false, "lastSeen" to System.currentTimeMillis()))
        }
    }
}