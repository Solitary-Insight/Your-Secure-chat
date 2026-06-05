import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.prod.Models.Message

class ChatDBHelper(context: Context) :
    SQLiteOpenHelper(context, "MessagingDatabase", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        val createTable = ("CREATE TABLE messages (" +
                "localId INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "roomId TEXT, " + // New Column
                "id TEXT UNIQUE, " +
                "text TEXT, " +
                "sender TEXT, " +
                "timestamp INTEGER, " +
                "message_type TEXT, " +
                "firebase_key TEXT, " +
                "call_key TEXT, " +
                "isEncrypted INTEGER, " +
                "isDecrypted INTEGER)")
        db.execSQL(createTable)
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        db.execSQL("DROP TABLE IF EXISTS messages")
        onCreate(db)
    }
    fun saveMessage(msg: Message) {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put("roomId", msg.roomId) // Save from the object field
            put("id", msg.id)
            put("text", msg.text)
            put("sender", msg.sender)
            put("timestamp", msg.timestamp)
            put("message_type", msg.message_type)
            put("firebase_key", msg.firebase_key)
            put("call_key", msg.call_key)
            put("isEncrypted", if (msg.isEncrypted) 1 else 0)
            put("isDecrypted", if (msg.isDecrypted) 1 else 0)
        }
        db.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        db.close()
    }

    fun getMessagesByRoom(roomId: String): List<Message> {
        val list = mutableListOf<Message>()
        val db = this.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM messages WHERE roomId = ? ORDER BY timestamp ASC", arrayOf(roomId))

        if (cursor.moveToFirst()) {
            do {
                val msg = Message(
                    localId = cursor.getInt(cursor.getColumnIndexOrThrow("localId")),
                    roomId = cursor.getString(cursor.getColumnIndexOrThrow("roomId")),
                    id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                    text = cursor.getString(cursor.getColumnIndexOrThrow("text")),
                    sender = cursor.getString(cursor.getColumnIndexOrThrow("sender")),
                    timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                    message_type = cursor.getString(cursor.getColumnIndexOrThrow("message_type")),
                    firebase_key = cursor.getString(cursor.getColumnIndexOrThrow("firebase_key")),
                    call_key = cursor.getString(cursor.getColumnIndexOrThrow("call_key")),
                    isEncrypted = cursor.getInt(cursor.getColumnIndexOrThrow("isEncrypted")) == 1,
                    isDecrypted = cursor.getInt(cursor.getColumnIndexOrThrow("isDecrypted")) == 1
                )
                list.add(msg)
            } while (cursor.moveToNext())
        }
        cursor.close()
        return list
    }
    fun deleteMessage(messageId: String) {
        val db = this.writableDatabase
        db.delete("messages", "id = ?", arrayOf(messageId))
        db.close()
    }

    fun deleteMessagesByRoom(roomId: String) {
        val db = this.writableDatabase
        try {
            db.delete("messages", "roomId = ?", arrayOf(roomId))
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            db.close()
        }
    }
}