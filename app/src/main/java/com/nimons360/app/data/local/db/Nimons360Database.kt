package com.nimons360.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity

@Database(
    entities = [PinnedFamilyEntity::class, FavoriteLocationEntity::class],
    version = 1,
    exportSchema = false
)
abstract class Nimons360Database : RoomDatabase() {
    abstract fun pinnedFamilyDao(): PinnedFamilyDao
    abstract fun favoriteLocationDao(): FavoriteLocationDao
}
