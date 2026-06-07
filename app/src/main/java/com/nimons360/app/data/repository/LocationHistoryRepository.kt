package com.nimons360.app.data.repository

import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import kotlinx.coroutines.flow.Flow

interface LocationHistoryRepository {
    fun getAllLocations(userId: Int): Flow<List<LocationHistoryEntity>>
    fun getRecentLocations(userId: Int, limit: Int): Flow<List<LocationHistoryEntity>>
    suspend fun saveLocation(userId: Int, latitude: Double, longitude: Double, timestamp: Long)
    suspend fun deleteAll(userId: Int)
    fun getTotalDistanceSince(userId: Int, startTime: Long): Flow<Double>
    fun getActiveDaysCount(userId: Int): Flow<Int>
}
