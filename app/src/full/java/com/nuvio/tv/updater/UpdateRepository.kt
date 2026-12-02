package com.nuvio.tv.updater

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.network.CineBackendConfig
import com.nuvio.tv.data.remote.api.GitHubReleaseApi
import com.nuvio.tv.data.remote.dto.GitHubReleaseDto
import com.nuvio.tv.updater.model.AppUpdate
import javax.inject.Inject
import javax.inject.Singleton

internal class NoEligibleUpdateException(channel: UpdateChannel) :
    IllegalStateException("No compatible APK release found for ${channel.storedValue} channel")

@Singleton
class UpdateRepository @Inject constructor(
    private val gitHubReleaseApi: GitHubReleaseApi
) {

    suspend fun getLatestUpdate(channel: UpdateChannel): Result<AppUpdate> {
        return runCatching {
            val owner = BuildConfig.GITHUB_OWNER.trim()
            val repo = BuildConfig.GITHUB_REPO.trim()

            val releases: List<GitHubReleaseDto> = if (owner.isNotBlank() && repo.isNotBlank()) {
                val githubResult = runCatching {
                    when (channel) {
                        UpdateChannel.STABLE -> {
                            val response = gitHubReleaseApi.getLatestRelease(owner = owner, repo = repo)
                            if (!response.isSuccessful) error("GitHub API error: ${response.code()}")
                            listOf(response.body() ?: error("Empty GitHub release response"))
                        }
                        UpdateChannel.BETA -> {
                            val response = gitHubReleaseApi.getReleases(owner = owner, repo = repo)
                            if (!response.isSuccessful) error("GitHub API error: ${response.code()}")
                            response.body() ?: error("Empty GitHub release response")
                        }
                    }
                }
                githubResult.getOrElse { fetchFromCineTvBackend(channel) }
            } else {
                fetchFromCineTvBackend(channel)
            }

            val releaseWithAsset = ReleaseSelector
                .eligibleReleases(releases, channel)
                .firstNotNullOfOrNull { release ->
                    AbiSelector.chooseBestApkAsset(release.assets)?.let { asset ->
                        release to asset
                    }
                }
                ?: throw NoEligibleUpdateException(channel)
            val (dto, asset) = releaseWithAsset

            val tag = dto.tagName?.takeIf { it.isNotBlank() }
                ?: dto.name?.takeIf { it.isNotBlank() }
                ?: error("Release has no tag/name")

            AppUpdate(
                tag = tag,
                title = dto.name?.takeIf { it.isNotBlank() } ?: tag,
                notes = dto.body.orEmpty(),
                releaseUrl = dto.htmlUrl,
                assetName = asset.name,
                assetUrl = asset.browserDownloadUrl,
                assetSizeBytes = asset.size
            )
        }
    }

    private suspend fun fetchFromCineTvBackend(channel: UpdateChannel): List<GitHubReleaseDto> {
        val url = "${CineBackendConfig.baseUrl}/api/app/latest?platform=tv&channel=${channel.storedValue}"
        return when (channel) {
            UpdateChannel.STABLE -> {
                val response = gitHubReleaseApi.getLatestReleaseByUrl(url)
                if (response.code() == 404) throw NoEligibleUpdateException(channel)
                if (!response.isSuccessful) error("Cine Ultimate TV updater error: ${response.code()}")
                listOf(response.body() ?: throw NoEligibleUpdateException(channel))
            }
            UpdateChannel.BETA -> {
                val response = gitHubReleaseApi.getReleasesByUrl(url)
                if (response.code() == 404) throw NoEligibleUpdateException(channel)
                if (!response.isSuccessful) error("Cine Ultimate TV updater error: ${response.code()}")
                response.body() ?: throw NoEligibleUpdateException(channel)
            }
        }
    }
}
