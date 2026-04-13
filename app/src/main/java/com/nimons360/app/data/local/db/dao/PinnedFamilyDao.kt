package com.nimons360.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PinnedFamilyDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun pin(entity: PinnedFamilyEntity)

    @Delete
    suspend fun unpin(entity: PinnedFamilyEntity)

    @Query("SELECT familyId FROM pinned_families")
    fun getAllPinnedIds(): Flow<List<Int>>

    @Query("SELECT EXISTS(SELECT 1 FROM pinned_families WHERE familyId = :familyId)")
    suspend fun isPinned(familyId: Int): Boolean
}
