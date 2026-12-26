package af.shizuku.manager.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(log: ActivityLogRoom): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(logs: List<ActivityLogRoom>)

    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC")
    fun getAll(): Flow<List<ActivityLogRoom>>

    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT :limit")
    fun getLimited(limit: Int): Flow<List<ActivityLogRoom>>

    @Query("DELETE FROM activity_logs")
    fun clear()

    @Query("DELETE FROM activity_logs WHERE id NOT IN (SELECT id FROM (SELECT id FROM activity_logs ORDER BY timestamp DESC, id DESC LIMIT :limit))")
    fun deleteExcess(limit: Int): Int

    @Query("DELETE FROM activity_logs WHERE action NOT LIKE 'Connection:%' AND id NOT IN (SELECT id FROM (SELECT id FROM activity_logs WHERE action NOT LIKE 'Connection:%' ORDER BY timestamp DESC, id DESC LIMIT :limit))")
    fun deleteExcessGeneral(limit: Int): Int

    @Query("DELETE FROM activity_logs WHERE action LIKE 'Connection:%' AND id NOT IN (SELECT id FROM (SELECT id FROM activity_logs WHERE action LIKE 'Connection:%' ORDER BY timestamp DESC, id DESC LIMIT :limit))")
    fun deleteExcessConnection(limit: Int): Int

    @Query("DELETE FROM activity_logs WHERE timestamp < :timestamp")
    fun deleteOlderThan(timestamp: Long): Int

    @Query("SELECT COUNT(*) FROM activity_logs")
    fun getCount(): Int

    @Delete
    fun delete(log: ActivityLogRoom)

    @Query("SELECT * FROM activity_logs ORDER BY timestamp ASC LIMIT 1")
    fun getOldest(): ActivityLogRoom?
}
