package com.nuvio.tv.core.sync

import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.auth.CineAuthClient
import com.nuvio.tv.core.auth.CineAuthStorage
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.remote.supabase.SupabaseProfile
import com.nuvio.tv.data.remote.supabase.SupabaseProfileLockState
import com.nuvio.tv.data.remote.supabase.SupabaseProfilePinVerifyResult
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.ServerConfiguration
import com.nuvio.tv.domain.model.UserProfile
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

private const val TAG = "ProfileSyncService"
private const val PROFILE_PULL_MIN_INTERVAL_MS = 10_000L

@Serializable
private data class CineCloudProfileDto(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("profile_index") val profileIndex: Int = 1,
    val name: String = "",
    @SerialName("avatar_color_hex") val avatarColorHex: String = "#1E88E5",
    @SerialName("avatar_id") val avatarId: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("profile_background_id") val profileBackgroundId: String? = null,
    @SerialName("profile_background_url") val profileBackgroundUrl: String? = null,
    @SerialName("uses_primary_addons") val usesPrimaryAddons: Boolean = false,
    @SerialName("uses_primary_plugins") val usesPrimaryPlugins: Boolean = false,
    @SerialName("pin_enabled") val pinEnabled: Boolean = false,
    @SerialName("pin_salt") val pinSalt: String? = null,
    @SerialName("pin_digest") val pinDigest: String? = null
)

internal data class ProfilePullFreshness(
    val userId: String? = null,
    val pulledAtMs: Long = 0L
) {
    fun isRecent(candidateUserId: String, nowMs: Long): Boolean {
        return userId == candidateUserId &&
            pulledAtMs > 0L &&
            nowMs >= pulledAtMs &&
            nowMs - pulledAtMs < PROFILE_PULL_MIN_INTERVAL_MS
    }
}

sealed class SetProfilePinResult {
    object Success : SetProfilePinResult()
    object CurrentPinRequired : SetProfilePinResult()
    data class Failure(val throwable: Throwable) : SetProfilePinResult()
}

