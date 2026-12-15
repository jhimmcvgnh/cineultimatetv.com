@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.auth.CineCheckoutPlanType
import com.nuvio.tv.core.auth.CinePlanInfo
import com.nuvio.tv.core.auth.CineReferralQuote
import com.nuvio.tv.core.auth.formatBrl
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import kotlinx.coroutines.delay

private val AuthGlassSurface = Color(0xFF050A16).copy(alpha = 0.87f)
private val AuthGlassBorder = Color(0xFF60A5FA).copy(alpha = 0.24f)
private val AuthPillBg = Color(0xFF0B1325).copy(alpha = 0.88f)
private val AuthPillFocusedBg = Color(0xFF142447)
private val AuthPillBorder = Color(0xFF4F8BFF).copy(alpha = 0.24f)
private val AuthEmerald = Color(0xFF34D399)

@Composable
fun CineTvAuthScreen(
    onExitApp: () -> Unit,
    viewModel: CineTvAuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val primaryFocusRequester = remember { FocusRequester() }

    BackHandler {
        when (uiState.mode) {
            CineTvAuthMode.PAYWALL -> onExitApp()
            CineTvAuthMode.INLINE_PIX,
            CineTvAuthMode.QR_CHECKOUT -> viewModel.goToPreviousQuizStep()
            CineTvAuthMode.PAYMENT_CONFIRMED_ANIM -> viewModel.finishPaymentConfirmationAnimation()
            CineTvAuthMode.PAYMENT_REWARDS -> viewModel.returnToPurchaseOptionsFromRewards()
            CineTvAuthMode.AUTH_FORM -> viewModel.returnToPaywall()
        }
    }

    LaunchedEffect(uiState.mode, uiState.quizStep, uiState.isSignUp, uiState.isTrialFlow) {
        primaryFocusRequester.requestFocusAfterFrames(frames = 3)
    }

    CineGlassRibbonsBackground(
        modifier = Modifier.fillMaxSize(),
        palette = CineGlassRibbonsPalette(
            glow = Color(0xFF4F8BFF),
            deep = Color(0xFF15367A),
            ground = Color(0xFF040814)
        ),
        columns = 7,
        speed = 0.9f
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = uiState.mode,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                },
                label = "cine_tv_auth_screen_transition"
            ) { mode ->
                when (mode) {
                    CineTvAuthMode.PAYWALL -> CineTvLoginHubScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onOpenLogin = viewModel::openExistingAccountLogin,
                        onStartFreeTrial = viewModel::startFreeTrial,
                        onOpenPayment = { viewModel.openInlinePixMode(resetQuizToStart = true) },
                        onVerifyConfirmedEmail = { email -> viewModel.verifyPaidEmailManually(email) }
                    )

                    CineTvAuthMode.AUTH_FORM -> CineTvAuthFormScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onSubmit = viewModel::submitAuth,
                        onValidateReferral = viewModel::validateReferralCode,
                        onClearReferral = viewModel::clearReferralCode,
                        onOpenPayment = { viewModel.openInlinePixMode(resetQuizToStart = true) },
                        onStartFreeTrial = viewModel::startFreeTrial,
                        onBack = viewModel::returnToPaywall
                    )

                    CineTvAuthMode.INLINE_PIX -> CineTvPaymentQuizScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onSelectPlan = viewModel::selectCheckoutPlan,
                        onAdvanceFromPlan = viewModel::advanceQuizFromPlan,
                        onSubmitName = viewModel::submitQuizName,
                        onSubmitEmail = viewModel::submitQuizEmail,
                        onSubmitPhone = viewModel::submitQuizPhone,
                        onValidateReferral = viewModel::validateReferralCode,
                        onClearReferral = viewModel::clearReferralCode,
                        onToggleUpsell = viewModel::setUpsellSelected,
                        onConfirmAndGeneratePix = viewModel::confirmQuizAndGeneratePix,
                        onCheckPaymentManually = viewModel::verifyPaidEmailManually,
                        onSwitchToQrCheckout = viewModel::startQrCheckout,
                        onStartFreeTrial = viewModel::startFreeTrial,
                        onPreviousStep = viewModel::goToPreviousQuizStep,
                        onBackToLogin = viewModel::returnToPaywall
                    )

                    CineTvAuthMode.QR_CHECKOUT -> CineTvQrCheckoutScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onCheckPaymentManually = viewModel::verifyPaidEmailManually,
                        onBackToQuiz = { viewModel.openInlinePixMode(resetQuizToStart = false) },
                        onBackToLogin = viewModel::returnToPaywall
                    )

                    CineTvAuthMode.PAYMENT_CONFIRMED_ANIM -> CineTvPaymentConfirmedAnimScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onAnimationComplete = viewModel::finishPaymentConfirmationAnimation
                    )

                    CineTvAuthMode.PAYMENT_REWARDS -> CineTvPaymentRewardsScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onReturnToPurchaseOptions = viewModel::returnToPurchaseOptionsFromRewards,
                        onContinueToAccount = viewModel::proceedToAccountSetupAfterRewards
                    )
                }
            }
        }
    }
}

@Composable
private fun CineGlassAuthCardContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A142B).copy(alpha = 0.88f),
                        AuthGlassSurface,
                        Color(0xFF040812).copy(alpha = 0.92f)
                    )
                )
            )
            .border(1.2.dp, AuthGlassBorder, shape)
            .padding(horizontal = 32.dp, vertical = 26.dp)
    ) {
        content()
    }
}

/**
 * Tela 1: Hub de Login minimalista (estilo Imagem 1 adaptado para Android TV).
 * Separa claramente Login, Teste Grátis de 30 dias e a Tela de Pagamento.
 */
