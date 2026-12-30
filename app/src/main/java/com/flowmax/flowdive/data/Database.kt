package com.flowmax.flowdive.data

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
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val time: Long = System.currentTimeMillis(),
)

@Entity(tableName = "commands")
data class Command(@PrimaryKey val text: String, val uses: Int)

@Dao
interface MemoryDao {
    @Insert suspend fun insert(message: Message)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(command: Command)
    @Query("SELECT * FROM messages ORDER BY id DESC LIMIT 300") fun messages(): Flow<List<Message>>
    @Query("SELECT * FROM messages ORDER BY id") suspend fun allMessages(): List<Message>
    @Query("SELECT * FROM commands ORDER BY uses DESC LIMIT 10") fun commands(): Flow<List<Command>>
    @Query("SELECT * FROM commands ORDER BY uses DESC") suspend fun allCommands(): List<Command>
    @Query("SELECT uses FROM commands WHERE text = :text") suspend fun uses(text: String): Int?
    @Query("DELETE FROM messages WHERE id = :id") suspend fun deleteMessage(id: Long)
    @Query("DELETE FROM commands WHERE text = :text") suspend fun deleteCommand(text: String)
    @Query("DELETE FROM messages") suspend fun clearMessages()
    @Query("DELETE FROM commands") suspend fun clearCommands()
}

@Database(entities = [Message::class, Command::class], version = 1, exportSchema = false)
abstract class FlowDatabase : RoomDatabase() {
    abstract fun dao(): MemoryDao

    companion object {
        fun create(context: Context) =
            Room.databaseBuilder(context, FlowDatabase::class.java, "flow.db").build()
    }
}

suspend fun MemoryDao.export(settings: Settings): String = JSONObject()
    .put("instructions", settings.instructions)
    .put("language", settings.language)
    .put("voice", settings.voice)
    .put("messages", JSONArray(allMessages().map {
        JSONObject().put("role", it.role).put("text", it.text).put("time", it.time)
    }))
    .put("commands", JSONArray(allCommands().map { JSONObject().put("text", it.text).put("uses", it.uses) }))
    .toString(2)
