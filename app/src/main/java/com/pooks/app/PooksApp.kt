package com.pooks.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.pooks.app.R
import com.pooks.app.di.AppContainer
import com.pooks.app.worker.BookDownloadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PooksApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createDownloadNotificationChannel()

        // Silently keep official Project Gutenberg CSV catalog fresh (weekly)
        appScope.launch {
            runCatching { container.gutenbergCatalogRepository.ensureCatalogFresh(forceRefresh = false) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        // Bounded memory cache tuned for low-end 32-bit Android devices
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.14)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true) // Halves bitmap memory footprint on low-end devices
            .crossfade(true)
            .build()
    }

    private fun createDownloadNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            BookDownloadWorker.NOTIFICATION_CHANNEL_ID,
            getString(R.string.download_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.download_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }
}
