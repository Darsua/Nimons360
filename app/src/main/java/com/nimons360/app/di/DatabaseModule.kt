package com.nimons360.app.di

import android.content.Context
import androidx.room.Room
import com.nimons360.app.data.local.db.Nimons360Database
import com.nimons360.app.data.local.db.dao.FavoriteLocationDao
import com.nimons360.app.data.local.db.dao.LocationHistoryDao
import com.nimons360.app.data.local.db.dao.PinnedFamilyDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): Nimons360Database =
        Room.databaseBuilder(
            context,
            Nimons360Database::class.java,
            "nimons360.db"
        ).addMigrations(
            Nimons360Database.MIGRATION_1_2,
            Nimons360Database.MIGRATION_2_3,
            Nimons360Database.MIGRATION_3_4
        ).build()

    @Provides
    fun providePinnedFamilyDao(db: Nimons360Database): PinnedFamilyDao =
        db.pinnedFamilyDao()

    @Provides
    fun provideFavoriteLocationDao(db: Nimons360Database): FavoriteLocationDao =
        db.favoriteLocationDao()

    @Provides
    fun provideLocationHistoryDao(db: Nimons360Database): LocationHistoryDao =
        db.locationHistoryDao()
}
