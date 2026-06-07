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

    override fun getAllLocations(): Flow<List<LocationHistoryEntity>> =
        locationHistoryDao.getAll()

    override fun getRecentLocations(limit: Int): Flow<List<LocationHistoryEntity>> =
        locationHistoryDao.getRecent(limit)

    override suspend fun saveLocation(latitude: Double, longitude: Double, timestamp: Long) {
        val lastLocation = locationHistoryDao.getLastLocation()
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
                    latitude = latitude,
                    longitude = longitude,
                    timestamp = timestamp,
                    distanceDelta = distanceDelta
                )
            )
        }
    }

    override suspend fun deleteAll() {
        locationHistoryDao.deleteAll()
    }

    override fun getTotalDistanceSince(startTime: Long): Flow<Double> =
        locationHistoryDao.getTotalDistanceSince(startTime).map { it ?: 0.0 }

    override fun getActiveDaysCount(): Flow<Int> =
        locationHistoryDao.getActiveDaysCount()
}
