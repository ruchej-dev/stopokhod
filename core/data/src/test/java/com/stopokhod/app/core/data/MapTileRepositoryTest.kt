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
        assertEquals(
            "https://tile.openstreetmap.org/12/100/200.png",
            mapTileUrl(MapProvider.OPEN_STREET_MAP, 12, 100, 200),
        )
        assertTrue(mapTileUrl(MapProvider.CARTO_DARK, 5, 1, 2).contains("dark_all/5/1/2.png"))
        assertTrue(mapTileUrl(MapProvider.OPEN_TOPO_MAP, 5, 1, 2).contains("opentopomap.org/5/1/2.png"))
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
