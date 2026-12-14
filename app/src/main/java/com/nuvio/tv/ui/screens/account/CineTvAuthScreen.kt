@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import com.nuvio.tv.core.auth.CinePlanInfo
import com.nuvio.tv.core.auth.CineReferralQuote
import com.nuvio.tv.core.auth.formatBrl
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames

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
        if (uiState.mode != CineTvAuthMode.PAYWALL) {
            viewModel.returnToPaywall()
        } else {
            onExitApp()
        }
    }

    LaunchedEffect(uiState.mode, uiState.isSignUp, uiState.isTrialFlow) {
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
                        onOpenPayment = viewModel::openInlinePixMode,
                        onVerifyConfirmedEmail = { email -> viewModel.verifyPaidEmailManually(email) }
                    )

                    CineTvAuthMode.AUTH_FORM -> CineTvAuthFormScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onSubmit = viewModel::submitAuth,
                        onValidateReferral = viewModel::validateReferralCode,
                        onClearReferral = viewModel::clearReferralCode,
                        onOpenPayment = viewModel::openInlinePixMode,
                        onStartFreeTrial = viewModel::startFreeTrial,
                        onBack = viewModel::returnToPaywall
                    )

                    CineTvAuthMode.INLINE_PIX,
                    CineTvAuthMode.QR_CHECKOUT -> CineTvPaymentScreen(
                        uiState = uiState,
                        primaryFocusRequester = primaryFocusRequester,
                        onSwitchToInlinePix = viewModel::openInlinePixMode,
                        onSwitchToQrCheckout = viewModel::startQrCheckout,
                        onGenerateInlinePix = viewModel::generateInlinePix,
                        onResetInlinePix = viewModel::openInlinePixMode,
                        onCheckPaymentManually = viewModel::verifyPaidEmailManually,
                        onValidateReferral = viewModel::validateReferralCode,
                        onClearReferral = viewModel::clearReferralCode,
                        onToggleUpsell = viewModel::setUpsellSelected,
                        onStartFreeTrial = viewModel::startFreeTrial,
                        onBackToLogin = viewModel::returnToPaywall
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

            // Pill 3: Ir para a tela dedicada de Pagamento PIX
            val priceSubtitle = if (uiState.quote.hasDiscount) {
                "50% OFF aplicado • ${uiState.quote.formattedTotalAmount} (pagamento único)"
            } else {
                "Pagamento único ${uiState.quote.formattedTotalAmount} • Sem mensalidade"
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
 * Tela 3: Tela dedicada e separada de Pagamento PIX (com anúncio discreto de Teste Grátis 30 dias + 50% OFF).
 */
@Composable
private fun CineTvPaymentScreen(
    uiState: CineTvAuthUiState,
    primaryFocusRequester: FocusRequester,
    onSwitchToInlinePix: () -> Unit,
    onSwitchToQrCheckout: () -> Unit,
    onGenerateInlinePix: (String, String, String) -> Unit,
    onResetInlinePix: () -> Unit,
    onCheckPaymentManually: (String) -> Unit,
    onValidateReferral: (String, String?) -> Unit,
    onClearReferral: () -> Unit,
    onToggleUpsell: (Boolean) -> Unit,
    onStartFreeTrial: () -> Unit,
    onBackToLogin: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable(uiState.lockedTrialEmail) {
        mutableStateOf(uiState.lockedTrialEmail.orEmpty())
    }
    var phone by rememberSaveable { mutableStateOf("") }
    var referralInput by rememberSaveable(uiState.appliedReferralCode) {
        mutableStateOf(uiState.appliedReferralCode.orEmpty())
    }
    val leftScroll = rememberScrollState()
    val rightScroll = rememberScrollState()
    val isInlinePix = uiState.mode == CineTvAuthMode.INLINE_PIX

    CineGlassAuthCardContainer(
        modifier = Modifier
            .widthIn(min = 760.dp, max = 1020.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header bar: título + alternador PIX na TV / QR Celular + voltar ao login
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
                    Column {
                        Text(
                            text = "Assinatura Vitalícia • Pagamento Único",
                            style = MaterialTheme.typography.titleMedium,
                            color = CineAuthTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sem mensalidade • Liberação automática após o PIX",
                            style = MaterialTheme.typography.labelSmall,
                            color = CineAuthTextSecondary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CineCompactPillButton(
                        text = "PIX na TV",
                        selected = isInlinePix,
                        onClick = onSwitchToInlinePix
                    )
                    CineCompactPillButton(
                        text = "QR Celular",
                        selected = !isInlinePix,
                        onClick = onSwitchToQrCheckout
                    )
                    CineCompactPillButton(
                        text = "← Login",
                        onClick = onBackToLogin
                    )
                }
            }

            // Anúncio discreto com a dica do Teste Grátis de 30 dias + indicação 50% OFF
            if (!uiState.isTrialExpired && !uiState.quote.hasDiscount) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A1D2E).copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, AuthEmerald.copy(alpha = 0.34f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CardGiftcard,
                            contentDescription = null,
                            tint = AuthEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Dica: comece pelo Teste Grátis de 30 dias e indique um amigo para pagar metade do preço (${uiState.planInfo.formattedDiscountedPrice}) + ganhar VIP quando for assinar.",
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

            if (!uiState.error.isNullOrBlank()) {
                CineStatusPill(text = uiState.error, isError = true)
            }
            if (!uiState.infoBanner.isNullOrBlank()) {
                CineStatusPill(text = uiState.infoBanner, isError = false)
            }

            // Corpo widescreen 2 colunas para TV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Coluna esquerda: Resumo de preço + Código de Indicação + Order Bump
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .verticalScroll(leftScroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CinePriceSummaryCard(
                        planInfo = uiState.planInfo,
                        quote = uiState.quote,
                        isQuoting = uiState.isQuoting
                    )

                    CineReferralCodeSection(
                        planInfo = uiState.planInfo,
                        appliedCode = uiState.appliedReferralCode,
                        referralMessage = uiState.referralMessage,
                        isValidating = uiState.isValidatingReferral,
                        inputValue = referralInput,
                        onInputChange = { referralInput = it.uppercase() },
                        onApply = { onValidateReferral(referralInput, uiState.lockedTrialEmail ?: email) },
                        onClear = {
                            referralInput = ""
                            onClearReferral()
                        }
                    )

                    if (uiState.planInfo.upsellEnabled) {
                        CineOrderBumpCard(
                            planInfo = uiState.planInfo,
                            quote = uiState.quote,
                            upsellSelected = uiState.upsellSelected,
                            onToggleUpsell = onToggleUpsell
                        )
                    }
                }

                // Coluna direita: Fluxo PIX na TV OU QR Checkout Web
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .verticalScroll(rightScroll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isInlinePix) {
                        val payment = uiState.inlinePixPayment
                        if (payment == null) {
                            Text(
                                text = "Gerar PIX direto na TV",
                                style = MaterialTheme.typography.titleMedium,
                                color = CineAuthTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth()
                            )
                            InputField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = "Seu nome completo",
                                imeAction = ImeAction.Next,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(primaryFocusRequester)
                            )
                            if (uiState.lockedTrialEmail != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = AuthPillBg,
                                    border = BorderStroke(1.dp, AuthPillBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Gmail vinculado: ${uiState.lockedTrialEmail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CineAuthAccentBlueSoft,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                    )
                                }
                            } else {
                                InputField(
                                    value = email,
                                    onValueChange = { email = it },
                                    placeholder = "Seu Gmail (@gmail.com)",
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            InputField(
                                value = phone,
                                onValueChange = { phone = it },
                                placeholder = "WhatsApp com DDD (ex: 11999999999)",
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Done,
                                onImeAction = {
                                    onGenerateInlinePix(name, uiState.lockedTrialEmail ?: email, phone)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            CineAuthPillRowButton(
                                title = if (uiState.isLoading) "Gerando QR Code PIX..." else "Gerar QR Code PIX • ${uiState.quote.formattedTotalAmount}",
                                subtitle = if (uiState.quote.hasDiscount) "50% OFF + VIP + Brinde grátis aplicados" else "Pague pelo app do seu banco",
                                icon = Icons.Default.QrCode2,
                                highlighted = true,
                                isLoading = uiState.isLoading,
                                onClick = {
                                    if (!uiState.isLoading) {
                                        onGenerateInlinePix(name, uiState.lockedTrialEmail ?: email, phone)
                                    }
                                }
                            )
                        } else {
                            // QR Code PIX gerado
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White,
                                modifier = Modifier.size(188.dp)
                            ) {
                                val bmp = uiState.inlinePixQrBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "QR Code PIX",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(10.dp)
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        CircularProgressIndicator(color = CineAuthAccentBlue)
                                    }
                                }
                            }

                            Text(
                                text = "Valor do PIX: ${formatBrl(payment.amount)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = CineAuthTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Escaneie no app do banco • A TV libera automaticamente",
                                style = MaterialTheme.typography.bodySmall,
                                color = CineAuthTextSecondary,
                                textAlign = TextAlign.Center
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
                                    onClick = { onCheckPaymentManually(payment.email) }
                                )
                                CineCompactPillButton(
                                    text = "Novo PIX",
                                    modifier = Modifier.weight(0.75f),
                                    onClick = onResetInlinePix
                                )
                            }
                        }
                    } else {
                        // QR Checkout Web pelo celular
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            modifier = Modifier.size(188.dp)
                        ) {
                            val bmp = uiState.checkoutQrBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "QR Code Checkout Web",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp)
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    CircularProgressIndicator(color = CineAuthAccentBlue)
                                }
                            }
                        }

                        Text(
                            text = "Aponte a câmera do celular para pagar ${uiState.quote.formattedTotalAmount}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CineAuthTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )

                        if (uiState.lockedTrialEmail == null) {
                            InputField(
                                value = email,
                                onValueChange = { email = it },
                                placeholder = "Gmail usado no pagamento (verificação manual)",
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
    quote: CineReferralQuote,
    isQuoting: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0A1429).copy(alpha = 0.90f),
        border = BorderStroke(
            1.dp,
            if (quote.hasDiscount) AuthEmerald.copy(alpha = 0.55f) else AuthPillBorder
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
                    text = if (quote.hasDiscount) "Plano VIP • 50% OFF" else planInfo.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (quote.hasDiscount) AuthEmerald else CineAuthTextPrimary,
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
                if (quote.hasDiscount) {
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
                    color = if (quote.hasDiscount) AuthEmerald else Color.White,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "pagamento único",
                    style = MaterialTheme.typography.labelSmall,
                    color = CineAuthTextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Text(
                text = if (quote.hasDiscount) {
                    "Inclui até ${planInfo.vipMaxProfiles} perfis + Temas VIP + brinde grátis."
                } else {
                    "Inclui até ${planInfo.standardMaxProfiles} perfis • Use um código para 50% OFF + VIP (${planInfo.vipMaxProfiles} perfis)."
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
