package com.example.prod

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Models.ChatRoom
import com.example.prod.Models.Message
import java.text.SimpleDateFormat
import java.util.*

class ChatAdapter(
    private val chatRooms: MutableMap<String, ChatRoom>,
    private val currentUserId: String,
    private val onChatClick: (roomId: String, room: ChatRoom) -> Unit
) : RecyclerView.Adapter<ChatAdapter.ChatViewHolder>() {

    private val roomKeys: List<String>
        get() = chatRooms.keys.toList() // keeps order when binding

    class ChatViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val usernameText: TextView = itemView.findViewById(R.id.username_text)
        val lastMessageText: TextView = itemView.findViewById(R.id.last_message_text)
        val send_check: ImageView = itemView.findViewById(R.id.send_check)
        val timestampText: TextView = itemView.findViewById(R.id.timestamp_text)
        val encryptionIcon: ImageView = itemView.findViewById(R.id.encryption_icon)
        val unreadCountBadge: TextView = itemView.findViewById(R.id.unread_count_badge)
    }
    fun getMessagesFromOthers(room: ChatRoom, currentUser: String): List<Message> {
        val messages = room.messages.values.toList()
        return messages.filter { it.sender != currentUser }
    }



    fun getLastMessage(room: ChatRoom): Message? {
        val messages = room.messages.values.toList()
        return messages.maxByOrNull { it.timestamp }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat, parent, false)
        return ChatViewHolder(view)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        val roomId = roomKeys[position]
        val room = chatRooms[roomId] ?: return
        val lastMessage: Message?= getLastMessage(room)
        val messages_by_other=getMessagesFromOthers(room,currentUserId)



        // Extract other user id from roomId (roomId looks like "u1-u3")
        val users = roomId.split("-")
        val otherUserId = users.firstOrNull { it != currentUserId } ?: "Unknown"

        // Username = other member
        holder.usernameText.text = otherUserId


        // Last message
        holder.lastMessageText.text =lastMessage?.text?: "No new message"
        if (lastMessage == null) {
            holder.timestampText.visibility = View.INVISIBLE
            holder.encryptionIcon.visibility = View.INVISIBLE
            holder.send_check.visibility = View.GONE
        }

        // Format timestamp
        val timeFormatted = lastMessage?.timestamp?.takeIf { it > 0 }?.let { ts ->
            val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
            sdf.format(Date(ts))
        } ?: ""

        holder.timestampText.text = timeFormatted

        // Encryption icon
        holder.encryptionIcon.setImageResource(
            if (room.secure) R.drawable.ic_lock else R.drawable.ic_shield
        )
        holder.encryptionIcon.setColorFilter(
            ContextCompat.getColor(
                holder.itemView.context,
                if (room.secure) R.color.green else R.color.yellow
            )
        )

        // Unread count for current user
        val unreadCount = messages_by_other?.size ?: 0
        if (unreadCount > 0 ) {
            if(lastMessage?.sender.equals(currentUserId)){
                holder.send_check.visibility= View.VISIBLE
            }else{
                holder.send_check.visibility= View.INVISIBLE


            }
            holder.unreadCountBadge.visibility = View.VISIBLE
            holder.unreadCountBadge.text = unreadCount.toString()
        } else {
            holder.unreadCountBadge.visibility = View.GONE
        }

        // Click listener
        holder.itemView.setOnClickListener { onChatClick(roomId, room) }
    }

    override fun getItemCount(): Int = chatRooms.size
}
