package com.example.prod.Adapters

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Build
import android.util.Base64
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.prod.Controllers.AudioEffectUtils
import com.example.prod.Controllers.ChatMediaController
import com.example.prod.FirebaseHelper
import com.example.prod.Models.Message
import com.example.prod.Network.HttpClient
import com.example.prod.R
import com.example.prod.Utils.App
import com.example.prod.security.TextualEncryptionManager
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.*
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class MessageAdapter(
    private val messages: List<Message>,
    private val currentUsername: String,
    private val roomId: String,
    private val context: Context,
    private var decryptionKey: String? = null
) : RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

    private val adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val card: com.google.android.material.card.MaterialCardView = itemView.findViewById(R.id.card)
        val messageText: TextView = itemView.findViewById(R.id.message_text)
        val timestampText: TextView = itemView.findViewById(R.id.timestamp_text)
        val lockIcon: ImageView = itemView.findViewById(R.id.lock_icon)
        val encryptionHeader: LinearLayout = itemView.findViewById(R.id.encryption_header)
        val audioLayout: LinearLayout = itemView.findViewById(R.id.audio_layout)
        val playButton: ImageView = itemView.findViewById(R.id.btn_play_audio)
        val visualizer: ImageView = itemView.findViewById(R.id.audio_visualizer)
        val videoView: VideoView = itemView.findViewById(R.id.video_view)
        val mediaContainer: FrameLayout = itemView.findViewById(R.id.media_container)
        val imageView: ImageView = itemView.findViewById(R.id.image_view)
        val videoOverlay: ImageView = itemView.findViewById(R.id.video_play_overlay)
        val mediaLoader: ProgressBar = itemView.findViewById(R.id.media_loader)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false)
        return MessageViewHolder(view)
    }

    override fun getItemCount(): Int = messages.size
    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val message = messages[position]
        val isSent = message.sender == currentUsername
        val isThisPlaying = ChatMediaController.isThisPlaying(message.id)

        setupBubbleDesign(holder, isSent)
        holder.timestampText.text = App.formatTimestamp(message.timestamp)

        // Reset Visibilities
        holder.messageText.visibility = View.GONE
        holder.audioLayout.visibility = View.GONE
        holder.mediaContainer.visibility = View.GONE
        holder.encryptionHeader.visibility = if (message.isEncrypted) View.VISIBLE else View.GONE

        val type = message.message_type ?: ""
        val hasKey = !decryptionKey.isNullOrEmpty()

        when {
            type.startsWith("audio") -> {
                holder.audioLayout.visibility = View.VISIBLE
                val isThisPlaying = ChatMediaController.isThisPlaying(message.id)
                holder.playButton.setImageResource(if (isThisPlaying) R.drawable.pause_button else R.drawable.play_button)

                if (message.isEncrypted && !hasKey) {
                    // Updated text for locked audio
                    holder.messageText.visibility = View.VISIBLE
                    holder.messageText.text = "Encrypted Audio: Please enter key"
                    holder.messageText.alpha = 0.7f
                    holder.playButton.setOnClickListener {
                        Toast.makeText(holder.itemView.context, "Enter decryption key in chat settings", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    holder.playButton.setOnClickListener { handleAudioPlayback(message, holder) }
                }
            }
            type == "image" || type == "video" -> {
                holder.mediaContainer.visibility = View.VISIBLE
                handleMediaDisplayLogic(holder, message, isThisPlaying)

                when {
                    message.isEncrypted && !hasKey -> {
                        holder.mediaContainer.setOnClickListener {
                            Toast.makeText(holder.itemView.context, "Encrypted Media: Please set key", Toast.LENGTH_SHORT).show()
                        }
                    }

                    message.isEncrypted && hasKey -> {
                        loadEncryptedMedia(holder, message)  // ✅ Only here
                    }

                    else -> {
                        loadNormalMedia(holder, message)     // ✅ NEW FUNCTION
                    }
                }
            }
            else -> {
                holder.messageText.visibility = View.VISIBLE
                if (message.isEncrypted && !hasKey) {
                    holder.messageText.text = "Encrypted Message: Please enter key"
                    holder.messageText.alpha = 0.5f
                } else {
                    renderTextMessage(holder, message)
                }
            }
        }
        handleMessageCleanup(message)
    }


    private fun loadNormalMedia(holder: MessageViewHolder, message: Message) {
        holder.mediaLoader.visibility = View.VISIBLE

        adapterScope.launch(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(message.text).build()
                val response = HttpClient.client.newCall(request).execute()
                val mediaBytes = response.body?.bytes() ?: throw Exception()

                withContext(Dispatchers.Main) {
                    if (message.message_type == "image") {
                        val bitmap = BitmapFactory.decodeByteArray(mediaBytes, 0, mediaBytes.size)
                        holder.imageView.setImageBitmap(bitmap)
                    } else if (message.message_type == "video") {
                        val tempFile = File(holder.itemView.context.cacheDir, "vid_${message.id}.mp4")
                        FileOutputStream(tempFile).use { it.write(mediaBytes) }

                        val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            android.media.ThumbnailUtils.createVideoThumbnail(
                                tempFile,
                                android.util.Size(640, 480),
                                null
                            )
                        } else {
                            android.media.ThumbnailUtils.createVideoThumbnail(
                                tempFile.absolutePath,
                                android.provider.MediaStore.Video.Thumbnails.MINI_KIND
                            )
                        }

                        holder.imageView.setImageBitmap(thumb)

                        holder.mediaContainer.setOnClickListener {
                            showVideoDialog(holder.itemView.context, tempFile.absolutePath, message.id)
                        }
                    }

                    holder.mediaLoader.visibility = View.GONE
                }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    holder.mediaLoader.visibility = View.GONE
                    holder.imageView.setImageResource(R.drawable.ic_error)
                }
            }
        }
    }
