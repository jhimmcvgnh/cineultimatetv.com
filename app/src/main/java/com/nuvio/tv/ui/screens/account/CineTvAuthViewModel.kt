package com.nuvio.tv.ui.screens.account

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.core.auth.AuthManager
import com.nuvio.tv.core.auth.CineAuthClient
import com.nuvio.tv.core.auth.CineCheckoutPlanType
import com.nuvio.tv.core.auth.CinePixPaymentResult
import com.nuvio.tv.core.auth.CinePlanInfo
import com.nuvio.tv.core.auth.CineReferralQuote
import com.nuvio.tv.core.auth.CineSessionPersistence
import com.nuvio.tv.core.auth.PersistedDeviceTrialLock
import com.nuvio.tv.core.auth.PersistedPaymentState
import com.nuvio.tv.core.auth.formatBrl
import com.nuvio.tv.core.network.CineBackendConfig
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.sync.ProfileSyncService
import com.nuvio.tv.core.sync.StartupSyncService
import com.nuvio.tv.domain.model.AuthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject

enum class CineTvAuthMode {
    PAYWALL,
    QR_CHECKOUT,
    INLINE_PIX,
    PAYMENT_CONFIRMED_ANIM,
    PAYMENT_REWARDS,
    AUTH_FORM
}

enum class CinePaymentQuizStep {
    CHOOSE_PLAN,
    ENTER_NAME,
    ENTER_EMAIL,
    ENTER_PHONE,
    REFERRAL_AND_EXTRAS,
    PIX_QR
}

data class CineTvAuthUiState(
    val mode: CineTvAuthMode = CineTvAuthMode.PAYWALL,
    val selectedPlan: CineCheckoutPlanType = CineCheckoutPlanType.LIFETIME,
    val quizStep: CinePaymentQuizStep = CinePaymentQuizStep.CHOOSE_PLAN,
    val quizName: String = "",
    val quizEmail: String = "",
    val quizPhone: String = "",
    val planInfo: CinePlanInfo = CinePlanInfo(),
    val quote: CineReferralQuote = CineReferralQuote(),
    val priceLabel: String = "R$ 100,00",
    val appliedReferralCode: String? = null,
    val referralMessage: String? = null,
    val isValidatingReferral: Boolean = false,
    val upsellSelected: Boolean = false,
    val isQuoting: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val infoBanner: String? = null,
    val isSignUp: Boolean = true,
    val isTrialFlow: Boolean = false,
    val verifiedPaidEmail: String? = null,
    val lockedTrialEmail: String? = null,
    val isTrialExpired: Boolean = false,
    val checkoutSessionId: String? = null,
    val checkoutUrl: String? = null,
    val checkoutQrBitmap: Bitmap? = null,
    val confirmedPaidEmail: String? = null,
    val confirmedPaidHasAccount: Boolean = false,
    val confirmedPaymentId: String? = null,
    val confirmedPlanType: CineCheckoutPlanType = CineCheckoutPlanType.LIFETIME,
    val confirmedAmountPaid: Double = 100.0,
    val confirmedHadReferralDiscount: Boolean = false,
    val confirmedHadUpsell: Boolean = false,
    val inlinePixPayment: CinePixPaymentResult? = null,
    val inlinePixQrBitmap: Bitmap? = null,
    val isCheckingPayment: Boolean = false
)

