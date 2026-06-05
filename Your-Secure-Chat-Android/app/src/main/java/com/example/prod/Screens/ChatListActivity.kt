package com.example.prod

import ChatDBHelper
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Parcelable
import android.text.TextUtils.split
import android.util.Log
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Controllers.Chat.PresenceHandler
import com.example.prod.Controllers.Chat.RoomManager
import com.example.prod.Models.ChatRoom
import com.example.prod.Repos.AuthRepository
import com.example.prod.Utils.NetworkHandler
import com.example.prod.Utils.OnNetworkChangeListener
import com.example.prod.Utils.PrefsHelper
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import kotlin.math.log

@Parcelize
data class Chat(
    val id: String,
    val username: String,
    val lastMessage: String,
    val timestamp: String,
    val unreadCount: Int,
    val isEncrypted: Boolean
) : Parcelable



class ChatListActivity : AppCompatActivity() {
    private lateinit var usernameTextView: TextView
    private lateinit var searchInput: EditText
    private lateinit var chatListRecyclerView: RecyclerView
    private lateinit var emptyStateLayout: LinearLayout
    private lateinit var newChatButton: ImageButton
    private lateinit var settingsButton: ImageButton
    private lateinit var emptyNewChatButton: MaterialButton

    private lateinit var chatAdapter: ChatAdapter
    private var chat_rooms = mutableMapOf<String , ChatRoom>()       // master list
    private var filteredChatRooms = mutableMapOf<String , ChatRoom>()  // display list

    private lateinit var network_event_listner: OnNetworkChangeListener
    private lateinit var username: String ;


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat_list)

        // Views
        usernameTextView = findViewById(R.id.username_text)
        searchInput = findViewById(R.id.search_input)
        chatListRecyclerView = findViewById(R.id.chat_list)
        emptyStateLayout = findViewById(R.id.empty_state)
        newChatButton = findViewById(R.id.new_chat_button)
        settingsButton = findViewById(R.id.settings_button)
        emptyNewChatButton = findViewById(R.id.empty_new_chat_button)

