package com.nimons360.app.di

import com.nimons360.app.BuildConfig
import com.nimons360.app.data.remote.api.LivekitTokenApi
import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.util.AuthInterceptor
import com.nimons360.app.util.Constants
import com.nimons360.app.util.TokenExpiredInterceptor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenExpiredInterceptor: TokenExpiredInterceptor
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(tokenExpiredInterceptor)

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BODY
                redactHeader("Authorization")
            })
        }

        return builder.build()
    }

    @Provides
    @Singleton
    @Named("publicDownloadClient")
    fun providePublicDownloadClient(): OkHttpClient = OkHttpClient.Builder().build()

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit = Retrofit.Builder()
        .baseUrl(Constants.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    @Provides
    @Singleton
    fun provideNimons360Api(retrofit: Retrofit): Nimons360Api =
        retrofit.create(Nimons360Api::class.java)

    @Provides
    @Singleton
    @Named("livekitRetrofit")
    fun provideLivekitRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.LIVEKIT_TOKENS_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    @Provides
    @Singleton
    fun provideLivekitTokenApi(@Named("livekitRetrofit") retrofit: Retrofit): LivekitTokenApi =
        retrofit.create(LivekitTokenApi::class.java)
}
