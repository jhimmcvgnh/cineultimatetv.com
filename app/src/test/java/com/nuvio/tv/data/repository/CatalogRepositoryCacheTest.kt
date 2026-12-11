package com.nuvio.tv.data.repository

import android.content.Context
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.CatalogResponseDto
import com.nuvio.tv.data.remote.dto.MetaPreviewDto
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class CatalogRepositoryCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createContext(): Context {
        val cacheRoot = tempFolder.root
        return mockk<Context>(relaxed = true) {
            every { cacheDir } returns cacheRoot
        }
    }

    private fun createPreferences(): LayoutPreferenceDataStore = mockk {
        every { customPosterUrlPattern } returns flowOf("")
        every { customPosterEnabledScreens } returns flowOf(emptySet())
    }

    @Test
    fun `page zero writes disk snapshot and cold instance emits cached before network update`() = runTest {
        val calls = AtomicInteger(0)
        val firstPayload = CatalogResponseDto(
            metas = listOf(MetaPreviewDto(id = "tt1", type = "movie", name = "Old Movie"))
        )
        val updatedPayload = CatalogResponseDto(
            metas = listOf(
                MetaPreviewDto(id = "tt2", type = "movie", name = "New Release"),
                MetaPreviewDto(id = "tt1", type = "movie", name = "Old Movie")
            )
        )
        val api = mockk<AddonApi>()
        coEvery { api.getCatalog(any()) } coAnswers {
            val n = calls.incrementAndGet()
            Response.success(if (n == 1) firstPayload else updatedPayload)
        }

        val coldRepo1 = CatalogRepositoryImpl(createContext(), api, createPreferences(), mockk(relaxed = true))
        val firstEmissions = coldRepo1.getCatalog(
            addonBaseUrl = "https://addon.example",
            addonId = "addon1",
            addonName = "Addon 1",
            catalogId = "top",
            catalogName = "Top",
            type = "movie"
        ).toList()

        assertEquals(2, firstEmissions.size) // Loading + Success
        assertEquals(listOf("tt1"), (firstEmissions[1] as NetworkResult.Success).data.items.map { it.id })

        // New instance simulates cold app restart (empty memory cache, disk snapshot warm)
        val coldRepo2 = CatalogRepositoryImpl(createContext(), api, createPreferences(), mockk(relaxed = true))
        val secondEmissions = coldRepo2.getCatalog(
            addonBaseUrl = "https://addon.example",
            addonId = "addon1",
            addonName = "Addon 1",
            catalogId = "top",
            catalogName = "Top",
            type = "movie"
        ).toList()

        // Loading -> instant cached Success(tt1) -> fresh Success(tt2, tt1)
        assertEquals(3, secondEmissions.size)
        assertEquals(listOf("tt1"), (secondEmissions[1] as NetworkResult.Success).data.items.map { it.id })
        assertEquals(listOf("tt2", "tt1"), (secondEmissions[2] as NetworkResult.Success).data.items.map { it.id })
    }

    @Test
    fun `fresh memory cache serves repeat load without network hit until cleared`() = runTest {
        val calls = AtomicInteger(0)
        val api = mockk<AddonApi>()
        coEvery { api.getCatalog(any()) } coAnswers {
            calls.incrementAndGet()
            Response.success(
                CatalogResponseDto(metas = listOf(MetaPreviewDto(id = "tt10", type = "movie", name = "Cached")))
            )
        }

        val repo = CatalogRepositoryImpl(createContext(), api, createPreferences(), mockk(relaxed = true))
        repo.getCatalog("https://addon.example", "a1", "A1", "pop", "Popular", "movie").toList()
        repo.getCatalog("https://addon.example", "a1", "A1", "pop", "Popular", "movie").toList()

        assertEquals(1, calls.get())

        repo.clearMemoryCache()
        val afterClear = repo.getCatalog("https://addon.example", "a1", "A1", "pop", "Popular", "movie").toList()
        assertEquals(2, calls.get())
        // Disk snapshot still emitted first, identical to server so only 1 Success emission
        assertEquals(2, afterClear.size)
        assertTrue(afterClear[1] is NetworkResult.Success)
    }

    @Test
    fun `offline error preserves emitted disk cache without surfacing error`() = runTest {
        val apiOnline = mockk<AddonApi>()
        coEvery { apiOnline.getCatalog(any()) } returns Response.success(
            CatalogResponseDto(metas = listOf(MetaPreviewDto(id = "tt99", type = "movie", name = "Offline Hero")))
        )
        val repoOnline = CatalogRepositoryImpl(createContext(), apiOnline, createPreferences(), mockk(relaxed = true))
        repoOnline.getCatalog("https://addon.example", "a1", "A1", "top", "Top", "movie").toList()

        val apiOffline = mockk<AddonApi>()
        coEvery { apiOffline.getCatalog(any()) } throws IOException("No network")
        val repoOffline = CatalogRepositoryImpl(createContext(), apiOffline, createPreferences(), mockk(relaxed = true))
        val emissions = repoOffline.getCatalog("https://addon.example", "a1", "A1", "top", "Top", "movie").toList()

        assertEquals(2, emissions.size)
        val success = emissions[1] as NetworkResult.Success
        assertEquals(listOf("tt99"), success.data.items.map { it.id })
    }
}
