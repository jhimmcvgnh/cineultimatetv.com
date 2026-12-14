package com.nuvio.tv.core.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SavedHostSession(
    val userId: String,
    val email: String,
    val accessToken: String = "",
    val refreshToken: String = "",
    val paidVerified: Boolean = true,
    val isTrial: Boolean = false,
    val trialExpiresAtEpochMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val planId: String = "plano_unico_100",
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
) {
    val hasReferralVipRewards: Boolean
        get() = vipUnlocked || hasDiscount || !referredByCode.isNullOrBlank() || referralUsesCount > 0

    val resolvedMaxProfiles: Int
        get() = resolveHostMaxProfiles(maxProfiles, hasReferralVipRewards)

    val resolvedMaxSimultaneousScreens: Int
        get() = if (hasReferralVipRewards) 4 else 2
}

fun resolveHostMaxProfiles(rawMaxProfiles: Int?, vipUnlocked: Boolean): Int {
    val defaultCap = if (vipUnlocked) 8 else 4
    val base = rawMaxProfiles?.takeIf { it > 0 } ?: defaultCap
    return if (vipUnlocked) base.coerceAtLeast(8).coerceAtMost(8) else base.coerceIn(1, 8)
}

@Serializable
data class PersistedPaymentState(
    val pendingCheckoutSessionId: String? = null,
    val confirmedPaidEmail: String? = null,
    val confirmedPaidHasAccount: Boolean = false,
    val confirmedPaymentId: String? = null,
    val verifiedPaidEmail: String? = null,
    val isSignUpMode: Boolean = true,
    val appliedReferralCode: String? = null,
    val upsellSelected: Boolean = false
)

@Serializable
data class PersistedDeviceTrialLock(
    val boundTrialEmail: String,
    val isTrialExpired: Boolean = false,
    val trialExpiresAtEpochMs: Long? = null,
    val trialDaysRemaining: Int = 0,
    val isPaidUpgraded: Boolean = false,
    val referredByCode: String? = null
)

object CineSessionPersistence {
    private const val KEY_HOST_SESSION = "cine_host_session_v1"
    private const val KEY_PAYMENT_STATE = "cine_pending_payment_v1"
    private const val KEY_ACCOUNT_JUST_CREATED = "cine_account_just_created_v1"
    private const val KEY_DEVICE_TRIAL_LOCK = "cine_device_trial_lock_v1"

    private val json = Json { ignoreUnknownKeys = true }

    private val _hostSessionFlow = MutableStateFlow<SavedHostSession?>(null)
    val hostSessionFlow: StateFlow<SavedHostSession?> = _hostSessionFlow.asStateFlow()

    fun loadHostSession(): SavedHostSession? {
        val raw = CineAuthStorage.loadValue(KEY_HOST_SESSION).orEmpty().trim()
        if (raw.isEmpty()) {
            _hostSessionFlow.value = null
            return null
        }
        val parsed = runCatching { json.decodeFromString<SavedHostSession>(raw) }
            .getOrNull()
            ?.takeIf { it.userId.isNotBlank() && it.email.isNotBlank() && it.paidVerified }
        _hostSessionFlow.value = parsed
        AdultContentGate.refreshState(parsed)
        return parsed
    }

    fun saveHostSession(session: SavedHostSession) {
        val normalized = session.copy(
            userId = session.userId.trim(),
            email = session.email.trim().lowercase(),
            referralCode = session.referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            referredByCode = session.referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() },
            maxProfiles = resolveHostMaxProfiles(session.maxProfiles, session.hasReferralVipRewards)
        )
        if (normalized.userId.isBlank() || normalized.email.isBlank()) return
        CineAuthStorage.saveValue(KEY_HOST_SESSION, json.encodeToString(normalized))
        _hostSessionFlow.value = normalized
        AdultContentGate.refreshState(normalized)
    }

    fun clearHostSession() {
        CineAuthStorage.saveValue(KEY_HOST_SESSION, null)
        _hostSessionFlow.value = null
        AdultContentGate.clearVerification()
    }

    fun loadPaymentState(): PersistedPaymentState? {
        val raw = CineAuthStorage.loadPaymentValue(KEY_PAYMENT_STATE).orEmpty().trim()
        if (raw.isEmpty()) return null
        return runCatching { json.decodeFromString<PersistedPaymentState>(raw) }.getOrNull()
    }

    fun savePaymentState(state: PersistedPaymentState) {
        val normalized = state.copy(
            confirmedPaidEmail = state.confirmedPaidEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
            verifiedPaidEmail = state.verifiedPaidEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
            pendingCheckoutSessionId = state.pendingCheckoutSessionId?.trim()?.takeIf { it.isNotBlank() },
            confirmedPaymentId = state.confirmedPaymentId?.trim()?.takeIf { it.isNotBlank() },
            appliedReferralCode = state.appliedReferralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        )
        if (
            normalized.pendingCheckoutSessionId == null &&
            normalized.confirmedPaidEmail == null &&
            normalized.verifiedPaidEmail == null &&
            normalized.appliedReferralCode == null &&
            !normalized.upsellSelected
        ) {
            clearPaymentState()
            return
        }
        CineAuthStorage.savePaymentValue(KEY_PAYMENT_STATE, json.encodeToString(normalized))
    }

    fun clearPaymentState() {
        CineAuthStorage.savePaymentValue(KEY_PAYMENT_STATE, null)
    }

    fun markAccountJustCreated(userId: String) {
        CineAuthStorage.saveValue(KEY_ACCOUNT_JUST_CREATED, userId.trim())
    }

    fun consumeAccountJustCreated(userId: String): Boolean {
        val pending = CineAuthStorage.loadValue(KEY_ACCOUNT_JUST_CREATED)?.trim()
        if (pending.isNullOrBlank() || pending != userId.trim()) return false
        CineAuthStorage.saveValue(KEY_ACCOUNT_JUST_CREATED, null)
        return true
    }

    fun loadDeviceTrialLock(): PersistedDeviceTrialLock? {
        val raw = CineAuthStorage.loadPaymentValue(KEY_DEVICE_TRIAL_LOCK).orEmpty().trim()
        if (raw.isEmpty()) return null
        return runCatching { json.decodeFromString<PersistedDeviceTrialLock>(raw) }
            .getOrNull()
            ?.takeIf { it.boundTrialEmail.isNotBlank() }
    }

    fun saveDeviceTrialLock(lock: PersistedDeviceTrialLock) {
        val cleanEmail = lock.boundTrialEmail.trim().lowercase()
        if (cleanEmail.isBlank()) return
        val existing = loadDeviceTrialLock()
        val resolvedCode = lock.referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            ?: existing?.takeIf { it.boundTrialEmail.equals(cleanEmail, ignoreCase = true) }?.referredByCode
        val normalized = lock.copy(
            boundTrialEmail = cleanEmail,
            referredByCode = resolvedCode
        )
        CineAuthStorage.savePaymentValue(KEY_DEVICE_TRIAL_LOCK, json.encodeToString(normalized))
    }

    fun markDeviceTrialPaid(email: String) {
        val existing = loadDeviceTrialLock() ?: return
        if (existing.boundTrialEmail.equals(email.trim(), ignoreCase = true)) {
            saveDeviceTrialLock(
                existing.copy(
                    isTrialExpired = false,
                    isPaidUpgraded = true
                )
            )
        }
    }
}