@Composable
private fun CineTvLoginHubScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onOpenLogin: () -> Unit,
    onStartFreeTrial: () -> Unit,
    onOpenPayment: () -> Unit,
    onVerifyConfirmedEmail: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 420.dp, max = 540.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandWordmark(
                modifier = Modifier.height(30.dp),
                contentDescription = "Cine Ultimate"
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Bem-vindo de volta",
                style = MaterialTheme.typography.headlineMedium,
                color = CineAuthTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Entre na sua conta ou libere seu acesso na TV",
                style = MaterialTheme.typography.bodyMedium,
                color = CineAuthTextSecondary,
                textAlign = TextAlign.Center
            )

            if (uiState.isTrialExpired && !uiState.lockedTrialEmail.isNullOrBlank()) {
                CineStatusPill(
                    text = "Seu teste de 30 dias (${uiState.lockedTrialEmail}) encerrou. Assine com o mesmo Gmail.",
                    isError = true
                )
            }

            if (!uiState.error.isNullOrBlank()) {
                CineStatusPill(text = uiState.error, isError = true)
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Pill 1: Login com Gmail e senha (destaque principal igual Imagem 1)
            CineAuthPillRowButton(
                title = "Entrar com Gmail e senha",
                subtitle = "Já tenho conta ativa ou teste grátis",
                icon = Icons.Default.Email,
                highlighted = true,
                modifier = Modifier.focusRequester(primaryFocusRequester),
                onClick = onOpenLogin
            )

            // Divisor discreto "OU" (fiel à Imagem 1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.12f)
                )
                Text(
                    text = "OU",
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextMuted,
                    letterSpacing = 1.4.sp
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.12f)
                )
            }

            // Pill 2: Iniciar Teste Grátis de 30 dias
            if (!uiState.isTrialExpired) {
                CineAuthPillRowButton(
                    title = "Iniciar Teste Grátis de 30 dias",
                    subtitle = "Sem cartão • Liberação imediata com @gmail.com",
                    icon = Icons.Default.Star,
                    highlighted = false,
                    onClick = onStartFreeTrial
                )
            }

            // Pill 3: Ir para a tela dedicada de Pagamento PIX (Quiz passo a passo)
            val priceSubtitle = if (uiState.quote.hasDiscount) {
                "R$ 29,99 (2 meses) ou Vitalício com 50% OFF (${uiState.planInfo.formattedDiscountedPrice})"
            } else {
                "A partir de R$ 29,99 (2 meses) ou Vitalício ${uiState.planInfo.formattedPrice}"
            }
            CineAuthPillRowButton(
                title = "Assinar Cine Ultimate via PIX",
                subtitle = priceSubtitle,
                icon = Icons.Default.QrCode2,
                highlighted = uiState.isTrialExpired,
                onClick = onOpenPayment
            )

            // Atalho caso já exista pagamento confirmado aguardando criação de conta
            if (!uiState.confirmedPaidEmail.isNullOrBlank()) {
                CineAuthPillRowButton(
                    title = "Finalizar conta já paga",
                    subtitle = uiState.confirmedPaidEmail,
                    icon = Icons.Default.Check,
                    highlighted = true,
                    accentColor = Color(0xFF10B981),
                    onClick = { onVerifyConfirmedEmail(uiState.confirmedPaidEmail) }
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Acesso vitalício sem mensalidade • Indique amigos e pague 50% OFF + VIP",
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Tela 2: Formulário separado de Login OU Cadastro do Teste Grátis de 30 dias / Pós-PIX.
 */
@Composable
private fun CineTvAuthFormScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onSubmit: (String, String) -> Unit,
    onValidateReferral: (String, String?) -> Unit,
    onClearReferral: () -> Unit,
    onOpenPayment: () -> Unit,
    onStartFreeTrial: () -> Unit,
    onBack: () -> Unit
) {
    val lockedEmail = uiState.verifiedPaidEmail ?: uiState.lockedTrialEmail
    var email by rememberSaveable(lockedEmail) { mutableStateOf(lockedEmail.orEmpty()) }
    var password by rememberSaveable { mutableStateOf("") }
    var referralInput by rememberSaveable(uiState.appliedReferralCode) {
        mutableStateOf(uiState.appliedReferralCode.orEmpty())
    }
    val scrollState = rememberScrollState()

    val screenTitle = when {
        uiState.isTrialFlow && uiState.isSignUp -> "Teste Grátis de 30 dias"
        uiState.isSignUp -> "Finalizar sua conta"
        else -> "Entrar na sua conta"
    }
    val screenSubtitle = when {
        uiState.isTrialFlow && uiState.isSignUp ->
            "Informe seu Gmail (@gmail.com) e crie uma senha para liberar 30 dias grátis nesta TV."
        uiState.isSignUp ->
            "Crie uma senha para ativar sua conta vitalícia do Cine Ultimate."
        else ->
            "Digite o Gmail e a senha cadastrados na sua conta."
    }

    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 430.dp, max = 560.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BrandWordmark(
                modifier = Modifier.height(26.dp),
                contentDescription = "Cine Ultimate"
            )

            Text(
                text = screenTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = CineAuthTextPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = screenSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = CineAuthTextSecondary,
                textAlign = TextAlign.Center
            )

            if (!uiState.infoBanner.isNullOrBlank()) {
                CineStatusPill(text = uiState.infoBanner, isError = false)
            }
            if (!uiState.error.isNullOrBlank()) {
                CineStatusPill(text = uiState.error, isError = true)
            }

            if (lockedEmail != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AuthPillBg,
                    border = BorderStroke(1.dp, AuthPillBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            tint = CineAuthAccentBlueSoft,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = lockedEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CineAuthTextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                InputField(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = if (uiState.isTrialFlow) "Seu Gmail (@gmail.com)" else "Seu Gmail",
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(primaryFocusRequester)
                )
            }

            InputField(
                value = password,
                onValueChange = { password = it },
                placeholder = if (uiState.isSignUp) "Crie sua senha (mín. 6 caracteres)" else "Sua senha",
                isPassword = true,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                onImeAction = { onSubmit(lockedEmail ?: email, password) },
                modifier = if (lockedEmail != null) {
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(primaryFocusRequester)
                } else {
                    Modifier.fillMaxWidth()
                }
            )

            // Campo opcional de código de indicação no cadastro do Teste Grátis de 30 dias
            if (uiState.isSignUp && uiState.isTrialFlow) {
                CineReferralCodeSection(
                    planInfo = uiState.planInfo,
                    appliedCode = uiState.appliedReferralCode,
                    referralMessage = uiState.referralMessage,
                    isValidating = uiState.isValidatingReferral,
                    inputValue = referralInput,
                    onInputChange = { referralInput = it.uppercase() },
                    onApply = { onValidateReferral(referralInput, lockedEmail ?: email) },
                    onClear = {
                        referralInput = ""
                        onClearReferral()
                    },
                    helperNote = "Opcional: use um código de amigo e já garanta 50% OFF (${uiState.planInfo.formattedDiscountedPrice}) + VIP (${uiState.planInfo.vipMaxProfiles} perfis) + brinde grátis."
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            CineAuthPillRowButton(
                title = when {
                    uiState.isLoading -> "Processando..."
                    uiState.isTrialFlow && uiState.isSignUp -> "Ativar 30 dias grátis"
                    uiState.isSignUp -> "Criar conta e entrar"
                    else -> "Entrar no Cine Ultimate"
                },
                subtitle = null,
                icon = Icons.Default.Check,
                highlighted = true,
                isLoading = uiState.isLoading,
                onClick = { if (!uiState.isLoading) onSubmit(lockedEmail ?: email, password) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CineCompactPillButton(
                    text = "← Voltar",
                    onClick = onBack,
                    modifier = Modifier.weight(1f)
                )
                if (!uiState.isSignUp) {
                    CineCompactPillButton(
                        text = if (uiState.isTrialExpired) "Assinar PIX" else "Teste 30 dias",
                        onClick = if (uiState.isTrialExpired) onOpenPayment else onStartFreeTrial,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    CineCompactPillButton(
                        text = "Assinar via PIX",
                        onClick = onOpenPayment,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Tela 3: Checkout PIX em formato Quiz (1 informação por tela) adaptado para Android TV.
 * - Etapa 1: Escolha do plano (Assinatura 2 Meses R$ 29,99 vs Vitalício R$ 100,00 / 50% OFF)
 * - Etapa 2: Nome completo
 * - Etapa 3: Gmail
 * - Etapa 4: WhatsApp com DDD
 * - Etapa 5: Código de indicação (exclusivo Vitalício) + Extras / Resumo
 * - Etapa 6: QR Code PIX na TV com verificação automática
 */
@Composable
private fun CineTvPaymentQuizScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onSelectPlan: (CineCheckoutPlanType) -> Unit,
    onAdvanceFromPlan: () -> Unit,
    onSubmitName: (String) -> Unit,
    onSubmitEmail: (String) -> Unit,
    onSubmitPhone: (String) -> Unit,
    onValidateReferral: (String, String?) -> Unit,
    onClearReferral: () -> Unit,
    onToggleUpsell: (Boolean) -> Unit,
    onConfirmAndGeneratePix: () -> Unit,
    onCheckPaymentManually: (String) -> Unit,
    onSwitchToQrCheckout: () -> Unit,
    onStartFreeTrial: () -> Unit,
    onPreviousStep: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var nameInput by rememberSaveable(uiState.quizName) { mutableStateOf(uiState.quizName) }
    var emailInput by rememberSaveable(uiState.lockedTrialEmail, uiState.quizEmail) {
        mutableStateOf(uiState.lockedTrialEmail ?: uiState.quizEmail)
    }
    var phoneInput by rememberSaveable(uiState.quizPhone) { mutableStateOf(uiState.quizPhone) }
    var referralInput by rememberSaveable(uiState.appliedReferralCode) {
        mutableStateOf(uiState.appliedReferralCode.orEmpty())
    }

    val stepIndex = when (uiState.quizStep) {
        CinePaymentQuizStep.CHOOSE_PLAN -> 1
        CinePaymentQuizStep.ENTER_NAME -> 2
        CinePaymentQuizStep.ENTER_EMAIL -> 3
        CinePaymentQuizStep.ENTER_PHONE -> 4
        CinePaymentQuizStep.REFERRAL_AND_EXTRAS -> 5
        CinePaymentQuizStep.PIX_QR -> 6
    }
    val totalSteps = 6
    val progress = stepIndex / totalSteps.toFloat()

    val isWideStep = uiState.quizStep == CinePaymentQuizStep.CHOOSE_PLAN ||
        uiState.quizStep == CinePaymentQuizStep.REFERRAL_AND_EXTRAS ||
        uiState.quizStep == CinePaymentQuizStep.PIX_QR

    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(
                min = if (isWideStep) 720.dp else 460.dp,
                max = if (isWideStep) 980.dp else 580.dp
            )
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cabeçalho do Quiz: logo + etapa atual + ações rápidas
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BrandWordmark(
                        modifier = Modifier.height(22.dp),
                        contentDescription = "Cine Ultimate"
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0E1D3A),
                        border = BorderStroke(1.dp, AuthPillBorder)
                    ) {
                        Text(
                            text = "Etapa $stepIndex de $totalSteps",
                            style = MaterialTheme.typography.labelSmall,
                            color = CineAuthAccentBlueSoft,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.quizStep == CinePaymentQuizStep.CHOOSE_PLAN) {
                        CineCompactPillButton(
                            text = "Pagar pelo Celular (QR)",
                            onClick = onSwitchToQrCheckout
                        )
                    }
                    CineCompactPillButton(
                        text = if (uiState.quizStep == CinePaymentQuizStep.CHOOSE_PLAN) "← Login" else "← Voltar",
                        onClick = if (uiState.quizStep == CinePaymentQuizStep.CHOOSE_PLAN) onBackToLogin else onPreviousStep
                    )
                }
            }

            // Barra de progresso discreta do Quiz
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(CineAuthAccentBlue, CineAuthAccentBlueBright, AuthEmerald)
                            )
                        )
                )
            }

            if (!uiState.error.isNullOrBlank()) {
                CineStatusPill(text = uiState.error, isError = true)
            }
            if (!uiState.infoBanner.isNullOrBlank() && uiState.quizStep == CinePaymentQuizStep.PIX_QR) {
                CineStatusPill(text = uiState.infoBanner, isError = false)
            }

            AnimatedContent(
                targetState = uiState.quizStep,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                },
                label = "cine_tv_payment_quiz_step"
            ) { step ->
                when (step) {
                    CinePaymentQuizStep.CHOOSE_PLAN -> {
                        val scroll = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scroll),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Escolha o seu plano",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Assinatura de 2 meses ou acesso vitalício sem mensalidade.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CinePlanOptionCard(
                                    badge = "ASSINATURA • 2 MESES",
                                    title = "Plano 2 Meses",
                                    price = formatBrl(CineCheckoutPlanType.SUBSCRIPTION_2M.defaultAmount),
                                    originalPrice = null,
                                    periodLabel = "por 2 meses (60 dias)",
                                    highlights = listOf(
                                        "Acesso completo na TV por 2 meses",
                                        "Até 2 telas simultâneas e 4 perfis",
                                        "Código 50% OFF exclusivo do Vitalício"
                                    ),
                                    selected = uiState.selectedPlan == CineCheckoutPlanType.SUBSCRIPTION_2M,
                                    accentColor = CineAuthAccentBlueSoft,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectPlan(CineCheckoutPlanType.SUBSCRIPTION_2M) }
                                )

                                val lifetimeHasDiscount = uiState.appliedReferralCode != null
                                val lifetimePrice = if (lifetimeHasDiscount) {
                                    uiState.planInfo.formattedDiscountedPrice
                                } else {
                                    uiState.planInfo.formattedPrice
                                }
                                CinePlanOptionCard(
                                    badge = if (lifetimeHasDiscount) "VIP • 50% OFF APLICADO" else "VITALÍCIO • ACEITA 50% OFF",
                                    title = "Plano Vitalício",
                                    price = lifetimePrice,
                                    originalPrice = if (lifetimeHasDiscount) uiState.planInfo.formattedPrice else null,
                                    periodLabel = "pagamento único • sem mensalidade",
                                    highlights = listOf(
                                        "Pague uma vez e use para sempre",
                                        "Aceita código de indicação (50% OFF)",
                                        "Com código: VIP (4 telas, 8 perfis, Cine 3D)"
                                    ),
                                    selected = uiState.selectedPlan == CineCheckoutPlanType.LIFETIME,
                                    accentColor = AuthEmerald,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectPlan(CineCheckoutPlanType.LIFETIME) }
                                )
                            }

                            // Anúncio discreto com a dica do Teste Grátis de 30 dias + indicação 50% OFF
                            if (!uiState.isTrialExpired && uiState.appliedReferralCode == null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF0A1D2E).copy(alpha = 0.85f),
                                    border = BorderStroke(1.dp, AuthEmerald.copy(alpha = 0.34f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CardGiftcard,
                                            contentDescription = null,
                                            tint = AuthEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Dica: inicie o Teste Grátis de 30 dias e indique um amigo para pagar metade do preço no Vitalício (${uiState.planInfo.formattedDiscountedPrice}) + liberar VIP.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color(0xFFD1FAE5),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        CineCompactPillButton(
                                            text = "Testar 30 dias →",
                                            accentBorder = AuthEmerald.copy(alpha = 0.65f),
                                            onClick = onStartFreeTrial
                                        )
                                    }
                                }
                            }

                            CineAuthPillRowButton(
                                title = "Continuar com ${uiState.selectedPlan.displayName}",
                                subtitle = if (uiState.selectedPlan == CineCheckoutPlanType.SUBSCRIPTION_2M) {
                                    "Total: ${uiState.quote.formattedTotalAmount} • Acesso por 2 meses"
                                } else {
                                    "Total: ${uiState.quote.formattedTotalAmount} • Acesso vitalício"
                                },
                                icon = Icons.Default.Check,
                                highlighted = true,
                                modifier = Modifier.focusRequester(primaryFocusRequester),
                                onClick = onAdvanceFromPlan
                            )
                        }
                    }

                    CinePaymentQuizStep.ENTER_NAME -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Qual é o seu nome completo?",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Usamos seu nome para emitir o comprovante do PIX (${uiState.selectedPlan.displayName}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            InputField(
                                value = nameInput,
                                onValueChange = { nameInput = it },
                                placeholder = "Digite seu nome completo",
                                imeAction = ImeAction.Next,
                                onImeAction = { onSubmitName(nameInput) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(primaryFocusRequester)
                            )

                            CineAuthPillRowButton(
                                title = "Continuar",
                                subtitle = "Próxima etapa: seu Gmail da conta",
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                highlighted = true,
                                onClick = { onSubmitName(nameInput) }
                            )
                        }
                    }

                    CinePaymentQuizStep.ENTER_EMAIL -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Qual Gmail você vai usar na conta?",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Sua licença do Cine Ultimate será ativada automaticamente nesse Gmail.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            if (uiState.lockedTrialEmail != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = AuthPillBg,
                                    border = BorderStroke(1.dp, AuthPillBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Gmail vinculado nesta TV: ${uiState.lockedTrialEmail}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CineAuthAccentBlueSoft,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                            } else {
                                InputField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    placeholder = "seuemail@gmail.com",
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next,
                                    onImeAction = { onSubmitEmail(emailInput) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(primaryFocusRequester)
                                )
                            }

                            CineAuthPillRowButton(
                                title = "Continuar",
                                subtitle = "Próxima etapa: WhatsApp com DDD",
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                highlighted = true,
                                modifier = if (uiState.lockedTrialEmail != null) {
                                    Modifier.focusRequester(primaryFocusRequester)
                                } else {
                                    Modifier
                                },
                                onClick = { onSubmitEmail(uiState.lockedTrialEmail ?: emailInput) }
                            )
                        }
                    }

                    CinePaymentQuizStep.ENTER_PHONE -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Qual é o seu WhatsApp com DDD?",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Informe apenas números com DDD (ex: 11999999999) para o pedido PIX.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            InputField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                placeholder = "WhatsApp com DDD (ex: 11999999999)",
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done,
                                onImeAction = { onSubmitPhone(phoneInput) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(primaryFocusRequester)
                            )

                            CineAuthPillRowButton(
                                title = "Continuar para revisão",
                                subtitle = if (uiState.selectedPlan.supportsReferralDiscount) {
                                    "Próxima etapa: código 50% OFF e resumo"
                                } else {
                                    "Próxima etapa: revisão do pedido e PIX"
                                },
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                highlighted = true,
                                onClick = { onSubmitPhone(phoneInput) }
                            )
                        }
                    }

                    CinePaymentQuizStep.REFERRAL_AND_EXTRAS -> {
                        val scroll = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scroll),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Revisão e código de desconto",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Confira seus dados e gere o QR Code PIX na próxima tela.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(0.95f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CinePriceSummaryCard(
                                        planInfo = uiState.planInfo,
                                        selectedPlan = uiState.selectedPlan,
                                        quote = uiState.quote,
                                        isQuoting = uiState.isQuoting
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = AuthPillBg,
                                        border = BorderStroke(1.dp, AuthPillBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "Dados do pedido",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CineAuthAccentBlueSoft,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = uiState.quizName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CineAuthTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = uiState.lockedTrialEmail ?: uiState.quizEmail,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CineAuthTextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = uiState.quizPhone,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CineAuthTextMuted
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1.05f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (uiState.selectedPlan.supportsReferralDiscount) {
                                        CineReferralCodeSection(
                                            planInfo = uiState.planInfo,
                                            appliedCode = uiState.appliedReferralCode,
                                            referralMessage = uiState.referralMessage,
                                            isValidating = uiState.isValidatingReferral,
                                            inputValue = referralInput,
                                            onInputChange = { referralInput = it.uppercase() },
                                            onApply = {
                                                onValidateReferral(
                                                    referralInput,
                                                    uiState.lockedTrialEmail ?: uiState.quizEmail
                                                )
                                            },
                                            onClear = {
                                                referralInput = ""
                                                onClearReferral()
                                            }
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = Color(0xFF0A1429).copy(alpha = 0.90f),
                                            border = BorderStroke(1.dp, AuthPillBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "Código de 50% OFF indisponível neste plano",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = CineAuthTextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "O código de indicação (50% OFF + VIP + brinde grátis) funciona somente no Plano Vitalício.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CineAuthTextSecondary
                                                )
                                                CineCompactPillButton(
                                                    text = "Trocar para Vitalício (aceita 50% OFF)",
                                                    accentBorder = AuthEmerald.copy(alpha = 0.65f),
                                                    onClick = { onSelectPlan(CineCheckoutPlanType.LIFETIME) }
                                                )
                                            }
                                        }
                                    }

                                    if (uiState.planInfo.upsellEnabled) {
                                        CineOrderBumpCard(
                                            planInfo = uiState.planInfo,
                                            quote = uiState.quote,
                                            upsellSelected = uiState.upsellSelected,
                                            onToggleUpsell = onToggleUpsell
                                        )
                                    }
                                }
                            }

                            CineAuthPillRowButton(
                                title = if (uiState.isLoading) {
                                    "Gerando QR Code PIX..."
                                } else {
                                    "Gerar QR Code PIX • ${uiState.quote.formattedTotalAmount}"
                                },
                                subtitle = when {
                                    uiState.selectedPlan == CineCheckoutPlanType.SUBSCRIPTION_2M ->
                                        "Assinatura de 2 meses • Liberação imediata na TV"
                                    uiState.quote.hasDiscount ->
                                        "Vitalício com 50% OFF + VIP + Brinde grátis aplicados"
                                    else ->
                                        "Pagamento único vitalício • Pague pelo app do seu banco"
                                },
                                icon = Icons.Default.QrCode2,
                                highlighted = true,
                                isLoading = uiState.isLoading,
                                modifier = Modifier.focusRequester(primaryFocusRequester),
                                onClick = { if (!uiState.isLoading) onConfirmAndGeneratePix() }
                            )
                        }
                    }

                    CinePaymentQuizStep.PIX_QR -> {
                        val payment = uiState.inlinePixPayment
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color.White,
                                modifier = Modifier.size(216.dp)
                            ) {
                                val bmp = uiState.inlinePixQrBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "QR Code PIX",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp)
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        CircularProgressIndicator(color = CineAuthAccentBlue)
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF0E1D3A),
                                    border = BorderStroke(1.dp, AuthPillBorder)
                                ) {
                                    Text(
                                        text = if (uiState.selectedPlan == CineCheckoutPlanType.SUBSCRIPTION_2M) {
                                            "ASSINATURA 2 MESES"
                                        } else if (uiState.quote.hasDiscount) {
                                            "PLANO VITALÍCIO VIP • 50% OFF"
                                        } else {
                                            "PLANO VITALÍCIO"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (uiState.quote.hasDiscount) AuthEmerald else CineAuthAccentBlueSoft,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }

                                Text(
                                    text = "Valor do PIX: ${formatBrl(payment?.amount ?: uiState.quote.totalAmount)}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                Text(
                                    text = "Abra o app do seu banco, aponte a câmera para o QR Code e confirme o pagamento. Assim que compensar, a confirmação aparece automaticamente aqui na TV.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CineCompactPillButton(
                                        text = if (uiState.isCheckingPayment) "Verificando..." else "Já paguei • Verificar",
                                        selected = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(primaryFocusRequester),
                                        onClick = {
                                            val targetEmail = payment?.email
                                                ?: uiState.lockedTrialEmail
                                                ?: uiState.quizEmail
                                            onCheckPaymentManually(targetEmail)
                                        }
                                    )
                                    CineCompactPillButton(
                                        text = "Alterar dados",
                                        modifier = Modifier.weight(0.75f),
                                        onClick = onPreviousStep
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinePlanOptionCard(
    badge: String,
    title: String,
    price: String,
    originalPrice: String?,
    periodLabel: String,
    highlights: List<String>,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = if (selected) Color(0xFF102247) else Color(0xFF091226)
    val borderColor = if (selected) accentColor else AuthPillBorder

    Card(
        onClick = onClick,
        modifier = modifier,
        shape = CardDefaults.shape(RoundedCornerShape(18.dp)),
        colors = CardDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = Color(0xFF152C5C)
        ),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(if (selected) 1.8.dp else 1.dp, borderColor),
                shape = RoundedCornerShape(18.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.2.dp, Color.White),
                shape = RoundedCornerShape(18.dp)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.02f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(if (selected) accentColor else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) Color.Transparent else CineAuthTextMuted,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF04101E),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = CineAuthTextPrimary,
                fontWeight = FontWeight.Bold
            )

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!originalPrice.isNullOrBlank()) {
                    Text(
                        text = originalPrice,
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDecoration = TextDecoration.LineThrough
                        ),
                        color = CineAuthTextMuted
                    )
                }
                Text(
                    text = price,
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (selected) Color.White else CineAuthTextPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Text(
                text = periodLabel,
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextSecondary
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = Color.White.copy(alpha = 0.08f)
            )

            highlights.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Tela alternativa: Pagamento via QR Code pelo navegador do celular.
 */
@Composable
private fun CineTvQrCheckoutScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onCheckPaymentManually: (String) -> Unit,
    onBackToQuiz: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var email by rememberSaveable(uiState.lockedTrialEmail, uiState.quizEmail) {
        mutableStateOf(uiState.lockedTrialEmail ?: uiState.quizEmail)
    }

    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 640.dp, max = 820.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandWordmark(
                    modifier = Modifier.height(22.dp),
                    contentDescription = "Cine Ultimate"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CineCompactPillButton(
                        text = "← Voltar ao Quiz PIX",
                        onClick = onBackToQuiz
                    )
                    CineCompactPillButton(
                        text = "Login",
                        onClick = onBackToLogin
                    )
                }
            }

            if (!uiState.error.isNullOrBlank()) {
                CineStatusPill(text = uiState.error, isError = true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    modifier = Modifier.size(204.dp)
                ) {
                    val bmp = uiState.checkoutQrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "QR Code Checkout Web",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = CineAuthAccentBlue)
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Pague pelo celular • ${uiState.selectedPlan.displayName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = CineAuthTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Aponte a câmera do celular para pagar ${uiState.quote.formattedTotalAmount} via PIX. A confirmação aparece automaticamente nesta TV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CineAuthTextSecondary
                    )
                    if (uiState.lockedTrialEmail == null) {
                        InputField(
                            value = email,
                            onValueChange = { email = it },
                            placeholder = "Gmail usado no pagamento (opcional)",
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done,
                            onImeAction = { onCheckPaymentManually(email) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    CineCompactPillButton(
                        text = if (uiState.isCheckingPayment) "Verificando pagamento..." else "Já paguei • Verificar agora",
                        selected = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(primaryFocusRequester),
                        onClick = { onCheckPaymentManually(uiState.lockedTrialEmail ?: email) }
                    )
                }
            }
        }
    }
}

