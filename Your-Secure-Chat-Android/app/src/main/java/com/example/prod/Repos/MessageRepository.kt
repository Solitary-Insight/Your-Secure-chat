package com.example.prod

import com.example.prod.Models.Message
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener

class MessageRepository(private val roomId: String) {

    private val ref = FirebaseDatabase.getInstance()
        .getReference("chats/rooms/$roomId/messages")

    private val helper = FirebaseHelper(ref, Message::class.java)

    // ---------------- CREATE ----------------
    fun sendMessage(message: Message, onComplete: (Boolean, String?) -> Unit) {
        helper.create(message) { success, key ->
            onComplete(success, key)
        }
    }

    // ---------------- READ ONCE ----------------
    fun getMessagesOnce(onData: (List<Message>) -> Unit, onError: (String) -> Unit) {
        helper.readOnce(onData, onError)
    }

    fun getMessagesOnceWithKeys(onData: (List<Pair<Message, String>>) -> Unit, onError: (String) -> Unit) {
        helper.readOnceWithKeys(onData, onError)
    }

    // ---------------- LISTEN ----------------
    fun listenAll(onData: (List<Message>) -> Unit, onError: (String) -> Unit): ValueEventListener {
        return helper.listenValue(onData, onError)
    }

    fun listenAllWithKeys(onData: (List<Pair<Message, String>>) -> Unit, onError: (String) -> Unit): ValueEventListener {
        return helper.listenValueWithKeys(onData, onError)
    }

    fun listenMessages(
        onAdded: (Message, String) -> Unit,
        onChanged: (Message, String) -> Unit,
        onRemoved: (String) -> Unit,
        onMoved: (Message, String) -> Unit,
        onError: (String) -> Unit
    ): ChildEventListener {
        return helper.listenChildren(onAdded, onChanged, onRemoved, onMoved, onError)
    }

    // ---------------- REMOVE LISTENERS ----------------
    fun removeListener(listener: ChildEventListener) = helper.removeListener(listener)

    fun removeListener(listener: ValueEventListener) = helper.removeListener(listener)

    // ---------------- UPDATE ----------------
    fun updateMessage(messageId: String, updates: Map<String, Any?>, onComplete: (Boolean) -> Unit) {
        helper.updateFields(messageId, updates, onComplete)
    }

    // ---------------- DELETE ----------------
    fun deleteMessage(messageId: String, onComplete: (Boolean) -> Unit) {
        helper.delete(messageId, onComplete)
    }
}
