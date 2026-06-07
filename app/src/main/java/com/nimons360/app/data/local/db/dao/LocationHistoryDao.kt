package com.nimons360.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(location: LocationHistoryEntity)

    @Query("SELECT * FROM location_history ORDER BY timestamp DESC")
    fun getAll(): Flow<List<LocationHistoryEntity>>

    @Query("SELECT * FROM location_history ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int): Flow<List<LocationHistoryEntity>>

    @Query("SELECT * FROM location_history ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastLocation(): LocationHistoryEntity?

    @Query("DELETE FROM location_history")
    suspend fun deleteAll()

    @Query("SELECT SUM(distanceDelta) FROM location_history WHERE timestamp >= :startTime")
    fun getTotalDistanceSince(startTime: Long): Flow<Double?>

    @Query("SELECT COUNT(DISTINCT(timestamp / 86400000)) FROM location_history")
    fun getActiveDaysCount(): Flow<Int>
}