private fun handleMediaDisplayLogic(holder: MessageViewHolder, message: Message, isThisPlaying: Boolean) {
    // Both image and video will now use the ImageView for the row display
    holder.videoView.visibility = View.GONE
    holder.imageView.visibility = View.VISIBLE

    // Only show the Play icon if it's a video
    holder.videoOverlay.visibility = if (message.message_type == "video") View.VISIBLE else View.GONE
}
    private fun loadEncryptedMedia(holder: MessageViewHolder, message: Message) {
        val key = decryptionKey ?: return
        holder.mediaLoader.visibility = View.VISIBLE

        adapterScope.launch(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(message.text).build()
                val response = HttpClient.client.newCall(request).execute()
                val encryptedText = response.body?.string() ?: ""
                val decryptedBase64 = TextualEncryptionManager.decrypt(encryptedText, key)

                // CRITICAL: If decryption fails, this will likely be garbage or empty
                if (decryptedBase64.isNullOrBlank()) throw Exception("Decryption failed")

                val mediaBytes = Base64.decode(decryptedBase64, Base64.DEFAULT)

                withContext(Dispatchers.Main) {
                    if (message.message_type == "image") {
                        val bitmap = BitmapFactory.decodeByteArray(mediaBytes, 0, mediaBytes.size)
                        holder.imageView.setImageBitmap(bitmap)
                        holder.mediaLoader.visibility = View.GONE
                    } else if (message.message_type == "video") {
                        val tempFile = File(holder.itemView.context.cacheDir, "vid_${message.id}.mp4")

                        // FORCED OVERWRITE: Always write the bytes.
                        // If the key is wrong, this overwrites the old "good" file with "garbage"
                        FileOutputStream(tempFile).use { it.write(mediaBytes) }

                        // Generate Thumbnail from the fresh (potentially garbage) file
                        val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            android.media.ThumbnailUtils.createVideoThumbnail(tempFile, android.util.Size(640, 480), null)
                        } else {
                            android.media.ThumbnailUtils.createVideoThumbnail(tempFile.absolutePath, android.provider.MediaStore.Video.Thumbnails.MINI_KIND)
                        }

                        holder.imageView.setImageBitmap(thumb)
                        holder.mediaLoader.visibility = View.GONE
                        holder.mediaContainer.setOnClickListener {
                            showVideoDialog(holder.itemView.context, tempFile.absolutePath, message.id)
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    holder.mediaLoader.visibility = View.GONE
                    holder.imageView.setImageResource(R.drawable.ic_error)
                }
            }
        }
    }


    private fun playEncryptedVideo(holder: MessageViewHolder, bytes: ByteArray, msgId: String) {
        if (ChatMediaController.isThisPlaying(msgId)) {
            ChatMediaController.stopAll { notifyDataSetChanged() }
            return
        }

        ChatMediaController.stopAll { notifyDataSetChanged() }

        val tempFile = File(holder.itemView.context.cacheDir, "vid_$msgId.mp4")
        if (!tempFile.exists()) FileOutputStream(tempFile).use { it.write(bytes) }

        holder.mediaLoader.visibility = View.VISIBLE
        ChatMediaController.playVideo(msgId, holder.videoView, tempFile.absolutePath, {
            holder.mediaLoader.visibility = View.GONE
            holder.imageView.visibility = View.GONE
            holder.videoView.visibility = View.VISIBLE
            holder.videoOverlay.visibility = View.GONE
        }) { notifyDataSetChanged() }
    }

    private fun handleAudioPlayback(message: Message, holder: MessageViewHolder) {
        val typeString = message.message_type ?: ""
        val effectName = if (typeString.contains("|")) {
            typeString.split("|").getOrNull(1) ?: "none"
        } else {
            "none"
        }
        if (ChatMediaController.isThisPlaying(message.id)) {
            ChatMediaController.stopAll { notifyDataSetChanged() }
            return
        }

        ChatMediaController.stopAll { notifyDataSetChanged() }

        adapterScope.launch(Dispatchers.IO) {
            try {
                val audioData = if (message.isEncrypted) {
                    TextualEncryptionManager.decrypt(message.text ?: "", decryptionKey!!)
                } else message.text ?: ""

                val tempFile = File(context.cacheDir, "voice_${message.id}.mp3")
                FileOutputStream(tempFile).use { it.write(Base64.decode(audioData, Base64.DEFAULT)) }

                withContext(Dispatchers.Main) {
                    // Pass the effectName into the playerSetup lambda
                    ChatMediaController.playAudio(message.id, tempFile.absolutePath, { player ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            // Apply the effect using your AudioEffectUtils
                            player.playbackParams = AudioEffectUtils.applyEffect(player.playbackParams, effectName)
                        }
                    }) {
                        notifyDataSetChanged()
                    }
                    notifyDataSetChanged()
                }
            }catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(holder.itemView.context, "Decryption Failed: Check Key", Toast.LENGTH_SHORT).show()
                    ChatMediaController.stopAll { notifyDataSetChanged() }
                }
            }
        }
    }

    private fun renderTextMessage(holder: MessageViewHolder, message: Message) {
        try {
            if (message.isEncrypted) {
                if (decryptionKey.isNullOrEmpty()) {
                    holder.messageText.text = "Encrypted Message: Please enter key"
                    holder.messageText.alpha = 0.5f
                    return
                }

                val content = TextualEncryptionManager.decrypt(message.text ?: "", decryptionKey!!)
                holder.messageText.text = content
                holder.lockIcon.setColorFilter(
                    ContextCompat.getColor(holder.itemView.context, android.R.color.holo_green_light)
                )
            } else {
                // 🔥 NORMAL MESSAGE — DO NOT DECRYPT
                holder.messageText.text = message.text
                holder.lockIcon.clearColorFilter()
            }
        } catch (e: Exception) {
            holder.messageText.text = "[Decryption Failed: Wrong Key]"
            holder.lockIcon.setColorFilter(
                ContextCompat.getColor(holder.itemView.context, android.R.color.holo_red_light)
            )
        }
    }

    private fun setupBubbleDesign(holder: MessageViewHolder, isSent: Boolean) {
        val context = holder.itemView.context
        val density = context.resources.displayMetrics.density
        val radius = 18f * density

        holder.card.shapeAppearanceModel = holder.card.shapeAppearanceModel.toBuilder()
            .setBottomLeftCornerSize(if (isSent) radius else 0f)
            .setBottomRightCornerSize(if (isSent) 0f else radius)
            .build()

        val lp = holder.card.layoutParams as FrameLayout.LayoutParams
        lp.gravity = if (isSent) Gravity.END else Gravity.START
        holder.card.setCardBackgroundColor(ContextCompat.getColor(context, if (isSent) R.color.primary else R.color.muted_foreground))
    }

    private fun handleMessageCleanup(message: Message) {
        if (message.firebase_key != null && message.sender != currentUsername) {
            val roomsRef = FirebaseDatabase.getInstance().getReference("chats/rooms/${roomId}/messages")
            FirebaseHelper<Message>(roomsRef, Message::class.java).delete(message.firebase_key!!, onComplete = {})
        }
    }

    fun setDecryptionKey(key: String) {
        this.decryptionKey = key

        adapterScope.launch(Dispatchers.IO) {
            try {
                // Now we use the context passed in the constructor
                val cacheDir = context.cacheDir
                cacheDir.listFiles()?.forEach { file ->
                    if (file.name.startsWith("vid_") || file.name.startsWith("voice_")) {
                        file.delete()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            withContext(Dispatchers.Main) {
                notifyDataSetChanged()
            }
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        adapterScope.cancel()
    }


    private fun showVideoDialog(context: android.content.Context, videoPath: String, msgId: String) {
        val dialog = android.app.Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(R.layout.dialog_video_player)

        val videoView = dialog.findViewById<VideoView>(R.id.dialog_video_view)
        val loader = dialog.findViewById<ProgressBar>(R.id.dialog_loader)

        // 1. Stop any background audio before starting video
        ChatMediaController.stopAll { notifyDataSetChanged() }

        // 2. Start Video through the outsourced controller
        ChatMediaController.playVideo(msgId, videoView, videoPath, {
            loader.visibility = View.GONE // Hide loader when video is ready
        }) {
            dialog.dismiss() // Auto-close dialog when video ends
        }

        // 3. Cleanup: If user closes dialog manually, stop the video hardware
        dialog.setOnDismissListener {
            ChatMediaController.stopAll { notifyDataSetChanged() }
        }

        dialog.show()
    }
}