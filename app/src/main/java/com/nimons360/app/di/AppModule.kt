package com.nimons360.app.di

import android.content.Context
import com.nimons360.app.util.BatteryInfoProvider
import com.nimons360.app.util.LocationProvider
import com.nimons360.app.util.NetworkObserver
import com.nimons360.app.util.OrientationSensorManager
import com.nimons360.app.util.PhotoStorageHelper
import com.nimons360.app.util.SessionManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideNetworkObserver(
        @ApplicationContext context: Context,
    ): NetworkObserver = NetworkObserver(context)

    @Provides
    @Singleton
    fun provideSessionManager(): SessionManager = SessionManager()

    @Provides
    @Singleton
    fun provideBatteryInfoProvider(
        @ApplicationContext context: Context,
    ): BatteryInfoProvider = BatteryInfoProvider(context)

    @Provides
    @Singleton
    fun provideOrientationSensorManager(
        @ApplicationContext context: Context,
    ): OrientationSensorManager = OrientationSensorManager(context)

    @Provides
    @Singleton
    fun provideLocationProvider(
        @ApplicationContext context: Context,
    ): LocationProvider = LocationProvider(context)

    @Provides
    @Singleton
    fun providePhotoStorageHelper(
        @ApplicationContext context: Context,
    ): PhotoStorageHelper = PhotoStorageHelper(context)
}
