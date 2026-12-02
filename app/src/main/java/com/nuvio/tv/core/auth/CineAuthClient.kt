package com.nuvio.tv.core.auth

import com.nuvio.tv.core.network.CineBackendConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

data class CinePlanInfo(
    val id: String = "plano_unico_29",
    val amount: Double = 29.0,
    val formattedPrice: String = "R$ 29,00"
)

data class CheckEmailResult(
    val email: String,
    val entitlementActive: Boolean,
    val hasAccount: Boolean,
    val isPaid: Boolean = false,
    val isTrial: Boolean = false,
    val isTrialExpired: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val boundTrialEmail: String? = null
)

data class SessionStatusResult(
    val approved: Boolean,
    val email: String,
    val hasAccount: Boolean,
    val paymentId: String? = null,
    val endpointUnavailable: Boolean = false
)

data class CinePixPaymentResult(
    val paymentId: String,
    val email: String,
    val name: String,
    val amount: Double,
    val status: String,
    val qrCode: String,
    val qrCodeBase64: String,
    val ticketUrl: String = ""
)

data class CinePixStatusResult(
    val approved: Boolean,
    val status: String,
    val email: String,
    val hasAccount: Boolean
)

data class CineAuthUser(
    val id: String,
    val email: String,
    val name: String,
    val subscriptionActive: Boolean,
    val isTrial: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0
)

data class CineAuthSuccess(
    val token: String,
    val refreshToken: String? = null,
    val expiresIn: Long = 3600L,
    val user: CineAuthUser
)

@Serializable
data class SupabaseAuthSessionDto(
    val access_token: String = "",
    val refresh_token: String = "",
    val expires_in: Long = 3600L,
    val user: SupabaseAuthUserDto? = null
)

@Serializable
data class SupabaseAuthUserDto(
    val id: String = "",
    val email: String? = null,
    val user_metadata: JsonObject? = null
)

class CineAuthException(
    val code: String?,
    override val message: String,
    val boundTrialEmail: String? = null,
    val isTrialExpired: Boolean = false
) : Exception(message)

@Serializable
private data class CheckEmailApiResponse(
    val ok: Boolean = false,
    val email: String = "",
    val entitlementActive: Boolean = false,
    val isPaid: Boolean = false,
    val isTrial: Boolean = false,
    val isTrialExpired: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val hasAccount: Boolean = false,
    val boundTrialEmail: String? = null,
    val error: String? = null
)

@Serializable
private data class HealthPlanDto(
    val id: String? = null,
    val amount: Double? = null,
    val formattedAmount: String? = null
)

@Serializable
private data class HealthApiResponse(
    val status: String? = null,
    val plan: HealthPlanDto? = null
)

@Serializable
private data class SessionStatusApiResponse(
    val ok: Boolean = false,
    val approved: Boolean = false,
    val email: String = "",
    val hasAccount: Boolean = false,
    val paymentId: String? = null,
    val error: String? = null
)

@Serializable
private data class PixPaymentDto(
    val paymentId: String = "",
    val mpPaymentId: String = "",
    val email: String = "",
    val name: String = "",
    val amount: Double = 29.0,
    val status: String = "pending",
    val qrCode: String = "",
    val qrCodeBase64: String = "",
    val ticketUrl: String = ""
)

@Serializable
private data class CreatePixApiResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val code: String? = null,
    val payment: PixPaymentDto? = null
)

@Serializable
private data class PixStatusApiResponse(
    val ok: Boolean = false,
    val status: String = "pending",
    val approved: Boolean = false,
    val email: String = "",
    val hasAccount: Boolean = false,
    val error: String? = null
)

@Serializable
private data class AuthUserDto(
    val id: String = "",
    val email: String = "",
    val name: String = "",
    val subscriptionActive: Boolean = false,
    val isTrial: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0
)

@Serializable
private data class AuthApiResponse(
    val ok: Boolean = false,
    val code: String? = null,
    val error: String? = null,
    val token: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Long? = null,
    val boundTrialEmail: String? = null,
    val isTrialExpired: Boolean = false,
    val user: AuthUserDto? = null
)

