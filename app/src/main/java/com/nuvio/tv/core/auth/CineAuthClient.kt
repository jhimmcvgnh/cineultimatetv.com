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

enum class CineCheckoutPlanType(
    val id: String,
    val displayName: String,
    val defaultAmount: Double,
    val durationMonths: Int?,
    val supportsReferralDiscount: Boolean
) {
    SUBSCRIPTION_2M(
        id = "plano_assinatura_2m",
        displayName = "Assinatura 2 Meses",
        defaultAmount = 29.99,
        durationMonths = 2,
        supportsReferralDiscount = false
    ),
    LIFETIME(
        id = "plano_unico_100",
        displayName = "Plano Vitalício",
        defaultAmount = 100.0,
        durationMonths = null,
        supportsReferralDiscount = true
    )
}

data class CineUpsellInfo(
    val enabled: Boolean = false,
    val id: String = "pack_vip_extra",
    val name: String = "Pacote VIP & Extras Cine Ultimate",
    val badge: String = "OFERTA OPCIONAL NO PIX",
    val description: String = "Desbloqueie recursos extras VIP e vantagens exclusivas na sua conta.",
    val amount: Double = 19.90,
    val formattedAmount: String = "R$ 19,90"
)

data class CinePlanInfo(
    val id: String = "plano_unico_100",
    val name: String = "Plano Acesso Completo Cine Ultimate",
    val amount: Double = 100.0,
    val formattedPrice: String = "R$ 100,00",
    val discountedAmount: Double = 50.0,
    val formattedDiscountedPrice: String = "R$ 50,00",
    val discountPercent: Int = 50,
    val standardMaxProfiles: Int = 4,
    val vipMaxProfiles: Int = 8,
    val upsell: CineUpsellInfo = CineUpsellInfo()
) {
    val upsellEnabled: Boolean get() = upsell.enabled
}

data class CineReferralQuote(
    val anchorAmount: Double = 100.0,
    val formattedAnchorAmount: String = "R$ 100,00",
    val baseAmount: Double = 100.0,
    val formattedBaseAmount: String = "R$ 100,00",
    val discountPercent: Int = 0,
    val hasDiscount: Boolean = false,
    val appliedCode: String? = null,
    val upsellSelected: Boolean = false,
    val upsellIncludedFree: Boolean = false,
    val upsellId: String? = null,
    val upsellAmount: Double = 0.0,
    val formattedUpsellAmount: String = "R$ 0,00",
    val totalAmount: Double = 100.0,
    val formattedTotalAmount: String = "R$ 100,00"
)

data class ReferralValidationResult(
    val code: String,
    val discountPercent: Int = 50,
    val message: String? = null,
    val ownerEmail: String? = null,
    val quote: CineReferralQuote? = null
)

data class ReferralApplyResult(
    val code: String?,
    val message: String? = null,
    val discountPercent: Int = 50,
    val hasDiscount: Boolean = true,
    val vipUnlocked: Boolean = true,
    val upsellUnlocked: Boolean = true,
    val maxProfiles: Int = 8,
    val effectiveAmount: Double = 50.0,
    val formattedEffectiveAmount: String = "R$ 50,00",
    val user: CineAuthUser? = null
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
    val boundTrialEmail: String? = null,
    val referralCode: String? = null,
    val referredByCode: String? = null,
    val referralUsesCount: Int = 0,
    val discountPercent: Int = 0,
    val hasDiscount: Boolean = false,
    val vipUnlocked: Boolean = false,
    val upsellUnlocked: Boolean = false,
    val maxProfiles: Int = 4,
    val effectiveAmount: Double = 100.0,
    val formattedEffectiveAmount: String = "R$ 100,00"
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
    val ticketUrl: String = "",
    val referralCode: String? = null,
    val upsellSelected: Boolean = false,
    val upsellIncludedFree: Boolean = false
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
    val planId: String = "plano_unico_100",
    val isTrial: Boolean = false,
    val isTrialExpired: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val referralCode: String? = null,
    val referredByCode: String? = null,
    val referralUsesCount: Int = 0,
    val discountPercent: Int = 0,
    val hasDiscount: Boolean = false,
    val vipUnlocked: Boolean = false,
    val upsellUnlocked: Boolean = false,
    val maxProfiles: Int = 4,
    val effectiveAmount: Double = 100.0,
    val formattedEffectiveAmount: String = "R$ 100,00"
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
    val referralCode: String? = null,
    val referredByCode: String? = null,
    val referralUsesCount: Int = 0,
    val discountPercent: Int = 0,
    val hasDiscount: Boolean = false,
    val vipUnlocked: Boolean = false,
    val upsellUnlocked: Boolean = false,
    val maxProfiles: Int? = null,
    val effectiveAmount: Double? = null,
    val formattedEffectiveAmount: String? = null,
    val error: String? = null
)

