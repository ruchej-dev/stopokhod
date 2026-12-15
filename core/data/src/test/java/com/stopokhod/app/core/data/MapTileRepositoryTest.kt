package com.stopokhod.app.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.model.MapProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** Map tiles: URL per provider, disk/memory caching and cache cleanup. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
)
class MapTileRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        java.io.File(context.filesDir, "map-tiles").deleteRecursively()
    }

    @Test
    fun `tile urls differ per provider and carry zoom x y`() {
        assertTrue(
            mapTileUrl(MapProvider.OPEN_STREET_MAP, 12, 100, 200).endsWith(".tile.openstreetmap.org/12/100/200.png"),
        )
        assertTrue(mapTileUrl(MapProvider.CARTO_DARK, 5, 1, 2).contains("dark_all/5/1/2.png"))
        assertTrue(mapTileUrl(MapProvider.OPEN_TOPO_MAP, 5, 1, 2).contains("opentopomap.org/5/1/2.png"))
        assertTrue(
            mapTileUrl(MapProvider.CARTO_LIGHT, 5, 1, 2, "secret").endsWith("light_all/5/1/2.png?key=secret"),
        )
        assertTrue(
            mapTileUrl(MapProvider.GOOGLE_MAPS, 5, 1, 2, "secret").contains("tile.googleapis.com/v1/2dtiles/5/1/2"),
        )
    }

    @Test
    fun `carto and google tiles require a user api key`() =
        runTest {
            val repository = HttpMapTileRepository(context = context, ioDispatcher = Dispatchers.Unconfined)
            assertTrue(repository.tile(MapProvider.CARTO_DARK, 10, 1, 2).isFailure)
            assertTrue(repository.tile(MapProvider.GOOGLE_MAPS, 10, 1, 2).isFailure)
        }

    @Test
    fun `google tiles use a session token and cache it per key`() =
        runTest {
            var sessions = 0
            val urls = mutableListOf<String>()
            val repository =
                HttpMapTileRepository(
                    context = context,
                    apiKey = { "secret" },
                    ioDispatcher = Dispatchers.Unconfined,
                    fetch = { url ->
                        urls += url
                        byteArrayOf(7)
                    },
                    googleSession = {
                        sessions++
                        "session-token"
                    },
                )
            repository.tile(MapProvider.GOOGLE_MAPS, 10, 1, 2).getOrThrow()
            repository.tile(MapProvider.GOOGLE_MAPS, 10, 2, 2).getOrThrow()

            assertEquals(1, sessions)
            assertTrue(urls.all { it.contains("session=session-token") && it.contains("key=secret") })
        }

    @Test
    fun `a downloaded tile is cached on disk and in memory`() =
        runTest {
            var requests = 0
            val repository =
                HttpMapTileRepository(
                    context = context,
                    ioDispatcher = Dispatchers.Unconfined,
                    fetch = {
                        requests++
                        byteArrayOf(1, 2, 3)
                    },
                )

            val first = repository.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).getOrThrow()
            val second = repository.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).getOrThrow()

            assertArrayEquals(byteArrayOf(1, 2, 3), first)
            assertArrayEquals(first, second)
            assertEquals(1, requests)

            // A fresh instance without the memory cache still uses the disk cache.
            val fresh =
                HttpMapTileRepository(
                    context = context,
                    ioDispatcher = Dispatchers.Unconfined,
                    fetch = { throw AssertionError("network must not be used") },
                )
            assertArrayEquals(byteArrayOf(1, 2, 3), fresh.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).getOrThrow())
        }

    @Test
    fun `a network failure is returned as a failure`() =
        runTest {
            val repository =
                HttpMapTileRepository(
                    context = context,
                    ioDispatcher = Dispatchers.Unconfined,
                    fetch = { throw IOException("offline") },
                )

            assertTrue(repository.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).isFailure)
        }

    @Test
    fun `clearCache removes cached tiles`() =
        runTest {
            var requests = 0
            val repository =
                HttpMapTileRepository(
                    context = context,
                    ioDispatcher = Dispatchers.Unconfined,
                    fetch = {
                        requests++
                        byteArrayOf(9)
                    },
                )
            repository.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).getOrThrow()

            repository.clearCache()
            repository.tile(MapProvider.OPEN_STREET_MAP, 10, 1, 2).getOrThrow()

            assertEquals(2, requests)
        }
}