@Singleton
class CineAuthClient @Inject constructor(
    baseHttpClient: OkHttpClient
) {
    private val http: OkHttpClient = baseHttpClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _planInfo = MutableStateFlow(CinePlanInfo())
    val planInfo: StateFlow<CinePlanInfo> = _planInfo.asStateFlow()

    fun currentFormattedPrice(): String = _planInfo.value.formattedPrice

    private data class RawHttpResponse(val status: Int, val body: String)

    private suspend fun executeRequest(
        method: String,
        url: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap()
    ): RawHttpResponse = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        when (method.uppercase()) {
            "POST" -> reqBuilder.post((body ?: "{}").toRequestBody(jsonMediaType))
            "PUT" -> reqBuilder.put((body ?: "{}").toRequestBody(jsonMediaType))
            else -> reqBuilder.get()
        }
        http.newCall(reqBuilder.build()).execute().use { resp ->
            RawHttpResponse(resp.code, resp.body?.string().orEmpty())
        }
    }

    suspend fun refreshPlanInfo(): Result<CinePlanInfo> = runCatching {
        val resp = executeRequest("GET", "${CineBackendConfig.baseUrl}/api/health")
        val parsed = json.decodeFromString<HealthApiResponse>(resp.body)
        val plan = parsed.plan
        val amount = plan?.amount
        if (resp.status in 200..299 && amount != null && amount > 0.0) {
            val formatted = plan.formattedAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(amount)
            val updated = CinePlanInfo(
                id = plan.id?.trim()?.takeIf { it.isNotBlank() } ?: _planInfo.value.id,
                amount = amount,
                formattedPrice = formatted
            )
            _planInfo.value = updated
            updated
        } else {
            _planInfo.value
        }
    }

    suspend fun checkEmail(email: String, paymentId: String? = null): Result<CheckEmailResult> = runCatching {
        val normalized = email.trim().lowercase()
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val payload = buildJsonObject {
            put("email", normalized)
            paymentId?.trim()?.takeIf { it.isNotBlank() }?.let { put("paymentId", it) }
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/auth/check-email", payload)
        val parsed = json.decodeFromString<CheckEmailApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) {
            throw CineAuthException(null, parsed.error ?: "Falha ao verificar pagamento do Gmail.")
        }
        val resolvedEmail = parsed.email.ifBlank { normalized }
        val boundEmail = parsed.boundTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: resolvedEmail.takeIf { parsed.isTrial || parsed.isTrialExpired }
        if (boundEmail != null) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = boundEmail,
                    isTrialExpired = parsed.isTrialExpired && !parsed.isPaid,
                    trialExpiresAtEpochMs = parsed.trialExpiresAtMs,
                    trialDaysRemaining = parsed.trialDaysRemaining,
                    isPaidUpgraded = parsed.isPaid && boundEmail == resolvedEmail
                )
            )
        } else if (parsed.isPaid && resolvedEmail.isNotBlank()) {
            CineSessionPersistence.markDeviceTrialPaid(resolvedEmail)
        }
        CheckEmailResult(
            email = resolvedEmail,
            entitlementActive = parsed.entitlementActive,
            hasAccount = parsed.hasAccount,
            isPaid = parsed.isPaid,
            isTrial = parsed.isTrial,
            isTrialExpired = parsed.isTrialExpired,
            trialExpiresAt = parsed.trialExpiresAt,
            trialExpiresAtMs = parsed.trialExpiresAtMs,
            trialDaysRemaining = parsed.trialDaysRemaining,
            boundTrialEmail = boundEmail
        )
    }

    suspend fun checkDeviceTrialStatus(): Result<CheckEmailResult?> = runCatching {
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        if (deviceId.isBlank()) return@runCatching null
        val payload = buildJsonObject {
            put("email", "")
            put("deviceId", deviceId)
        }.toString()
        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/auth/check-email", payload)
        val parsed = json.decodeFromString<CheckEmailApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) return@runCatching null
        val boundEmail = parsed.boundTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: parsed.email.trim().lowercase().takeIf { it.isNotBlank() }
            ?: return@runCatching null

        CineSessionPersistence.saveDeviceTrialLock(
            PersistedDeviceTrialLock(
                boundTrialEmail = boundEmail,
                isTrialExpired = parsed.isTrialExpired && !parsed.isPaid,
                trialExpiresAtEpochMs = parsed.trialExpiresAtMs,
                trialDaysRemaining = parsed.trialDaysRemaining,
                isPaidUpgraded = parsed.isPaid
            )
        )
        CheckEmailResult(
            email = boundEmail,
            entitlementActive = parsed.entitlementActive,
            hasAccount = parsed.hasAccount,
            isPaid = parsed.isPaid,
            isTrial = parsed.isTrial,
            isTrialExpired = parsed.isTrialExpired,
            trialExpiresAt = parsed.trialExpiresAt,
            trialExpiresAtMs = parsed.trialExpiresAtMs,
            trialDaysRemaining = parsed.trialDaysRemaining,
            boundTrialEmail = boundEmail
        )
    }

    suspend fun checkSessionStatus(sessionId: String): Result<SessionStatusResult> = runCatching {
        val encoded = URLEncoder.encode(sessionId.trim(), "UTF-8")
        val resp = executeRequest("GET", "${CineBackendConfig.baseUrl}/api/pix/session-status?sessionId=$encoded")
        if (resp.status in setOf(404, 405, 501)) {
            return@runCatching SessionStatusResult(
                approved = false,
                email = "",
                hasAccount = false,
                endpointUnavailable = true
            )
        }
        val parsed = json.decodeFromString<SessionStatusApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) {
            throw CineAuthException(null, parsed.error ?: "Não foi possível consultar o pagamento.")
        }
        SessionStatusResult(
            approved = parsed.approved,
            email = parsed.email.trim().lowercase(),
            hasAccount = parsed.hasAccount,
            paymentId = parsed.paymentId?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    suspend fun createPixPayment(
        name: String,
        email: String,
        phone: String,
        sessionId: String? = null,
        lockedTrialEmail: String? = null
    ): Result<CinePixPaymentResult> = runCatching {
        val payload = buildJsonObject {
            put("name", name.trim())
            put("email", email.trim().lowercase())
            put("phone", phone.trim())
            sessionId?.trim()?.takeIf { it.isNotBlank() }?.let { put("sessionId", it) }
            lockedTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { put("lockedTrialEmail", it) }
        }.toString()
        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/pix/create", payload)
        val parsed = json.decodeFromString<CreatePixApiResponse>(resp.body)
        val p = parsed.payment
        if (resp.status !in 200..299 || !parsed.ok || p == null) {
            throw CineAuthException(parsed.code, parsed.error ?: "Erro ao gerar cobrança PIX no Mercado Pago.")
        }
        CinePixPaymentResult(
            paymentId = p.paymentId.ifBlank { p.mpPaymentId },
            email = p.email.trim().lowercase(),
            name = p.name,
            amount = p.amount,
            status = p.status,
            qrCode = p.qrCode,
            qrCodeBase64 = p.qrCodeBase64,
            ticketUrl = p.ticketUrl
        )
    }

    suspend fun checkPixStatus(paymentId: String, email: String): Result<CinePixStatusResult> = runCatching {
        val encId = URLEncoder.encode(paymentId.trim(), "UTF-8")
        val encEmail = URLEncoder.encode(email.trim().lowercase(), "UTF-8")
        val resp = executeRequest("GET", "${CineBackendConfig.baseUrl}/api/pix/status?paymentId=$encId&email=$encEmail")
        val parsed = json.decodeFromString<PixStatusApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) {
            throw CineAuthException(null, parsed.error ?: "Falha ao verificar status do PIX.")
        }
        CinePixStatusResult(
            approved = parsed.approved,
            status = parsed.status,
            email = parsed.email.trim().lowercase().ifBlank { email.trim().lowercase() },
            hasAccount = parsed.hasAccount
        )
    }

    private fun parseAuthSuccess(
        rawBody: String,
        statusCode: Int,
        fallbackEmail: String,
        defaultError: String
    ): CineAuthSuccess {
        val parsed = json.decodeFromString<AuthApiResponse>(rawBody)
        val boundEmail = parsed.boundTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val expiredTrial = parsed.isTrialExpired || parsed.code == "TRIAL_EXPIRED"
        if (boundEmail != null) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = boundEmail,
                    isTrialExpired = expiredTrial
                )
            )
        }
        if (statusCode !in 200..299 || !parsed.ok || parsed.token.isNullOrBlank() || parsed.user == null) {
            throw CineAuthException(
                code = parsed.code,
                message = parsed.error ?: defaultError,
                boundTrialEmail = boundEmail,
                isTrialExpired = expiredTrial
            )
        }
        if (!parsed.user.subscriptionActive) {
            throw CineAuthException(
                code = if (expiredTrial) "TRIAL_EXPIRED" else "PAYMENT_REQUIRED",
                message = parsed.error
                    ?: "Acesso negado: Este Gmail não possui pagamento de ${currentFormattedPrice()} aprovado.",
                boundTrialEmail = boundEmail,
                isTrialExpired = expiredTrial
            )
        }
        val resolvedEmail = parsed.user.email.ifBlank { fallbackEmail }.trim().lowercase()
        if (parsed.user.isTrial) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = resolvedEmail,
                    isTrialExpired = false,
                    trialExpiresAtEpochMs = parsed.user.trialExpiresAtMs,
                    trialDaysRemaining = parsed.user.trialDaysRemaining,
                    isPaidUpgraded = false
                )
            )
        } else {
            CineSessionPersistence.markDeviceTrialPaid(resolvedEmail)
        }
        return CineAuthSuccess(
            token = parsed.token,
            refreshToken = parsed.refreshToken?.takeIf { it.isNotBlank() },
            expiresIn = parsed.expiresIn ?: 3600L,
            user = CineAuthUser(
                id = parsed.user.id,
                email = resolvedEmail,
                name = parsed.user.name,
                subscriptionActive = parsed.user.subscriptionActive,
                isTrial = parsed.user.isTrial,
                trialExpiresAt = parsed.user.trialExpiresAt,
                trialExpiresAtMs = parsed.user.trialExpiresAtMs,
                trialDaysRemaining = parsed.user.trialDaysRemaining
            )
        )
    }

    suspend fun register(
        email: String,
        password: String,
        isTrial: Boolean = false
    ): Result<CineAuthSuccess> = runCatching {
        val normalized = email.trim().lowercase()
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val payload = buildJsonObject {
            put("email", normalized)
            put("password", password)
            put("isTrial", isTrial)
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/auth/register", payload)
        parseAuthSuccess(
            rawBody = resp.body,
            statusCode = resp.status,
            fallbackEmail = normalized,
            defaultError = if (isTrial) {
                "Não foi possível ativar o teste grátis de 20 dias nesta TV."
            } else {
                "Não foi possível criar sua conta. Verifique se o PIX foi aprovado."
            }
        )
    }

    suspend fun login(email: String, password: String): Result<CineAuthSuccess> = runCatching {
        val normalized = email.trim().lowercase()
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val payload = buildJsonObject {
            put("email", normalized)
            put("password", password)
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/auth/login", payload)
        parseAuthSuccess(
            rawBody = resp.body,
            statusCode = resp.status,
            fallbackEmail = normalized,
            defaultError = "Gmail ou senha incorretos ou pagamento não encontrado."
        )
    }

    suspend fun refreshSupabaseToken(refreshToken: String): Result<SupabaseAuthSessionDto> = runCatching {
        val token = refreshToken.trim()
        require(token.isNotBlank()) { "Refresh token vazio" }
        val payload = buildJsonObject {
            put("refresh_token", token)
        }.toString()
        val resp = executeRequest(
            method = "POST",
            url = "${CineBackendConfig.supabaseUrl}/auth/v1/token?grant_type=refresh_token",
            body = payload,
            headers = mapOf("apikey" to CineBackendConfig.supabaseAnonKey)
        )
        val parsed = json.decodeFromString<SupabaseAuthSessionDto>(resp.body)
        if (resp.status !in 200..299 || parsed.access_token.isBlank()) {
            throw CineAuthException("SESSION_REFRESH_FAILED", "Falha ao renovar sessão (${resp.status})")
        }
        parsed
    }

    suspend fun fetchSupabaseUser(accessToken: String): Result<SupabaseAuthUserDto> = runCatching {
        val token = accessToken.trim()
        require(token.isNotBlank()) { "Access token vazio" }
        val resp = executeRequest(
            method = "GET",
            url = "${CineBackendConfig.supabaseUrl}/auth/v1/user",
            headers = mapOf(
                "apikey" to CineBackendConfig.supabaseAnonKey,
                "Authorization" to "Bearer $token"
            )
        )
        if (resp.status !in 200..299) {
            throw CineAuthException(
                code = if (resp.status == 401 || resp.status == 403) "SESSION_UNAUTHORIZED" else null,
                message = "HTTP ${resp.status}"
            )
        }
        json.decodeFromString<SupabaseAuthUserDto>(resp.body)
    }

    suspend fun saveSupabaseProfilesMetadata(
        accessToken: String,
        profilesArray: JsonArray
    ): Result<JsonArray?> = runCatching {
        val token = accessToken.trim()
        require(token.isNotBlank()) { "Access token vazio" }
        val body = buildJsonObject {
            put(
                "data",
                buildJsonObject {
                    put("cine_profiles", profilesArray)
                }
            )
        }.toString()
        val resp = executeRequest(
            method = "PUT",
            url = "${CineBackendConfig.supabaseUrl}/auth/v1/user",
            body = body,
            headers = mapOf(
                "apikey" to CineBackendConfig.supabaseAnonKey,
                "Authorization" to "Bearer $token"
            )
        )
        if (resp.status !in 200..299) {
            throw CineAuthException(
                code = if (resp.status == 401 || resp.status == 403) "SESSION_UNAUTHORIZED" else null,
                message = "HTTP ${resp.status}"
            )
        }
        val user = json.decodeFromString<SupabaseAuthUserDto>(resp.body)
        user.user_metadata?.get("cine_profiles") as? JsonArray
    }
}

fun formatBrl(amount: Double): String {
    val totalCents = (amount * 100.0).roundToInt()
    val sign = if (totalCents < 0) "-" else ""
    val absCents = abs(totalCents)
    val reais = absCents / 100
    val centavos = absCents % 100
    return "${sign}R$ $reais,${centavos.toString().padStart(2, '0')}"
}
