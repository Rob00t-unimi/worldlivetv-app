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
                .memoryCache {
                    MemoryCache.Builder(context.applicationContext)
                        .maxSizePercent(0.15)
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
            .size(96, 96)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    fun listLogoUrl(listId: String, listName: String): String? {
        val key = "${listId.lowercase()} ${listName.lowercase()}"
        return when {
            "pluto" in key -> "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c3/Pluto_TV_logo_2024.svg/240px-Pluto_TV_logo_2024.svg.png"
            "samsung" in key -> "https://upload.wikimedia.org/wikipedia/commons/thumb/2/24/Samsung_Logo.svg/240px-Samsung_Logo.svg.png"
            "rakuten" in key -> "https://upload.wikimedia.org/wikipedia/commons/thumb/4/4c/Rakuten_Global_Brand_Logo.svg/240px-Rakuten_Global_Brand_Logo.svg.png"
            "wedo" in key -> "https://www.wedotv.com/favicon.ico"
            "sony" in key -> "https://upload.wikimedia.org/wikipedia/commons/thumb/c/ca/Sony_logo.svg/240px-Sony_logo.svg.png"
            else -> null
        }
    }
}
