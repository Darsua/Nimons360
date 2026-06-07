package com.nimons360.app.data.repository

import android.location.Location
import com.nimons360.app.data.local.db.dao.LocationHistoryDao
import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationHistoryRepositoryImpl @Inject constructor(
    private val locationHistoryDao: LocationHistoryDao
) : LocationHistoryRepository {

    override fun getAllLocations(userId: Int): Flow<List<LocationHistoryEntity>> =
        locationHistoryDao.getAllForUser(userId)

    override fun getRecentLocations(userId: Int, limit: Int): Flow<List<LocationHistoryEntity>> =
        locationHistoryDao.getRecentForUser(userId, limit)

    override suspend fun saveLocation(userId: Int, latitude: Double, longitude: Double, timestamp: Long) {
        val lastLocation = locationHistoryDao.getLastLocationForUser(userId)
        val distanceDelta = if (lastLocation != null) {
            val results = FloatArray(1)
            Location.distanceBetween(
                lastLocation.latitude, lastLocation.longitude,
                latitude, longitude,
                results
            )
            results[0].toDouble()
        } else {
            0.0
        }

        // Only log significant movements to avoid "too little" deltas
        val timeSinceLast = if (lastLocation != null) timestamp - lastLocation.timestamp else Long.MAX_VALUE

        if (lastLocation == null || distanceDelta > 30.0 || timeSinceLast >= 30_000L) {
            locationHistoryDao.insert(
                LocationHistoryEntity(
                    userId = userId,
                    latitude = latitude,
                    longitude = longitude,
                    timestamp = timestamp,
                    distanceDelta = distanceDelta
                )
            )
        }
    }

    override suspend fun deleteAll(userId: Int) {
        locationHistoryDao.deleteAllForUser(userId)
    }

    override fun getTotalDistanceSince(userId: Int, startTime: Long): Flow<Double> =
        locationHistoryDao.getTotalDistanceSince(userId, startTime).map { it ?: 0.0 }

    override fun getActiveDaysCount(userId: Int): Flow<Int> =
        locationHistoryDao.getActiveDaysCount(userId)
}