// --- Initialize Swipe Logic ---

        val prefsHelper = PrefsHelper()
         username = prefsHelper.getUserName(baseContext).toString()


        handleExistingRooms()




        // Presence
        PresenceHandler.init(username)
        PresenceHandler.goOnline()
        network_event_listner = { isOnline ->
            if (isOnline) PresenceHandler.goOnline()
            else PresenceHandler.goOffline()
        }
        NetworkHandler.addListener(network_event_listner)

        usernameTextView.text = "@$username"

        filteredChatRooms.putAll(chat_rooms)


        // 🔥 Setup RecyclerView

        chatAdapter = ChatAdapter(filteredChatRooms, currentUserId = username) { roomId, room ->
            // Handle chat click
            navigateToChats(roomId,username,null)

//            Toast.makeText(this, "Clicked $roomId with ${room.members}", Toast.LENGTH_SHORT).show()
        }
        chatListRecyclerView.layoutManager = LinearLayoutManager(this)
        chatListRecyclerView.adapter = chatAdapter


        settingsButton.setOnClickListener {
            startActivity(Intent(baseContext, SettingsActivity::class.java))
        }

        // 🔍 Search
        searchInput.addTextChangedListener { text ->
            val query = text.toString().trim().lowercase()

            filteredChatRooms.clear()

            if (query.isEmpty()) {
                // 🔄 show all rooms if search is empty
                filteredChatRooms.putAll(chat_rooms)
            } else {
                // 🔎 filter by partner username OR last message
                val filtered = chat_rooms.filter { (roomId, room) ->
                    val users = roomId.split("-")
                    val otherUserId = users.firstOrNull { it != username } ?: "Unknown"

                    otherUserId.lowercase().contains(query) ||
                            room.lastMessage.lowercase().contains(query)
                }

                filteredChatRooms.putAll(filtered)
            }

            chatAdapter.notifyDataSetChanged()

            updateEmptyState()
        }


        // ➕ New Chat
        newChatButton.setOnClickListener {newChatStart() }
        emptyNewChatButton.setOnClickListener { newChatStart()}


        setupSwipeToDelete()

    }

    private fun newChatStart() {
        try {
            showNewChatDialog()
        }catch (e: Exception){
            Log.d("CRASH-NEW-CHAT",e.toString())
        }

    }


    private fun handleExistingRooms() {
          chat_rooms= mutableMapOf<String,ChatRoom>()       // master list

//        _______________________
        RoomManager.listenUserRooms(
            userId = username,
            onInitialLoad = { rooms ->
                Log.d("Rooms", "✅ Initial rooms loaded: $rooms")
                for ((roomId, room) in rooms) {
                    chat_rooms.put(roomId,room)

                }
                filteredChatRooms.putAll(chat_rooms)

                chatAdapter.notifyDataSetChanged()
                updateEmptyState()

//                Toast.makeText(baseContext,filteredChatRooms.size.toString(), Toast.LENGTH_LONG).show()
            },
            onRoomAdded = { roomId, room ->
                Log.d("Rooms", "➕ Room added: $roomId -> $room")
                chat_rooms.put(roomId,room)
                filteredChatRooms.put(roomId,room)

                chatAdapter.notifyDataSetChanged()
                updateEmptyState()




            },
            onRoomRemoved = { roomId ->
                Log.d("Rooms", "➖ Room removed: $roomId")
            },
            onRoomUpdated = { roomId, room ->
                Log.d("Rooms", "🔄 Room updated: $roomId -> $room")
            },
            onError = { err ->
                Log.e("Rooms", "❌ Error: $err")
            }
        )

//        _______________
    }

    private fun updateEmptyState() {

        if (filteredChatRooms.isEmpty()) {
            chatListRecyclerView.visibility = View.GONE
            emptyStateLayout.visibility = View.VISIBLE
        } else {
            chatListRecyclerView.visibility = View.VISIBLE
            emptyStateLayout.visibility = View.GONE
        }
    }

    private fun showNewChatDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_new_chat, null)

        // View References
        val usernameLayout = dialogView.findViewById<TextInputLayout>(R.id.username_input_layout)
        val messageLayout = dialogView.findViewById<TextInputLayout>(R.id.message_input_layout)
        val usernameInput = dialogView.findViewById<TextInputEditText>(R.id.input_username)
        val messageInput = dialogView.findViewById<TextInputEditText>(R.id.input_message)
        val actionButton = dialogView.findViewById<MaterialButton>(R.id.action_button) // Our single button
        val loadingIndicator = dialogView.findViewById<ProgressBar>(R.id.loading_indicator)
        val statusMessage = dialogView.findViewById<TextView>(R.id.status_message)

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .setBackground(ColorDrawable(Color.TRANSPARENT))
            .create()

        // --- Single Button Logic ---
        actionButton.setOnClickListener {
            val targetUsername = usernameInput.text.toString().trim()
            if (targetUsername.trim().equals(username.trim())){
                usernameLayout.error = "You can not chat with yourself"
                return@setOnClickListener

            }
            // STATE A: Verification
            else if (messageLayout.visibility == View.GONE) {
                if (targetUsername.isEmpty()) {
                    usernameLayout.error = "Enter a username"
                    return@setOnClickListener
                }

                loadingIndicator.visibility = View.VISIBLE
                actionButton.isEnabled = false // Disable during network call

                lifecycleScope.launch {
                    try {
                        val response = AuthRepository(baseContext).profile(targetUsername)
                        loadingIndicator.visibility = View.GONE
                        actionButton.isEnabled = true

                        if (response.user != null) {
                            // Success Transition
                            usernameLayout.error="";

                            messageLayout.visibility = View.VISIBLE
                            usernameInput.isEnabled = false

                            // Transform the button for the next state
                            actionButton.text = "Send Message"
                            actionButton.setIconResource(R.drawable.ic_send) // Optional icon

                            statusMessage.visibility = View.GONE
                            messageInput.requestFocus()
                        } else {
                            usernameLayout.error = "User not found"
                        }
                    } catch (e: Exception) {
                        loadingIndicator.visibility = View.GONE
                        actionButton.isEnabled = true
                        usernameLayout.error = "Connection failed"
                    }
                }
            }
            // STATE B: Sending
            else {
                val msg = messageInput.text.toString().trim()
                if (msg.isEmpty()) {
                    messageLayout.error = "Message is empty"
                    return@setOnClickListener
                }

                actionButton.isEnabled = false
                RoomManager.createRoom(username, targetUsername, msg) { success, roomId ->
                    if (success && roomId != null) {
                        dialog.dismiss()
                        navigateToChats(roomId, username,msg)
                    } else {
                        actionButton.isEnabled = true
                        messageLayout.error = "Failed to send"
                    }
                }
            }
        }

        dialog.show()
    }

