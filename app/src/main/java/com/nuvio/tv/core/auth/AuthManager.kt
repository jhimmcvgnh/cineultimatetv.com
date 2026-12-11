package com.nuvio.tv.core.auth

import android.os.SystemClock
import android.util.Log
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.auth.diagnostics.AuthDiagnosticEventListenerFactory
import com.nuvio.tv.core.auth.diagnostics.AuthDiagnosticsSession
import com.nuvio.tv.core.auth.diagnostics.authDiagnosticFilteredBody
import com.nuvio.tv.core.logging.bodySnippetForLog
import com.nuvio.tv.core.logging.diagnosticSummary
import com.nuvio.tv.core.logging.rawForLog
import com.nuvio.tv.core.logging.urlForLog
import com.nuvio.tv.core.util.findCause
import com.nuvio.tv.data.local.AuthSessionNoticeDataStore
import com.nuvio.tv.data.remote.supabase.DeviceLoginStartResult
import com.nuvio.tv.data.remote.supabase.TvLoginExchangeResult
import com.nuvio.tv.data.remote.supabase.TvLoginPollResult
import com.nuvio.tv.data.remote.supabase.TvLoginStartResult
import com.nuvio.tv.data.repository.AuthDiagnosticReportRepository
import com.nuvio.tv.domain.model.AuthState
import com.nuvio.tv.domain.model.ServerConfiguration
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ServerResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import javax.net.ssl.SSLException

private const val TAG = "AuthManager"
private const val ENTITLEMENT_REVALIDATE_COOLDOWN_MS = 45_000L
private const val AUTH_ENDPOINT_SIGNUP = "/auth/v1/signup"
private const val AUTH_ENDPOINT_PASSWORD = "/auth/v1/token?grant_type=password"
private const val AUTH_ENDPOINT_REFRESH = "/auth/v1/token?grant_type=refresh_token"
private const val AUTH_ENDPOINT_START_DEVICE_LOGIN = "/rest/v1/rpc/start_device_login_session"
private const val AUTH_ENDPOINT_START_TV_LOGIN = "/rest/v1/rpc/start_tv_login_session"
private const val AUTH_ENDPOINT_POLL_TV_LOGIN = "/rest/v1/rpc/poll_tv_login_session"
private const val AUTH_ENDPOINT_EXCHANGE_TV_LOGIN = "/functions/v1/tv-logins-exchange"
private val tvLoginRequestCounter = AtomicLong(0L)
private val authJsonMediaType = "application/json".toMediaType()

private enum class SessionRefreshResult {
    REFRESHED,
    INVALID_SESSION,
    TRANSIENT_FAILURE
}

private data class SessionRefreshOutcome(
    val result: SessionRefreshResult,
    val error: Throwable? = null
)

