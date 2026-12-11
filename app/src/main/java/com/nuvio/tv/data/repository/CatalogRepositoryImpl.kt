package com.nuvio.tv.data.repository

import android.content.Context
import android.util.Log
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.core.poster.withCustomPosterUrls
import com.nuvio.tv.data.local.LayoutPreferenceDataStore
import com.nuvio.tv.data.mapper.toDomainOrNull
import com.nuvio.tv.data.mediaserver.ServerCatalog
import com.nuvio.tv.data.mediaserver.messageRes
import com.nuvio.tv.data.mediaserver.serverFailure
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.data.remote.dto.CatalogResponseDto
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.repository.CatalogRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AddonApi,
    private val layoutPreferenceDataStore: LayoutPreferenceDataStore,
    private val serverCatalog: ServerCatalog
) : CatalogRepository {
    companion object {
        private const val TAG = "CatalogRepository"
        private const val MEMORY_FRESH_TTL_MS = 90_000L
        private const val DISK_MAX_AGE_MS = 24L * 60 * 60 * 1000L
        private const val MAX_MEMORY_CATALOG_ENTRIES = 32
        private const val DISK_CACHE_DIR = "catalog_swr_v1"
    }

    private data class CachedCatalogDto(
        val dto: CatalogResponseDto,
        val cachedAtMs: Long
    )

    private val memoryCatalogCache: MutableMap<String, CachedCatalogDto> =
        java.util.Collections.synchronizedMap(
            object : LinkedHashMap<String, CachedCatalogDto>(MAX_MEMORY_CATALOG_ENTRIES + 4, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedCatalogDto>?): Boolean =
                    size > MAX_MEMORY_CATALOG_ENTRIES
            }
        )

    private val diskMoshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val diskAdapter by lazy {
        diskMoshi.adapter(CatalogResponseDto::class.java)
    }

    override fun clearMemoryCache() {
        memoryCatalogCache.clear()
    }

    override fun getCatalog(
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int,
        skipStep: Int,
        extraArgs: Map<String, String>,
        supportsSkip: Boolean,
        posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
    ): Flow<NetworkResult<CatalogRow>> = flow {
        emit(NetworkResult.Loading)

        if (ServerCatalog.isServerAddon(addonBaseUrl)) {
            val row = try {
                serverCatalog.catalog(addonBaseUrl, addonId, addonName, catalogId, catalogName, type, skip, extraArgs)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                emit(NetworkResult.Error(context.getString(error.serverFailure().messageRes())))
                return@flow
            }
            emit(NetworkResult.Success(row))
            return@flow
        }

        val url = buildCatalogUrl(addonBaseUrl, type, catalogId, skip, extraArgs)
        val isCacheableHomePage = skip == 0 && extraArgs.isEmpty()
        val cacheKey = if (isCacheableHomePage) "$type|$catalogId|$url" else null

        var cachedRow: CatalogRow? = null
        if (cacheKey != null) {
            val nowMs = System.currentTimeMillis()
            val memoryEntry = memoryCatalogCache[cacheKey]
            if (memoryEntry != null && (nowMs - memoryEntry.cachedAtMs) in 0 until MEMORY_FRESH_TTL_MS) {
                val hotRow = buildCatalogRow(
                    dto = memoryEntry.dto,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = skip,
                    skipStep = skipStep,
                    extraArgs = extraArgs,
                    supportsSkip = supportsSkip,
                    posterScreen = posterScreen
                )
                emit(NetworkResult.Success(hotRow))
                return@flow
            }

            val diskDto = memoryEntry?.dto ?: readDiskSnapshot(cacheKey, nowMs)
            if (diskDto != null) {
                cachedRow = buildCatalogRow(
                    dto = diskDto,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = skip,
                    skipStep = skipStep,
                    extraArgs = extraArgs,
                    supportsSkip = supportsSkip,
                    posterScreen = posterScreen
                )
                emit(NetworkResult.Success(cachedRow))
            }
        }

        Log.d(
            TAG,
            "Fetching catalog addonId=$addonId addonName=$addonName type=$type catalogId=$catalogId skip=$skip skipStep=$skipStep supportsSkip=$supportsSkip url=$url"
        )

        when (val result = safeApiCall(context) { api.getCatalog(url) }) {
            is NetworkResult.Success -> {
                if (cacheKey != null) {
                    memoryCatalogCache[cacheKey] = CachedCatalogDto(
                        dto = result.data,
                        cachedAtMs = System.currentTimeMillis()
                    )
                    writeDiskSnapshot(cacheKey, result.data)
                }

                val catalogRow = buildCatalogRow(
                    dto = result.data,
                    addonBaseUrl = addonBaseUrl,
                    addonId = addonId,
                    addonName = addonName,
                    catalogId = catalogId,
                    catalogName = catalogName,
                    type = type,
                    skip = skip,
                    skipStep = skipStep,
                    extraArgs = extraArgs,
                    supportsSkip = supportsSkip,
                    posterScreen = posterScreen
                )
                Log.d(
                    TAG,
                    "Catalog fetch success addonId=$addonId type=$type catalogId=$catalogId items=${catalogRow.items.size}"
                )
                if (cachedRow == null || catalogRow != cachedRow) {
                    emit(NetworkResult.Success(catalogRow))
                }
            }
            is NetworkResult.Error -> {
                Log.w(
                    TAG,
                    "Catalog fetch failed addonId=$addonId type=$type catalogId=$catalogId code=${result.code} message=${result.message} url=$url"
                )
                if (cachedRow == null) {
                    emit(result)
                }
            }
            NetworkResult.Loading -> { /* Already emitted */ }
        }
    }

    private suspend fun buildCatalogRow(
        dto: CatalogResponseDto,
        addonBaseUrl: String,
        addonId: String,
        addonName: String,
        catalogId: String,
        catalogName: String,
        type: String,
        skip: Int,
        skipStep: Int,
        extraArgs: Map<String, String>,
        supportsSkip: Boolean,
        posterScreen: com.nuvio.tv.core.poster.CustomPosterScreen
    ): CatalogRow {
        val rawItemCount = dto.metas.size
        val posterPattern = layoutPreferenceDataStore.customPosterUrlPattern.first()
        val enabledScreens = layoutPreferenceDataStore.customPosterEnabledScreens.first()

        val items = dto.metas
            .mapNotNull { it?.toDomainOrNull(type, addonBaseUrl) }
            .distinctBy { it.id }
            .withCustomPosterUrls(
                com.nuvio.tv.core.poster.patternForScreen(posterPattern, posterScreen, enabledScreens)
            )

        return CatalogRow(
            addonId = addonId,
            addonName = addonName,
            addonBaseUrl = addonBaseUrl,
            catalogId = catalogId,
            catalogName = catalogName,
            type = ContentType.fromString(type),
            rawType = type,
            items = items,
            isLoading = false,
            hasMore = supportsSkip && rawItemCount > 0,
            currentPage = if (skipStep > 0) skip / skipStep else 0,
            supportsSkip = supportsSkip,
            skipStep = skipStep,
            nextSkip = if (supportsSkip && rawItemCount > 0) skip + rawItemCount else skip,
            extraArgs = extraArgs
        )
    }

    private fun resolveDiskCacheFile(cacheKey: String): File? {
        val baseDir = runCatching { context.cacheDir }.getOrNull() ?: return null
        if (baseDir.path.isBlank()) return null
        val dir = File(baseDir, DISK_CACHE_DIR)
        if (!dir.exists() && !dir.mkdirs()) return null
        return File(dir, "${sha256Hex(cacheKey)}.json")
    }

    private suspend fun readDiskSnapshot(cacheKey: String, nowMs: Long): CatalogResponseDto? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveDiskCacheFile(cacheKey) ?: return@withContext null
                if (!file.exists() || !file.isFile) return@withContext null
                val ageMs = nowMs - file.lastModified()
                if (ageMs < 0L || ageMs > DISK_MAX_AGE_MS) {
                    return@withContext null
                }
                val raw = file.readText(Charsets.UTF_8)
                if (raw.isBlank()) return@withContext null
                diskAdapter.fromJson(raw)
            }.getOrNull()
        }

    private suspend fun writeDiskSnapshot(cacheKey: String, dto: CatalogResponseDto) =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = resolveDiskCacheFile(cacheKey) ?: return@withContext
                val json = diskAdapter.toJson(dto)
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(json, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun buildCatalogUrl(
        baseUrl: String,
        type: String,
        catalogId: String,
        skip: Int,
        extraArgs: Map<String, String>
    ): String {
        val trimmedBase = baseUrl.trimEnd('/')
        val queryStart = trimmedBase.indexOf('?')
        val basePath = if (queryStart >= 0) trimmedBase.substring(0, queryStart).trimEnd('/') else trimmedBase
        val baseQuery = if (queryStart >= 0) trimmedBase.substring(queryStart) else ""

        val catalogPath = if (extraArgs.isEmpty()) {
            if (skip > 0) {
                "$basePath/catalog/$type/$catalogId/skip=$skip.json"
            } else {
                "$basePath/catalog/$type/$catalogId.json"
            }
        } else {
            val allArgs = LinkedHashMap<String, String>()
            allArgs.putAll(extraArgs)

            if (!allArgs.containsKey("skip") && skip > 0) {
                allArgs["skip"] = skip.toString()
            }

            val encodedArgs = allArgs.entries.joinToString("&") { (key, value) ->
                "${encodeArg(key)}=${encodeArg(value)}"
            }

            "$basePath/catalog/$type/$catalogId/$encodedArgs.json"
        }

        return catalogPath + baseQuery
    }

    private fun encodeArg(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
