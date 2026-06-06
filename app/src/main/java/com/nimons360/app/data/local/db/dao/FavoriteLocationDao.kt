package com.nimons360.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteLocationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FavoriteLocationEntity)

    @Query("SELECT * FROM favorite_locations ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(): FavoriteLocationEntity?

    @Update
    suspend fun update(entity: FavoriteLocationEntity)

    @Delete
    suspend fun delete(entity: FavoriteLocationEntity)

    @Query("SELECT * FROM favorite_locations")
    fun getAll(): Flow<List<FavoriteLocationEntity>>
}
