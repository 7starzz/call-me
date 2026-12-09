package com.callme.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val msgId: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val avatarColor: Int,
    val text: String,
    val kind: String,
    val timestamp: Long
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE roomId = :roomId ORDER BY timestamp ASC")
    fun observeMessages(roomId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(messages: List<ChatMessageEntity>)

    @Query("SELECT * FROM chat_messages WHERE roomId = :roomId AND timestamp > :sinceTs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessagesSinceDesc(roomId: String, sinceTs: Long, limit: Int): List<ChatMessageEntity>

    @Query("SELECT MAX(timestamp) FROM chat_messages WHERE roomId = :roomId")
    suspend fun getLatestTimestamp(roomId: String): Long?

    @Query("DELETE FROM chat_messages WHERE roomId = :roomId")
    suspend fun clearRoom(roomId: String)
}

@Database(entities = [ChatMessageEntity::class], version = 1, exportSchema = false)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var instance: ChatDatabase? = null

        fun getInstance(context: Context): ChatDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChatDatabase::class.java,
                    "callme_chat.db"
                ).build().also { instance = it }
            }
        }
    }
}
