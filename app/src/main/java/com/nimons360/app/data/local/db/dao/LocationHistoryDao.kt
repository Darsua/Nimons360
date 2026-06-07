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

    @Query("SELECT * FROM location_history WHERE userId = :userId ORDER BY timestamp DESC")
    fun getAllForUser(userId: Int): Flow<List<LocationHistoryEntity>>

    @Query("SELECT * FROM location_history WHERE userId = :userId ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentForUser(userId: Int, limit: Int): Flow<List<LocationHistoryEntity>>

    @Query("SELECT * FROM location_history WHERE userId = :userId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastLocationForUser(userId: Int): LocationHistoryEntity?

    @Query("DELETE FROM location_history WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: Int)

    @Query("SELECT SUM(distanceDelta) FROM location_history WHERE userId = :userId AND timestamp >= :startTime")
    fun getTotalDistanceSince(userId: Int, startTime: Long): Flow<Double?>

    @Query("SELECT COUNT(DISTINCT(timestamp / 86400000)) FROM location_history WHERE userId = :userId")
    fun getActiveDaysCount(userId: Int): Flow<Int>
}
