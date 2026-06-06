package com.nimons360.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity

@Database(
    entities = [PinnedFamilyEntity::class, FavoriteLocationEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class Nimons360Database : RoomDatabase() {
    abstract fun pinnedFamilyDao(): PinnedFamilyDao
    abstract fun favoriteLocationDao(): FavoriteLocationDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorite_locations ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE favorite_locations ADD COLUMN photoPaths TEXT NOT NULL DEFAULT '[]'")
            }
        }
    }
}
