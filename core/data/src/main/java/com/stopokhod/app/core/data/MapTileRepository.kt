package com.stopokhod.app.core.data

import android.content.Context
import android.util.Log
import com.stopokhod.app.core.model.MapProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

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
    apiKey: String = "",
): String {
    val shard = SUBDOMAINS[Math.floorMod(x + y, SUBDOMAINS.size)]
    return when (provider) {
        MapProvider.OPEN_STREET_MAP -> "https://$shard.tile.openstreetmap.org/$zoom/$x/$y.png"
        MapProvider.OPEN_TOPO_MAP -> "https://$shard.tile.opentopomap.org/$zoom/$x/$y.png"
        MapProvider.CARTO_LIGHT -> cartoTileUrl("light_all", zoom, x, y, apiKey)
        MapProvider.CARTO_DARK -> cartoTileUrl("dark_all", zoom, x, y, apiKey)
        MapProvider.GOOGLE_MAPS -> googleTileUrl("", zoom, x, y, apiKey)
    }
}

internal fun googleTileUrl(
    session: String,
    zoom: Int,
    x: Int,
    y: Int,
    apiKey: String,
): String {
    val encodedKey = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
    if (session.isEmpty()) return "https://tile.googleapis.com/v1/2dtiles/$zoom/$x/$y?key=$encodedKey"
    val encodedSession = URLEncoder.encode(session, Charsets.UTF_8.name())
    return "https://tile.googleapis.com/v1/2dtiles/$zoom/$x/$y?session=$encodedSession&key=$encodedKey"
}

private fun cartoTileUrl(
    style: String,
    zoom: Int,
    x: Int,
    y: Int,
    apiKey: String,
): String {
    val base = "https://a.basemaps.cartocdn.com/$style/$zoom/$x/$y.png"
    if (apiKey.isBlank()) return base
    return "$base?key=" + URLEncoder.encode(apiKey, Charsets.UTF_8.name())
}

@Suppress("TooGenericExceptionCaught")
internal class HttpMapTileRepository(
    context: Context,
    private val apiKey: (MapProvider) -> String = { "" },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val fetch: (String) -> ByteArray? = ::fetchTile,
    private val googleSession: suspend (String) -> String? = ::fetchGoogleSession,
) : MapTileRepository {
    private val cacheDir = File(context.applicationContext.filesDir, CACHE_DIR)
    private val googleSessions = HashMap<String, String>()
    private val parallel = Semaphore(MAX_PARALLEL_REQUESTS)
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
            val key = apiKey(provider).trim()
            if (provider.requiresApiKey && key.isBlank()) {
                return@withContext Result.failure(IllegalStateException("${provider.name} requires an API key"))
            }
            val cacheKey = "${provider.name}/${keyCacheToken(provider, key)}/$zoom/$x/$y"
            synchronized(memory) { memory[cacheKey] }?.let { return@withContext Result.success(it) }
            try {
                val file = File(cacheDir, "$cacheKey.png")
                val bytes =
                    if (file.exists()) {
                        file.readBytes()
                    } else {
                        val loaded =
                            parallel.withPermit {
                                if (provider == MapProvider.GOOGLE_MAPS) {
                                    val session =
                                        googleSessionFor(key)
                                            ?: throw IOException("No Google Maps session for the API key")
                                    fetchWithRetry(googleTileUrl(session, zoom, x, y, key))
                                } else {
                                    fetchWithRetry(mapTileUrl(provider, zoom, x, y, key))
                                }
                            } ?: throw IOException("Empty tile response for $cacheKey")
                        file.parentFile?.mkdirs()
                        file.writeBytes(loaded)
                        loaded
                    }
                synchronized(memory) { memory[cacheKey] = bytes }
                Result.success(bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (provider == MapProvider.GOOGLE_MAPS) {
                    synchronized(googleSessions) { googleSessions.remove(key) }
                }
                Log.w(TAG, "Cannot load map tile $cacheKey from ${provider.name}", e)
                Result.failure(e)
            }
        }

    private suspend fun googleSessionFor(key: String): String? {
        synchronized(googleSessions) { googleSessions[key] }?.let { return it }
        val session = googleSession(key)?.takeIf { it.isNotBlank() } ?: return null
        synchronized(googleSessions) { googleSessions[key] = session }
        return session
    }

    private fun fetchWithRetry(url: String): ByteArray? {
        var lastError: Exception? = null
        repeat(FETCH_ATTEMPTS) { attempt ->
            try {
                fetch(url)?.let { return it }
            } catch (e: IOException) {
                lastError = e
                if (attempt + 1 < FETCH_ATTEMPTS) {
                    Log.w(TAG, "Tile fetch failed, retrying: ${e.message}")
                }
            }
        }
        if (lastError != null) throw lastError
        return null
    }

    override suspend fun clearCache() =
        withContext(ioDispatcher) {
            synchronized(memory) { memory.clear() }
            cacheDir.deleteRecursively()
            Unit
        }

    private fun keyCacheToken(
        provider: MapProvider,
        key: String,
    ): String =
        if (provider.requiresApiKey && key.isNotEmpty()) {
            "k" + Integer.toHexString(key.hashCode())
        } else {
            "public"
        }

    private companion object {
        const val TAG = "MapTileRepository"
        const val CACHE_DIR = "map-tiles"
        const val MEMORY_CAPACITY = 96
        const val MAX_ZOOM = 20
        const val MAX_PARALLEL_REQUESTS = 6
        const val FETCH_ATTEMPTS = 2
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
            Log.w(LOG_TAG, "Tile server returned ${connection.responseCode} for $url")
            null
        } else {
            connection.inputStream.use { it.readBytes() }
        }
    } finally {
        connection.disconnect()
    }
}

private const val LOG_TAG = "MapTileRepository"
private const val TIMEOUT_MS = 12_000
private const val USER_AGENT = "Stopokhod/1.4 (https://github.com/ruchej-dev/stopokhod)"
private val SUBDOMAINS = listOf("a", "b", "c")

@Suppress("TooGenericExceptionCaught")
private fun fetchGoogleSession(apiKey: String): String? {
    val key = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
    val connection =
        URL("https://tile.googleapis.com/v1/createSession?key=$key").openConnection() as? HttpURLConnection
            ?: return null
    return try {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        val body =
            """{"mapType":"roadmap","language":"en-US","region":"US","imageFormat":"png"}"""
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            Log.w(LOG_TAG, "Google Maps session request returned ${connection.responseCode}")
            null
        } else {
            val text = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            JSONObject(text).optString("session").takeIf { it.isNotBlank() }
        }
    } catch (e: IOException) {
        Log.w(LOG_TAG, "Cannot create a Google Maps session: ${e.message}")
        null
    } catch (e: JSONException) {
        Log.w(LOG_TAG, "Malformed Google Maps session response: ${e.message}")
        null
    } finally {
        connection.disconnect()
    }
}
