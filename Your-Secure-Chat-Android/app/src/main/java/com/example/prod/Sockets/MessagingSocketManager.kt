package com.example.prod.Sockets

import android.content.Context
import android.util.Log
import com.example.prod.Models.Message
import com.example.prod.SocketConfig
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.util.UUID

class MessagingSocketManager(
    private val userId: String,
    private val context: Context
) {
    private var socket: Socket? = null

    // Callbacks
    var onMessageReceived: ((Message) -> Unit)? = null
    var onMessageSent: ((Message) -> Unit)? = null
    var onUserDisconnected: ((String) -> Unit)? = null
    var onConnected: (() -> Unit)? = null

    fun connect() {
        try {
            SocketConfig.init(context)

            val opts = IO.Options().apply {
                reconnection = true
                reconnectionAttempts = 5
                reconnectionDelay = 1000
                path = "/messaging"   // 👈 must match server `path`
                transports = arrayOf("polling", "websocket") // let it upgrade
            }

            val url = SocketConfig.BASE_URL // e.g. "http://192.168.0.199:3000"
            Log.d("MessagingSocket", "🔌 Connecting to $url with path=${opts.path}")

            socket = IO.socket(url, opts)

            // Lifecycle
            socket?.on(Socket.EVENT_CONNECT) {
                Log.d("MessagingSocket", "✅ Connected to messaging server")
                joinUser()
                onConnected?.invoke()
            }

            socket?.on(Socket.EVENT_CONNECT_ERROR) { args ->
                Log.e("MessagingSocket", "❌ Connect error: ${args.joinToString()}")
            }

            socket?.on(Socket.EVENT_DISCONNECT) {
                Log.d("MessagingSocket", "🛑 Disconnected from server")
                onUserDisconnected?.invoke(userId)
            }

            // Messaging events
            socket?.on("receive-message") { args ->
                if (args.isNotEmpty() && args[0] is JSONObject) {
                    parseMessage(args[0] as JSONObject)?.let { msg ->
                        Log.d("MessagingSocket", "📥 Direct: $msg")
                        onMessageReceived?.invoke(msg)

                        // ✅ Send ack back
                        val ackPayload = JSONObject().apply { put("id", msg.id) }
                        socket?.emit("ack-message", ackPayload)
                    }
                }
            }


            socket?.on("room-message") { args ->
                if (args.isNotEmpty() && args[0] is JSONObject) {
                    parseMessage(args[0] as JSONObject)?.let {
                        Log.d("MessagingSocket", "🏠 Room: $it")
                        onMessageReceived?.invoke(it)
                    }
                }
            }

            socket?.connect()
        } catch (e: Exception) {
            Log.e("MessagingSocket", "❌ Connection exception: ${e.message}")
        }
    }

    private fun joinUser() {
        val payload = JSONObject().apply { put("userId", userId) }
        Log.d("MessagingSocket", "👤 Emitting join: $payload")
        socket?.emit("join", payload)
    }

    fun joinRoom(roomId: String) {
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("userId", userId)
        }
        Log.d("MessagingSocket", "🚪 Joining room: $payload")
        socket?.emit("join-room", payload)
    }

    fun sendMessage(roomId: String, to: String, message: Message) {
        val payload = JSONObject().apply {
            put("roomId", roomId)
            put("sender", message.sender)
            put("to", to)
            put("id", message.id)
            put("text", message.text)
            put("timestamp", message.timestamp)
            put("isEncrypted", message.isEncrypted)
            put("isDecrypted", message.isDecrypted)
            put("message_type", message.message_type)
        }

        Log.d("MessagingSocket", "📤 Sending: $payload")
        socket?.emit("send-message", payload)
        onMessageSent?.invoke(message)
    }

    private fun parseMessage(data: JSONObject): Message? {
        return try {
            Message(
                id = data.optString("id", UUID.randomUUID().toString()),
                text = data.optString("text", ""),
                sender = data.optString("sender", ""),
                timestamp = data.optLong("timestamp", System.currentTimeMillis()),
                isEncrypted = data.optBoolean("isEncrypted", false),
                message_type = data.optString("message_type", "message"),
                isDecrypted = data.optBoolean("isDecrypted", true)
            )
        } catch (e: Exception) {
            Log.e("MessagingSocket", "❌ Parse error: ${e.message}")
            null
        }
    }

    fun disconnect() {
        Log.d("MessagingSocket", "🔌 Disconnecting")
        socket?.disconnect()
    }
}
