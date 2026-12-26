package af.shizuku.manager.database

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Database(
    entities = [ActivityLogRoom::class],
    version = 1,
    exportSchema = false
)
abstract class ActivityLogDatabase : RoomDatabase() {

    abstract fun activityLogDao(): ActivityLogDao

    companion object {
        private const val DATABASE_NAME = "shizuku_activity_logs.db"

        @Volatile
        private var instance: ActivityLogDatabase? = null

        private val lock = ReentrantLock()

        fun getInstance(context: Context): ActivityLogDatabase {
            return instance ?: lock.withLock {
                instance ?: buildDatabase(context).also { instance = it }
            }
        }

        private fun buildDatabase(context: Context): ActivityLogDatabase =
            buildRoomDatabaseWithStorageFallback(
                context, DATABASE_NAME, ActivityLogDatabase::class.java, "ActivityLogDatabase"
            )

        fun resetInstance() {
            lock.withLock {
                instance?.close()
                instance = null
            }
        }
    }
}
