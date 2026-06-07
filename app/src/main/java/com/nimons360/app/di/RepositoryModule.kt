package com.nimons360.app.di

import com.nimons360.app.data.repository.AuthRepository
import com.nimons360.app.data.repository.AuthRepositoryImpl
import com.nimons360.app.data.repository.FamilyRepository
import com.nimons360.app.data.repository.FamilyRepositoryImpl
import com.nimons360.app.data.repository.LivestreamRepository
import com.nimons360.app.data.repository.LivestreamRepositoryImpl
import com.nimons360.app.data.repository.LocationHistoryRepository
import com.nimons360.app.data.repository.LocationHistoryRepositoryImpl
import com.nimons360.app.data.repository.NotificationRepository
import com.nimons360.app.data.repository.NotificationRepositoryImpl
import com.nimons360.app.data.repository.UserRepository
import com.nimons360.app.data.repository.UserRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindFamilyRepository(impl: FamilyRepositoryImpl): FamilyRepository

    @Binds
    @Singleton
    abstract fun bindLivestreamRepository(
        livestreamRepositoryImpl: LivestreamRepositoryImpl
    ): LivestreamRepository

    @Binds
    abstract fun bindNotificationRepository(
        notificationRepositoryImpl: NotificationRepositoryImpl
    ): NotificationRepository

    @Binds
    @Singleton
    abstract fun bindLocationHistoryRepository(
        locationHistoryRepositoryImpl: LocationHistoryRepositoryImpl
    ): LocationHistoryRepository
}