/**
 * Tela 4: Animação sóbria e editorial de confirmação de pagamento (sem estética genérica/IA),
 * integrada ao fundo azul escuro Glass Ribbons. Avança automaticamente para a tela de recompensas.
 */
@Composable
private fun CineTvPaymentConfirmedAnimScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onAnimationComplete: () -> Unit
) {
    val ringProgress = remember { Animatable(0f) }
    val checkProgress = remember { Animatable(0f) }
    val contentAlpha = remember { Animatable(0f) }
    val footerProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        ringProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
        checkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = LinearOutSlowInEasing)
        )
        contentAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
        footerProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1500, easing = LinearOutSlowInEasing)
        )
        delay(120)
        onAnimationComplete()
    }

    val planLabel = when {
        uiState.confirmedPlanType == CineCheckoutPlanType.SUBSCRIPTION_2M -> "Assinatura 2 Meses"
        uiState.confirmedHadReferralDiscount -> "Plano Vitalício VIP (50% OFF)"
        else -> "Plano Vitalício"
    }

    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 460.dp, max = 560.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BrandWordmark(
                modifier = Modifier.height(22.dp),
                contentDescription = "Cine Ultimate"
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Anel geométrico + checkmark vetorial progressivo desenhado em Canvas
            Box(
                modifier = Modifier.size(104.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 4.5.dp.toPx()
                    val inset = strokePx + 6.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)

                    // Halo sutil coerente com o azul escuro do app
                    drawCircle(
                        color = AuthEmerald.copy(alpha = 0.08f * ringProgress.value),
                        radius = size.minDimension * 0.48f
                    )

                    // Trilha base discreta
                    drawArc(
                        color = Color.White.copy(alpha = 0.09f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Arco animado de confirmação
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                CineAuthAccentBlueBright,
                                AuthEmerald,
                                CineAuthAccentBlueSoft,
                                AuthEmerald
                            )
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress.value,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Checkmark vetorial desenhado progressivamente via PathMeasure
                    if (checkProgress.value > 0f) {
                        val fullCheck = Path().apply {
                            moveTo(size.width * 0.31f, size.height * 0.52f)
                            lineTo(size.width * 0.44f, size.height * 0.65f)
                            lineTo(size.width * 0.69f, size.height * 0.38f)
                        }
                        val partialCheck = Path()
                        val measure = PathMeasure()
                        measure.setPath(fullCheck, false)
                        measure.getSegment(
                            startDistance = 0f,
                            stopDistance = measure.length * checkProgress.value,
                            destination = partialCheck,
                            startWithMoveTo = true
                        )
                        drawPath(
                            path = partialCheck,
                            color = AuthEmerald,
                            style = Stroke(
                                width = strokePx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = contentAlpha.value },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Pagamento confirmado",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CineAuthTextPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$planLabel • ${formatBrl(uiState.confirmedAmountPaid)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = AuthEmerald,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                val paidEmail = uiState.confirmedPaidEmail ?: uiState.verifiedPaidEmail
                if (!paidEmail.isNullOrBlank()) {
                    Text(
                        text = paidEmail,
                        style = MaterialTheme.typography.labelMedium,
                        color = CineAuthTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Barra fina indicando transição automática para o resumo visual do que foi ganho
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(footerProgress.value.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(AuthEmerald)
                )
            }

            CineCompactPillButton(
                text = "Ver o que você ganhou →",
                selected = true,
                modifier = Modifier.focusRequester(primaryFocusRequester),
                onClick = onAnimationComplete
            )
        }
    }
}

private data class CinePurchaseRewardItem(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color
)

/**
 * Tela 5: Tela visual pós-confirmação mostrando tudo que o cliente ganhou na compra,
 * com opção de voltar para as opções de compra ou seguir para ativar/entrar na conta.
 */
@Composable
private fun CineTvPaymentRewardsScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onReturnToPurchaseOptions: () -> Unit,
    onContinueToAccount: () -> Unit
) {
    val is2Months = uiState.confirmedPlanType == CineCheckoutPlanType.SUBSCRIPTION_2M
    val hasVip = !is2Months && uiState.confirmedHadReferralDiscount
    val hasUpsell = uiState.confirmedHadUpsell

    val planBadge = when {
        is2Months -> "ASSINATURA 2 MESES CONFIRMADA"
        hasVip -> "PLANO VITALÍCIO VIP • 50% OFF CONFIRMADO"
        else -> "PLANO VITALÍCIO CONFIRMADO"
    }

    val rewards = remember(is2Months, hasVip, hasUpsell, uiState.confirmedAmountPaid, uiState.planInfo) {
        when {
            hasVip -> listOf(
                CinePurchaseRewardItem(
                    title = "Acesso Vitalício (50% OFF)",
                    description = "Sem mensalidade para sempre • Pago ${formatBrl(uiState.confirmedAmountPaid)} com desconto de indicação.",
                    icon = Icons.Default.VerifiedUser,
                    accent = AuthEmerald
                ),
                CinePurchaseRewardItem(
                    title = "Até 4 Telas e 8 Perfis VIP",
                    description = "Assista em até 4 dispositivos ao mesmo tempo com 8 perfis privados e PIN.",
                    icon = Icons.Default.Devices,
                    accent = CineAuthAccentBlueBright
                ),
                CinePurchaseRewardItem(
                    title = "Ícones, Cores e Temas VIP",
                    description = "6 ícones exclusivos do app + personalização completa de cores e temas.",
                    icon = Icons.Default.Palette,
                    accent = Color(0xFF60A5FA)
                ),
                CinePurchaseRewardItem(
                    title = "Cine 3D + Addons +18 + Brinde",
                    description = "Botão Cine 3D na barra, addons +18 (com verificação de idade) e ${uiState.planInfo.upsell.name} grátis.",
                    icon = Icons.Default.CardGiftcard,
                    accent = AuthEmerald
                )
            )

            is2Months -> listOf(
                CinePurchaseRewardItem(
                    title = "Acesso Completo por 2 Meses",
                    description = "60 dias liberados no Cine Ultimate TV • Pago ${formatBrl(uiState.confirmedAmountPaid)}.",
                    icon = Icons.Default.VerifiedUser,
                    accent = CineAuthAccentBlueBright
                ),
                CinePurchaseRewardItem(
                    title = "Até 2 Telas e 4 Perfis",
                    description = "Perfis individuais com histórico, favoritos e sincronização automática.",
                    icon = Icons.Default.Devices,
                    accent = Color(0xFF60A5FA)
                ),
                CinePurchaseRewardItem(
                    title = "Catálogo Completo na TV",
                    description = "Filmes, séries, pular abertura/recapitulação e atualizações no app.",
                    icon = Icons.Default.Tv,
                    accent = CineAuthAccentBlueSoft
                ),
                if (hasUpsell) {
                    CinePurchaseRewardItem(
                        title = "Extra: ${uiState.planInfo.upsell.name}",
                        description = uiState.planInfo.upsell.description,
                        icon = Icons.Default.CardGiftcard,
                        accent = AuthEmerald
                    )
                } else {
                    CinePurchaseRewardItem(
                        title = "Upgrade Vitalício Disponível",
                        description = "Quando quiser, você pode migrar para o Plano Vitalício com código 50% OFF.",
                        icon = Icons.Default.Star,
                        accent = AuthEmerald
                    )
                }
            )

            else -> listOf(
                CinePurchaseRewardItem(
                    title = "Acesso Vitalício Completo",
                    description = "Pagamento único de ${formatBrl(uiState.confirmedAmountPaid)} sem mensalidade para assistir quando quiser.",
                    icon = Icons.Default.VerifiedUser,
                    accent = AuthEmerald
                ),
                CinePurchaseRewardItem(
                    title = "Até 2 Telas e 4 Perfis",
                    description = "Perfis separados com histórico, favoritos e sincronização em nuvem.",
                    icon = Icons.Default.Devices,
                    accent = CineAuthAccentBlueBright
                ),
                CinePurchaseRewardItem(
                    title = "Catálogo Completo na TV",
                    description = "Filmes, séries, pular abertura/recapitulação e atualizações integradas.",
                    icon = Icons.Default.Tv,
                    accent = Color(0xFF60A5FA)
                ),
                if (hasUpsell) {
                    CinePurchaseRewardItem(
                        title = "Extra: ${uiState.planInfo.upsell.name}",
                        description = uiState.planInfo.upsell.description,
                        icon = Icons.Default.CardGiftcard,
                        accent = AuthEmerald
                    )
                } else {
                    CinePurchaseRewardItem(
                        title = "Desbloqueie VIP Indicando",
                        description = "Use a aba Indique 50% dentro do app para liberar 4 telas, 8 perfis e Cine 3D.",
                        icon = Icons.Default.Star,
                        accent = CineAuthAccentBlueSoft
                    )
                }
            )
        }
    }

    val scroll = rememberScrollState()
    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 740.dp, max = 960.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0A2420),
                        border = BorderStroke(1.dp, AuthEmerald.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = planBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = AuthEmerald,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Tudo o que você ganhou na sua compra",
                        style = MaterialTheme.typography.headlineSmall,
                        color = CineAuthTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                BrandWordmark(
                    modifier = Modifier.height(22.dp),
                    contentDescription = "Cine Ultimate"
                )
            }

            // Grade visual 2x2 de benefícios conquistados
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CineRewardTile(item = rewards[0], modifier = Modifier.weight(1f))
                    CineRewardTile(item = rewards[1], modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CineRewardTile(item = rewards[2], modifier = Modifier.weight(1f))
                    CineRewardTile(item = rewards[3], modifier = Modifier.weight(1f))
                }
            }

            // Ações: voltar para opções de compra OU criar senha / entrar na conta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CineAuthPillRowButton(
                    title = "Voltar para opções de compra",
                    subtitle = "Ver planos novamente ou gerar outro pedido",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    highlighted = false,
                    modifier = Modifier.weight(0.95f),
                    onClick = onReturnToPurchaseOptions
                )
                CineAuthPillRowButton(
                    title = if (uiState.confirmedPaidHasAccount) "Entrar na minha conta" else "Criar senha e ativar conta",
                    subtitle = uiState.confirmedPaidEmail ?: "Continuar para o Cine Ultimate",
                    icon = Icons.Default.Check,
                    highlighted = true,
                    accentColor = AuthEmerald,
                    modifier = Modifier
                        .weight(1.05f)
                        .focusRequester(primaryFocusRequester),
                    onClick = onContinueToAccount
                )
            }
        }
    }
}

