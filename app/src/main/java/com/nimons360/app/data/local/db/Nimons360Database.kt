package com.nimons360.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.dao.LocationHistoryDao
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import com.nimons360.app.data.local.db.entity.FavoriteLocationEntity
import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import com.nimons360.app.data.local.db.entity.PinnedFamilyEntity

@Database(
    entities = [PinnedFamilyEntity::class, FavoriteLocationEntity::class, LocationHistoryEntity::class],
    version = 4,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class Nimons360Database : RoomDatabase() {
    abstract fun pinnedFamilyDao(): PinnedFamilyDao
    abstract fun favoriteLocationDao(): FavoriteLocationDao
    abstract fun locationHistoryDao(): LocationHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorite_locations ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE favorite_locations ADD COLUMN photoPaths TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS location_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        timestamp INTEGER NOT NULL,
                        distanceDelta REAL NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE location_history ADD COLUMN userId INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