@Singleton
class ProfileSyncService @Inject constructor(
    private val authManager: AuthManager,
    private val postgrest: Postgrest,
    private val profileManager: ProfileManager,
    private val syncClientIdentity: SyncClientIdentity,
    private val serverConfiguration: ServerConfiguration,
    private val cineAuthClient: CineAuthClient
) {
    private val pullMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var pullFreshness = ProfilePullFreshness()
    private var lastPulledProfiles = emptyList<UserProfile>()

    private suspend fun <T> withJwtRefreshRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: Exception) {
            if (!authManager.refreshSessionIfJwtExpired(e)) throw e
            block()
        }
    }

    private fun generateProfilePinSalt(): String {
        val first = Random.nextLong().toULong().toString(16)
        val second = Random.nextLong().toULong().toString(16)
        return "$first$second"
    }

    private fun hashProfilePin(profileIndex: Int, salt: String, pin: String): String =
        CineAuthStorage.sha256Hex("profile:$profileIndex:$salt:$pin")

    private fun buildDefaultHostProfile(account: AuthState.FullAccount): UserProfile {
        val emailPrefix = account.email
            .substringBefore('@')
            .trim()
            .takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
            ?.take(18)
        return UserProfile(
            id = 1,
            name = emailPrefix ?: "Principal",
            avatarColorHex = "#2563EB"
        )
    }

    private fun encodeCineProfilesArray(profiles: List<UserProfile>, userId: String): JsonArray = buildJsonArray {
        profiles.sortedBy { it.id }.forEach { profile ->
            addJsonObject {
                put("id", "profile_${userId.take(8)}_${profile.id}")
                put("user_id", userId)
                put("profile_index", profile.id)
                put("name", profile.name)
                put("avatar_color_hex", profile.avatarColorHex)
                put("uses_primary_addons", profile.usesPrimaryAddons)
                put("uses_primary_plugins", profile.usesPrimaryPlugins)
                put("avatar_id", if (profile.avatarUrl.isNullOrBlank()) profile.avatarId else null)
                put("avatar_url", profile.avatarUrl?.takeIf { it.isNotBlank() })
                put("profile_background_id", profile.profileBackgroundId)
                put("profile_background_url", profile.profileBackgroundUrl?.takeIf { it.isNotBlank() })
                put("pin_enabled", profile.pinEnabled)
                put("pin_salt", profile.pinSalt)
                put("pin_digest", profile.pinDigest)
            }
        }
    }

    private suspend fun saveCloudMetadataProfiles(profiles: List<UserProfile>): Result<Unit> {
        val account = authManager.authState.value as? AuthState.FullAccount
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        var token = authManager.currentAccessToken()
            ?: authManager.refreshAccessToken()
            ?: return Result.failure(IllegalStateException("Missing access token"))

        val array = encodeCineProfilesArray(profiles, account.userId)
        var res = cineAuthClient.saveSupabaseProfilesMetadata(token, array)
        if (res.isFailure) {
            val refreshed = authManager.refreshAccessToken()
            if (!refreshed.isNullOrBlank() && refreshed != token) {
                token = refreshed
                res = cineAuthClient.saveSupabaseProfilesMetadata(token, array)
            }
        }
        return res.map { Unit }
    }

    private suspend fun fetchCloudMetadataProfiles(): Result<List<UserProfile>> {
        var token = authManager.currentAccessToken()
            ?: authManager.refreshAccessToken()
            ?: return Result.failure(IllegalStateException("Missing access token"))

        var userRes = cineAuthClient.fetchSupabaseUser(token)
        if (userRes.isFailure) {
            val refreshed = authManager.refreshAccessToken()
            if (!refreshed.isNullOrBlank() && refreshed != token) {
                token = refreshed
                userRes = cineAuthClient.fetchSupabaseUser(token)
            }
        }
        val user = userRes.getOrElse { return Result.failure(it) }
        val rawArray = user.user_metadata?.get("cine_profiles") as? JsonArray
            ?: return Result.success(emptyList())
        val decoded = rawArray.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement<CineCloudProfileDto>(element) }.getOrNull()
        }.map { dto ->
            UserProfile(
                id = dto.profileIndex.coerceIn(1, ProfileManager.MAX_PROFILES),
                name = dto.name.ifBlank { "Perfil ${dto.profileIndex}" },
                avatarColorHex = dto.avatarColorHex.ifBlank { "#2563EB" },
                usesPrimaryAddons = dto.usesPrimaryAddons,
                usesPrimaryPlugins = dto.usesPrimaryPlugins,
                avatarId = dto.avatarId,
                avatarUrl = dto.avatarUrl,
                profileBackgroundId = dto.profileBackgroundId,
                profileBackgroundUrl = dto.profileBackgroundUrl,
                pinEnabled = dto.pinEnabled,
                pinSalt = dto.pinSalt,
                pinDigest = dto.pinDigest
            )
        }.sortedBy { it.id }
        return Result.success(decoded)
    }

    suspend fun pushToRemote(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            return@withContext saveCloudMetadataProfiles(profileManager.profiles.value)
        }
        try {
            val profiles = profileManager.profiles.value
            val params = buildJsonObject {
                put("p_client_max_profiles", profileManager.maxAllowedProfiles.value)
                put("p_profiles", buildJsonArray {
                    profiles.forEach { profile ->
                        addJsonObject {
                            put("profile_index", profile.id)
                            put("name", profile.name)
                            put("avatar_color_hex", profile.avatarColorHex)
                            put("uses_primary_addons", profile.usesPrimaryAddons)
                            put("uses_primary_plugins", profile.usesPrimaryPlugins)
                            put("avatar_id", if (profile.avatarUrl.isNullOrBlank()) profile.avatarId else null)
                            put("avatar_url", profile.avatarUrl?.takeIf { it.isNotBlank() })
                            put("profile_background_id", profile.profileBackgroundId)
                            put("profile_background_url", profile.profileBackgroundUrl?.takeIf { it.isNotBlank() })
                        }
                    }
                })
                putSyncOriginClientId(syncClientIdentity)
            }
            withJwtRefreshRetry {
                postgrest.rpc("sync_push_profiles", params)
            }

            Log.d(TAG, "Pushed ${profiles.size} profiles to remote")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to push profiles to remote", e)
            Result.failure(e)
        }
    }

    suspend fun pullFromRemote(force: Boolean = false): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        pullMutex.withLock {
            val account = authManager.authState.value as? AuthState.FullAccount
            val userId = account?.userId
            val now = SystemClock.elapsedRealtime()
            if (!force && userId != null && pullFreshness.isRecent(userId, now)) {
                return@withLock Result.success(lastPulledProfiles)
            }

            if (!serverConfiguration.isCustom) {
                if (account == null) return@withLock Result.success(profileManager.profiles.value)
                val cloudResult = fetchCloudMetadataProfiles()
                val cloudProfiles = cloudResult.getOrNull()
                val resolved = when {
                    !cloudProfiles.isNullOrEmpty() -> cloudProfiles
                    cloudResult.isSuccess -> {
                        val current = profileManager.profiles.value
                        val seed = if (current.size == 1 && current.first().name.startsWith("Profile", ignoreCase = true)) {
                            listOf(buildDefaultHostProfile(account))
                        } else if (current.isNotEmpty()) {
                            current
                        } else {
                            listOf(buildDefaultHostProfile(account))
                        }
                        saveCloudMetadataProfiles(seed)
                        seed
                    }
                    else -> return@withLock cloudResult
                }
                profileManager.replaceAllProfiles(resolved)
                lastPulledProfiles = resolved
                pullFreshness = ProfilePullFreshness(userId = account.userId, pulledAtMs = SystemClock.elapsedRealtime())
                return@withLock Result.success(resolved)
            }

            try {
                val response = withJwtRefreshRetry {
                    postgrest.rpc("sync_pull_profiles")
                }
                val remote = response.decodeList<SupabaseProfile>()

                Log.d(TAG, "pullFromRemote: fetched ${remote.size} profiles from Supabase")

                val profiles = remote.map { entry ->
                    UserProfile(
                        id = entry.profileIndex,
                        name = entry.name,
                        avatarColorHex = entry.avatarColorHex,
                        usesPrimaryAddons = entry.usesPrimaryAddons,
                        usesPrimaryPlugins = entry.usesPrimaryPlugins,
                        avatarId = entry.avatarId,
                        avatarUrl = entry.avatarUrl,
                        profileBackgroundId = entry.profileBackgroundId,
                        profileBackgroundUrl = entry.profileBackgroundUrl
                    )
                }

                if (profiles.isNotEmpty()) {
                    profileManager.replaceAllProfiles(profiles)
                    Log.d(TAG, "Merged ${profiles.size} remote profiles into local store")
                }

                val currentUserId = (authManager.authState.value as? AuthState.FullAccount)?.userId
                if (userId != null && currentUserId == userId) {
                    lastPulledProfiles = profiles
                    pullFreshness = ProfilePullFreshness(
                        userId = userId,
                        pulledAtMs = SystemClock.elapsedRealtime()
                    )
                }
                Result.success(profiles)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pull profiles from remote", e)
                Result.failure(e)
            }
        }
    }

    suspend fun deleteProfileData(profileId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            return@withContext saveCloudMetadataProfiles(
                profileManager.profiles.value.filterNot { it.id == profileId }
            )
        }
        try {
            val params = buildJsonObject {
                put("p_profile_id", profileId)
                putSyncOriginClientId(syncClientIdentity)
            }
            withJwtRefreshRetry {
                postgrest.rpc("sync_delete_profile_data", params)
            }

            Log.d(TAG, "Deleted remote data for profile $profileId")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete remote profile data for profile $profileId", e)
            Result.failure(e)
        }
    }

    suspend fun pullProfileLockStates(): Result<Map<Int, Boolean>> = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            pullFromRemote(force = false)
            return@withContext Result.success(
                profileManager.profiles.value.associate { it.id to it.pinEnabled }
            )
        }
        try {
            val response = withJwtRefreshRetry {
                postgrest.rpc("sync_pull_profile_locks")
            }
            val remote = response.decodeList<SupabaseProfileLockState>()
            val result = remote.associate { it.profileIndex to it.pinEnabled }
            Result.success(result)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pull profile lock states", e)
            Result.failure(e)
        }
    }

    suspend fun setProfilePin(profileId: Int, pin: String, currentPin: String? = null): SetProfilePinResult = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            val profile = profileManager.profiles.value.firstOrNull { it.id == profileId }
                ?: return@withContext SetProfilePinResult.Failure(IllegalArgumentException("Profile not found"))
            if (profile.pinEnabled && !profile.pinSalt.isNullOrBlank() && !profile.pinDigest.isNullOrBlank()) {
                if (currentPin.isNullOrBlank()) {
                    return@withContext SetProfilePinResult.CurrentPinRequired
                }
                val expected = hashProfilePin(profileId, profile.pinSalt, currentPin)
                if (expected != profile.pinDigest) {
                    return@withContext SetProfilePinResult.Failure(IllegalArgumentException("PIN atual incorreto"))
                }
            }
            val newSalt = generateProfilePinSalt()
            val newDigest = hashProfilePin(profileId, newSalt, pin)
            val updatedProfile = profile.copy(
                pinEnabled = true,
                pinSalt = newSalt,
                pinDigest = newDigest
            )
            profileManager.updateProfile(updatedProfile)
            val updatedList = profileManager.profiles.value.map { if (it.id == profileId) updatedProfile else it }
            saveCloudMetadataProfiles(updatedList)
            return@withContext SetProfilePinResult.Success
        }
        try {
            val params = buildJsonObject {
                put("p_profile_id", profileId)
                put("p_pin", pin)
                if (!currentPin.isNullOrBlank()) {
                    put("p_current_pin", currentPin)
                }
            }
            withJwtRefreshRetry {
                postgrest.rpc("set_profile_pin", params)
            }
            SetProfilePinResult.Success
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set profile PIN", e)
            if (isCurrentPinRequiredError(e)) {
                SetProfilePinResult.CurrentPinRequired
            } else {
                SetProfilePinResult.Failure(e)
            }
        }
    }

    private fun isCurrentPinRequiredError(e: Throwable): Boolean =
        e.message?.contains("Current PIN is required", ignoreCase = true) == true

    suspend fun clearProfilePin(profileId: Int, currentPin: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            val profile = profileManager.profiles.value.firstOrNull { it.id == profileId }
                ?: return@withContext Result.failure(IllegalArgumentException("Profile not found"))
            if (profile.pinEnabled && !currentPin.isNullOrBlank() && !profile.pinSalt.isNullOrBlank() && !profile.pinDigest.isNullOrBlank()) {
                val expected = hashProfilePin(profileId, profile.pinSalt, currentPin)
                if (expected != profile.pinDigest) {
                    return@withContext Result.failure(IllegalArgumentException("PIN atual incorreto"))
                }
            }
            val updatedProfile = profile.copy(
                pinEnabled = false,
                pinSalt = null,
                pinDigest = null
            )
            profileManager.updateProfile(updatedProfile)
            val updatedList = profileManager.profiles.value.map { if (it.id == profileId) updatedProfile else it }
            saveCloudMetadataProfiles(updatedList)
            return@withContext Result.success(Unit)
        }
        try {
            val params = buildJsonObject {
                put("p_profile_id", profileId)
                if (!currentPin.isNullOrBlank()) {
                    put("p_current_pin", currentPin)
                }
            }
            withJwtRefreshRetry {
                postgrest.rpc("clear_profile_pin", params)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear profile PIN", e)
            Result.failure(e)
        }
    }

    suspend fun verifyProfilePin(profileId: Int, pin: String): Result<SupabaseProfilePinVerifyResult> = withContext(Dispatchers.IO) {
        if (!serverConfiguration.isCustom) {
            val profile = profileManager.profiles.value.firstOrNull { it.id == profileId }
            if (profile == null || !profile.pinEnabled) {
                return@withContext Result.success(SupabaseProfilePinVerifyResult(unlocked = true, retryAfterSeconds = 0))
            }
            val salt = profile.pinSalt.orEmpty()
            val digest = profile.pinDigest.orEmpty()
            if (salt.isBlank() || digest.isBlank()) {
                return@withContext Result.success(SupabaseProfilePinVerifyResult(unlocked = false, retryAfterSeconds = 0))
            }
            val matched = hashProfilePin(profileId, salt, pin) == digest
            return@withContext Result.success(SupabaseProfilePinVerifyResult(unlocked = matched, retryAfterSeconds = 0))
        }
        try {
            val params = buildJsonObject {
                put("p_profile_id", profileId)
                put("p_pin", pin)
            }
            val response = withJwtRefreshRetry {
                postgrest.rpc("verify_profile_pin", params)
            }
            val decoded = response.decodeList<SupabaseProfilePinVerifyResult>().firstOrNull()
                ?: SupabaseProfilePinVerifyResult(unlocked = false, retryAfterSeconds = 0)
            Result.success(decoded)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to verify profile PIN", e)
            Result.failure(e)
        }
    }
}