@HiltViewModel
class CineTvAuthViewModel @Inject constructor(
    private val authManager: AuthManager,
    private val cineAuthClient: CineAuthClient,
    private val profileSyncService: ProfileSyncService,
    private val startupSyncService: StartupSyncService
) : ViewModel() {

    val authState: StateFlow<AuthState> = authManager.authState

    private val _uiState = MutableStateFlow(CineTvAuthUiState())
    val uiState: StateFlow<CineTvAuthUiState> = _uiState.asStateFlow()

    private var sessionPollJob: Job? = null
    private var inlinePixPollJob: Job? = null

    init {
        restorePersistedState()
        observePlanAndLocks()
        refreshRemoteInfo()
    }

    private fun computeFallbackQuote(
        plan: CinePlanInfo,
        referralCode: String?,
        upsellSelected: Boolean,
        selectedPlan: CineCheckoutPlanType = _uiState.value.selectedPlan
    ): CineReferralQuote {
        if (!selectedPlan.supportsReferralDiscount) {
            val baseAmount = selectedPlan.defaultAmount
            val upsellCost = if (upsellSelected && plan.upsellEnabled) plan.upsell.amount else 0.0
            val total = baseAmount + upsellCost
            return CineReferralQuote(
                anchorAmount = baseAmount,
                formattedAnchorAmount = formatBrl(baseAmount),
                baseAmount = baseAmount,
                formattedBaseAmount = formatBrl(baseAmount),
                discountPercent = 0,
                hasDiscount = false,
                appliedCode = null,
                upsellSelected = upsellSelected && plan.upsellEnabled,
                upsellIncludedFree = false,
                upsellId = if (plan.upsellEnabled && upsellSelected) plan.upsell.id else null,
                upsellAmount = upsellCost,
                formattedUpsellAmount = formatBrl(upsellCost),
                totalAmount = total,
                formattedTotalAmount = formatBrl(total)
            )
        }
        val cleanCode = referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        val hasDiscount = cleanCode != null
        val baseAmount = if (hasDiscount) plan.discountedAmount else plan.amount
        val upsellFree = hasDiscount && plan.upsellEnabled
        val upsellCost = if (!hasDiscount && upsellSelected && plan.upsellEnabled) plan.upsell.amount else 0.0
        val total = baseAmount + upsellCost
        return CineReferralQuote(
            anchorAmount = plan.amount,
            formattedAnchorAmount = plan.formattedPrice,
            baseAmount = baseAmount,
            formattedBaseAmount = formatBrl(baseAmount),
            discountPercent = if (hasDiscount) plan.discountPercent else 0,
            hasDiscount = hasDiscount,
            appliedCode = cleanCode,
            upsellSelected = upsellFree || (upsellSelected && plan.upsellEnabled),
            upsellIncludedFree = upsellFree,
            upsellId = if (plan.upsellEnabled && (upsellFree || upsellSelected)) plan.upsell.id else null,
            upsellAmount = upsellCost,
            formattedUpsellAmount = formatBrl(upsellCost),
            totalAmount = total,
            formattedTotalAmount = formatBrl(total)
        )
    }

    private fun restorePersistedState() {
        val paymentState = CineSessionPersistence.loadPaymentState()
        val trialLock = authManager.refreshDeviceTrialLock()
        val lockedEmail = trialLock?.boundTrialEmail?.takeIf { it.isNotBlank() && !trialLock.isPaidUpgraded }
        val trialExpired = trialLock?.isTrialExpired == true && !trialLock.isPaidUpgraded
        val verifiedEmail = paymentState?.verifiedPaidEmail?.takeIf { it.isNotBlank() }
        val restoredCode = paymentState?.appliedReferralCode?.takeIf { it.isNotBlank() }
            ?: trialLock?.referredByCode?.takeIf { it.isNotBlank() }
        val restoredUpsell = paymentState?.upsellSelected ?: false
        val currentPlan = cineAuthClient.planInfo.value

        _uiState.update {
            it.copy(
                mode = if (verifiedEmail != null) CineTvAuthMode.AUTH_FORM else CineTvAuthMode.PAYWALL,
                planInfo = currentPlan,
                quote = computeFallbackQuote(currentPlan, restoredCode, restoredUpsell),
                priceLabel = currentPlan.formattedPrice,
                appliedReferralCode = restoredCode,
                referralMessage = restoredCode?.let { code ->
                    "Código $code aplicado (${currentPlan.discountPercent}% OFF + VIP + Brinde Grátis)"
                },
                upsellSelected = restoredUpsell,
                isSignUp = if (verifiedEmail != null) paymentState.isSignUpMode else true,
                verifiedPaidEmail = verifiedEmail,
                lockedTrialEmail = lockedEmail,
                isTrialExpired = trialExpired,
                checkoutSessionId = paymentState?.pendingCheckoutSessionId,
                confirmedPaidEmail = paymentState?.confirmedPaidEmail,
                confirmedPaidHasAccount = paymentState?.confirmedPaidHasAccount ?: false,
                confirmedPaymentId = paymentState?.confirmedPaymentId
            )
        }
    }

    private fun observePlanAndLocks() {
        viewModelScope.launch {
            cineAuthClient.planInfo.collect { plan: CinePlanInfo ->
                _uiState.update { state ->
                    val nextQuote = computeFallbackQuote(plan, state.appliedReferralCode, state.upsellSelected)
                    state.copy(
                        planInfo = plan,
                        priceLabel = plan.formattedPrice,
                        quote = if (state.quote.appliedCode == state.appliedReferralCode && state.quote.totalAmount > 0.0 && state.appliedReferralCode != null) {
                            state.quote
                        } else {
                            nextQuote
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            authManager.deviceTrialLock.collect { lock: PersistedDeviceTrialLock? ->
                val lockedEmail = lock?.boundTrialEmail?.takeIf { it.isNotBlank() && !lock.isPaidUpgraded }
                val trialExpired = lock?.isTrialExpired == true && !lock.isPaidUpgraded
                val serverRef = lock?.referredByCode?.takeIf { it.isNotBlank() }
                val shouldAdoptRef = serverRef != null && _uiState.value.appliedReferralCode.isNullOrBlank()
                _uiState.update { state ->
                    val nextCode = if (shouldAdoptRef) serverRef else state.appliedReferralCode
                    state.copy(
                        lockedTrialEmail = lockedEmail,
                        isTrialExpired = trialExpired,
                        appliedReferralCode = nextCode,
                        referralMessage = if (shouldAdoptRef) {
                            "Código $serverRef vinculado ao seu aparelho (${state.planInfo.discountPercent}% OFF + VIP + Brinde)"
                        } else {
                            state.referralMessage
                        },
                        quote = if (shouldAdoptRef) {
                            computeFallbackQuote(state.planInfo, nextCode, state.upsellSelected)
                        } else {
                            state.quote
                        }
                    )
                }
                if (shouldAdoptRef) {
                    refreshQuoteInternal()
                }
            }
        }
        viewModelScope.launch {
            authManager.cineAuthError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _uiState.update { it.copy(error = err) }
                }
            }
        }
    }

    fun refreshRemoteInfo() {
        viewModelScope.launch {
            cineAuthClient.refreshPlanInfo()
            val lock = authManager.syncDeviceTrialFromServer()
            val serverRef = lock?.referredByCode?.takeIf { it.isNotBlank() }
            if (serverRef != null && _uiState.value.appliedReferralCode.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        appliedReferralCode = serverRef,
                        referralMessage = "Código $serverRef ativo (${it.planInfo.discountPercent}% OFF + VIP + Brinde Grátis)"
                    )
                }
            }
            refreshQuoteInternal()
        }
    }

    fun refreshQuote(emailOverride: String? = null) {
        viewModelScope.launch {
            refreshQuoteInternal(emailOverride)
        }
    }

    private suspend fun refreshQuoteInternal(emailOverride: String? = null) {
        val snapshot = _uiState.value
        if (!snapshot.selectedPlan.supportsReferralDiscount) {
            val plan = cineAuthClient.planInfo.value
            _uiState.update { state ->
                state.copy(
                    isQuoting = false,
                    planInfo = plan,
                    priceLabel = plan.formattedPrice,
                    quote = computeFallbackQuote(plan, null, state.upsellSelected, state.selectedPlan)
                )
            }
            if (_uiState.value.mode == CineTvAuthMode.QR_CHECKOUT) {
                regenerateCheckoutQrWithCurrentState()
            }
            return
        }
        val hasCode = !snapshot.appliedReferralCode.isNullOrBlank()
        val effectiveUpsell = snapshot.planInfo.upsellEnabled && (hasCode || snapshot.upsellSelected)
        _uiState.update { it.copy(isQuoting = true) }
        val result = cineAuthClient.fetchReferralQuote(
            referralCode = snapshot.appliedReferralCode,
            upsellSelected = effectiveUpsell,
            email = emailOverride?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                ?: snapshot.lockedTrialEmail
                ?: snapshot.confirmedPaidEmail
        )
        result.fold(
            onSuccess = { quote ->
                _uiState.update { state ->
                    val plan = cineAuthClient.planInfo.value
                    state.copy(
                        isQuoting = false,
                        planInfo = plan,
                        priceLabel = plan.formattedPrice,
                        quote = if (state.selectedPlan.supportsReferralDiscount) {
                            quote
                        } else {
                            computeFallbackQuote(plan, null, state.upsellSelected, state.selectedPlan)
                        },
                        appliedReferralCode = quote.appliedCode ?: state.appliedReferralCode.takeIf { quote.hasDiscount }
                    )
                }
                if (_uiState.value.mode == CineTvAuthMode.QR_CHECKOUT) {
                    regenerateCheckoutQrWithCurrentState()
                }
            },
            onFailure = {
                _uiState.update { state ->
                    val plan = cineAuthClient.planInfo.value
                    state.copy(
                        isQuoting = false,
                        planInfo = plan,
                        quote = computeFallbackQuote(plan, state.appliedReferralCode, state.upsellSelected, state.selectedPlan)
                    )
                }
            }
        )
    }

    fun validateReferralCode(codeInput: String, emailInput: String? = null) {
        val state = _uiState.value
        if (state.mode != CineTvAuthMode.AUTH_FORM && !state.selectedPlan.supportsReferralDiscount) {
            _uiState.update {
                it.copy(error = "O código de desconto 50% OFF funciona somente no Plano Vitalício (R$ 100,00 → R$ 50,00).")
            }
            return
        }
        val cleanCode = codeInput.trim().uppercase()
        if (cleanCode.length < 3) {
            _uiState.update { it.copy(error = "Informe um código de indicação válido.") }
            return
        }
        val emailToSend = (state.lockedTrialEmail ?: emailInput)?.trim()?.lowercase()?.takeIf { it.contains("@") }
        _uiState.update { it.copy(isValidatingReferral = true, error = null) }
        viewModelScope.launch {
            val result = cineAuthClient.validateReferralCode(cleanCode, emailToSend)
            result.fold(
                onSuccess = { validated ->
                    val currentPlan = cineAuthClient.planInfo.value
                    val nextUpsellSelected = if (currentPlan.upsellEnabled) true else _uiState.value.upsellSelected
                    val fallbackQuote = validated.quote ?: computeFallbackQuote(
                        currentPlan,
                        validated.code,
                        nextUpsellSelected
                    )
                    _uiState.update { s ->
                        s.copy(
                            isValidatingReferral = false,
                            planInfo = currentPlan,
                            priceLabel = currentPlan.formattedPrice,
                            appliedReferralCode = validated.code,
                            upsellSelected = nextUpsellSelected,
                            quote = fallbackQuote,
                            referralMessage = validated.message
                                ?: "✓ Código ${validated.code} aplicado: ${validated.discountPercent}% OFF (${currentPlan.formattedDiscountedPrice}) + VIP + Brinde Grátis!",
                            error = null
                        )
                    }
                    persistPaymentState()
                    refreshQuoteInternal(emailToSend)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isValidatingReferral = false,
                            error = err.message ?: "Código de indicação inválido ou expirado."
                        )
                    }
                }
            )
        }
    }

    fun clearReferralCode() {
        _uiState.update { state ->
            val resetUpsell = false
            state.copy(
                appliedReferralCode = null,
                referralMessage = null,
                upsellSelected = resetUpsell,
                error = null,
                quote = computeFallbackQuote(state.planInfo, null, resetUpsell)
            )
        }
        persistPaymentState()
        viewModelScope.launch {
            refreshQuoteInternal()
        }
    }

    fun setUpsellSelected(selected: Boolean) {
        val state = _uiState.value
        if (!state.planInfo.upsellEnabled) return
        if (state.selectedPlan.supportsReferralDiscount && (state.quote.hasDiscount || !state.appliedReferralCode.isNullOrBlank())) {
            return
        }
        _uiState.update { s ->
            s.copy(
                upsellSelected = selected,
                error = null,
                quote = computeFallbackQuote(s.planInfo, s.appliedReferralCode, selected, s.selectedPlan)
            )
        }
        persistPaymentState()
        viewModelScope.launch {
            refreshQuoteInternal()
        }
    }

    fun selectCheckoutPlan(planType: CineCheckoutPlanType) {
        _uiState.update { s ->
            val effectiveCode = if (planType.supportsReferralDiscount) s.appliedReferralCode else null
            val nextUpsell = if (!planType.supportsReferralDiscount && s.quote.upsellIncludedFree) false else s.upsellSelected
            s.copy(
                selectedPlan = planType,
                upsellSelected = nextUpsell,
                error = null,
                quote = computeFallbackQuote(s.planInfo, effectiveCode, nextUpsell, planType)
            )
        }
        viewModelScope.launch {
            refreshQuoteInternal()
        }
    }

    fun advanceQuizFromPlan() {
        _uiState.update {
            it.copy(
                quizStep = CinePaymentQuizStep.ENTER_NAME,
                error = null
            )
        }
    }

    fun submitQuizName(nameInput: String) {
        val cleanName = nameInput.trim()
        if (cleanName.length < 2) {
            _uiState.update { it.copy(error = "Informe seu nome completo para continuar.") }
            return
        }
        val state = _uiState.value
        val nextStep = if (!state.lockedTrialEmail.isNullOrBlank()) {
            CinePaymentQuizStep.ENTER_PHONE
        } else {
            CinePaymentQuizStep.ENTER_EMAIL
        }
        _uiState.update {
            it.copy(
                quizName = cleanName,
                quizEmail = state.lockedTrialEmail ?: it.quizEmail,
                quizStep = nextStep,
                error = null
            )
        }
    }

    fun submitQuizEmail(emailInput: String) {
        val locked = _uiState.value.lockedTrialEmail
        val cleanEmail = (locked ?: emailInput).trim().lowercase()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _uiState.update { it.copy(error = "Informe um endereço de Gmail válido.") }
            return
        }
        _uiState.update {
            it.copy(
                quizEmail = cleanEmail,
                quizStep = CinePaymentQuizStep.ENTER_PHONE,
                error = null
            )
        }
    }

    fun submitQuizPhone(phoneInput: String) {
        val cleanPhone = phoneInput.trim()
        if (cleanPhone.filter { it.isDigit() }.length < 8) {
            _uiState.update { it.copy(error = "Informe seu telefone/WhatsApp com DDD.") }
            return
        }
        _uiState.update {
            it.copy(
                quizPhone = cleanPhone,
                quizStep = CinePaymentQuizStep.REFERRAL_AND_EXTRAS,
                error = null
            )
        }
    }

    fun goToPreviousQuizStep() {
        val state = _uiState.value
        if (state.mode == CineTvAuthMode.QR_CHECKOUT) {
            openInlinePixMode(resetQuizToStart = false)
            return
        }
        when (state.quizStep) {
            CinePaymentQuizStep.CHOOSE_PLAN -> returnToPaywall()
            CinePaymentQuizStep.ENTER_NAME -> _uiState.update {
                it.copy(quizStep = CinePaymentQuizStep.CHOOSE_PLAN, error = null)
            }
            CinePaymentQuizStep.ENTER_EMAIL -> _uiState.update {
                it.copy(quizStep = CinePaymentQuizStep.ENTER_NAME, error = null)
            }
            CinePaymentQuizStep.ENTER_PHONE -> _uiState.update {
                val prev = if (!it.lockedTrialEmail.isNullOrBlank()) {
                    CinePaymentQuizStep.ENTER_NAME
                } else {
                    CinePaymentQuizStep.ENTER_EMAIL
                }
                it.copy(quizStep = prev, error = null)
            }
            CinePaymentQuizStep.REFERRAL_AND_EXTRAS -> _uiState.update {
                it.copy(quizStep = CinePaymentQuizStep.ENTER_PHONE, error = null)
            }
            CinePaymentQuizStep.PIX_QR -> {
                stopAllPolling()
                _uiState.update {
                    it.copy(
                        quizStep = CinePaymentQuizStep.REFERRAL_AND_EXTRAS,
                        inlinePixPayment = null,
                        inlinePixQrBitmap = null,
                        error = null,
                        infoBanner = null
                    )
                }
            }
        }
    }

    fun confirmQuizAndGeneratePix() {
        val state = _uiState.value
        generateInlinePix(
            name = state.quizName,
            email = state.lockedTrialEmail ?: state.quizEmail,
            phone = state.quizPhone
        )
    }

    fun finishPaymentConfirmationAnimation() {
        _uiState.update { state ->
            if (state.mode == CineTvAuthMode.PAYMENT_CONFIRMED_ANIM) {
                state.copy(mode = CineTvAuthMode.PAYMENT_REWARDS, error = null)
            } else {
                state
            }
        }
    }

    fun proceedToAccountSetupAfterRewards() {
        val state = _uiState.value
        val email = state.confirmedPaidEmail ?: state.verifiedPaidEmail
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.AUTH_FORM,
                verifiedPaidEmail = email,
                isSignUp = !it.confirmedPaidHasAccount,
                isTrialFlow = false,
                error = null,
                infoBanner = if (!it.confirmedPaidHasAccount) {
                    "Crie uma senha para ativar sua conta (${email.orEmpty()})."
                } else {
                    "Entre com sua senha cadastrada para ${email.orEmpty()}."
                }
            )
        }
        persistPaymentState()
    }

    fun returnToPurchaseOptionsFromRewards() {
        openInlinePixMode(resetQuizToStart = true)
    }

    fun clearError() {
        authManager.clearCineAuthError()
        _uiState.update { it.copy(error = null) }
    }

    fun returnToPaywall() {
        stopAllPolling()
        authManager.clearCineAuthError()
        val state = _uiState.value
        val preservedEmail = state.confirmedPaidEmail ?: state.verifiedPaidEmail
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.PAYWALL,
                error = null,
                infoBanner = null,
                isLoading = false,
                isCheckingPayment = false,
                isTrialFlow = false,
                verifiedPaidEmail = null,
                confirmedPaidEmail = preservedEmail
            )
        }
        persistPaymentState()
    }

    fun openExistingAccountLogin() {
        stopAllPolling()
        authManager.clearCineAuthError()
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.AUTH_FORM,
                isSignUp = false,
                isTrialFlow = false,
                verifiedPaidEmail = null,
                error = null,
                infoBanner = null
            )
        }
    }

    fun startFreeTrial() {
        stopAllPolling()
        authManager.clearCineAuthError()
        val current = _uiState.value
        if (current.isTrialExpired && !current.lockedTrialEmail.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    error = "Os 30 dias do Teste Grátis (${current.lockedTrialEmail}) já terminaram! Pague ${current.quote.formattedTotalAmount} via PIX usando obrigatoriamente o Gmail ${current.lockedTrialEmail}."
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.AUTH_FORM,
                verifiedPaidEmail = null,
                isTrialFlow = true,
                isSignUp = current.lockedTrialEmail.isNullOrBlank(),
                error = null,
                infoBanner = null
            )
        }
    }

    private fun buildCheckoutWebUrl(
        sessionId: String,
        planType: CineCheckoutPlanType,
        lockedEmail: String?,
        referralCode: String?,
        upsellSelected: Boolean
    ): String = buildString {
        append("${CineBackendConfig.checkoutUrl}?session=$sessionId&plan=${planType.id}")
        if (planType.durationMonths != null) {
            append("&durationMonths=${planType.durationMonths}")
        }
        if (!lockedEmail.isNullOrBlank()) {
            append("&email=${URLEncoder.encode(lockedEmail, "UTF-8")}&lockEmail=1")
        }
        if (planType.supportsReferralDiscount && !referralCode.isNullOrBlank()) {
            append("&code=${URLEncoder.encode(referralCode.trim().uppercase(), "UTF-8")}")
        }
        if (upsellSelected) {
            append("&upsell=1")
        }
    }

    private fun regenerateCheckoutQrWithCurrentState() {
        val state = _uiState.value
        val sessionId = state.checkoutSessionId ?: return
        val checkoutUrl = buildCheckoutWebUrl(
            sessionId = sessionId,
            planType = state.selectedPlan,
            lockedEmail = state.lockedTrialEmail,
            referralCode = if (state.selectedPlan.supportsReferralDiscount) state.appliedReferralCode else null,
            upsellSelected = state.planInfo.upsellEnabled && (
                (state.selectedPlan.supportsReferralDiscount && state.quote.hasDiscount) || state.upsellSelected
            )
        )
        if (checkoutUrl == state.checkoutUrl) return
        _uiState.update {
            it.copy(
                checkoutUrl = checkoutUrl,
                infoBanner = "Escaneie o QR Code com seu celular para pagar ${state.quote.formattedTotalAmount} via PIX. A TV libera automaticamente!"
            )
        }
        viewModelScope.launch {
            val qrBitmap = withContext(Dispatchers.Default) {
                runCatching { QrCodeGenerator.generate(checkoutUrl, 440, margin = 1) }.getOrNull()
            }
            _uiState.update { it.copy(checkoutQrBitmap = qrBitmap) }
        }
    }

    fun startQrCheckout() {
        stopAllPolling()
        authManager.clearCineAuthError()
        val state = _uiState.value
        val sessionId = "chk_${UUID.randomUUID()}"
        val checkoutUrl = buildCheckoutWebUrl(
            sessionId = sessionId,
            planType = state.selectedPlan,
            lockedEmail = state.lockedTrialEmail,
            referralCode = if (state.selectedPlan.supportsReferralDiscount) state.appliedReferralCode else null,
            upsellSelected = state.planInfo.upsellEnabled && (
                (state.selectedPlan.supportsReferralDiscount && state.quote.hasDiscount) || state.upsellSelected
            )
        )
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.QR_CHECKOUT,
                checkoutSessionId = sessionId,
                checkoutUrl = checkoutUrl,
                checkoutQrBitmap = null,
                confirmedPaidEmail = null,
                confirmedPaidHasAccount = false,
                confirmedPaymentId = null,
                verifiedPaidEmail = null,
                isTrialFlow = false,
                error = null,
                infoBanner = "Escaneie o QR Code com seu celular para pagar ${it.quote.formattedTotalAmount} via PIX Mercado Pago. A TV libera automaticamente!"
            )
        }
        persistPaymentState()

        viewModelScope.launch {
            val qrBitmap = withContext(Dispatchers.Default) {
                runCatching { QrCodeGenerator.generate(checkoutUrl, 440, margin = 1) }.getOrNull()
            }
            _uiState.update { it.copy(checkoutQrBitmap = qrBitmap) }
        }

        startSessionPolling(sessionId)
        refreshQuote()
    }

    fun openInlinePixMode(resetQuizToStart: Boolean = true) {
        stopAllPolling()
        authManager.clearCineAuthError()
        _uiState.update {
            it.copy(
                mode = CineTvAuthMode.INLINE_PIX,
                quizStep = if (resetQuizToStart) CinePaymentQuizStep.CHOOSE_PLAN else it.quizStep,
                inlinePixPayment = null,
                inlinePixQrBitmap = null,
                error = null,
                infoBanner = null,
                isLoading = false
            )
        }
        refreshQuote()
    }

    fun generateInlinePix(name: String, email: String, phone: String) {
        val state = _uiState.value
        val cleanName = name.trim()
        val lockedEmail = state.lockedTrialEmail
        val cleanEmail = (lockedEmail ?: email).trim().lowercase()
        val cleanPhone = phone.trim()

        if (cleanName.length < 2) {
            _uiState.update { it.copy(error = "Informe seu nome completo.") }
            return
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _uiState.update { it.copy(error = "Informe um Gmail válido.") }
            return
        }
        if (cleanPhone.filter { it.isDigit() }.length < 8) {
            _uiState.update { it.copy(error = "Informe seu telefone/WhatsApp com DDD.") }
            return
        }

        val allowsReferral = state.selectedPlan.supportsReferralDiscount
        val cleanReferral = if (allowsReferral) {
            state.appliedReferralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val sendUpsellSelected = state.planInfo.upsellEnabled && (cleanReferral != null || state.upsellSelected)

        stopAllPolling()
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val sessionId = "tvpix_${UUID.randomUUID()}"
            val result = cineAuthClient.createPixPayment(
                name = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                sessionId = sessionId,
                lockedTrialEmail = lockedEmail,
                referralCode = cleanReferral,
                upsellSelected = sendUpsellSelected,
                planId = state.selectedPlan.id,
                planDurationMonths = state.selectedPlan.durationMonths
            )
            result.fold(
                onSuccess = { payment ->
                    val qrBitmap = withContext(Dispatchers.Default) {
                        decodePixQrBitmap(payment)
                    }
                    val amountText = formatBrl(payment.amount)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            quizStep = CinePaymentQuizStep.PIX_QR,
                            inlinePixPayment = payment,
                            inlinePixQrBitmap = qrBitmap,
                            infoBanner = "Escaneie o QR Code PIX no app do seu banco para pagar $amountText. A liberação é automática!"
                        )
                    }
                    startInlinePixPolling(payment)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = err.message ?: "Não foi possível gerar o PIX no Mercado Pago."
                        )
                    }
                }
            )
        }
    }

    private fun decodePixQrBitmap(payment: CinePixPaymentResult): Bitmap? {
        if (payment.qrCode.isNotBlank()) {
            runCatching { QrCodeGenerator.generate(payment.qrCode, 440, margin = 1) }.getOrNull()?.let { return it }
        }
        if (payment.qrCodeBase64.isNotBlank()) {
            runCatching {
                val bytes = Base64.decode(payment.qrCodeBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()?.let { return it }
        }
        return null
    }

    fun verifyPaidEmailManually(emailInput: String) {
        val lockedEmail = _uiState.value.lockedTrialEmail
        val cleanEmail = (lockedEmail ?: emailInput).trim().lowercase()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _uiState.update { it.copy(error = "Informe o Gmail usado no pagamento PIX.") }
            return
        }
        _uiState.update { it.copy(isCheckingPayment = true, error = null) }
        viewModelScope.launch {
            val check = cineAuthClient.checkEmail(cleanEmail, _uiState.value.confirmedPaymentId)
            _uiState.update { it.copy(isCheckingPayment = false) }
            check.fold(
                onSuccess = { info ->
                    if (!lockedEmail.isNullOrBlank() && !info.email.equals(lockedEmail, ignoreCase = true)) {
                        _uiState.update {
                            it.copy(
                                error = "Esta TV utilizou o Teste Grátis com o Gmail $lockedEmail. O pagamento deve ser feito com $lockedEmail."
                            )
                        }
                    } else if (info.entitlementActive && (info.isPaid || !info.isTrial)) {
                        unlockAfterConfirmedPayment(info.email, info.hasAccount, _uiState.value.confirmedPaymentId)
                    } else {
                        _uiState.update {
                            it.copy(
                                error = "Pagamento PIX de ${_uiState.value.quote.formattedTotalAmount} ainda não confirmado para ${info.email}. Conclua o PIX no celular e tente novamente."
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(error = err.message ?: "Não foi possível verificar o pagamento agora.")
                    }
                }
            )
        }
    }

    fun handlePaymentDeepLink(email: String, paymentId: String?) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPayment = true, error = null) }
            val check = cineAuthClient.checkEmail(cleanEmail, paymentId)
            _uiState.update { it.copy(isCheckingPayment = false) }
            check.onSuccess { info ->
                if (info.entitlementActive) {
                    unlockAfterConfirmedPayment(info.email, info.hasAccount, paymentId)
                }
            }
        }
    }

    fun toggleAuthMode() {
        authManager.clearCineAuthError()
        _uiState.update {
            it.copy(
                isSignUp = !it.isSignUp,
                error = null
            )
        }
    }

    fun submitAuth(emailInput: String, passwordInput: String) {
        val state = _uiState.value
        val cleanEmail = (state.verifiedPaidEmail ?: state.lockedTrialEmail ?: emailInput).trim().lowercase()
        val password = passwordInput

        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _uiState.update { it.copy(error = "Informe um endereço de Gmail válido.") }
            return
        }
        if (password.length < 6) {
            _uiState.update { it.copy(error = "Escolha uma senha com pelo menos 6 caracteres.") }
            return
        }
        if (state.isSignUp && state.isTrialFlow && !cleanEmail.endsWith("@gmail.com")) {
            _uiState.update {
                it.copy(error = "Para ativar o Teste Grátis de 30 dias, informe obrigatoriamente um endereço @gmail.com.")
            }
            return
        }
        if (!state.lockedTrialEmail.isNullOrBlank() && !cleanEmail.equals(state.lockedTrialEmail, ignoreCase = true)) {
            _uiState.update {
                it.copy(
                    error = "Esta TV já está vinculada ao Gmail ${state.lockedTrialEmail}. Use o mesmo Gmail."
                )
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val result = if (state.isSignUp) {
                authManager.signUpWithCineUltimate(
                    email = cleanEmail,
                    password = password,
                    isTrial = state.isTrialFlow,
                    referralCode = state.appliedReferralCode
                )
            } else {
                authManager.signInWithCineUltimate(cleanEmail, password)
            }
            result.fold(
                onSuccess = {
                    stopAllPolling()
                    runCatching { profileSyncService.pullFromRemote(force = true) }
                    startupSyncService.requestSyncNow()
                    _uiState.update { it.copy(isLoading = false, error = null) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = err.message ?: "Não foi possível entrar. Verifique seus dados."
                        )
                    }
                }
            )
        }
    }

    private fun startSessionPolling(sessionId: String) {
        sessionPollJob?.cancel()
        sessionPollJob = viewModelScope.launch {
            repeat(600) { attempt ->
                if (!isActive) return@launch
                if (attempt > 0) {
                    delay(if (attempt < 45) 1_000L else 1_600L)
                }
                val result = cineAuthClient.checkSessionStatus(sessionId).getOrNull() ?: return@repeat
                if (result.endpointUnavailable) return@launch
                if (result.approved && result.email.isNotBlank()) {
                    unlockAfterConfirmedPayment(result.email, result.hasAccount, result.paymentId)
                    return@launch
                }
            }
        }
    }

    private fun startInlinePixPolling(payment: CinePixPaymentResult) {
        inlinePixPollJob?.cancel()
        inlinePixPollJob = viewModelScope.launch {
            repeat(400) {
                if (!isActive) return@launch
                delay(1_500L)
                val status = cineAuthClient.checkPixStatus(payment.paymentId, payment.email).getOrNull() ?: return@repeat
                if (status.approved) {
                    unlockAfterConfirmedPayment(status.email, status.hasAccount, payment.paymentId)
                    return@launch
                }
            }
        }
    }

    private fun unlockAfterConfirmedPayment(approvedEmail: String, hasAccount: Boolean, paymentId: String?) {
        stopAllPolling()
        val cleanEmail = approvedEmail.trim().lowercase()
        val nextSignUpMode = !hasAccount
        authManager.clearCineAuthError()
        _uiState.update { s ->
            val paidAmount = s.inlinePixPayment?.amount ?: s.quote.totalAmount
            val usedReferral = s.selectedPlan.supportsReferralDiscount &&
                (s.quote.hasDiscount || !s.appliedReferralCode.isNullOrBlank())
            val hadUpsell = s.inlinePixPayment?.upsellSelected == true ||
                s.inlinePixPayment?.upsellIncludedFree == true ||
                s.quote.upsellSelected ||
                s.quote.upsellIncludedFree
            s.copy(
                mode = CineTvAuthMode.PAYMENT_CONFIRMED_ANIM,
                verifiedPaidEmail = cleanEmail,
                confirmedPaidEmail = cleanEmail,
                confirmedPaidHasAccount = hasAccount,
                confirmedPaymentId = paymentId ?: s.confirmedPaymentId,
                confirmedPlanType = s.selectedPlan,
                confirmedAmountPaid = paidAmount,
                confirmedHadReferralDiscount = usedReferral,
                confirmedHadUpsell = hadUpsell,
                isSignUp = nextSignUpMode,
                isTrialFlow = false,
                isCheckingPayment = false,
                error = null,
                infoBanner = null
            )
        }
        persistPaymentState()
    }

    private fun persistPaymentState() {
        val s = _uiState.value
        CineSessionPersistence.savePaymentState(
            PersistedPaymentState(
                pendingCheckoutSessionId = s.checkoutSessionId,
                confirmedPaidEmail = s.confirmedPaidEmail,
                confirmedPaidHasAccount = s.confirmedPaidHasAccount,
                confirmedPaymentId = s.confirmedPaymentId,
                verifiedPaidEmail = s.verifiedPaidEmail,
                isSignUpMode = s.isSignUp,
                appliedReferralCode = s.appliedReferralCode,
                upsellSelected = s.upsellSelected
            )
        )
    }

    private fun stopAllPolling() {
        sessionPollJob?.cancel()
        sessionPollJob = null
        inlinePixPollJob?.cancel()
        inlinePixPollJob = null
    }

    override fun onCleared() {
        stopAllPolling()
        super.onCleared()
    }
}
