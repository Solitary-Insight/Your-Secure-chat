package com.example.prod // Your package name

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Models.User

class UserAdapter(
    private val onCallClick: (User, String) -> Unit
) : RecyclerView.Adapter<UserAdapter.UserViewHolder>() {

    private val users = mutableListOf<User>()

    fun updateUsers(newUsers: List<User>) {
        users.clear()
        users.addAll(newUsers)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_user, parent, false)
        return UserViewHolder(view)
    }

    override fun onBindViewHolder(holder: UserViewHolder, position: Int) {
        val user = users[position]
        holder.bind(user, onCallClick)
    }

    override fun getItemCount(): Int = users.size

    class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvUsername: TextView = itemView.findViewById(R.id.tvUsername)
        private val btnAudioCall: Button = itemView.findViewById(R.id.btnAudioCall)
        private val btnVideoCall: Button = itemView.findViewById(R.id.btnVideoCall)

        fun bind(user: User, onCallClick: (User, String) -> Unit) {
            tvUsername.text = user.name

            // A user is available if they are online and not already in a call
            val isAvailable = user.online && user.callInfo == null
            btnAudioCall.isEnabled = isAvailable
            btnVideoCall.isEnabled = isAvailable
            btnAudioCall.text = if (isAvailable) "Audio Call" else "Busy"
            btnVideoCall.text = if (isAvailable) "Video Call" else "Busy"

            btnAudioCall.setOnClickListener {
                if (isAvailable) {
                    onCallClick(user,"audio")
                }
            }
            btnVideoCall.setOnClickListener {
                if (isAvailable) {
                    onCallClick(user,"video")
                }
            }


        }
    }
}