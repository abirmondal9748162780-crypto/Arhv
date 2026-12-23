package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.ChatMessage
import com.example.model.ColumbinaMood
import com.example.model.MessageRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val role: String,
  val text: String,
  val mood: String,
  val timestampMs: Long,
)

@Dao
interface ChatDao {
  @Query("SELECT * FROM chat_messages ORDER BY timestampMs ASC, id ASC")
  fun observeAll(): Flow<List<ChatMessageEntity>>

  @Insert
  suspend fun insert(entity: ChatMessageEntity): Long

  @Query("DELETE FROM chat_messages")
  suspend fun clearAll()
}

@Database(entities = [ChatMessageEntity::class], version = 1, exportSchema = false)
abstract class MoonDatabase : RoomDatabase() {
  abstract fun chatDao(): ChatDao

  companion object {
    @Volatile private var instance: MoonDatabase? = null

    fun get(context: Context): MoonDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          MoonDatabase::class.java,
          "moon_ai.db",
        ).fallbackToDestructiveMigration(dropAllTables = true).build().also { instance = it }
      }
  }
}

class ChatRepository(private val dao: ChatDao) {
  val messages: Flow<List<ChatMessage>> = dao.observeAll().map { rows ->
    rows.map { row ->
      ChatMessage(
        id = row.id,
        role = if (row.role == MessageRole.USER.name) MessageRole.USER else MessageRole.MODEL,
        text = row.text,
        mood = ColumbinaMood.fromTag(row.mood),
        timestampMs = row.timestampMs,
      )
    }
  }

  suspend fun addMessage(role: MessageRole, text: String, mood: ColumbinaMood): ChatMessage {
    val now = System.currentTimeMillis()
    val id = dao.insert(
      ChatMessageEntity(
        role = role.name,
        text = text,
        mood = mood.tag,
        timestampMs = now,
      ),
    )
    return ChatMessage(id = id, role = role, text = text, mood = mood, timestampMs = now)
  }

  suspend fun clearAll() = dao.clearAll()
}