fun navigateToChats(roomId: String, username: String,newMessage: String?){
    val users = roomId.split("-")
    val otherUserId = users.firstOrNull { it != username } ?: "Unknown"
    var intent= Intent(baseContext, ChatActivity::class.java)
    intent.putExtra("IAM", username)
    intent.putExtra("ROOM_ID", roomId)

    if(newMessage!=null){
        intent.putExtra("NEW_MESSAGE", newMessage)
    }
    intent.putExtra("PARTNER_USERNAME", otherUserId)

    startActivity(intent)
}

    override fun onDestroy() {
        super.onDestroy()
        PresenceHandler.goOffline()
        NetworkHandler.removeListener(network_event_listner)
    }


    private fun setupSwipeToDelete() {
        val swipeHandler = object : androidx.recyclerview.widget.ItemTouchHelper.SimpleCallback(
            0, androidx.recyclerview.widget.ItemTouchHelper.LEFT
        ) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.adapterPosition
                val roomId = filteredChatRooms.keys.elementAt(position)

                MaterialAlertDialogBuilder(this@ChatListActivity)
                    .setTitle("Delete Conversation")
                    .setMessage("Delete all messages and remove this chat?")
                    .setNegativeButton("Cancel") { d, _ ->
                        chatAdapter.notifyItemChanged(position)
                        d.dismiss()
                    }
                    .setPositiveButton("Delete") { d, _ ->
                        performDelete(roomId, position)
                        d.dismiss()
                    }
                    .show()
            }

            // Add visual background and icon while swiping
            override fun onChildDraw(
                c: android.graphics.Canvas,
                rv: RecyclerView,
                vh: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                val itemView = vh.itemView
                val itemHeight = itemView.bottom - itemView.top

                // Draw Red Background
                val background = ColorDrawable(Color.parseColor("#E53935"))
                background.setBounds(itemView.right + dX.toInt(), itemView.top, itemView.right, itemView.bottom)
                background.draw(c)

                // Draw Trash Icon
                val icon = ContextCompat.getDrawable(this@ChatListActivity, R.drawable.delete)
                val iconMargin = (itemHeight - icon!!.intrinsicHeight) / 2
                val iconTop = itemView.top + iconMargin
                val iconBottom = iconTop + icon.intrinsicHeight
                val iconLeft = itemView.right - iconMargin - icon.intrinsicWidth
                val iconRight = itemView.right - iconMargin

                if (dX < -icon.intrinsicWidth) { // Only show icon if swiped enough
                    icon.setBounds(iconLeft, iconTop, iconRight, iconBottom)
                    icon.draw(c)
                }

                super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
            }
        }
        androidx.recyclerview.widget.ItemTouchHelper(swipeHandler).attachToRecyclerView(chatListRecyclerView)
    }

    private fun performDelete(roomId: String, position: Int) {
        // 1. Delete from Firebase
        RoomManager.deleteRoomForUser(username, roomId) { success ->
            if (success) {
                // 2. Clear Local Database Messages
                lifecycleScope.launch(Dispatchers.IO) {
                    val dbHelper = ChatDBHelper(this@ChatListActivity)
                    dbHelper.deleteMessagesByRoom(roomId)
                }

                // 3. Update Master and Filtered Lists
                chat_rooms.remove(roomId)
                filteredChatRooms.remove(roomId)

                // 4. Update UI
                chatAdapter.notifyItemRemoved(position)
                updateEmptyState()

                Toast.makeText(this, "Chat and history deleted locally", Toast.LENGTH_SHORT).show()
            } else {
                // Restore item if delete failed
                chatAdapter.notifyItemChanged(position)
                Toast.makeText(this, "Failed to delete chat", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
