package af.shizuku.manager.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "script_snippets",
    indices = [Index(value = ["title"])]
)
data class ScriptSnippetRoom(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val script: String,
    val autoRun: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
