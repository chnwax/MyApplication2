package com.example.myapplication

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject

@HiltAndroidApp
class AnimeApp : Application() {

    companion object {
        @Volatile var streamCache: SimpleCache? = null
            private set
    }

    @Inject lateinit var settingsStore: SettingsStore
    @Inject lateinit var downloadService: DownloadService

    @Volatile private var cachedAuthHdr: String? = null
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        appScope.launch(Dispatchers.IO) {
            streamCache = SimpleCache(
                File(cacheDir, "exo_stream"),
                LeastRecentlyUsedCacheEvictor(512L * 1024 * 1024),
                StandaloneDatabaseProvider(this@AnimeApp)
            )
        }

        // One-time creds migration to encrypted storage + clean leftover .part files
        appScope.launch(Dispatchers.IO) {
            runCatching { settingsStore.migrateAuthIfNeeded() }
            runCatching { downloadService.cleanupOrphanedFiles() }
        }

        appScope.launch {
            settingsStore.authHeader.collect { cachedAuthHdr = it }
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                val authHdr = cachedAuthHdr
                if (authHdr != null) builder.header("Authorization", authHdr)
                val cacheControl = if (isOnline()) "max-age=86400"
                    else "only-if-cached, max-stale=${365 * 24 * 3600}"
                builder.header("Cache-Control", cacheControl)
                chain.proceed(builder.build())
            }
            .build()

        val imageLoader = ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    // Bigger pool keeps scrolled-past posters/tiles in RAM so they
                    // don't re-decode on the way back — kills the scroll micro-stutter.
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    // filesDir is never auto-cleaned by Android — safe for persistent cache
                    .directory(File(filesDir, "coil_image_cache"))
                    .maxSizeBytes(150L * 1024 * 1024)
                    .build()
            }
            // RGB_565 halves bitmap memory → less GC churn while scrolling the grid.
            .allowRgb565(true)
            // No fade-in animation — tiles snap in, no per-frame alpha work on scroll.
            .crossfade(false)
            .build()

        Coil.setImageLoader(imageLoader)
    }

    private fun isOnline(): Boolean {
        val cm      = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps    = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
