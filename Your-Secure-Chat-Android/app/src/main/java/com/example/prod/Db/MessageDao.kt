//package com.example.prod
//import androidx.room.Dao
//import androidx.room.Insert
//import androidx.room.OnConflictStrategy
//import androidx.room.Query
//import com.example.prod.Models.Message
//import kotlinx.coroutines.flow.Flow
//
//
//@Dao
//interface MessageDao {
//    @Insert(onConflict = OnConflictStrategy.REPLACE)
//    suspend fun insertMessage(message: Message)
//
//    // You can still search by your String ID
//    @Query("SELECT * FROM messages WHERE id = :stringId")
//    suspend fun getMessageByStringId(stringId: String): Message?
//
//    @Query("SELECT * FROM messages ORDER BY localId ASC")
//    fun getAllMessages(): Flow<List<Message>>
//}