@Composable
private fun CineRewardTile(
    item: CinePurchaseRewardItem,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF091328).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.30f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(item.accent.copy(alpha = 0.14f))
                    .border(1.dp, item.accent.copy(alpha = 0.40f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = item.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CineAuthTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Botão Pill inspirado na Imagem 1: superfície translúcida escura, ícone à esquerda,
 * texto limpo e círculo com seta `→` à direita que acende no foco D-pad.
 */
@Composable
private fun CineAuthPillRowButton(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    accentColor: Color = CineAuthAccentBlueBright,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> AuthPillFocusedBg
        highlighted -> Color(0xFF0E1B36).copy(alpha = 0.94f)
        else -> AuthPillBg
    }
    val borderColor = when {
        focused -> Color.White.copy(alpha = 0.92f)
        highlighted -> accentColor.copy(alpha = 0.65f)
        else -> AuthPillBorder
    }
    val arrowCircleBg = when {
        focused || highlighted -> accentColor
        else -> Color.White.copy(alpha = 0.08f)
    }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        shape = CardDefaults.shape(RoundedCornerShape(999.dp)),
        colors = CardDefaults.colors(
            containerColor = bgColor,
            focusedContainerColor = AuthPillFocusedBg
        ),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, borderColor),
                shape = RoundedCornerShape(999.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color.White),
                shape = RoundedCornerShape(999.dp)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused || highlighted) Color.White else CineAuthAccentBlueSoft,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CineAuthTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (focused) Color(0xFFDBEAFE) else CineAuthTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(arrowCircleBg),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CineCompactPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentBorder: Color? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
        colors = ButtonDefaults.colors(
            containerColor = if (selected) CineAuthAccentBlue else AuthPillBg,
            contentColor = Color.White,
            focusedContainerColor = CineAuthAccentBlueBright,
            focusedContentColor = Color.White
        ),
        border = ButtonDefaults.border(
            border = Border(
                border = BorderStroke(
                    1.dp,
                    accentBorder ?: if (selected) CineAuthAccentBlueSoft else AuthPillBorder
                ),
                shape = RoundedCornerShape(999.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color.White),
                shape = RoundedCornerShape(999.dp)
            )
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CineStatusPill(
    text: String,
    isError: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) Color(0xFF2D0E18) else Color(0xFF0A2420),
        border = BorderStroke(
            1.dp,
            if (isError) Color(0xFFF87171).copy(alpha = 0.55f) else AuthEmerald.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) Color(0xFFFECACA) else Color(0xFFA7F3D0),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CinePriceSummaryCard(
    planInfo: CinePlanInfo,
    selectedPlan: CineCheckoutPlanType,
    quote: CineReferralQuote,
    isQuoting: Boolean
) {
    val is2Months = selectedPlan == CineCheckoutPlanType.SUBSCRIPTION_2M
    val showDiscount = !is2Months && quote.hasDiscount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0A1429).copy(alpha = 0.90f),
        border = BorderStroke(
            1.dp,
            if (showDiscount) AuthEmerald.copy(alpha = 0.55f) else AuthPillBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        is2Months -> "Assinatura 2 Meses"
                        showDiscount -> "Plano Vitalício VIP • 50% OFF"
                        else -> "Plano Vitalício"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (showDiscount) AuthEmerald else CineAuthTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (isQuoting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = CineAuthAccentBlueSoft
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showDiscount) {
                    Text(
                        text = quote.formattedAnchorAmount,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = TextDecoration.LineThrough
                        ),
                        color = CineAuthTextMuted
                    )
                }
                Text(
                    text = quote.formattedTotalAmount,
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (showDiscount) AuthEmerald else Color.White,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (is2Months) "por 2 meses" else "pagamento único",
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Text(
                text = when {
                    is2Months -> "Acesso completo por 60 dias • Até ${planInfo.standardMaxProfiles} perfis."
                    showDiscount -> "Inclui até ${planInfo.vipMaxProfiles} perfis + 4 telas + Cine 3D + brinde grátis."
                    else -> "Inclui até ${planInfo.standardMaxProfiles} perfis • Use um código para 50% OFF + VIP (${planInfo.vipMaxProfiles} perfis)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextSecondary
            )
        }
    }
}

