package com.wltv.tif.sync

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import java.io.File

object LogoCache {
    @Volatile
    private var loader: ImageLoader? = null

    fun getLoader(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(context.applicationContext)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .allowRgb565(true)
                .memoryCache {
                    MemoryCache.Builder(context.applicationContext)
                        .maxSizePercent(0.12)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(context.applicationContext.cacheDir, "logo_cache"))
                        .maxSizeBytes(40L * 1024 * 1024)
                        .build()
                }
                .crossfade(false)
                .build()
                .also { loader = it }
        }
    }

    fun lowResRequest(context: Context, url: String): ImageRequest {
        return ImageRequest.Builder(context)
            .data(url)
            .size(72, 72)
            .allowRgb565(true)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    fun listLogoUrl(listId: String, listName: String): String? {
        val key = "${listId.lowercase()} ${listName.lowercase()}"
        val domain = when {
            "pluto" in key -> "pluto.tv"
            "samsung" in key -> "samsungtvplus.com"
            "rakuten" in key -> "rakuten.tv"
            "wedo" in key -> "wedotv.com"
            "sony" in key -> "sony.com"
            else -> null
        } ?: return null
        return "https://www.google.com/s2/favicons?domain=$domain&sz=128"
    }
}