@Singleton
class AuthManager @Inject constructor(
    private val auth: Auth,
    private val postgrest: Postgrest,
    private val httpClient: OkHttpClient,
    @param:Named("customServerAuth") private val customServerHttpClient: OkHttpClient,
    private val authSessionNoticeDataStore: AuthSessionNoticeDataStore,
    private val accountLocalDataResetService: AccountLocalDataResetService,
    private val authDiagnosticReportRepository: AuthDiagnosticReportRepository,
    private val serverConfiguration: ServerConfiguration,
    val cineAuthClient: CineAuthClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val refreshMutex = Mutex()
    private val entitlementRevalidateMutex = Mutex()
    private val sessionValidator = AuthSessionValidator(auth)
    private val startupAuthLock = Any()
    private val authHttpClient = if (serverConfiguration.isCustom) customServerHttpClient else httpClient

    @Volatile
    private var lastEntitlementValidatedAtMs: Long = 0L

    @Volatile
    private var lastEntitlementValidResult: Boolean = true

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _hostSession = MutableStateFlow<SavedHostSession?>(null)
    val hostSession: StateFlow<SavedHostSession?> = _hostSession.asStateFlow()

    private val _deviceTrialLock = MutableStateFlow<PersistedDeviceTrialLock?>(null)
    val deviceTrialLock: StateFlow<PersistedDeviceTrialLock?> = _deviceTrialLock.asStateFlow()

    private val _cineAuthError = MutableStateFlow<String?>(null)
    val cineAuthError: StateFlow<String?> = _cineAuthError.asStateFlow()

    @Volatile
    private var explicitSignOutRequested = false

    private var cachedEffectiveUserId: String? = null
    private var cachedEffectiveUserSourceUserId: String? = null
    private var startupAuthDiagnostics: AuthDiagnosticsSession? = null
    private var startupAuthCompleted = false

    init {
        bootstrapCineSession()
        observeSessionStatus()
    }

    fun clearCineAuthError() {
        _cineAuthError.value = null
    }

    fun refreshDeviceTrialLock(): PersistedDeviceTrialLock? {
        val loaded = CineSessionPersistence.loadDeviceTrialLock() ?: run {
            _deviceTrialLock.value = null
            return null
        }
        val expiresAt = loaded.trialExpiresAtEpochMs
        val now = System.currentTimeMillis()
        val updated = if (!loaded.isPaidUpgraded && expiresAt != null && expiresAt > 0L) {
            val remainingMs = expiresAt - now
            if (remainingMs <= 0L) {
                loaded.copy(isTrialExpired = true, trialDaysRemaining = 0)
            } else {
                val days = ((remainingMs + 86_400_000L - 1L) / 86_400_000L).toInt().coerceAtLeast(1)
                loaded.copy(isTrialExpired = false, trialDaysRemaining = days)
            }
        } else {
            loaded
        }
        if (updated != loaded) {
            CineSessionPersistence.saveDeviceTrialLock(updated)
        }
        _deviceTrialLock.value = updated
        return updated
    }

    suspend fun syncDeviceTrialFromServer(): PersistedDeviceTrialLock? {
        cineAuthClient.checkDeviceTrialStatus()
        return refreshDeviceTrialLock()
    }

    private fun bootstrapCineSession() {
        refreshDeviceTrialLock()
        if (serverConfiguration.isCustom) return

        val saved = CineSessionPersistence.loadHostSession()
        if (saved != null) {
            val expiresAt = saved.trialExpiresAtEpochMs
            if (saved.isTrial && expiresAt != null && expiresAt > 0L && System.currentTimeMillis() >= expiresAt) {
                CineSessionPersistence.saveDeviceTrialLock(
                    PersistedDeviceTrialLock(
                        boundTrialEmail = saved.email,
                        isTrialExpired = true,
                        trialExpiresAtEpochMs = expiresAt,
                        trialDaysRemaining = 0,
                        isPaidUpgraded = false
                    )
                )
                refreshDeviceTrialLock()
                _hostSession.value = null
                _authState.value = AuthState.SignedOut
                scope.launch {
                    val check = cineAuthClient.checkEmail(saved.email).getOrNull()
                    refreshDeviceTrialLock()
                    if (check != null && check.entitlementActive) {
                        val upgraded = saved.copy(
                            isTrial = check.isTrial && !check.isPaid,
                            trialExpiresAtEpochMs = check.trialExpiresAtMs,
                            trialDaysRemaining = check.trialDaysRemaining,
                            referralCode = check.referralCode ?: saved.referralCode,
                            referredByCode = check.referredByCode ?: saved.referredByCode,
                            referralUsesCount = check.referralUsesCount,
                            discountPercent = check.discountPercent,
                            hasDiscount = check.hasDiscount,
                            vipUnlocked = check.vipUnlocked,
                            upsellUnlocked = check.upsellUnlocked,
                            maxProfiles = check.maxProfiles,
                            effectiveAmount = check.effectiveAmount,
                            formattedEffectiveAmount = check.formattedEffectiveAmount
                        )
                        CineSessionPersistence.saveHostSession(upgraded)
                        _hostSession.value = upgraded
                        _authState.value = AuthState.FullAccount(upgraded.userId, upgraded.email)
                    } else {
                        clearLocalCineSessionAfterInvalidation()
                        _cineAuthError.value =
                            "Seu teste grátis de 20 dias terminou! Para voltar a assistir, realize o pagamento único de ${cineAuthClient.currentFormattedPrice()} usando obrigatoriamente o Gmail ${saved.email}."
                    }
                }
            } else {
                _hostSession.value = saved
                _authState.value = AuthState.FullAccount(userId = saved.userId, email = saved.email)
                scope.launch {
                    val valid = coroutineScope {
                        val planJob = async { runCatching { cineAuthClient.refreshPlanInfo() } }
                        val entitlementValid = revalidateActiveEntitlement(force = true)
                        planJob.await()
                        entitlementValid
                    }
                    if (valid && shouldProactivelyRefreshAccessToken()) {
                        refreshAccessToken()
                    }
                }
            }
        } else {
            _hostSession.value = null
            _authState.value = AuthState.SignedOut
            scope.launch {
                coroutineScope {
                    val planJob = async { runCatching { cineAuthClient.refreshPlanInfo() } }
                    val trialJob = async { runCatching { syncDeviceTrialFromServer() } }
                    planJob.await()
                    trialJob.await()
                }
            }
        }
    }

    fun currentAccessToken(): String? =
        runCatching { auth.currentAccessTokenOrNull() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: CineSessionPersistence.loadHostSession()?.accessToken?.takeIf { it.isNotBlank() }

    suspend fun refreshAccessToken(): String? {
        val saved = CineSessionPersistence.loadHostSession()
        val supaSession = runCatching { auth.currentSessionOrNull() }.getOrNull()
        val refreshToken = supaSession?.refreshToken?.takeIf { it.isNotBlank() }
            ?: saved?.refreshToken?.takeIf { it.isNotBlank() }
            ?: return saved?.accessToken?.takeIf { it.isNotBlank() }

        val refreshed = cineAuthClient.refreshSupabaseToken(refreshToken).getOrNull()
        if (refreshed != null && refreshed.access_token.isNotBlank()) {
            val uid = refreshed.user?.id?.takeIf { it.isNotBlank() } ?: saved?.userId.orEmpty()
            val email = refreshed.user?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                ?: saved?.email.orEmpty()
            if (uid.isNotBlank() && email.isNotBlank()) {
                val updated = (saved ?: SavedHostSession(userId = uid, email = email)).copy(
                    userId = uid,
                    email = email,
                    accessToken = refreshed.access_token,
                    refreshToken = refreshed.refresh_token.ifBlank { refreshToken },
                    paidVerified = true
                )
                CineSessionPersistence.saveHostSession(updated)
                _hostSession.value = updated
            }
            runCatching {
                auth.importTokenResponse(
                    TvLoginExchangeResult(
                        accessToken = refreshed.access_token,
                        refreshToken = refreshed.refresh_token.ifBlank { refreshToken },
                        tokenType = "bearer",
                        expiresIn = refreshed.expires_in.coerceAtLeast(60L)
                    )
                )
            }
            return refreshed.access_token
        }
        return currentAccessToken()
    }

    private fun shouldProactivelyRefreshAccessToken(): Boolean {
        val token = currentAccessToken() ?: return true
        val payloadPart = token.split('.').getOrNull(1) ?: return true
        return runCatching {
            val decoded = String(
                android.util.Base64.decode(
                    payloadPart,
                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                ),
                Charsets.UTF_8
            )
            val expSec = org.json.JSONObject(decoded).optLong("exp", 0L)
            if (expSec <= 0L) {
                true
            } else {
                val nowSec = System.currentTimeMillis() / 1000L
                (expSec - nowSec) < 600L
            }
        }.getOrDefault(true)
    }

    suspend fun revalidateActiveEntitlement(force: Boolean = false): Boolean {
        if (serverConfiguration.isCustom) return isAuthenticated
        val saved = CineSessionPersistence.loadHostSession() ?: return false
        val expiresAt = saved.trialExpiresAtEpochMs
        val localTrialExpired = saved.isTrial && expiresAt != null && expiresAt > 0L && System.currentTimeMillis() >= expiresAt
        if (!force && !localTrialExpired) {
            val elapsed = SystemClock.elapsedRealtime() - lastEntitlementValidatedAtMs
            if (lastEntitlementValidatedAtMs > 0L && elapsed in 0 until ENTITLEMENT_REVALIDATE_COOLDOWN_MS) {
                return lastEntitlementValidResult
            }
        }

        return entitlementRevalidateMutex.withLock {
            val currentSaved = CineSessionPersistence.loadHostSession() ?: return@withLock false
            val currentExpiresAt = currentSaved.trialExpiresAtEpochMs
            val currentLocalTrialExpired =
                currentSaved.isTrial && currentExpiresAt != null && currentExpiresAt > 0L &&
                    System.currentTimeMillis() >= currentExpiresAt
            if (!force && !currentLocalTrialExpired) {
                val elapsed = SystemClock.elapsedRealtime() - lastEntitlementValidatedAtMs
                if (lastEntitlementValidatedAtMs > 0L && elapsed in 0 until ENTITLEMENT_REVALIDATE_COOLDOWN_MS) {
                    return@withLock lastEntitlementValidResult
                }
            }

            val token = currentAccessToken()
            val (check, prefetchedMe) = coroutineScope {
                val checkDeferred = async { cineAuthClient.checkEmail(currentSaved.email) }
                val meDeferred = async { token?.let { cineAuthClient.fetchMe(it).getOrNull() } }
                checkDeferred.await() to meDeferred.await()
            }
            refreshDeviceTrialLock()
            if (check.isSuccess) {
                val info = check.getOrThrow()
                if (!info.entitlementActive) {
                    clearLocalCineSessionAfterInvalidation()
                    refreshDeviceTrialLock()
                    _cineAuthError.value = if (info.isTrialExpired) {
                        "Seu teste grátis de 20 dias para ${currentSaved.email} encerrou! Realize o pagamento único de ${cineAuthClient.currentFormattedPrice()} usando obrigatoriamente o mesmo Gmail (${currentSaved.email})."
                    } else {
                        "Acesso negado: Este Gmail (${currentSaved.email}) não possui pagamento aprovado de ${cineAuthClient.currentFormattedPrice()}."
                    }
                    lastEntitlementValidResult = false
                    lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
                    return@withLock false
                }
                var updated = currentSaved.copy(
                    isTrial = info.isTrial && !info.isPaid,
                    trialExpiresAtEpochMs = info.trialExpiresAtMs,
                    trialDaysRemaining = info.trialDaysRemaining,
                    referralCode = info.referralCode ?: currentSaved.referralCode,
                    referredByCode = info.referredByCode ?: currentSaved.referredByCode,
                    referralUsesCount = info.referralUsesCount,
                    discountPercent = info.discountPercent,
                    hasDiscount = info.hasDiscount,
                    vipUnlocked = info.vipUnlocked,
                    upsellUnlocked = info.upsellUnlocked,
                    maxProfiles = info.maxProfiles,
                    effectiveAmount = info.effectiveAmount,
                    formattedEffectiveAmount = info.formattedEffectiveAmount
                )
                val resolvedMe = prefetchedMe ?: currentAccessToken()?.let { tok ->
                    cineAuthClient.fetchMe(tok).getOrNull()
                }
                resolvedMe?.let { me ->
                    updated = mergeSessionWithAuthUser(updated, me)
                }
                CineSessionPersistence.saveHostSession(updated)
                _hostSession.value = updated
                lastEntitlementValidResult = true
                lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
                return@withLock true
            }

            if (currentLocalTrialExpired) {
                CineSessionPersistence.saveDeviceTrialLock(
                    PersistedDeviceTrialLock(
                        boundTrialEmail = currentSaved.email,
                        isTrialExpired = true,
                        trialExpiresAtEpochMs = currentExpiresAt,
                        trialDaysRemaining = 0,
                        isPaidUpgraded = false
                    )
                )
                refreshDeviceTrialLock()
                clearLocalCineSessionAfterInvalidation()
                _cineAuthError.value =
                    "Seu teste grátis de 20 dias terminou! Para voltar a assistir, realize o pagamento único de ${cineAuthClient.currentFormattedPrice()} usando obrigatoriamente o Gmail ${currentSaved.email}."
                lastEntitlementValidResult = false
                lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
                return@withLock false
            }
            lastEntitlementValidResult = true
            lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
            true
        }
    }

    private suspend fun clearLocalCineSessionAfterInvalidation() {
        lastEntitlementValidatedAtMs = 0L
        CineSessionPersistence.clearHostSession()
        _hostSession.value = null
        cachedEffectiveUserId = null
        cachedEffectiveUserSourceUserId = null
        sessionValidator.reset()
        runCatching { auth.clearSession() }
        _authState.value = AuthState.SignedOut
        runCatching { accountLocalDataResetService.clearAfterSignOut() }
    }

    private fun mergeSessionWithAuthUser(base: SavedHostSession, user: CineAuthUser): SavedHostSession {
        return base.copy(
            email = user.email.ifBlank { base.email }.trim().lowercase(),
            planId = user.planId.ifBlank { base.planId },
            isTrial = user.isTrial,
            trialExpiresAtEpochMs = user.trialExpiresAtMs ?: base.trialExpiresAtEpochMs,
            trialDaysRemaining = user.trialDaysRemaining,
            referralCode = user.referralCode ?: base.referralCode,
            referredByCode = user.referredByCode ?: base.referredByCode,
            referralUsesCount = user.referralUsesCount,
            discountPercent = user.discountPercent,
            hasDiscount = user.hasDiscount,
            vipUnlocked = user.vipUnlocked,
            upsellUnlocked = user.upsellUnlocked,
            maxProfiles = user.maxProfiles,
            effectiveAmount = user.effectiveAmount,
            formattedEffectiveAmount = user.formattedEffectiveAmount
        )
    }

    suspend fun refreshHostAccountStatus(): Result<SavedHostSession> = runCatching {
        val current = _hostSession.value ?: CineSessionPersistence.loadHostSession()
            ?: throw IllegalStateException("Nenhuma conta conectada.")
        var merged = current

        val (meResult, check) = coroutineScope {
            val planJob = async { runCatching { cineAuthClient.refreshPlanInfo() } }
            val checkJob = async { cineAuthClient.checkEmail(merged.email).getOrNull() }
            val meJob = async {
                var token = currentAccessToken()
                var res = token?.let { cineAuthClient.fetchMe(it) }
                if (res?.isFailure == true) {
                    val refreshed = refreshAccessToken()
                    if (!refreshed.isNullOrBlank() && refreshed != token) {
                        token = refreshed
                        res = cineAuthClient.fetchMe(token)
                    }
                }
                res
            }
            planJob.await()
            meJob.await() to checkJob.await()
        }
        val meUser = meResult?.getOrNull()
        if (meUser != null) {
            merged = mergeSessionWithAuthUser(merged, meUser)
        }

        if (check != null) {
            merged = merged.copy(
                isTrial = check.isTrial && !check.isPaid,
                trialExpiresAtEpochMs = check.trialExpiresAtMs ?: merged.trialExpiresAtEpochMs,
                trialDaysRemaining = check.trialDaysRemaining,
                referralCode = check.referralCode ?: merged.referralCode,
                referredByCode = check.referredByCode ?: merged.referredByCode,
                referralUsesCount = maxOf(check.referralUsesCount, meUser?.referralUsesCount ?: 0),
                discountPercent = if (meUser != null) meUser.discountPercent else check.discountPercent,
                hasDiscount = meUser?.hasDiscount ?: check.hasDiscount,
                vipUnlocked = (meUser?.vipUnlocked == true) || check.vipUnlocked,
                upsellUnlocked = (meUser?.upsellUnlocked == true) || check.upsellUnlocked,
                maxProfiles = resolveHostMaxProfiles(
                    maxOf(meUser?.maxProfiles ?: 4, check.maxProfiles),
                    (meUser?.vipUnlocked == true) || check.vipUnlocked
                ),
                effectiveAmount = meUser?.effectiveAmount ?: check.effectiveAmount,
                formattedEffectiveAmount = meUser?.formattedEffectiveAmount ?: check.formattedEffectiveAmount
            )
        } else if (meUser == null) {
            meResult?.exceptionOrNull()?.let { throw it }
        }

        CineSessionPersistence.saveHostSession(merged)
        _hostSession.value = merged
        refreshDeviceTrialLock()
        lastEntitlementValidResult = true
        lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
        merged
    }

    suspend fun applyReferralCode(code: String): Result<SavedHostSession> = runCatching {
        val current = _hostSession.value ?: CineSessionPersistence.loadHostSession()
            ?: throw IllegalStateException("Entre na sua conta antes de aplicar um código.")
        val applied = cineAuthClient.applyReferralCode(current.email, code).getOrThrow()
        var updated = if (applied.user != null) {
            mergeSessionWithAuthUser(current, applied.user)
        } else {
            current.copy(
                referredByCode = applied.code ?: current.referredByCode,
                discountPercent = applied.discountPercent,
                hasDiscount = applied.hasDiscount,
                vipUnlocked = applied.vipUnlocked,
                upsellUnlocked = applied.upsellUnlocked,
                maxProfiles = applied.maxProfiles,
                effectiveAmount = applied.effectiveAmount,
                formattedEffectiveAmount = applied.formattedEffectiveAmount
            )
        }
        CineSessionPersistence.saveHostSession(updated)
        _hostSession.value = updated
        if (updated.isTrial) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = updated.email,
                    isTrialExpired = false,
                    trialExpiresAtEpochMs = updated.trialExpiresAtEpochMs,
                    trialDaysRemaining = updated.trialDaysRemaining,
                    isPaidUpgraded = false,
                    referredByCode = updated.referredByCode
                )
            )
        }
        refreshHostAccountStatus().getOrNull()?.let { updated = it }
        updated
    }

    suspend fun signUpWithCineUltimate(
        email: String,
        password: String,
        isTrial: Boolean = false,
        referralCode: String? = null
    ): Result<Unit> {
        _cineAuthError.value = null
        explicitSignOutRequested = false
        val normalized = email.trim().lowercase()
        val result = cineAuthClient.register(
            email = normalized,
            password = password,
            isTrial = isTrial,
            referralCode = referralCode
        )
        refreshDeviceTrialLock()
        if (result.isFailure) {
            val ex = result.exceptionOrNull()
            val msg = ex?.message ?: if (isTrial) {
                "Não foi possível ativar o teste grátis de 20 dias nesta TV."
            } else {
                "Acesso negado: O Gmail $normalized não possui pagamento PIX de ${cineAuthClient.currentFormattedPrice()} aprovado."
            }
            _cineAuthError.value = msg
            return Result.failure(ex ?: Exception(msg))
        }
        return finishCineAuthentication(result.getOrThrow(), isSignUp = true)
    }

    suspend fun signInWithCineUltimate(email: String, password: String): Result<Unit> {
        _cineAuthError.value = null
        explicitSignOutRequested = false
        val normalized = email.trim().lowercase()
        val result = cineAuthClient.login(normalized, password)
        refreshDeviceTrialLock()
        if (result.isFailure) {
            val ex = result.exceptionOrNull()
            val msg = ex?.message ?: "Gmail ou senha incorretos ou pagamento não encontrado."
            _cineAuthError.value = msg
            return Result.failure(ex ?: Exception(msg))
        }
        return finishCineAuthentication(result.getOrThrow(), isSignUp = false)
    }

    private suspend fun finishCineAuthentication(
        backend: CineAuthSuccess,
        isSignUp: Boolean
    ): Result<Unit> = runCatching {
        runCatching {
            auth.importTokenResponse(
                TvLoginExchangeResult(
                    accessToken = backend.token,
                    refreshToken = backend.refreshToken.orEmpty(),
                    tokenType = "bearer",
                    expiresIn = backend.expiresIn.coerceAtLeast(60L)
                )
            )
        }.onFailure { e ->
            Log.w(TAG, "Supabase SDK importTokenResponse fallback; continuing with verified host session", e)
        }

        val supaSession = runCatching { auth.currentSessionOrNull() }.getOrNull()
        val userId = supaSession?.user?.id?.takeIf { it.isNotBlank() } ?: backend.user.id
        val finalEmail = supaSession?.user?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: backend.user.email.trim().lowercase()
        val accessToken = supaSession?.accessToken?.takeIf { it.isNotBlank() } ?: backend.token
        val refreshToken = supaSession?.refreshToken?.takeIf { it.isNotBlank() }
            ?: backend.refreshToken.orEmpty()

        val savedSession = SavedHostSession(
            userId = userId,
            email = finalEmail,
            accessToken = accessToken,
            refreshToken = refreshToken,
            paidVerified = true,
            isTrial = backend.user.isTrial,
            trialExpiresAtEpochMs = backend.user.trialExpiresAtMs,
            trialDaysRemaining = backend.user.trialDaysRemaining,
            planId = backend.user.planId,
            referralCode = backend.user.referralCode,
            referredByCode = backend.user.referredByCode,
            referralUsesCount = backend.user.referralUsesCount,
            discountPercent = backend.user.discountPercent,
            hasDiscount = backend.user.hasDiscount,
            vipUnlocked = backend.user.vipUnlocked,
            upsellUnlocked = backend.user.upsellUnlocked,
            maxProfiles = backend.user.maxProfiles,
            effectiveAmount = backend.user.effectiveAmount,
            formattedEffectiveAmount = backend.user.formattedEffectiveAmount
        )
        CineSessionPersistence.saveHostSession(savedSession)
        _hostSession.value = savedSession
        refreshDeviceTrialLock()
        CineSessionPersistence.clearPaymentState()
        if (isSignUp) {
            CineSessionPersistence.markAccountJustCreated(userId)
        }
        authSessionNoticeDataStore.markNuvioAuthenticated()
        lastEntitlementValidResult = true
        lastEntitlementValidatedAtMs = SystemClock.elapsedRealtime()
        _authState.value = AuthState.FullAccount(userId = userId, email = finalEmail)
    }.onFailure { e ->
        Log.e(TAG, "finishCineAuthentication failed", e)
        _cineAuthError.value = e.message ?: "Não foi possível iniciar sessão. Tente novamente."
    }

    private fun observeSessionStatus() {
        scope.launch {
            auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val diagnostics = getStartupAuthDiagnostics()
                        val user = auth.currentUserOrNull()
                        val tokenPresent = auth.currentAccessTokenOrNull()?.isNotBlank() == true
                        diagnostics?.recordState(
                            "session_status_authenticated",
                            mapOf(
                                "userId" to user?.id,
                                "emailPresent" to (!user?.email.isNullOrBlank()).toString(),
                                "tokenPresent" to tokenPresent.toString(),
                                "authState" to _authState.value.nameForLog()
                            )
                        )
                        Log.d(TAG, "SessionStatus.Authenticated user=${user?.id.rawForLog()} emailPresent=${!user?.email.isNullOrBlank()} tokenPresent=$tokenPresent")
                        if (!serverConfiguration.isCustom) {
                            val saved = CineSessionPersistence.loadHostSession()
                            val email = user?.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: saved?.email
                            val userId = user?.id?.takeIf { it.isNotBlank() } ?: saved?.userId
                            if (email.isNullOrBlank() || userId.isNullOrBlank()) {
                                clearLocalCineSessionAfterInvalidation()
                                finishStartupAuthDiagnostics("signed_out", "cine_session_missing_identity")
                            } else {
                                if (saved == null) {
                                    val check = cineAuthClient.checkEmail(email).getOrNull()
                                    if (check == null || !check.entitlementActive) {
                                        clearLocalCineSessionAfterInvalidation()
                                        finishStartupAuthDiagnostics("signed_out", "cine_entitlement_inactive")
                                        return@collect
                                    }
                                    val newSaved = SavedHostSession(
                                        userId = userId,
                                        email = email,
                                        accessToken = auth.currentAccessTokenOrNull().orEmpty(),
                                        refreshToken = auth.currentSessionOrNull()?.refreshToken.orEmpty(),
                                        paidVerified = true,
                                        isTrial = check.isTrial && !check.isPaid,
                                        trialExpiresAtEpochMs = check.trialExpiresAtMs,
                                        trialDaysRemaining = check.trialDaysRemaining,
                                        referralCode = check.referralCode,
                                        referredByCode = check.referredByCode,
                                        referralUsesCount = check.referralUsesCount,
                                        discountPercent = check.discountPercent,
                                        hasDiscount = check.hasDiscount,
                                        vipUnlocked = check.vipUnlocked,
                                        upsellUnlocked = check.upsellUnlocked,
                                        maxProfiles = check.maxProfiles,
                                        effectiveAmount = check.effectiveAmount,
                                        formattedEffectiveAmount = check.formattedEffectiveAmount
                                    )
                                    CineSessionPersistence.saveHostSession(newSaved)
                                    _hostSession.value = newSaved
                                } else {
                                    val updated = saved.copy(
                                        accessToken = auth.currentAccessTokenOrNull()?.takeIf { it.isNotBlank() } ?: saved.accessToken,
                                        refreshToken = auth.currentSessionOrNull()?.refreshToken?.takeIf { it.isNotBlank() } ?: saved.refreshToken
                                    )
                                    CineSessionPersistence.saveHostSession(updated)
                                    _hostSession.value = updated
                                }
                                explicitSignOutRequested = false
                                _authState.value = AuthState.FullAccount(userId = userId, email = email)
                                authSessionNoticeDataStore.markNuvioAuthenticated()
                                finishStartupAuthDiagnostics("success", "cine_authenticated")
                            }
                            return@collect
                        }
                        if (user != null) {
                            if (cachedEffectiveUserSourceUserId != user.id) {
                                cachedEffectiveUserId = null
                                cachedEffectiveUserSourceUserId = null
                            }
                            if (user.email.isNullOrBlank()) {
                                clearInvalidRemoteSession()
                                finishStartupAuthDiagnostics("signed_out", "authenticated_session_missing_email")
                            } else if (!validateAuthenticatedSession(force = false)) {
                                finishStartupAuthDiagnostics("signed_out", "authenticated_session_invalid")
                            } else {
                                _authState.value = AuthState.FullAccount(userId = user.id, email = user.email!!)
                                authSessionNoticeDataStore.markNuvioAuthenticated()
                                finishStartupAuthDiagnostics("success", "authenticated_session_validated")
                            }
                        } else {
                            clearInvalidRemoteSession()
                            finishStartupAuthDiagnostics("signed_out", "authenticated_status_without_user")
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (!serverConfiguration.isCustom) {
                            val saved = CineSessionPersistence.loadHostSession()
                            if (!explicitSignOutRequested && saved != null) {
                                _hostSession.value = saved
                                _authState.value = AuthState.FullAccount(saved.userId, saved.email)
                            } else {
                                _hostSession.value = null
                                _authState.value = AuthState.SignedOut
                            }
                            finishStartupAuthDiagnostics("signed_out", "cine_not_authenticated")
                            return@collect
                        }
                        val diagnostics = getStartupAuthDiagnostics()
                        val session = auth.currentSessionOrNull()
                        val refreshToken = session?.refreshToken?.takeIf { it.isNotBlank() }
                        diagnostics?.recordState(
                            "session_status_not_authenticated",
                            mapOf(
                                "refreshTokenPresent" to (refreshToken != null).toString(),
                                "authState" to _authState.value.nameForLog()
                            )
                        )
                        Log.d(TAG, "SessionStatus.NotAuthenticated refreshTokenPresent=${refreshToken != null} authState=${_authState.value.nameForLog()}")
                        if (refreshToken != null) {
                            scope.launch {
                                val outcome = refreshCurrentSessionSerialized(
                                    observedRefreshToken = refreshToken,
                                    reason = "Session became unauthenticated",
                                    diagnostics = diagnostics
                                )
                                when (outcome.result) {
                                    SessionRefreshResult.REFRESHED -> {
                                        finishStartupAuthDiagnostics("success", "startup_refresh_token_completed")
                                    }
                                    SessionRefreshResult.INVALID_SESSION -> {
                                        clearInvalidRemoteSession(outcome.error)
                                        finishStartupAuthDiagnostics("signed_out", "startup_refresh_token_invalid", AUTH_ENDPOINT_REFRESH, outcome.error?.authHttpStatus(), outcome.error)
                                    }
                                    SessionRefreshResult.TRANSIENT_FAILURE -> {
                                        Log.w(TAG, "Session refresh failed transiently; keeping current auth state")
                                        finishStartupAuthDiagnostics("failed", "startup_refresh_token_transient_failure", AUTH_ENDPOINT_REFRESH, outcome.error?.authHttpStatus(), outcome.error)
                                    }
                                }
                            }
                        } else {
                            handleUnexpectedSignedOut()
                            finishStartupAuthDiagnostics("signed_out", "startup_no_refresh_token")
                        }
                    }
                    is SessionStatus.Initializing -> {
                        if (!serverConfiguration.isCustom && CineSessionPersistence.loadHostSession() != null) {
                            return@collect
                        }
                        getStartupAuthDiagnostics()?.recordState(
                            "session_status_initializing",
                            mapOf("authState" to _authState.value.nameForLog())
                        )
                        Log.d(TAG, "SessionStatus.Initializing")
                        _authState.value = AuthState.Loading
                    }
                    else -> {
                        val diagnostics = getStartupAuthDiagnostics()
                        diagnostics?.recordState(
                            "session_status_other",
                            mapOf(
                                "statusClass" to status.javaClass.name,
                                "status" to status.toString(),
                                "authState" to _authState.value.nameForLog()
                            )
                        )
                        finishStartupAuthDiagnostics("failed", "startup_session_status_${status.javaClass.simpleName}")
                    }
                }
            }
        }
    }

    private fun getStartupAuthDiagnostics(): AuthDiagnosticsSession? {
        var created = false
        val diagnostics = synchronized(startupAuthLock) {
            if (startupAuthCompleted) {
                null
            } else {
                startupAuthDiagnostics ?: AuthDiagnosticsSession(
                    authDiagnosticReportRepository,
                    "startup_auth",
                    serverConfiguration = serverConfiguration
                ).also {
                    startupAuthDiagnostics = it
                    created = true
                }
            }
        }
        if (created) {
            diagnostics?.recordState(
                "startup_auth_begin",
                mapOf(
                    "supabaseUrl" to serverConfiguration.backendUrl,
                    "authFallbackSupabaseUrl" to serverConfiguration.fallbackBackendUrl,
                    "tvLoginWebBaseUrl" to serverConfiguration.tvLoginWebBaseUrl,
                    "reportsBaseUrlConfigured" to BuildConfig.PLAYBACK_REPORTS_BASE_URL.isNotBlank().toString(),
                    "authState" to _authState.value.nameForLog()
                )
            )
        }
        return diagnostics
    }

    private fun finishStartupAuthDiagnostics(status: String, reason: String, failingEndpoint: String? = null, httpStatus: Int? = null, error: Throwable? = null) {
        val diagnostics = synchronized(startupAuthLock) {
            if (startupAuthCompleted) {
                null
            } else {
                startupAuthCompleted = true
                startupAuthDiagnostics.also {
                    startupAuthDiagnostics = null
                }
            }
        }
        diagnostics?.let {
            scope.launch {
                it.finishTerminal(status = status, reason = reason, failingEndpoint = failingEndpoint, httpStatus = httpStatus, error = error)
            }
        }
    }

    val isAuthenticated: Boolean
        get() = _authState.value is AuthState.FullAccount

    val currentUserId: String?
        get() = when (val state = _authState.value) {
            is AuthState.FullAccount -> state.userId
            else -> null
        }

    /**
     * Returns the effective user ID for data operations.
     * For sync-linked devices, this returns the sync owner's user ID.
     * For direct users, returns their own user ID.
     */
    suspend fun getEffectiveUserId(fallbackToOwnIdOnFailure: Boolean = true): String? {
        val userId = currentUserId ?: return null
        if (cachedEffectiveUserSourceUserId != userId) {
            cachedEffectiveUserId = null
            cachedEffectiveUserSourceUserId = null
        }
        cachedEffectiveUserId?.let { return it }

        suspend fun resolveAndCache(): String {
            val result = postgrest.rpc("get_sync_owner")
            val effectiveId = result.decodeAs<String>()
            cachedEffectiveUserId = effectiveId
            cachedEffectiveUserSourceUserId = userId
            return effectiveId
        }

        return try {
            resolveAndCache()
        } catch (e: Exception) {
            if (refreshSessionIfJwtExpired(e)) {
                return try {
                    resolveAndCache()
                } catch (retryError: Exception) {
                    if (fallbackToOwnIdOnFailure) {
                        Log.e(TAG, "Failed to get effective user ID after refresh; falling back to own ID", retryError)
                        userId
                    } else {
                        Log.e(TAG, "Failed to get effective user ID after refresh", retryError)
                        null
                    }
                }
            }

            if (fallbackToOwnIdOnFailure) {
                Log.e(TAG, "Failed to get effective user ID, falling back to own ID", e)
                userId
            } else {
                Log.e(TAG, "Failed to get effective user ID", e)
                null
            }
        }
    }

    suspend fun signUpWithEmail(email: String, password: String): Result<Unit> {
        if (!serverConfiguration.isCustom) {
            return signUpWithCineUltimate(email, password, isTrial = false)
        }
        val diagnostics = AuthDiagnosticsSession(
            authDiagnosticReportRepository,
            "signup",
            serverConfiguration = serverConfiguration
        )
        return try {
            val payload = buildJsonObject {
                put("email", email)
                put("password", password)
            }.toString()
            val body = executeSupabaseJsonRequest(
                diagnostics = diagnostics,
                endpoint = AUTH_ENDPOINT_SIGNUP,
                url = supabaseUrl(AUTH_ENDPOINT_SIGNUP),
                headers = supabaseHeaders(),
                body = payload
            ).body
            runCatching {
                val result = json.decodeFromString<TvLoginExchangeResult>(body)
                auth.importTokenResponse(result)
            }
            diagnostics.finishSuccess("signup_completed")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Sign up failed", e)
            diagnostics.finishFailure("signup_failed", AUTH_ENDPOINT_SIGNUP, e.authHttpStatus(), e)
            Result.failure(e)
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<Unit> {
        if (!serverConfiguration.isCustom) {
            return signInWithCineUltimate(email, password)
        }
        val diagnostics = AuthDiagnosticsSession(
            authDiagnosticReportRepository,
            "password_login",
            serverConfiguration = serverConfiguration
        )
        return try {
            val payload = buildJsonObject {
                put("email", email)
                put("password", password)
            }.toString()
            val body = executeSupabaseJsonRequest(
                diagnostics = diagnostics,
                endpoint = AUTH_ENDPOINT_PASSWORD,
                url = supabaseUrl(AUTH_ENDPOINT_PASSWORD),
                headers = supabaseHeaders(),
                body = payload
            ).body
            val result = json.decodeFromString<TvLoginExchangeResult>(body)
            Log.d(TAG, "Sign in token response tokenType=${result.tokenType ?: "-"} expiresIn=${result.expiresIn ?: "-"} accessTokenPresent=${result.accessToken.isNotBlank()} refreshTokenPresent=${result.refreshToken.isNotBlank()}")
            auth.importTokenResponse(result)
            diagnostics.finishSuccess("password_login_completed")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Sign in failed", e)
            diagnostics.finishFailure("password_login_failed", AUTH_ENDPOINT_PASSWORD, e.authHttpStatus(), e)
            Result.failure(e)
        }
    }

    suspend fun signOut(explicit: Boolean = true) {
        explicitSignOutRequested = true
        _cineAuthError.value = null
        CineSessionPersistence.clearHostSession()
        CineSessionPersistence.clearPaymentState()
        _hostSession.value = null
        sessionValidator.reset()
        if (explicit) {
            authSessionNoticeDataStore.markNuvioExplicitLogout()
        } else {
            authSessionNoticeDataStore.markUnexpectedNuvioLogoutIfNeeded()
        }
        try {
            auth.signOut()
        } catch (e: Exception) {
            Log.e(TAG, "Sign out failed", e)
            runCatching { auth.clearSession() }
        }
        cachedEffectiveUserId = null
        cachedEffectiveUserSourceUserId = null
        _authState.value = AuthState.SignedOut
        accountLocalDataResetService.clearAfterSignOut()
    }

    suspend fun prepareForServerSwitch(): Result<Unit> {
        val hadSession = auth.currentSessionOrNull() != null || _authState.value is AuthState.FullAccount
        sessionValidator.reset()
        val sessionClearResult = runCatching { auth.clearSession() }
        if (sessionClearResult.isFailure) return sessionClearResult
        cachedEffectiveUserId = null
        cachedEffectiveUserSourceUserId = null
        _authState.value = AuthState.SignedOut
        authSessionNoticeDataStore.markNuvioExplicitLogout()
        if (hadSession) accountLocalDataResetService.clearAfterSignOut()
        return Result.success(Unit)
    }

    fun clearEffectiveUserIdCache() {
        cachedEffectiveUserId = null
        cachedEffectiveUserSourceUserId = null
    }

    private suspend fun handleUnexpectedSignedOut() {
        sessionValidator.reset()
        cachedEffectiveUserId = null
        cachedEffectiveUserSourceUserId = null
        _authState.value = AuthState.SignedOut
        if (authSessionNoticeDataStore.markUnexpectedNuvioLogoutIfNeeded()) {
            accountLocalDataResetService.clearAfterSignOut()
        }
    }

    suspend fun refreshSessionIfJwtExpired(error: Throwable): Boolean {
        if (!error.isJwtExpiredAuthError()) return false
        val refreshToken = auth.currentSessionOrNull()?.refreshToken?.takeIf { it.isNotBlank() }
            ?: run {
                Log.w(TAG, "JWT expired but no refresh token available; cannot refresh session")
                clearInvalidRemoteSession(error)
                return false
            }
        val outcome = refreshCurrentSessionSerialized(
            observedRefreshToken = refreshToken,
            reason = "JWT expired"
        )
        if (outcome.result == SessionRefreshResult.INVALID_SESSION) {
            clearInvalidRemoteSession(outcome.error)
        }
        return outcome.result == SessionRefreshResult.REFRESHED
    }

    private suspend fun validateAuthenticatedSession(force: Boolean): Boolean =
        sessionValidator.validate(force).let { outcome ->
            when (outcome.result) {
                AuthSessionValidationResult.VALID -> true
                AuthSessionValidationResult.EXPIRED_ACCESS_TOKEN -> {
                    val error = outcome.error
                    if (error == null) {
                        clearInvalidRemoteSession()
                        false
                    } else {
                        val refreshed = refreshSessionIfJwtExpired(error)
                        if (refreshed) {
                            sessionValidator.markCurrentSessionValidated()
                            true
                        } else {
                            _authState.value !is AuthState.SignedOut
                        }
                    }
                }
                AuthSessionValidationResult.INVALID_SESSION -> {
                    outcome.error?.let { error ->
                        Log.w(TAG, "Supabase session is no longer active; clearing local authentication", error)
                    }
                    clearInvalidRemoteSession(outcome.error)
                    false
                }
                AuthSessionValidationResult.TRANSIENT_FAILURE -> {
                    Log.w(TAG, "Unable to validate Supabase session; keeping cached authentication", outcome.error)
                    true
                }
            }
        }

    private suspend fun clearInvalidRemoteSession(error: Throwable? = null) {
        sessionValidator.reset()
        try {
            auth.clearSession()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (clearError: Throwable) {
            if (error != null) clearError.addSuppressed(error)
            Log.w(TAG, "Failed to clear invalid Supabase session", clearError)
        }
        handleUnexpectedSignedOut()
    }

    private suspend fun refreshCurrentSessionSerialized(
        observedRefreshToken: String?,
        reason: String,
        diagnostics: AuthDiagnosticsSession? = null
    ): SessionRefreshOutcome = refreshMutex.withLock {
        val currentRefreshToken = auth.currentSessionOrNull()?.refreshToken?.takeIf { it.isNotBlank() }
        if (currentRefreshToken == null) {
            Log.w(TAG, "$reason but no refresh token available; cannot refresh session")
            return@withLock SessionRefreshOutcome(SessionRefreshResult.INVALID_SESSION)
        }
        if (observedRefreshToken != null && currentRefreshToken != observedRefreshToken) {
            Log.d(TAG, "$reason; session was already refreshed by another request")
            return@withLock SessionRefreshOutcome(SessionRefreshResult.REFRESHED)
        }
        val refreshDiagnostics = diagnostics ?: AuthDiagnosticsSession(
            authDiagnosticReportRepository,
            "refresh_token",
            serverConfiguration = serverConfiguration
        )
        val ownsDiagnostics = diagnostics == null
        return@withLock try {
            Log.w(TAG, "$reason; refreshing Supabase session")
            val payload = buildJsonObject {
                put("refresh_token", currentRefreshToken)
            }.toString()
            val body = executeSupabaseJsonRequest(
                diagnostics = refreshDiagnostics,
                endpoint = AUTH_ENDPOINT_REFRESH,
                url = supabaseUrl(AUTH_ENDPOINT_REFRESH),
                headers = supabaseHeaders(),
                body = payload
            ).body
            val result = json.decodeFromString<TvLoginExchangeResult>(body)
            Log.d(TAG, "Supabase session refresh token response tokenType=${result.tokenType ?: "-"} expiresIn=${result.expiresIn ?: "-"} accessTokenPresent=${result.accessToken.isNotBlank()} refreshTokenPresent=${result.refreshToken.isNotBlank()}")
            auth.importTokenResponse(result)
            if (ownsDiagnostics) {
                refreshDiagnostics.finishSuccess("refresh_token_completed")
            } else {
                refreshDiagnostics.recordState("refresh_token_completed")
            }
            SessionRefreshOutcome(SessionRefreshResult.REFRESHED)
        } catch (refreshError: Exception) {
            val result = refreshError.toSessionRefreshResult()
            if (ownsDiagnostics) {
                refreshDiagnostics.finishFailure("refresh_token_failed", AUTH_ENDPOINT_REFRESH, refreshError.authHttpStatus(), refreshError)
            } else {
                refreshDiagnostics.recordState(
                    "refresh_token_failed",
                    mapOf(
                        "httpStatus" to refreshError.authHttpStatus()?.toString(),
                        "result" to result.name
                    )
                )
            }
            if (result == SessionRefreshResult.INVALID_SESSION) {
                Log.e(TAG, "Supabase session refresh failed with invalid session", refreshError)
            } else {
                Log.w(TAG, "Supabase session refresh failed transiently", refreshError)
            }
            SessionRefreshOutcome(result, refreshError)
        }
    }

    suspend fun startDeviceLoginSession(
        deviceNonce: String,
        deviceName: String?,
        deviceType: String,
        redirectBaseUrl: String,
        legacyRedirectBaseUrl: String,
        traceId: Long? = null,
        diagnostics: AuthDiagnosticsSession? = null
    ): Result<DeviceLoginStartResult> {
        val startedAtMs = SystemClock.elapsedRealtime()
        val trace = qrTrace(traceId)
        return try {
            val params = buildJsonObject {
                put("p_device_nonce", deviceNonce)
                put("p_redirect_base_url", redirectBaseUrl)
                put("p_device_type", deviceType)
                if (!deviceName.isNullOrBlank()) put("p_device_name", deviceName)
            }
            Log.d(TAG, "$trace startDeviceLoginSession begin nonce=${deviceNonce.rawForLog()} deviceType=$deviceType redirect=${redirectBaseUrl.urlForLog()}")
            val body = executeSupabaseJsonRequest(
                diagnostics = diagnostics,
                endpoint = AUTH_ENDPOINT_START_DEVICE_LOGIN,
                url = supabaseUrl(AUTH_ENDPOINT_START_DEVICE_LOGIN),
                headers = supabaseHeaders(),
                body = params.toString()
            ).body
            val results = json.decodeFromString<List<DeviceLoginStartResult>>(body)
            val result = results.firstOrNull()
                ?: throw Exception("Empty response from start_device_login_session")
            Log.d(TAG, "$trace startDeviceLoginSession ok elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} deviceCode=${result.deviceCode.rawForLog()} userCode=${result.userCode.rawForLog()} url=${result.verificationUriComplete.urlForLog()}")
            Result.success(result)
        } catch (error: Exception) {
            val message = error.message.orEmpty().lowercase()
            val missingV2 = message.contains("could not find the function") &&
                message.contains("start_device_login_session")
            if (!missingV2) {
                Log.e(TAG, "$trace startDeviceLoginSession failed elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${error.diagnosticSummary()}", error)
                return Result.failure(error)
            }

            Log.w(TAG, "$trace startDeviceLoginSession unavailable; falling back to legacy TV login")
            startTvLoginSession(
                deviceNonce = deviceNonce,
                deviceName = deviceName,
                redirectBaseUrl = legacyRedirectBaseUrl,
                traceId = traceId,
                diagnostics = diagnostics
            ).map { legacy ->
                DeviceLoginStartResult(
                    deviceCode = legacy.code,
                    userCode = legacy.code,
                    verificationUri = legacyRedirectBaseUrl,
                    verificationUriComplete = legacy.webUrl,
                    expiresAt = legacy.expiresAt,
                    pollIntervalSeconds = legacy.pollIntervalSeconds,
                    legacy = true
                )
            }
        }
    }

    suspend fun startTvLoginSession(
        deviceNonce: String,
        deviceName: String?,
        redirectBaseUrl: String,
        traceId: Long? = null,
        diagnostics: AuthDiagnosticsSession? = null
    ): Result<TvLoginStartResult> {
        val startedAtMs = SystemClock.elapsedRealtime()
        val trace = qrTrace(traceId)
        Log.d(TAG, "$trace startTvLoginSession begin nonce=${deviceNonce.rawForLog()} deviceNamePresent=${!deviceName.isNullOrBlank()} redirect=${redirectBaseUrl.urlForLog()}")
        return try {
            val result = startTvLoginSessionRpc(
                deviceNonce = deviceNonce,
                deviceName = deviceName,
                redirectBaseUrl = redirectBaseUrl,
                traceId = traceId,
                diagnostics = diagnostics
            )
            Log.d(TAG, "$trace startTvLoginSession ok elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} code=${result.code.rawForLog()} url=${result.webUrl.urlForLog()} urlLength=${result.webUrl.length} expiresAt=${result.expiresAt} pollInterval=${result.pollIntervalSeconds}")
            Result.success(result)
        } catch (e: Exception) {
            val message = e.message.orEmpty().lowercase()
            val shouldRetryLegacySignature = !deviceName.isNullOrBlank() &&
                message.contains("could not find the function") &&
                message.contains("start_tv_login_session") &&
                message.contains("p_device_name")

            if (shouldRetryLegacySignature) {
                return try {
                    Log.w(TAG, "$trace start_tv_login_session legacy signature detected; retrying without p_device_name elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${e.diagnosticSummary()}")
                    val result = startTvLoginSessionRpc(
                        deviceNonce = deviceNonce,
                        deviceName = null,
                        redirectBaseUrl = redirectBaseUrl,
                        traceId = traceId,
                        diagnostics = diagnostics
                    )
                    Log.d(TAG, "$trace startTvLoginSession legacy retry ok elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} code=${result.code.rawForLog()} url=${result.webUrl.urlForLog()} urlLength=${result.webUrl.length} expiresAt=${result.expiresAt} pollInterval=${result.pollIntervalSeconds}")
                    Result.success(result)
                } catch (retryError: Exception) {
                    Log.e(TAG, "$trace startTvLoginSession legacy retry failed elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${retryError.diagnosticSummary()}", retryError)
                    Result.failure(retryError)
                }
            }

            Log.e(TAG, "$trace startTvLoginSession failed elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${e.diagnosticSummary()}", e)
            Result.failure(e)
        }
    }

    private suspend fun startTvLoginSessionRpc(
        deviceNonce: String,
        deviceName: String?,
        redirectBaseUrl: String,
        traceId: Long?,
        diagnostics: AuthDiagnosticsSession?
    ): TvLoginStartResult {
        val startedAtMs = SystemClock.elapsedRealtime()
        val trace = qrTrace(traceId)
        val params = buildJsonObject {
            put("p_device_nonce", deviceNonce)
            put("p_redirect_base_url", redirectBaseUrl)
            if (!deviceName.isNullOrBlank()) put("p_device_name", deviceName)
        }
        Log.d(TAG, "$trace rpc start_tv_login_session request nonce=${deviceNonce.rawForLog()} redirect=${redirectBaseUrl.urlForLog()} deviceNamePresent=${!deviceName.isNullOrBlank()}")
        val body = executeSupabaseJsonRequest(
            diagnostics = diagnostics,
            endpoint = AUTH_ENDPOINT_START_TV_LOGIN,
            url = supabaseUrl(AUTH_ENDPOINT_START_TV_LOGIN),
            headers = supabaseHeaders(),
            body = params.toString()
        ).body
        val results = json.decodeFromString<List<TvLoginStartResult>>(body)
        Log.d(TAG, "$trace rpc start_tv_login_session response rows=${results.size} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} firstCode=${results.firstOrNull()?.code.rawForLog()} firstUrl=${results.firstOrNull()?.webUrl.urlForLog()}")
        return results.firstOrNull()
            ?: throw Exception("Empty response from start_tv_login_session")
    }

    suspend fun pollTvLoginSession(
        code: String,
        deviceNonce: String,
        traceId: Long? = null,
        attempt: Int? = null,
        diagnostics: AuthDiagnosticsSession? = null
    ): Result<TvLoginPollResult> {
        val startedAtMs = SystemClock.elapsedRealtime()
        val trace = qrTrace(traceId)
        return try {
            Log.d(TAG, "$trace pollTvLoginSession begin attempt=${attempt ?: "-"} code=${code.rawForLog()} nonce=${deviceNonce.rawForLog()}")
            val params = buildJsonObject {
                put("p_code", code)
                put("p_device_nonce", deviceNonce)
            }
            val body = executeSupabaseJsonRequest(
                diagnostics = diagnostics,
                endpoint = AUTH_ENDPOINT_POLL_TV_LOGIN,
                url = supabaseUrl(AUTH_ENDPOINT_POLL_TV_LOGIN),
                headers = supabaseHeaders(),
                body = params.toString()
            ).body
            val results = json.decodeFromString<List<TvLoginPollResult>>(body)
            val result = results.firstOrNull()
                ?: throw Exception("Empty response from poll_tv_login_session")
            Log.d(TAG, "$trace pollTvLoginSession ok attempt=${attempt ?: "-"} rows=${results.size} status=${result.status} expiresAt=${result.expiresAt ?: "-"} pollInterval=${result.pollIntervalSeconds ?: "-"} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs}")
            Result.success(result)
        } catch (e: Exception) {
            Log.e(TAG, "$trace pollTvLoginSession failed attempt=${attempt ?: "-"} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${e.diagnosticSummary()}", e)
            Result.failure(e)
        }
    }

    suspend fun exchangeTvLoginSession(
        code: String,
        deviceNonce: String,
        traceId: Long? = null,
        diagnostics: AuthDiagnosticsSession? = null
    ): Result<Unit> {
        val startedAtMs = SystemClock.elapsedRealtime()
        val trace = qrTrace(traceId)
        return try {
            val payload = buildJsonObject {
                put("code", code)
                put("device_nonce", deviceNonce)
            }.toString()
            val url = supabaseUrl(AUTH_ENDPOINT_EXCHANGE_TV_LOGIN)
            Log.d(TAG, "$trace exchangeTvLoginSession request url=${url.urlForLog()} code=${code.rawForLog()} nonce=${deviceNonce.rawForLog()} payloadBytes=${payload.length}")
            val body = executeSupabaseJsonRequest(
                diagnostics = diagnostics,
                endpoint = AUTH_ENDPOINT_EXCHANGE_TV_LOGIN,
                url = url,
                headers = supabaseHeaders(),
                body = payload
            ).body
            val result = json.decodeFromString<TvLoginExchangeResult>(body)
            Log.d(TAG, "$trace exchangeTvLoginSession decoded tokenType=${result.tokenType ?: "-"} expiresIn=${result.expiresIn ?: "-"} accessTokenPresent=${result.accessToken.isNotBlank()} refreshTokenPresent=${result.refreshToken.isNotBlank()}")
            auth.importTokenResponse(result)
            Log.d(TAG, "$trace exchangeTvLoginSession imported auth token elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "$trace exchangeTvLoginSession failed elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${e.diagnosticSummary()}", e)
            Result.failure(e)
        }
    }

    private suspend fun executeSupabaseJsonRequest(
        diagnostics: AuthDiagnosticsSession?,
        endpoint: String,
        url: String,
        headers: Map<String, String>,
        body: String,
        method: String = "POST"
    ): AuthHttpResponse {
        val requestId = tvLoginRequestCounter.incrementAndGet()
        return try {
            executeSupabaseJsonRequestAttempt(
                requestId = requestId,
                attempt = "primary",
                diagnostics = diagnostics,
                endpoint = endpoint,
                url = url,
                headers = headers,
                body = body,
                method = method
            )
        } catch (primaryError: Exception) {
            val fallbackUrl = supabaseFallbackUrl(endpoint)
            if (fallbackUrl == null || !primaryError.shouldRetryWithAuthFallback()) {
                throw primaryError
            }
            diagnostics?.recordState(
                "auth_origin_fallback_retry",
                mapOf(
                    "endpoint" to endpoint,
                    "primaryUrl" to url,
                    "fallbackUrl" to fallbackUrl,
                    "reason" to primaryError.diagnosticSummary()
                )
            )
            Log.w(TAG, "auth request #$requestId endpoint=$endpoint retrying origin fallback url=${fallbackUrl.urlForLog()} reason=${primaryError.diagnosticSummary()}")
            try {
                executeSupabaseJsonRequestAttempt(
                    requestId = requestId,
                    attempt = "origin_fallback",
                    diagnostics = diagnostics,
                    endpoint = endpoint,
                    url = fallbackUrl,
                    headers = headers,
                    body = body,
                    method = method
                )
            } catch (fallbackError: Exception) {
                fallbackError.addSuppressed(primaryError)
                throw fallbackError
            }
        }
    }

    private suspend fun executeSupabaseJsonRequestAttempt(
        requestId: Long,
        attempt: String,
        diagnostics: AuthDiagnosticsSession?,
        endpoint: String,
        url: String,
        headers: Map<String, String>,
        body: String,
        method: String
    ): AuthHttpResponse {
        val startedAtMs = SystemClock.elapsedRealtime()
        diagnostics?.recordRequest(endpoint = endpoint, method = method, url = url, headers = headers, body = body)
        Log.d(TAG, "auth request #$requestId attempt=$attempt method=$method endpoint=$endpoint url=${url.urlForLog()} payloadBytes=${body.length}")
        val requestBuilder = Request.Builder().url(url)
        headers.forEach { (name, value) -> requestBuilder.header(name, value) }
        when (method.uppercase()) {
            "POST" -> requestBuilder.post(body.toRequestBody(authJsonMediaType))
            else -> error("Unsupported auth diagnostics method: $method")
        }
        val request = requestBuilder.build()
        val client = diagnostics?.let {
            authHttpClient.newBuilder()
                .eventListenerFactory(AuthDiagnosticEventListenerFactory(it, endpoint))
                .build()
        } ?: authHttpClient
        return try {
            withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    val body = response.body
                    val responseContentType = body?.contentType()?.toString()
                    val responseBody = body?.string().orEmpty()
                    diagnostics?.recordResponse(
                        endpoint = endpoint,
                        method = method,
                        url = url,
                        statusCode = response.code,
                        isSuccessful = response.isSuccessful,
                        headers = response.headers.toDiagnosticMap(),
                        body = responseBody,
                        contentType = responseContentType
                    )
                    Log.d(TAG, "auth response #$requestId attempt=$attempt endpoint=$endpoint http=${response.code} success=${response.isSuccessful} bodyBytes=${responseBody.length} elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} body=${authDiagnosticFilteredBody(responseBody).orEmpty().bodySnippetForLog()}")
                    if (!response.isSuccessful) {
                        throw AuthHttpException(endpoint, response.code, responseBody)
                    }
                    AuthHttpResponse(response.code, responseBody)
                }
            }
        } catch (e: Exception) {
            diagnostics?.recordException(endpoint, e)
            Log.e(TAG, "auth request #$requestId attempt=$attempt endpoint=$endpoint failed elapsedMs=${SystemClock.elapsedRealtime() - startedAtMs} error=${e.diagnosticSummary()}", e)
            throw e
        }
    }

    private fun supabaseUrl(endpoint: String): String =
        "${serverConfiguration.backendUrl.trimEnd('/')}$endpoint"

    private fun supabaseFallbackUrl(endpoint: String): String? {
        val primary = serverConfiguration.backendUrl.trimEnd('/')
        val fallback = serverConfiguration.fallbackBackendUrl.orEmpty().trim().trimEnd('/')
        if (fallback.isBlank()) return null
        if (primary.equals(fallback, ignoreCase = true)) return null
        return "$fallback$endpoint"
    }

    private fun supabaseHeaders(accessToken: String? = null): Map<String, String> =
        buildMap {
            put("apikey", serverConfiguration.publishableKey)
            put("Content-Type", "application/json")
            put("Accept", "application/json")
            if (!accessToken.isNullOrBlank()) put("Authorization", "Bearer $accessToken")
        }
}

private data class AuthHttpResponse(
    val statusCode: Int,
    val body: String
)

private class AuthHttpException(
    val endpoint: String,
    val statusCode: Int,
    val responseBody: String
) : Exception("Auth request failed endpoint=$endpoint status=$statusCode body=$responseBody")

private fun Headers.toDiagnosticMap(): Map<String, String> =
    names().associateWith { name -> values(name).joinToString(", ") }

private fun qrTrace(traceId: Long?): String =
    if (traceId == null) "QR_LOGIN" else "QR_LOGIN[$traceId]"

private fun AuthState.nameForLog(): String =
    when (this) {
        is AuthState.FullAccount -> "FullAccount(${userId.rawForLog()})"
        AuthState.Loading -> "Loading"
        AuthState.SignedOut -> "SignedOut"
    }

private fun Throwable.toSessionRefreshResult(): SessionRefreshResult {
    findCause<AuthHttpException>()?.let { error ->
        return if (isInvalidAuthRefreshResponse(error.statusCode, error.responseBody)) {
            SessionRefreshResult.INVALID_SESSION
        } else {
            SessionRefreshResult.TRANSIENT_FAILURE
        }
    }

    if (hasCause<HttpRequestTimeoutException>() ||
        hasCause<ServerResponseException>() ||
        hasCause<UnknownHostException>() ||
        hasCause<SocketTimeoutException>() ||
        hasCause<ConnectException>() ||
        hasCause<NoRouteToHostException>() ||
        hasCause<SSLException>() ||
        hasCause<IOException>()
    ) {
        return SessionRefreshResult.TRANSIENT_FAILURE
    }

    findCause<ClientRequestException>()?.let { error ->
        val status = error.response.status.value
        return if (isInvalidAuthRefreshResponse(status, error.message.orEmpty())) {
            SessionRefreshResult.INVALID_SESSION
        } else {
            SessionRefreshResult.TRANSIENT_FAILURE
        }
    }

    val message = causeMessages().lowercase()
    val invalidMarkers = listOf(
        "invalid refresh token",
        "refresh token is not valid",
        "refresh token not found",
        "refresh_token_not_found",
        "invalid_grant",
        "session not found",
        "session_not_found",
        "invalid session",
        "invalid token"
    )
    if (invalidMarkers.any { marker -> message.contains(marker) }) {
        return SessionRefreshResult.INVALID_SESSION
    }

    val transientMarkers = listOf(
        "timeout",
        "timed out",
        "unable to resolve host",
        "failed to connect",
        "connection reset",
        "connection refused",
        "network",
        "server error",
        "service unavailable",
        "502",
        "503",
        "504"
    )
    if (transientMarkers.any { marker -> message.contains(marker) }) {
        return SessionRefreshResult.TRANSIENT_FAILURE
    }

    return SessionRefreshResult.TRANSIENT_FAILURE
}

private fun Throwable.authHttpStatus(): Int? =
    findCause<AuthHttpException>()?.statusCode

private fun Throwable.shouldRetryWithAuthFallback(): Boolean {
    findCause<AuthHttpException>()?.let { error ->
        return error.statusCode in setOf(408, 500, 502, 503, 504, 520, 521, 522, 523, 524, 525, 526, 530) ||
            error.responseBody.contains("cloudflare", ignoreCase = true) ||
            error.responseBody.contains("cf-error-code", ignoreCase = true)
    }

    return hasCause<UnknownHostException>() ||
        hasCause<ConnectException>() ||
        hasCause<NoRouteToHostException>() ||
        hasCause<SSLException>()
}

private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean =
    findCause<T>() != null

private fun Throwable.causeMessages(): String {
    val messages = mutableListOf<String>()
    var current: Throwable? = this
    while (current != null) {
        current.message?.let(messages::add)
        current = current.cause
    }
    return messages.joinToString(" ")
}