@Serializable
private data class HealthUpsellDto(
    val enabled: Boolean? = null,
    val id: String? = null,
    val name: String? = null,
    val badge: String? = null,
    val description: String? = null,
    val amount: Double? = null,
    val formattedAmount: String? = null
)

@Serializable
private data class HealthPlanDto(
    val id: String? = null,
    val name: String? = null,
    val amount: Double? = null,
    val formattedAmount: String? = null,
    val discountedAmount: Double? = null,
    val formattedDiscountedAmount: String? = null,
    val discountPercent: Int? = null,
    val standardMaxProfiles: Int? = null,
    val vipMaxProfiles: Int? = null,
    val upsell: HealthUpsellDto? = null
)

@Serializable
private data class HealthApiResponse(
    val status: String? = null,
    val ok: Boolean? = null,
    val plan: HealthPlanDto? = null,
    val upsell: HealthUpsellDto? = null
)

@Serializable
private data class QuoteDto(
    val ok: Boolean? = null,
    val anchorAmount: Double? = null,
    val formattedAnchorAmount: String? = null,
    val baseAmount: Double? = null,
    val formattedBaseAmount: String? = null,
    val discountPercent: Int? = null,
    val hasDiscount: Boolean? = null,
    val appliedCode: String? = null,
    val upsellSelected: Boolean? = null,
    val upsellIncludedFree: Boolean? = null,
    val upsellId: String? = null,
    val upsellAmount: Double? = null,
    val formattedUpsellAmount: String? = null,
    val totalAmount: Double? = null,
    val formattedTotalAmount: String? = null
)

@Serializable
private data class ReferralMetaDto(
    val code: String? = null,
    val ownerEmail: String? = null,
    val discountPercent: Int? = null
)

@Serializable
private data class ReferralQuoteApiResponse(
    val ok: Boolean = false,
    val code: String? = null,
    val error: String? = null,
    val plan: HealthPlanDto? = null,
    val upsell: HealthUpsellDto? = null,
    val quote: QuoteDto? = null,
    val referral: ReferralMetaDto? = null
)

@Serializable
private data class ReferralValidateApiResponse(
    val ok: Boolean = false,
    val valid: Boolean? = null,
    val code: String? = null,
    val referralCode: String? = null,
    val discountPercent: Int? = null,
    val message: String? = null,
    val error: String? = null,
    val ownerEmail: String? = null,
    val referral: ReferralMetaDto? = null,
    val quote: QuoteDto? = null,
    val plan: HealthPlanDto? = null,
    val upsell: HealthUpsellDto? = null
)

