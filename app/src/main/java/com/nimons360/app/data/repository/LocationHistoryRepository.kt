package com.nimons360.app.data.repository

import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import kotlinx.coroutines.flow.Flow

interface LocationHistoryRepository {
    fun getAllLocations(): Flow<List<LocationHistoryEntity>>
    fun getRecentLocations(limit: Int): Flow<List<LocationHistoryEntity>>
    suspend fun saveLocation(latitude: Double, longitude: Double, timestamp: Long)
    suspend fun deleteAll()
    fun getTotalDistanceSince(startTime: Long): Flow<Double>
    fun getActiveDaysCount(): Flow<Int>
}
