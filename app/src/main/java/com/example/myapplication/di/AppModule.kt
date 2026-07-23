package com.example.myapplication.di

import android.content.Context
import com.example.myapplication.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton @AppScope
    fun provideAppScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton
    fun provideApiService(): ApiService = ApiService()

    @Provides @Singleton
    fun provideBannerService(@ApplicationContext ctx: Context): BannerService =
        BannerService(ctx)

    @Provides @Singleton
    fun provideJikanService(
        @ApplicationContext ctx: Context,
        settingsStore: SettingsStore
    ): JikanService = JikanService(ctx, settingsStore)

    @Provides @Singleton
    fun provideFirestoreService(settingsStore: SettingsStore): FirestoreService =
        FirestoreService(settingsStore)

    @Provides @Singleton
    fun provideDownloadService(@ApplicationContext ctx: Context, apiService: ApiService): DownloadService =
        DownloadService(ctx, apiService)

    @Provides @Singleton
    fun provideDownloadNotificationManager(@ApplicationContext ctx: Context): DownloadNotificationManager =
        DownloadNotificationManager(ctx)

    @Provides @Singleton
    fun provideSettingsStore(@ApplicationContext ctx: Context): SettingsStore =
        SettingsStore(ctx)

    @Provides @Singleton
    fun provideSeriesOrderStore(@ApplicationContext ctx: Context): SeriesOrderStore =
        SeriesOrderStore(ctx)

    @Provides @Singleton
    fun provideSeriesImageStore(@ApplicationContext ctx: Context): SeriesImageStore =
        SeriesImageStore(ctx)

    @Provides @Singleton
    fun provideBookmarkStore(@ApplicationContext ctx: Context): BookmarkStore =
        BookmarkStore(ctx)
}