@Composable
private fun CineReferralCodeSection(
    planInfo: CinePlanInfo,
    appliedCode: String?,
    referralMessage: String?,
    isValidating: Boolean,
    inputValue: String,
    onInputChange: (String) -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit,
    helperNote: String? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF081122).copy(alpha = 0.88f),
        border = BorderStroke(
            1.dp,
            if (!appliedCode.isNullOrBlank()) AuthEmerald.copy(alpha = 0.55f) else AuthPillBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Código de indicação (${planInfo.discountPercent}% OFF + VIP)",
                style = MaterialTheme.typography.labelMedium,
                color = if (!appliedCode.isNullOrBlank()) AuthEmerald else CineAuthTextPrimary,
                fontWeight = FontWeight.SemiBold
            )

            if (!appliedCode.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "✓ Código $appliedCode ativo",
                            style = MaterialTheme.typography.bodySmall,
                            color = AuthEmerald,
                            fontWeight = FontWeight.Bold
                        )
                        if (!referralMessage.isNullOrBlank()) {
                            Text(
                                text = referralMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA7F3D0),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    CineCompactPillButton(
                        text = "Remover",
                        onClick = onClear
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InputField(
                        value = inputValue,
                        onValueChange = onInputChange,
                        placeholder = "Digite o código do amigo",
                        imeAction = ImeAction.Done,
                        onImeAction = onApply,
                        modifier = Modifier.weight(1f)
                    )
                    CineCompactPillButton(
                        text = if (isValidating) "..." else "Aplicar",
                        selected = true,
                        onClick = { if (!isValidating) onApply() }
                    )
                }
                if (!helperNote.isNullOrBlank()) {
                    Text(
                        text = helperNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = CineAuthTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CineOrderBumpCard(
    planInfo: CinePlanInfo,
    quote: CineReferralQuote,
    upsellSelected: Boolean,
    onToggleUpsell: (Boolean) -> Unit
) {
    val isGift = quote.hasDiscount
    val checked = isGift || upsellSelected
    val upsell = planInfo.upsell
    val borderColor = when {
        isGift -> AuthEmerald
        checked -> CineAuthAccentBlueSoft
        else -> AuthPillBorder
    }
    val containerColor = when {
        isGift -> Color(0xFF0A2620)
        checked -> Color(0xFF122447)
        else -> Color(0xFF091122)
    }

    Card(
        onClick = { if (!isGift) onToggleUpsell(!upsellSelected) },
        modifier = Modifier.fillMaxWidth(),
        shape = CardDefaults.shape(RoundedCornerShape(16.dp)),
        colors = CardDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = if (isGift) Color(0xFF0F362D) else Color(0xFF182F5C)
        ),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(16.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, if (isGift) Color(0xFF6EE7B7) else Color.White),
                shape = RoundedCornerShape(16.dp)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.015f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            isGift -> Color(0xFF10B981)
                            checked -> CineAuthAccentBlueBright
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        1.5.dp,
                        if (checked) Color.Transparent else CineAuthTextMuted,
                        RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isGift) "BRINDE GRÁTIS COM INDICAÇÃO" else upsell.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGift) AuthEmerald else CineAuthAccentBlueSoft,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = upsell.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = CineAuthTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = upsell.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = if (isGift) "GRÁTIS" else "+ ${upsell.formattedAmount}",
                style = MaterialTheme.typography.labelLarge,
                color = if (isGift) AuthEmerald else Color.White,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
