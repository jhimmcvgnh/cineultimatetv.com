@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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

    LaunchedEffect(uiState.mode) {
        primaryFocusRequester.requestFocusAfterFrames(frames = 3)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070C))
    ) {
        CineAnimatedAtmosphere(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pane: Signature Cine Ultimate Obsidian Smoke Hero Card
                CineTvBrandHeroPane(
                    uiState = uiState,
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                )

                // Right Pane: Animated Glass Action Card (Paywall / QR PIX / Inline PIX / Login)
                Box(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    CineTvAnimatedGlassCard(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = uiState.mode,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "cineTvAuthMode"
                        ) { mode ->
                            when (mode) {
                                CineTvAuthMode.PAYWALL -> CineTvPaywallCardContent(
                                    uiState = uiState,
                                    initialFocusRequester = primaryFocusRequester,
                                    onStartQrCheckout = viewModel::startQrCheckout,
                                    onOpenInlinePix = viewModel::openInlinePixMode,
                                    onStartFreeTrial = viewModel::startFreeTrial,
                                    onOpenExistingLogin = viewModel::openExistingAccountLogin
                                )

                                CineTvAuthMode.QR_CHECKOUT -> CineTvQrCheckoutContent(
                                    uiState = uiState,
                                    initialFocusRequester = primaryFocusRequester,
                                    onValidateReferral = { code -> viewModel.validateReferralCode(code) },
                                    onClearReferral = viewModel::clearReferralCode,
                                    onToggleUpsell = viewModel::setUpsellSelected,
                                    onVerifyEmail = viewModel::verifyPaidEmailManually,
                                    onRegenerateQr = viewModel::startQrCheckout,
                                    onBack = viewModel::returnToPaywall
                                )

                                CineTvAuthMode.INLINE_PIX -> CineTvInlinePixContent(
                                    uiState = uiState,
                                    initialFocusRequester = primaryFocusRequester,
                                    onValidateReferral = viewModel::validateReferralCode,
                                    onClearReferral = viewModel::clearReferralCode,
                                    onToggleUpsell = viewModel::setUpsellSelected,
                                    onGeneratePix = viewModel::generateInlinePix,
                                    onBack = viewModel::returnToPaywall
                                )

                                CineTvAuthMode.AUTH_FORM -> CineTvAuthFormContent(
                                    uiState = uiState,
                                    initialFocusRequester = primaryFocusRequester,
                                    onValidateReferral = viewModel::validateReferralCode,
                                    onClearReferral = viewModel::clearReferralCode,
                                    onSubmit = viewModel::submitAuth,
                                    onToggleMode = viewModel::toggleAuthMode,
                                    onBackToPaywall = viewModel::returnToPaywall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CineTvBrandHeroPane(
    uiState: CineTvAuthUiState,
    modifier: Modifier = Modifier
) {
    CineSmokePaperCard(
        modifier = modifier,
        cornerRadius = 26
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandWordmark(
                    contentDescription = "Cine Ultimate",
                    modifier = Modifier.height(42.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CineAuthAccentBlue.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, CineAuthAccentBlueBright.copy(alpha = 0.42f))
                ) {
                    Text(
                        text = if (uiState.isTrialExpired) {
                            "⏳ TESTE GRÁTIS DE 20 DIAS ENCERRADO"
                        } else {
                            "CINE ULTIMATE TV • 4K ULTRA HD"
                        },
                        color = CineAuthAccentBlueSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = "Filmes, Séries e Canais na sua TV",
                    color = CineAuthTextPrimary,
                    fontSize = 30.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (uiState.isTrialExpired && !uiState.lockedTrialEmail.isNullOrBlank()) {
                        "Seu período de teste grátis (${uiState.lockedTrialEmail}) encerrou. Conclua o pagamento único de ${uiState.quote.formattedTotalAmount} usando o mesmo Gmail para continuar assistindo."
                    } else {
                        "Experiência exclusiva para Android TV com controle remoto, áudio dublado/legendado, perfis com PIN e liberação automática via PIX."
                    },
                    color = Color(0xFFAEBFD9),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeroBenefitRow(
                        if (uiState.quote.hasDiscount) {
                            "Pagamento Único: ${uiState.planInfo.formattedDiscountedPrice} (${uiState.quote.discountPercent}% OFF com indicação)"
                        } else {
                            "Pagamento Único: ${uiState.planInfo.formattedPrice} (ou ${uiState.planInfo.formattedDiscountedPrice} com código ${uiState.planInfo.discountPercent}% OFF)"
                        }
                    )
                    HeroBenefitRow("Teste Grátis de 20 dias na TV (${uiState.planInfo.standardMaxProfiles} perfis no padrão)")
                    HeroBenefitRow("Indicação libera VIP (até ${uiState.planInfo.vipMaxProfiles} perfis + Temas VIP) + Brinde Grátis")
                    HeroBenefitRow("Mesma conta e perfis sincronizados entre celular e TV")
                    HeroBenefitRow("Liberação imediata após confirmação do PIX no app")
                }

                if (!uiState.appliedReferralCode.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "✓ Código ${uiState.appliedReferralCode} ativo: ${uiState.quote.formattedBaseAmount} (${uiState.quote.discountPercent}% OFF) + VIP + Brinde Grátis!",
                            color = Color(0xFF6EE7B7),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (!uiState.lockedTrialEmail.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.36f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🔒 TV vinculada ao Gmail ${uiState.lockedTrialEmail}. Use este mesmo Gmail no pagamento ou login.",
                            color = Color(0xFFFDE68A),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBenefitRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "✓",
            color = CineAuthAccentBlueSoft,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = text,
            color = Color(0xFFE2E8F0),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun CineTvAnimatedGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cineTvCardBeams")
    val beamCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beamCycle"
    )
    val haloBreath by infiniteTransition.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.46f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "haloBreath"
    )

    val cardRadius = 22.dp
    val cardShape = RoundedCornerShape(cardRadius)

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val cornerPx = cardRadius.toPx()
                    drawRoundRect(
                        color = CineAuthAccentBlueBright.copy(alpha = haloBreath * 0.24f),
                        topLeft = Offset(-2.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()),
                        cornerRadius = CornerRadius(cornerPx + 2.dp.toPx()),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(CineAuthCardGlass)
                .drawWithCache {
                    val gridStep = 28.dp.toPx()
                    onDrawBehind {
                        val w = size.width
                        val h = size.height
                        val gridColor = Color.White.copy(alpha = 0.022f)
                        var x = -h
                        while (x < w + h) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x + h, h), strokeWidth = 0.7f)
                            drawLine(gridColor, Offset(x + h, 0f), Offset(x, h), strokeWidth = 0.7f)
                            x += gridStep
                        }
                        drawCineCardLightBeamsAndCorners(
                            cycle = beamCycle,
                            haloBreath = haloBreath,
                            cornerRadiusPx = cardRadius.toPx()
                        )
                    }
                }
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            CineAuthAccentBlueSoft.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.08f),
                            CineAuthAccentBlue.copy(alpha = 0.20f)
                        )
                    ),
                    shape = cardShape
                )
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun CineTvPaywallCardContent(
    uiState: CineTvAuthUiState,
    initialFocusRequester: FocusRequester,
    onStartQrCheckout: () -> Unit,
    onOpenInlinePix: () -> Unit,
    onStartFreeTrial: () -> Unit,
    onOpenExistingLogin: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CineEmblemBadge()

        Text(
            text = "Acesso Exclusivo",
            color = CineAuthTextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Escolha como liberar o Cine Ultimate na sua TV:",
            color = CineAuthTextSecondary,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center
        )

        if (uiState.quote.hasDiscount && !uiState.appliedReferralCode.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF10B981).copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "🎁 Indicação ${uiState.appliedReferralCode} ativa: ${uiState.quote.formattedTotalAmount} (${uiState.quote.discountPercent}% OFF + VIP + Brinde Grátis)",
                    color = Color(0xFF6EE7B7),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }

        uiState.error?.let { err ->
            CineErrorBanner(err)
        }

        Spacer(modifier = Modifier.height(2.dp))

        CineTvPrimaryButton(
            text = "📱 Pagar no App via PIX (${uiState.quote.formattedTotalAmount})",
            onClick = onOpenInlinePix,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(initialFocusRequester)
        )

        CineTvSecondaryButton(
            text = "⚡ Pagar via QR Code no Celular (${uiState.quote.formattedTotalAmount})",
            onClick = onStartQrCheckout,
            modifier = Modifier.fillMaxWidth()
        )

        if (!uiState.isTrialExpired) {
            CineTvSecondaryButton(
                text = if (!uiState.lockedTrialEmail.isNullOrBlank()) {
                    "🎁 Entrar no Teste Grátis (${uiState.lockedTrialEmail})"
                } else {
                    "🎁 Teste Grátis de 20 Dias (Criar Conta)"
                },
                onClick = onStartFreeTrial,
                modifier = Modifier.fillMaxWidth()
            )
        }

        CineTvSecondaryButton(
            text = "🔑 Já tenho conta cadastrada • Fazer Login",
            onClick = onOpenExistingLogin,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = if (uiState.quote.hasDiscount) {
                "Total com indicação: ${uiState.quote.formattedTotalAmount}. Inclui VIP (${uiState.planInfo.vipMaxProfiles} perfis) e Brinde grátis!"
            } else {
                "Sem mensalidade: ${uiState.planInfo.formattedPrice} padrão ou ${uiState.planInfo.formattedDiscountedPrice} com código de indicação."
            },
            color = CineAuthTextMuted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CineTvQrCheckoutContent(
    uiState: CineTvAuthUiState,
    initialFocusRequester: FocusRequester,
    onValidateReferral: (String) -> Unit,
    onClearReferral: () -> Unit,
    onToggleUpsell: (Boolean) -> Unit,
    onVerifyEmail: (String) -> Unit,
    onRegenerateQr: () -> Unit,
    onBack: () -> Unit
) {
    var manualEmail by rememberSaveable(uiState.lockedTrialEmail) {
        mutableStateOf(uiState.lockedTrialEmail.orEmpty())
    }
    var showManualVerify by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "⚡ Pagamento PIX • ${uiState.quote.formattedTotalAmount}",
            color = CineAuthTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Aponte a câmera do celular para o QR Code abaixo e conclua o PIX. A TV detectará a aprovação automaticamente:",
            color = CineAuthTextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center
        )

        val qrBitmap = remember(uiState.checkoutQrBitmap) { uiState.checkoutQrBitmap?.asImageBitmap() }
        if (qrBitmap != null) {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = qrBitmap,
                    contentDescription = "QR Code Checkout Cine Ultimate",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CineAuthSecondaryBg)
                    .border(1.dp, CineAuthSecondaryBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CineAuthAccentBlueSoft, modifier = Modifier.size(28.dp))
            }
        }

        CineReferralCodeSection(
            appliedCode = uiState.appliedReferralCode,
            planInfo = uiState.planInfo,
            isValidating = uiState.isValidatingReferral,
            referralMessage = uiState.referralMessage,
            onApply = onValidateReferral,
            onClear = onClearReferral
        )

        if (uiState.planInfo.upsellEnabled) {
            CineOrderBumpCard(
                planInfo = uiState.planInfo,
                quote = uiState.quote,
                upsellSelected = uiState.upsellSelected,
                onToggleUpsell = onToggleUpsell
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0E1627),
            border = BorderStroke(1.dp, CineAuthAccentBlueBright.copy(alpha = 0.36f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = CineAuthAccentBlueSoft,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Aguardando confirmação automática do PIX...",
                    color = Color(0xFFBFDBFE),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (showManualVerify) {
            InputField(
                value = manualEmail,
                onValueChange = { if (uiState.lockedTrialEmail == null) manualEmail = it },
                placeholder = "Gmail usado no pagamento PIX",
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
                onImeAction = { onVerifyEmail(manualEmail) },
                modifier = Modifier.fillMaxWidth()
            )
            CineTvPrimaryButton(
                text = if (uiState.isCheckingPayment) "Verificando..." else "✓ Confirmar Pagamento do Gmail",
                enabled = !uiState.isCheckingPayment,
                onClick = { onVerifyEmail(manualEmail) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        uiState.error?.let { CineErrorBanner(it) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CineTvPrimaryButton(
                text = if (showManualVerify) "Novo QR" else "✓ Já paguei • Verificar",
                onClick = {
                    if (showManualVerify) onRegenerateQr() else showManualVerify = true
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(initialFocusRequester)
            )
            CineTvSecondaryButton(
                text = "← Voltar",
                onClick = onBack,
                modifier = Modifier.weight(0.75f)
            )
        }
    }
}

@Composable
private fun CineTvInlinePixContent(
    uiState: CineTvAuthUiState,
    initialFocusRequester: FocusRequester,
    onValidateReferral: (String, String?) -> Unit,
    onClearReferral: () -> Unit,
    onToggleUpsell: (Boolean) -> Unit,
    onGeneratePix: (name: String, email: String, phone: String) -> Unit,
    onBack: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable(uiState.lockedTrialEmail) {
        mutableStateOf(uiState.lockedTrialEmail.orEmpty())
    }
    var phone by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        val payment = uiState.inlinePixPayment
        if (payment != null) {
            val chargedText = formatBrl(payment.amount)
            Text(
                text = "⚡ PIX Mercado Pago • $chargedText",
                color = CineAuthTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Abra o app do seu banco e escaneie o QR Code PIX gerado para ${payment.email}:",
                color = CineAuthTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center
            )

            if (payment.upsellIncludedFree || !payment.referralCode.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildString {
                            append("✓ Benefícios ativos no PIX")
                            payment.referralCode?.let { append(" • Código $it") }
                            if (payment.upsellIncludedFree) append(" • Brinde Order Bump Grátis")
                        },
                        color = Color(0xFF6EE7B7),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            val qrImg = remember(uiState.inlinePixQrBitmap) { uiState.inlinePixQrBitmap?.asImageBitmap() }
            if (qrImg != null) {
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrImg,
                        contentDescription = "QR Code PIX Mercado Pago",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF0E1627),
                border = BorderStroke(1.dp, Color(0xFF00BFA5).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF4DD0E1),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Verificando aprovação do PIX em tempo real...",
                        color = Color(0xFFBFDBFE),
                        fontSize = 12.sp
                    )
                }
            }

            CineTvSecondaryButton(
                text = "← Voltar",
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(initialFocusRequester)
            )
        } else {
            Text(
                text = "⚡ PIX Direto na TV • ${uiState.quote.formattedTotalAmount}",
                color = CineAuthTextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Preencha seus dados, aplique código 50% OFF (opcional) e gere o QR PIX na tela:",
                color = CineAuthTextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )

            InputField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Seu Nome Completo",
                imeAction = ImeAction.Next,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(initialFocusRequester)
            )

            InputField(
                value = email,
                onValueChange = { if (uiState.lockedTrialEmail == null) email = it },
                placeholder = "Seu Gmail (será seu login no app)",
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
                modifier = Modifier.fillMaxWidth()
            )

            InputField(
                value = phone,
                onValueChange = { phone = it },
                placeholder = "Telefone / WhatsApp com DDD",
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Done,
                onImeAction = { onGeneratePix(name, email, phone) },
                modifier = Modifier.fillMaxWidth()
            )

            CineReferralCodeSection(
                appliedCode = uiState.appliedReferralCode,
                planInfo = uiState.planInfo,
                isValidating = uiState.isValidatingReferral,
                referralMessage = uiState.referralMessage,
                onApply = { code -> onValidateReferral(code, email) },
                onClear = onClearReferral
            )

            if (uiState.planInfo.upsellEnabled) {
                CineOrderBumpCard(
                    planInfo = uiState.planInfo,
                    quote = uiState.quote,
                    upsellSelected = uiState.upsellSelected,
                    onToggleUpsell = onToggleUpsell
                )
            }

            CinePriceSummaryCard(
                planInfo = uiState.planInfo,
                quote = uiState.quote
            )

            uiState.error?.let { CineErrorBanner(it) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CineTvPrimaryButton(
                    text = if (uiState.isLoading) "Gerando PIX..." else "⚡ Gerar PIX ${uiState.quote.formattedTotalAmount}",
                    enabled = !uiState.isLoading,
                    onClick = { onGeneratePix(name, email, phone) },
                    modifier = Modifier.weight(1f)
                )
                CineTvSecondaryButton(
                    text = "← Voltar",
                    enabled = !uiState.isLoading,
                    onClick = onBack,
                    modifier = Modifier.weight(0.65f)
                )
            }
        }
    }
}

@Composable
private fun CineTvAuthFormContent(
    uiState: CineTvAuthUiState,
    initialFocusRequester: FocusRequester,
    onValidateReferral: (String, String?) -> Unit,
    onClearReferral: () -> Unit,
    onSubmit: (email: String, password: String) -> Unit,
    onToggleMode: () -> Unit,
    onBackToPaywall: () -> Unit
) {
    val lockedEmail = uiState.verifiedPaidEmail ?: uiState.lockedTrialEmail
    var email by rememberSaveable(lockedEmail) { mutableStateOf(lockedEmail.orEmpty()) }
    var password by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CineEmblemBadge()

        Text(
            text = when {
                uiState.isSignUp && uiState.isTrialFlow -> "Teste Grátis • 20 Dias"
                uiState.isSignUp -> "Criar Conta Principal (Host)"
                else -> "Entrar no Cine Ultimate"
            },
            color = CineAuthTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Text(
            text = when {
                uiState.verifiedPaidEmail != null && uiState.isSignUp ->
                    "Pagamento aprovado! Crie sua senha para o Gmail ${uiState.verifiedPaidEmail}."
                uiState.verifiedPaidEmail != null ->
                    "Pagamento aprovado! Entre com a senha do seu Gmail ${uiState.verifiedPaidEmail}."
                uiState.isSignUp && uiState.isTrialFlow ->
                    "Informe seu Gmail (@gmail.com) e crie uma senha para liberar 20 dias grátis nesta TV."
                uiState.isSignUp ->
                    "Informe o mesmo Gmail usado no pagamento PIX de ${uiState.quote.formattedTotalAmount}."
                else ->
                    "Entre com o Gmail e senha da sua conta Cine Ultimate (funciona a mesma conta do celular)."
            },
            color = CineAuthTextSecondary,
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            textAlign = TextAlign.Center
        )

        uiState.infoBanner?.let { info ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CineAuthAccentBlue.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CineAuthAccentBlueBright.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = info,
                    color = Color(0xFF93C5FD),
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        InputField(
            value = email,
            onValueChange = { if (lockedEmail == null) email = it },
            placeholder = if (uiState.isSignUp && uiState.isTrialFlow) {
                "Seu Gmail (@gmail.com)"
            } else {
                "Seu Gmail"
            },
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(initialFocusRequester)
        )

        InputField(
            value = password,
            onValueChange = { password = it },
            placeholder = "Senha (mínimo 6 caracteres)",
            keyboardType = KeyboardType.Password,
            isPassword = true,
            imeAction = ImeAction.Done,
            onImeAction = { onSubmit(email, password) },
            modifier = Modifier.fillMaxWidth()
        )

        if (uiState.isSignUp) {
            if (uiState.isTrialFlow && uiState.appliedReferralCode == null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "🎁 Tem um código de indicação? Ganhe ${uiState.planInfo.discountPercent}% OFF (${uiState.planInfo.formattedDiscountedPrice}) + VIP (${uiState.planInfo.vipMaxProfiles} perfis & Temas VIP) + Brinde do Order Bump grátis!",
                        color = Color(0xFFA7F3D0),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            CineReferralCodeSection(
                appliedCode = uiState.appliedReferralCode,
                planInfo = uiState.planInfo,
                isValidating = uiState.isValidatingReferral,
                referralMessage = uiState.referralMessage,
                onApply = { code -> onValidateReferral(code, email) },
                onClear = onClearReferral
            )
        }

        uiState.error?.let { CineErrorBanner(it) }

        CineTvPrimaryButton(
            text = when {
                uiState.isLoading -> "Conectando..."
                uiState.isSignUp && uiState.isTrialFlow -> "🎁 Ativar Teste Grátis de 20 Dias"
                uiState.isSignUp -> "Criar Conta e Entrar"
                else -> "Entrar no Cine Ultimate"
            },
            enabled = !uiState.isLoading,
            onClick = { onSubmit(email, password) },
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CineTvSecondaryButton(
                text = if (uiState.isSignUp) "Já tenho conta" else "Criar conta",
                enabled = !uiState.isLoading,
                onClick = onToggleMode,
                modifier = Modifier.weight(1f)
            )
            CineTvSecondaryButton(
                text = "← Pagamento PIX",
                enabled = !uiState.isLoading,
                onClick = onBackToPaywall,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CineReferralCodeSection(
    appliedCode: String?,
    planInfo: CinePlanInfo,
    isValidating: Boolean,
    referralMessage: String?,
    onApply: (String) -> Unit,
    onClear: () -> Unit
) {
    var codeInput by rememberSaveable { mutableStateOf("") }

    if (!appliedCode.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF10B981).copy(alpha = 0.14f),
            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "✓ Código $appliedCode aplicado (${planInfo.discountPercent}% OFF)",
                        color = Color(0xFF6EE7B7),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = referralMessage
                            ?: "VIP (até ${planInfo.vipMaxProfiles} perfis) + Order Bump Grátis!",
                        color = Color(0xFFA7F3D0),
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                }
                CineTvSecondaryButton(
                    text = "Remover",
                    onClick = onClear,
                    modifier = Modifier.width(96.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InputField(
                value = codeInput,
                onValueChange = { codeInput = it.uppercase() },
                placeholder = "Código de indicação (${planInfo.discountPercent}% OFF)",
                imeAction = ImeAction.Done,
                onImeAction = { onApply(codeInput) },
                modifier = Modifier.weight(1f)
            )
            CineTvSecondaryButton(
                text = if (isValidating) "..." else "Aplicar",
                enabled = !isValidating && codeInput.trim().length >= 3,
                onClick = { onApply(codeInput) },
                modifier = Modifier.width(104.dp)
            )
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
        isGift -> Color(0xFF34D399)
        checked -> CineAuthAccentBlueSoft
        else -> CineAuthSecondaryBorder
    }
    val containerColor = when {
        isGift -> Color(0xFF0B2922)
        checked -> Color(0xFF132242)
        else -> Color(0xFF0D1322)
    }

    Card(
        onClick = { if (!isGift) onToggleUpsell(!upsellSelected) },
        modifier = Modifier.fillMaxWidth(),
        shape = CardDefaults.shape(RoundedCornerShape(14.dp)),
        colors = CardDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = if (isGift) Color(0xFF10382E) else Color(0xFF182B52)
        ),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, if (isGift) Color(0xFF6EE7B7) else Color.White),
                shape = RoundedCornerShape(14.dp)
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.015f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isGift) Color(0xFF10B981).copy(alpha = 0.25f) else CineAuthAccentBlue.copy(alpha = 0.24f),
                border = BorderStroke(
                    1.dp,
                    if (isGift) Color(0xFF34D399).copy(alpha = 0.6f) else CineAuthAccentBlueSoft.copy(alpha = 0.45f)
                )
            ) {
                Text(
                    text = if (isGift) "🎁 BRINDE GRÁTIS COM INDICAÇÃO" else upsell.badge,
                    color = if (isGift) Color(0xFF6EE7B7) else Color(0xFF93C5FD),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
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
                            if (checked) Color.Transparent else Color(0xFF94A3B8),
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

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = upsell.name,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (upsell.description.isNotBlank()) {
                        Text(
                            text = if (isGift) {
                                "Incluído automaticamente sem custo extra com seu código de indicação!"
                            } else {
                                upsell.description
                            },
                            color = Color(0xFFAEBFD9),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (isGift) {
                        Text(
                            text = upsell.formattedAmount,
                            color = Color(0xFF94A3B8),
                            fontSize = 10.5.sp,
                            textDecoration = TextDecoration.LineThrough
                        )
                        Text(
                            text = "GRÁTIS",
                            color = Color(0xFF34D399),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    } else {
                        Text(
                            text = "+ ${upsell.formattedAmount}",
                            color = if (checked) Color(0xFF93C5FD) else Color(0xFFE2E8F0),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CinePriceSummaryCard(
    planInfo: CinePlanInfo,
    quote: CineReferralQuote
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0B111E),
        border = BorderStroke(1.dp, CineAuthSecondaryBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (quote.hasDiscount) {
                        "Plano Cine Ultimate (${quote.discountPercent}% OFF)"
                    } else {
                        "Plano Acesso Completo"
                    },
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.5.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (quote.hasDiscount) {
                        Text(
                            text = quote.formattedAnchorAmount,
                            color = Color(0xFF64748B),
                            fontSize = 11.sp,
                            textDecoration = TextDecoration.LineThrough
                        )
                    }
                    Text(
                        text = quote.formattedBaseAmount,
                        color = if (quote.hasDiscount) Color(0xFF6EE7B7) else Color(0xFFE2E8F0),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (planInfo.upsellEnabled && (quote.upsellSelected || quote.upsellIncludedFree)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = planInfo.upsell.name,
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (quote.upsellIncludedFree) "GRÁTIS (R$ 0,00)" else "+ ${quote.formattedUpsellAmount}",
                        color = if (quote.upsellIncludedFree) Color(0xFF34D399) else Color(0xFF93C5FD),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Total no PIX",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = quote.formattedTotalAmount,
                    color = if (quote.hasDiscount) Color(0xFF34D399) else Color(0xFF60A5FA),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun CineEmblemBadge() {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(CineAuthAccentBlue.copy(alpha = 0.36f), Color(0xFF0D1422))
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(CineAuthAccentBlueSoft.copy(alpha = 0.65f), Color.White.copy(alpha = 0.15f))
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun CineErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0x33C62828),
        border = BorderStroke(1.dp, Color(0x66EF4444)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = Color(0xFFFCA5A5),
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun CineTvPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        shape = ButtonDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ButtonDefaults.colors(
            containerColor = CineAuthAccentBlue,
            focusedContainerColor = CineAuthAccentBlueBright,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            disabledContainerColor = CineAuthAccentBlue.copy(alpha = 0.45f),
            disabledContentColor = Color.White.copy(alpha = 0.6f)
        ),
        border = ButtonDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, CineAuthAccentBlueSoft.copy(alpha = 0.38f)),
                shape = RoundedCornerShape(14.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color.White),
                shape = RoundedCornerShape(14.dp)
            )
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.03f)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CineTvSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        shape = ButtonDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ButtonDefaults.colors(
            containerColor = CineAuthSecondaryBg,
            focusedContainerColor = Color(0xFF1A2948),
            contentColor = CineAuthTextPrimary,
            focusedContentColor = Color.White,
            disabledContainerColor = CineAuthSecondaryBg.copy(alpha = 0.45f),
            disabledContentColor = CineAuthTextPrimary.copy(alpha = 0.5f)
        ),
        border = ButtonDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, CineAuthSecondaryBorder),
                shape = RoundedCornerShape(14.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, CineAuthAccentBlueSoft),
                shape = RoundedCornerShape(14.dp)
            )
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.02f)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}