@Serializable
private data class ReferralApplyApiResponse(
    val ok: Boolean = false,
    val code: String? = null,
    val appliedCode: String? = null,
    val referralCode: String? = null,
    val referredByCode: String? = null,
    val message: String? = null,
    val error: String? = null,
    val discountPercent: Int? = null,
    val hasDiscount: Boolean? = null,
    val vipUnlocked: Boolean? = null,
    val upsellUnlocked: Boolean? = null,
    val maxProfiles: Int? = null,
    val effectiveAmount: Double? = null,
    val formattedEffectiveAmount: String? = null,
    val user: AuthUserDto? = null,
    val referral: ReferralMetaDto? = null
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
    val amount: Double = 100.0,
    val status: String = "pending",
    val qrCode: String = "",
    val qrCodeBase64: String = "",
    val ticketUrl: String = "",
    val referralCode: String? = null,
    val appliedCode: String? = null,
    val upsellSelected: Boolean = false,
    val upsellIncludedFree: Boolean = false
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
    val planId: String? = null,
    val isTrial: Boolean = false,
    val isTrialExpired: Boolean = false,
    val trialExpiresAt: String? = null,
    val trialExpiresAtMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val referralCode: String? = null,
    val referredByCode: String? = null,
    val referralUsesCount: Int = 0,
    val discountPercent: Int = 0,
    val hasDiscount: Boolean = false,
    val vipUnlocked: Boolean = false,
    val upsellUnlocked: Boolean = false,
    val maxProfiles: Int? = null,
    val effectiveAmount: Double? = null,
    val formattedEffectiveAmount: String? = null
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

    private fun parseAndUpdatePlanInfo(
        planDto: HealthPlanDto?,
        upsellDto: HealthUpsellDto?,
        fallback: CinePlanInfo = _planInfo.value
    ): CinePlanInfo {
        val rawAmount = planDto?.amount?.takeIf { it > 0.0 } ?: fallback.amount
        val rawDiscountPercent = (planDto?.discountPercent ?: fallback.discountPercent).coerceIn(0, 95)
        val rawDiscounted = planDto?.discountedAmount?.takeIf { it > 0.0 }
            ?: (rawAmount * (1.0 - rawDiscountPercent / 100.0)).takeIf { it > 0.0 }
            ?: fallback.discountedAmount
        val resolvedUpsellDto = upsellDto ?: planDto?.upsell
        val upsellAmount = resolvedUpsellDto?.amount?.takeIf { it >= 0.0 } ?: fallback.upsell.amount
        val updatedUpsell = if (resolvedUpsellDto != null) {
            CineUpsellInfo(
                enabled = resolvedUpsellDto.enabled ?: false,
                id = resolvedUpsellDto.id?.trim()?.takeIf { it.isNotBlank() } ?: fallback.upsell.id,
                name = resolvedUpsellDto.name?.trim()?.takeIf { it.isNotBlank() } ?: fallback.upsell.name,
                badge = resolvedUpsellDto.badge?.trim()?.takeIf { it.isNotBlank() } ?: fallback.upsell.badge,
                description = resolvedUpsellDto.description?.trim()?.takeIf { it.isNotBlank() } ?: fallback.upsell.description,
                amount = upsellAmount,
                formattedAmount = resolvedUpsellDto.formattedAmount?.trim()?.takeIf { it.isNotBlank() }
                    ?: formatBrl(upsellAmount)
            )
        } else {
            fallback.upsell
        }
        return CinePlanInfo(
            id = planDto?.id?.trim()?.takeIf { it.isNotBlank() } ?: fallback.id,
            name = planDto?.name?.trim()?.takeIf { it.isNotBlank() } ?: fallback.name,
            amount = rawAmount,
            formattedPrice = planDto?.formattedAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(rawAmount),
            discountedAmount = rawDiscounted,
            formattedDiscountedPrice = planDto?.formattedDiscountedAmount?.trim()?.takeIf { it.isNotBlank() }
                ?: formatBrl(rawDiscounted),
            discountPercent = rawDiscountPercent,
            standardMaxProfiles = planDto?.standardMaxProfiles?.takeIf { it > 0 } ?: fallback.standardMaxProfiles,
            vipMaxProfiles = planDto?.vipMaxProfiles?.takeIf { it > 0 } ?: fallback.vipMaxProfiles,
            upsell = updatedUpsell
        ).also { _planInfo.value = it }
    }

    internal fun parseHealthResponse(rawBody: String, fallback: CinePlanInfo = _planInfo.value): CinePlanInfo {
        val parsed = json.decodeFromString<HealthApiResponse>(rawBody)
        return parseAndUpdatePlanInfo(parsed.plan, parsed.upsell, fallback)
    }

    private fun parseQuote(dto: QuoteDto?, fallbackPlan: CinePlanInfo = _planInfo.value): CineReferralQuote {
        val anchor = dto?.anchorAmount?.takeIf { it > 0.0 } ?: fallbackPlan.amount
        val base = dto?.baseAmount?.takeIf { it > 0.0 } ?: fallbackPlan.amount
        val hasDiscount = dto?.hasDiscount ?: false
        val upsellSelected = dto?.upsellSelected ?: false
        val upsellFree = dto?.upsellIncludedFree ?: false
        val upsellAmt = dto?.upsellAmount?.takeIf { it >= 0.0 } ?: if (upsellSelected && !upsellFree && fallbackPlan.upsellEnabled) fallbackPlan.upsell.amount else 0.0
        val total = dto?.totalAmount?.takeIf { it >= 0.0 } ?: (base + upsellAmt)
        return CineReferralQuote(
            anchorAmount = anchor,
            formattedAnchorAmount = dto?.formattedAnchorAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(anchor),
            baseAmount = base,
            formattedBaseAmount = dto?.formattedBaseAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(base),
            discountPercent = dto?.discountPercent ?: if (hasDiscount) fallbackPlan.discountPercent else 0,
            hasDiscount = hasDiscount,
            appliedCode = dto?.appliedCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            upsellSelected = upsellSelected,
            upsellIncludedFree = upsellFree,
            upsellId = dto?.upsellId?.trim()?.takeIf { it.isNotBlank() },
            upsellAmount = upsellAmt,
            formattedUpsellAmount = dto?.formattedUpsellAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(upsellAmt),
            totalAmount = total,
            formattedTotalAmount = dto?.formattedTotalAmount?.trim()?.takeIf { it.isNotBlank() } ?: formatBrl(total)
        )
    }

    private fun AuthUserDto.toDomain(fallbackEmail: String = ""): CineAuthUser {
        val currentPlan = _planInfo.value
        val resolvedEmail = email.ifBlank { fallbackEmail }.trim().lowercase()
        val resolvedDiscount = hasDiscount || !referredByCode.isNullOrBlank() || discountPercent > 0
        val resolvedEffectiveAmt = effectiveAmount?.takeIf { it > 0.0 }
            ?: if (resolvedDiscount) currentPlan.discountedAmount else currentPlan.amount
        return CineAuthUser(
            id = id,
            email = resolvedEmail,
            name = name,
            subscriptionActive = subscriptionActive,
            planId = planId?.takeIf { it.isNotBlank() } ?: currentPlan.id,
            isTrial = isTrial,
            isTrialExpired = isTrialExpired,
            trialExpiresAt = trialExpiresAt,
            trialExpiresAtMs = trialExpiresAtMs,
            trialDaysRemaining = trialDaysRemaining,
            referralCode = referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            referredByCode = referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            referralUsesCount = referralUsesCount.coerceAtLeast(0),
            discountPercent = if (discountPercent > 0) discountPercent else if (resolvedDiscount) currentPlan.discountPercent else 0,
            hasDiscount = resolvedDiscount,
            vipUnlocked = vipUnlocked,
            upsellUnlocked = upsellUnlocked,
            maxProfiles = resolveHostMaxProfiles(maxProfiles, vipUnlocked),
            effectiveAmount = resolvedEffectiveAmt,
            formattedEffectiveAmount = formattedEffectiveAmount?.trim()?.takeIf { it.isNotBlank() }
                ?: formatBrl(resolvedEffectiveAmt)
        )
    }

    suspend fun refreshPlanInfo(): Result<CinePlanInfo> = runCatching {
        val resp = executeRequest("GET", "${CineBackendConfig.baseUrl}/api/health")
        if (resp.status in 200..299 && resp.body.isNotBlank()) {
            parseHealthResponse(resp.body)
        } else {
            _planInfo.value
        }
    }

    suspend fun fetchReferralQuote(
        referralCode: String? = null,
        upsellSelected: Boolean = false,
        email: String? = null
    ): Result<CineReferralQuote> = runCatching {
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val cleanCode = referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val payload = buildJsonObject {
            cleanCode?.let { put("referralCode", it) }
            put("upsellSelected", upsellSelected)
            cleanEmail?.let { put("email", it) }
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/referral/quote", payload)
        val parsed = json.decodeFromString<ReferralQuoteApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) {
            throw CineAuthException(parsed.code, parsed.error ?: "Não foi possível calcular o valor agora.")
        }
        val plan = parseAndUpdatePlanInfo(parsed.plan, parsed.upsell)
        parseQuote(parsed.quote, plan)
    }

    suspend fun validateReferralCode(
        code: String,
        email: String? = null
    ): Result<ReferralValidationResult> = runCatching {
        val normalizedCode = code.trim().uppercase()
        if (normalizedCode.length < 3) {
            throw CineAuthException("INVALID_REFERRAL_CODE", "Informe um código de indicação válido.")
        }
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        val payload = buildJsonObject {
            put("code", normalizedCode)
            cleanEmail?.let { put("email", it) }
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/referral/validate", payload)
        val parsed = json.decodeFromString<ReferralValidateApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok || parsed.valid == false) {
            throw CineAuthException(parsed.code, parsed.error ?: "Código de indicação inválido ou indisponível.")
        }
        val plan = if (parsed.plan != null || parsed.upsell != null) {
            parseAndUpdatePlanInfo(parsed.plan, parsed.upsell)
        } else {
            _planInfo.value
        }
        val resolvedCode = parsed.quote?.appliedCode?.takeIf { it.isNotBlank() }
            ?: parsed.referral?.code?.takeIf { it.isNotBlank() }
            ?: parsed.referralCode?.takeIf { it.isNotBlank() }
            ?: normalizedCode
        val resolvedQuote = parsed.quote?.let { parseQuote(it, plan) }
        val resolvedDiscount = parsed.quote?.discountPercent
            ?: parsed.referral?.discountPercent
            ?: parsed.discountPercent
            ?: plan.discountPercent
        ReferralValidationResult(
            code = resolvedCode.trim().uppercase(),
            discountPercent = resolvedDiscount.coerceIn(1, 95),
            message = parsed.message?.trim()?.takeIf { it.isNotBlank() },
            ownerEmail = (parsed.ownerEmail ?: parsed.referral?.ownerEmail)?.trim()?.lowercase(),
            quote = resolvedQuote
        )
    }

    suspend fun applyReferralCode(
        email: String,
        code: String
    ): Result<ReferralApplyResult> = runCatching {
        val cleanEmail = email.trim().lowercase()
        val normalizedCode = code.trim().uppercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            throw CineAuthException("EMAIL_REQUIRED", "Gmail da conta inválido.")
        }
        if (normalizedCode.length < 3) {
            throw CineAuthException("INVALID_REFERRAL_CODE", "Informe um código de indicação válido.")
        }
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val payload = buildJsonObject {
            put("email", cleanEmail)
            put("code", normalizedCode)
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/referral/apply", payload)
        val parsed = json.decodeFromString<ReferralApplyApiResponse>(resp.body)
        if (resp.status !in 200..299 || !parsed.ok) {
            throw CineAuthException(parsed.code, parsed.error ?: "Não foi possível aplicar este código de indicação.")
        }
        val plan = _planInfo.value
        val user = parsed.user?.toDomain(cleanEmail)
        val resolvedCode = (user?.referredByCode
            ?: parsed.referredByCode
            ?: parsed.appliedCode
            ?: parsed.referralCode
            ?: parsed.referral?.code
            ?: normalizedCode).trim().uppercase()
        val vip = user?.vipUnlocked ?: parsed.vipUnlocked ?: true
        val upsell = user?.upsellUnlocked ?: parsed.upsellUnlocked ?: true
        val hasDisc = user?.hasDiscount ?: parsed.hasDiscount ?: true
        val discPct = (user?.discountPercent ?: parsed.discountPercent ?: plan.discountPercent).coerceIn(0, 95)
        val maxProf = user?.maxProfiles ?: resolveHostMaxProfiles(parsed.maxProfiles, vip)
        val effAmt = user?.effectiveAmount ?: parsed.effectiveAmount ?: if (hasDisc) plan.discountedAmount else plan.amount
        val fmtEff = user?.formattedEffectiveAmount
            ?: parsed.formattedEffectiveAmount?.trim()?.takeIf { it.isNotBlank() }
            ?: formatBrl(effAmt)

        ReferralApplyResult(
            code = resolvedCode,
            message = parsed.message?.trim()?.takeIf { it.isNotBlank() },
            discountPercent = discPct,
            hasDiscount = hasDisc,
            vipUnlocked = vip,
            upsellUnlocked = upsell,
            maxProfiles = maxProf,
            effectiveAmount = effAmt,
            formattedEffectiveAmount = fmtEff,
            user = user
        )
    }

    suspend fun fetchMe(accessToken: String): Result<CineAuthUser> = runCatching {
        val token = accessToken.trim()
        require(token.isNotBlank()) { "Token ausente" }
        val resp = executeRequest(
            method = "GET",
            url = "${CineBackendConfig.baseUrl}/api/auth/me",
            headers = mapOf("Authorization" to "Bearer $token")
        )
        val parsed = json.decodeFromString<AuthApiResponse>(resp.body)
        if (resp.status == 401 || resp.status == 403) {
            throw CineAuthException(
                code = parsed.code ?: "SESSION_UNAUTHORIZED",
                message = parsed.error ?: "HTTP ${resp.status}"
            )
        }
        val u = parsed.user
        if (resp.status !in 200..299 || !parsed.ok || u == null) {
            throw CineAuthException(parsed.code, parsed.error ?: "Falha ao consultar dados da conta.")
        }
        u.toDomain()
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
        val plan = _planInfo.value
        val resolvedEmail = parsed.email.ifBlank { normalized }
        val boundEmail = parsed.boundTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: resolvedEmail.takeIf { parsed.isTrial || parsed.isTrialExpired }
        val resolvedRefBy = parsed.referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val resolvedHasDiscount = parsed.hasDiscount || resolvedRefBy != null || parsed.discountPercent > 0
        val resolvedEffectiveAmt = parsed.effectiveAmount?.takeIf { it > 0.0 }
            ?: if (resolvedHasDiscount) plan.discountedAmount else plan.amount
        val resolvedFormattedEff = parsed.formattedEffectiveAmount?.trim()?.takeIf { it.isNotBlank() }
            ?: formatBrl(resolvedEffectiveAmt)
        val resolvedMaxProfiles = resolveHostMaxProfiles(parsed.maxProfiles, parsed.vipUnlocked)

        if (boundEmail != null) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = boundEmail,
                    isTrialExpired = parsed.isTrialExpired && !parsed.isPaid,
                    trialExpiresAtEpochMs = parsed.trialExpiresAtMs,
                    trialDaysRemaining = parsed.trialDaysRemaining,
                    isPaidUpgraded = parsed.isPaid && boundEmail == resolvedEmail,
                    referredByCode = resolvedRefBy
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
            boundTrialEmail = boundEmail,
            referralCode = parsed.referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            referredByCode = resolvedRefBy,
            referralUsesCount = parsed.referralUsesCount.coerceAtLeast(0),
            discountPercent = if (parsed.discountPercent > 0) parsed.discountPercent else if (resolvedHasDiscount) plan.discountPercent else 0,
            hasDiscount = resolvedHasDiscount,
            vipUnlocked = parsed.vipUnlocked,
            upsellUnlocked = parsed.upsellUnlocked,
            maxProfiles = resolvedMaxProfiles,
            effectiveAmount = resolvedEffectiveAmt,
            formattedEffectiveAmount = resolvedFormattedEff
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
        val plan = _planInfo.value
        val resolvedRefBy = parsed.referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val resolvedHasDiscount = parsed.hasDiscount || resolvedRefBy != null || parsed.discountPercent > 0
        val resolvedEffectiveAmt = parsed.effectiveAmount?.takeIf { it > 0.0 }
            ?: if (resolvedHasDiscount) plan.discountedAmount else plan.amount
        val resolvedFormattedEff = parsed.formattedEffectiveAmount?.trim()?.takeIf { it.isNotBlank() }
            ?: formatBrl(resolvedEffectiveAmt)
        val resolvedMaxProfiles = resolveHostMaxProfiles(parsed.maxProfiles, parsed.vipUnlocked)

        CineSessionPersistence.saveDeviceTrialLock(
            PersistedDeviceTrialLock(
                boundTrialEmail = boundEmail,
                isTrialExpired = parsed.isTrialExpired && !parsed.isPaid,
                trialExpiresAtEpochMs = parsed.trialExpiresAtMs,
                trialDaysRemaining = parsed.trialDaysRemaining,
                isPaidUpgraded = parsed.isPaid,
                referredByCode = resolvedRefBy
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
            boundTrialEmail = boundEmail,
            referralCode = parsed.referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            referredByCode = resolvedRefBy,
            referralUsesCount = parsed.referralUsesCount.coerceAtLeast(0),
            discountPercent = if (parsed.discountPercent > 0) parsed.discountPercent else if (resolvedHasDiscount) plan.discountPercent else 0,
            hasDiscount = resolvedHasDiscount,
            vipUnlocked = parsed.vipUnlocked,
            upsellUnlocked = parsed.upsellUnlocked,
            maxProfiles = resolvedMaxProfiles,
            effectiveAmount = resolvedEffectiveAmt,
            formattedEffectiveAmount = resolvedFormattedEff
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
        lockedTrialEmail: String? = null,
        referralCode: String? = null,
        upsellSelected: Boolean = false,
        planId: String = CineCheckoutPlanType.LIFETIME.id,
        planDurationMonths: Int? = null
    ): Result<CinePixPaymentResult> = runCatching {
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val isLifetimePlan = planId != CineCheckoutPlanType.SUBSCRIPTION_2M.id
        val cleanReferral = if (isLifetimePlan) {
            referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val payload = buildJsonObject {
            put("name", name.trim())
            put("email", email.trim().lowercase())
            put("phone", phone.trim())
            put("planId", planId)
            planDurationMonths?.let { put("durationMonths", it) }
            sessionId?.trim()?.takeIf { it.isNotBlank() }?.let { put("sessionId", it) }
            lockedTrialEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { put("lockedTrialEmail", it) }
            cleanReferral?.let { put("referralCode", it) }
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
            put("upsellSelected", upsellSelected)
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
            ticketUrl = p.ticketUrl,
            referralCode = (p.referralCode ?: p.appliedCode ?: cleanReferral)?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            upsellSelected = p.upsellSelected || upsellSelected,
            upsellIncludedFree = p.upsellIncludedFree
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
                    isTrialExpired = expiredTrial,
                    referredByCode = parsed.user?.referredByCode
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
        val domainUser = parsed.user.toDomain(fallbackEmail)
        if (domainUser.isTrial) {
            CineSessionPersistence.saveDeviceTrialLock(
                PersistedDeviceTrialLock(
                    boundTrialEmail = domainUser.email,
                    isTrialExpired = false,
                    trialExpiresAtEpochMs = domainUser.trialExpiresAtMs,
                    trialDaysRemaining = domainUser.trialDaysRemaining,
                    isPaidUpgraded = false,
                    referredByCode = domainUser.referredByCode
                )
            )
        } else {
            CineSessionPersistence.markDeviceTrialPaid(domainUser.email)
        }
        return CineAuthSuccess(
            token = parsed.token,
            refreshToken = parsed.refreshToken?.takeIf { it.isNotBlank() },
            expiresIn = parsed.expiresIn ?: 3600L,
            user = domainUser
        )
    }

    suspend fun register(
        email: String,
        password: String,
        isTrial: Boolean = false,
        referralCode: String? = null
    ): Result<CineAuthSuccess> = runCatching {
        val normalized = email.trim().lowercase()
        val deviceId = CineAuthStorage.loadDeviceFingerprint()
        val cleanReferral = referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val payload = buildJsonObject {
            put("email", normalized)
            put("password", password)
            put("isTrial", isTrial)
            cleanReferral?.let { put("referralCode", it) }
            if (deviceId.isNotBlank()) put("deviceId", deviceId)
        }.toString()

        val resp = executeRequest("POST", "${CineBackendConfig.baseUrl}/api/auth/register", payload)
        parseAuthSuccess(
            rawBody = resp.body,
            statusCode = resp.status,
            fallbackEmail = normalized,
            defaultError = if (isTrial) {
                "Não foi possível ativar o teste grátis de 30 dias nesta TV."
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
