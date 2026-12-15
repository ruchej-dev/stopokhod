package com.stopokhod.app.core.data

import android.content.Context
import android.util.Log
import com.stopokhod.app.core.model.MapProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads and caches raster map tiles for the workout route map.
 *
 * An interface so the map screen can be tested with a fake; the real implementation is
 * [HttpMapTileRepository] (disk cache + small in-memory LRU). Tiles go only to the selected
 * provider; the route itself never leaves the device.
 */
interface MapTileRepository {
    /** Raw image bytes of one tile; failures are returned as [Result] and render as a blank tile. */
    suspend fun tile(
        provider: MapProvider,
        zoom: Int,
        x: Int,
        y: Int,
    ): Result<ByteArray>

    /** Drops cached tiles; called by "Delete all data". */
    suspend fun clearCache()
}

internal fun mapTileUrl(
    provider: MapProvider,
    zoom: Int,
    x: Int,
    y: Int,
): String =
    when (provider) {
        MapProvider.OPEN_STREET_MAP -> "https://tile.openstreetmap.org/$zoom/$x/$y.png"
        MapProvider.OPEN_TOPO_MAP -> "https://a.tile.opentopomap.org/$zoom/$x/$y.png"
        MapProvider.CARTO_LIGHT -> "https://a.basemaps.cartocdn.com/light_all/$zoom/$x/$y.png"
        MapProvider.CARTO_DARK -> "https://a.basemaps.cartocdn.com/dark_all/$zoom/$x/$y.png"
    }

@Suppress("TooGenericExceptionCaught")
internal class HttpMapTileRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fetch: (String) -> ByteArray? = ::fetchTile,
) : MapTileRepository {
    private val cacheDir = File(context.applicationContext.filesDir, CACHE_DIR)
    private val memory =
        object : LinkedHashMap<String, ByteArray>(MEMORY_CAPACITY, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
                size > MEMORY_CAPACITY
        }

    override suspend fun tile(
        provider: MapProvider,
        zoom: Int,
        x: Int,
        y: Int,
    ): Result<ByteArray> =
        withContext(ioDispatcher) {
            if (zoom !in 0..MAX_ZOOM) return@withContext Result.failure(IllegalArgumentException("Bad zoom $zoom"))
            val key = "${provider.name}/$zoom/$x/$y"
            synchronized(memory) { memory[key] }?.let { return@withContext Result.success(it) }
            try {
                val file = File(cacheDir, "$key.png")
                val bytes =
                    if (file.exists()) {
                        file.readBytes()
                    } else {
                        val loaded =
                            fetch(mapTileUrl(provider, zoom, x, y))
                                ?: throw IOException("Empty tile response for $key")
                        file.parentFile?.mkdirs()
                        file.writeBytes(loaded)
                        loaded
                    }
                synchronized(memory) { memory[key] = bytes }
                Result.success(bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cannot load map tile $key from ${provider.name}", e)
                Result.failure(e)
            }
        }

    override suspend fun clearCache() =
        withContext(ioDispatcher) {
            synchronized(memory) { memory.clear() }
            cacheDir.deleteRecursively()
            Unit
        }

    private companion object {
        const val TAG = "MapTileRepository"
        const val CACHE_DIR = "map-tiles"
        const val MEMORY_CAPACITY = 64
        const val MAX_ZOOM = 20
    }
}

private fun fetchTile(url: String): ByteArray? {
    val connection = URL(url).openConnection() as? HttpURLConnection ?: return null
    return try {
        connection.requestMethod = "GET"
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", "image/png,image/*;q=0.8")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            Log.w("MapTileRepository", "Tile server returned ${connection.responseCode} for $url")
            null
        } else {
            connection.inputStream.use { it.readBytes() }
        }
    } finally {
        connection.disconnect()
    }
}

private const val TIMEOUT_MS = 8_000
private const val USER_AGENT = "Stopokhod/1.3 (https://github.com/ruchej-dev/stopokhod)"
