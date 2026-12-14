@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import android.graphics.Bitmap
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.auth.CineSessionPersistence
import com.nuvio.tv.core.network.CineBackendConfig
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

private val ReferralCardBg = Color(0xFF0A1326).copy(alpha = 0.92f)
private val ReferralCardBorder = Color(0xFF4F8BFF).copy(alpha = 0.28f)
private val ReferralEmerald = Color(0xFF34D399)

@Composable
fun ReferralHubScreen(
    showBuiltInHeader: Boolean = true,
    viewModel: AccountViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val hostSession by CineSessionPersistence.hostSessionFlow.collectAsState()
    val adultUnlocked by viewModel.adultAddonsUnlocked.collectAsState()
    val adultVerification by viewModel.adultVerification.collectAsState()
    val refreshFocusRequester = remember { FocusRequester() }
    var postSignupCode by rememberSaveable { mutableStateOf("") }
    var cpfInput by rememberSaveable { mutableStateOf("") }
    var birthDayInput by rememberSaveable { mutableStateOf("") }
    var birthMonthInput by rememberSaveable { mutableStateOf("") }
    var birthYearInput by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()

    val plan = uiState.planInfo
    val myCode = hostSession?.referralCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    val referredBy = hostSession?.referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    val referralUses = hostSession?.referralUsesCount ?: 0
    val hasDiscount = hostSession?.hasDiscount == true || referredBy != null || referralUses > 0
    val vipUnlocked = hostSession?.hasReferralVipRewards == true
    val maxProfiles = hostSession?.resolvedMaxProfiles ?: if (vipUnlocked) plan.vipMaxProfiles else plan.standardMaxProfiles
    val maxScreens = hostSession?.resolvedMaxSimultaneousScreens ?: if (vipUnlocked) 4 else 2
    val isAdultVerified = hostSession?.userId?.let { uid ->
        adultVerification != null && adultVerification?.userId == uid
    } == true
    val effectivePrice = hostSession?.formattedEffectiveAmount?.takeIf { it.isNotBlank() }
        ?: if (hasDiscount) plan.formattedDiscountedPrice else plan.formattedPrice

    LaunchedEffect(isAdultVerified) {
        if (isAdultVerified) {
            // Clear sensitive CPF text from memory immediately after successful verification
            cpfInput = ""
            birthDayInput = ""
            birthMonthInput = ""
            birthYearInput = ""
        }
    }

    val shareQrBitmap by produceState<Bitmap?>(initialValue = null, key1 = myCode) {
        value = if (myCode != null) {
            withContext(Dispatchers.Default) {
                val shareUrl = "${CineBackendConfig.checkoutUrl}?code=${URLEncoder.encode(myCode, "UTF-8")}"
                runCatching { QrCodeGenerator.generate(shareUrl, 320, margin = 1) }.getOrNull()
            }
        } else {
            null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAccountStatus(silent = true)
        refreshFocusRequester.requestFocusAfterFrames(frames = 3)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF060C1A),
                        Color(0xFF091327),
                        NuvioTheme.colors.Background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 36.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Cabeçalho
            if (showBuiltInHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(CineAuthAccentBlue.copy(alpha = 0.22f))
                                .border(1.dp, CineAuthAccentBlueSoft.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = null,
                                tint = CineAuthAccentBlueSoft,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Indique e Ganhe 50% OFF + VIP",
                                style = MaterialTheme.typography.headlineSmall,
                                color = CineAuthTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Compartilhe seu código com amigos, pague metade do preço e libere até ${plan.vipMaxProfiles} perfis + Temas VIP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CineAuthTextSecondary
                            )
                        }
                    }
                }
            }

            // Linha superior de métricas rápidas da conta
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ReferralStatCard(
                    title = "Seu valor atual",
                    value = effectivePrice,
                    caption = if (hasDiscount) "${plan.discountPercent}% OFF ativo" else "Padrão • indique para ${plan.formattedDiscountedPrice}",
                    accent = if (hasDiscount) ReferralEmerald else CineAuthAccentBlueSoft,
                    modifier = Modifier.weight(1f)
                )
                ReferralStatCard(
                    title = "Status VIP & Telas",
                    value = if (vipUnlocked) "VIP • $maxScreens telas" else "Padrão • $maxScreens telas",
                    caption = "Até $maxProfiles perfis${if (vipUnlocked) " • Ícones + Cores VIP" else " • VIP libera ${plan.vipMaxProfiles} perfis"}",
                    accent = if (vipUnlocked) ReferralEmerald else CineAuthAccentBlueSoft,
                    modifier = Modifier.weight(1f)
                )
                ReferralStatCard(
                    title = "Amigos indicados",
                    value = "$referralUses",
                    caption = if (referralUses > 0) "Indicação confirmada!" else "Indique 1 amigo para ativar",
                    accent = if (referralUses > 0) ReferralEmerald else CineAuthAccentBlueSoft,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!uiState.referralFeedbackMessage.isNullOrBlank()) {
                ReferralNoticeBanner(text = uiState.referralFeedbackMessage!!, isError = false)
            }
            if (!uiState.referralErrorMessage.isNullOrBlank()) {
                ReferralNoticeBanner(text = uiState.referralErrorMessage!!, isError = true)
            }

            // Corpo principal em 2 colunas (TV widescreen)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Coluna esquerda: Seu código em destaque + QR Code + Botão Atualizar
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ReferralCardBg,
                    border = BorderStroke(1.dp, ReferralCardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "SEU CÓDIGO DE DIVULGAÇÃO",
                            style = MaterialTheme.typography.labelMedium,
                            color = CineAuthAccentBlueSoft,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF050B18),
                                    border = BorderStroke(1.5.dp, CineAuthAccentBlueBright.copy(alpha = 0.65f))
                                ) {
                                    Text(
                                        text = myCode ?: "CARREGANDO...",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 3.sp
                                        ),
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = "Envie este código ou escaneie o QR Code ao lado com o celular para abrir o link com seu desconto já aplicado.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CineAuthTextSecondary
                                )
                            }

                            if (shareQrBitmap != null) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    modifier = Modifier.size(126.dp)
                                ) {
                                    Image(
                                        bitmap = shareQrBitmap!!.asImageBitmap(),
                                        contentDescription = "QR Code de indicação",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { viewModel.refreshAccountStatus(silent = false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .focusRequester(refreshFocusRequester),
                            shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
                            colors = ButtonDefaults.colors(
                                containerColor = CineAuthAccentBlue,
                                contentColor = Color.White,
                                focusedContainerColor = CineAuthAccentBlueBright,
                                focusedContentColor = Color.White
                            ),
                            border = ButtonDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(2.dp, Color.White),
                                    shape = RoundedCornerShape(999.dp)
                                )
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                        ) {
                            if (uiState.isRefreshingAccountStatus) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = if (uiState.isRefreshingAccountStatus) "Atualizando status..." else "Atualizar status e benefícios",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Coluna direita: Tutorial leve em 3 passos + Aplicar código de amigo
                Column(
                    modifier = Modifier.weight(1.05f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = ReferralCardBg,
                        border = BorderStroke(1.dp, ReferralCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = ReferralEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Como funciona (tutorial rápido)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            ReferralTutorialStep(
                                number = "1",
                                title = "Compartilhe seu código",
                                description = "Passe seu código para um amigo ou escaneie o QR Code no celular para mandar no WhatsApp."
                            )
                            ReferralTutorialStep(
                                number = "2",
                                title = "Seu amigo usa no Teste de 30 dias ou PIX",
                                description = "Ele digita seu código ao criar o Teste Grátis de 30 dias ou direto na tela de pagamento."
                            )
                            ReferralTutorialStep(
                                number = "3",
                                title = "Vocês dois ganham 50% OFF + VIP Completo",
                                description = "O acesso cai para ${plan.formattedDiscountedPrice} e libera automaticamente até 4 telas simultâneas, ${plan.vipMaxProfiles} perfis, 6 ícones exclusivos, cores/temas VIP e addons +18 (com verificação de idade)."
                            )
                        }
                    }

                    // Recompensas automáticas liberadas com código 50% OFF
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = ReferralCardBg,
                        border = BorderStroke(
                            1.dp,
                            if (vipUnlocked) ReferralEmerald.copy(alpha = 0.45f) else ReferralCardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (vipUnlocked) "✓ Suas Recompensas VIP Ativas" else "Recompensas liberadas ao usar código 50% OFF",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (vipUnlocked) ReferralEmerald else CineAuthTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "• Mais telas simultâneas (até 4 telas) e até ${plan.vipMaxProfiles} perfis\n" +
                                    "• Mais ícones exclusivos do app (6 ícones) e avatares VIP\n" +
                                    "• Cores e personalizações (Temas VIP, cores com gradiente e fundos de perfil)\n" +
                                    "• 3 novos addons +18 exclusivos (somente após verificação de CPF e idade)",
                                style = MaterialTheme.typography.labelSmall,
                                color = CineAuthTextSecondary
                            )
                        }
                    }

                    // Aplicar código de um amigo (se ainda não aplicou)
                    if (referredBy == null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ReferralCardBg,
                            border = BorderStroke(1.dp, ReferralCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Recebeu o código de um amigo?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CineAuthTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    InputField(
                                        value = postSignupCode,
                                        onValueChange = { postSignupCode = it.uppercase() },
                                        placeholder = "Digite o código recebido",
                                        imeAction = ImeAction.Done,
                                        onImeAction = {
                                            if (postSignupCode.isNotBlank() && !uiState.isApplyingReferral) {
                                                viewModel.applyReferralCode(postSignupCode)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            if (postSignupCode.isNotBlank() && !uiState.isApplyingReferral) {
                                                viewModel.applyReferralCode(postSignupCode)
                                            }
                                        },
                                        modifier = Modifier.height(42.dp),
                                        shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
                                        colors = ButtonDefaults.colors(
                                            containerColor = Color(0xFF10B981),
                                            contentColor = Color(0xFF042016),
                                            focusedContainerColor = Color(0xFF34D399),
                                            focusedContentColor = Color(0xFF042016)
                                        ),
                                        border = ButtonDefaults.border(
                                            focusedBorder = Border(
                                                border = BorderStroke(2.dp, Color.White),
                                                shape = RoundedCornerShape(999.dp)
                                            )
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (uiState.isApplyingReferral) "Aplicando..." else "Aplicar",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF09241E),
                            border = BorderStroke(1.dp, ReferralEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = ReferralEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Código $referredBy já aplicado na sua conta — 50% OFF + VIP garantidos!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD1FAE5),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Seção dedicada: Addons +18 exclusivos (somente após verificação de idade + CPF)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = ReferralCardBg,
                border = BorderStroke(
                    1.dp,
                    when {
                        adultUnlocked -> ReferralEmerald.copy(alpha = 0.55f)
                        vipUnlocked -> CineAuthAccentBlueSoft.copy(alpha = 0.45f)
                        else -> ReferralCardBorder
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isAdultVerified) Icons.Default.VerifiedUser else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (adultUnlocked) ReferralEmerald else CineAuthAccentBlueSoft,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Addons +18 Exclusivos (Recompensa 50% OFF • Verificação Obrigatória)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CineAuthTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Nenhum catálogo ou resultado +18 aparece no app ou na busca antes da verificação de idade.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CineAuthTextSecondary
                            )
                        }
                    }

                    if (!uiState.adultVerificationMessage.isNullOrBlank()) {
                        ReferralNoticeBanner(text = uiState.adultVerificationMessage!!, isError = false)
                    }
                    if (!uiState.adultVerificationError.isNullOrBlank()) {
                        ReferralNoticeBanner(text = uiState.adultVerificationError!!, isError = true)
                    }

                    when {
                        !vipUnlocked -> {
                            Text(
                                text = "Aplique um código de indicação de 50% OFF acima (ou indique um amigo) para liberar o acesso à verificação de idade e aos 3 addons +18 exclusivos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CineAuthTextMuted
                            )
                        }

                        !isAdultVerified -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF071326),
                                border = BorderStroke(1.dp, CineAuthAccentBlueSoft.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "🔒 Proteção contra vazamento de dados (LGPD): seu CPF e data de nascimento são validados localmente apenas para confirmar maioridade (+18) e nunca são salvos em texto, enviados ou exibidos em logs (apenas um hash irreversível é mantido).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFBFDBFE),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                InputField(
                                    value = cpfInput,
                                    onValueChange = { raw -> cpfInput = raw.filter { it.isDigit() }.take(11) },
                                    placeholder = "CPF (11 números)",
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                    modifier = Modifier.weight(1.5f)
                                )
                                InputField(
                                    value = birthDayInput,
                                    onValueChange = { raw -> birthDayInput = raw.filter { it.isDigit() }.take(2) },
                                    placeholder = "Dia (DD)",
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                    modifier = Modifier.weight(0.65f)
                                )
                                InputField(
                                    value = birthMonthInput,
                                    onValueChange = { raw -> birthMonthInput = raw.filter { it.isDigit() }.take(2) },
                                    placeholder = "Mês (MM)",
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                    modifier = Modifier.weight(0.65f)
                                )
                                InputField(
                                    value = birthYearInput,
                                    onValueChange = { raw -> birthYearInput = raw.filter { it.isDigit() }.take(4) },
                                    placeholder = "Ano (AAAA)",
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                    onImeAction = {
                                        if (!uiState.isVerifyingAdultAge) {
                                            viewModel.verifyAdultAgeAndUnlockAddons(
                                                cpf = cpfInput,
                                                day = birthDayInput,
                                                month = birthMonthInput,
                                                year = birthYearInput
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(0.85f)
                                )
                            }

                            Button(
                                onClick = {
                                    if (!uiState.isVerifyingAdultAge) {
                                        viewModel.verifyAdultAgeAndUnlockAddons(
                                            cpf = cpfInput,
                                            day = birthDayInput,
                                            month = birthMonthInput,
                                            year = birthYearInput
                                        )
                                    }
                                },
                                modifier = Modifier.height(42.dp),
                                shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
                                colors = ButtonDefaults.colors(
                                    containerColor = CineAuthAccentBlue,
                                    contentColor = Color.White,
                                    focusedContainerColor = CineAuthAccentBlueBright,
                                    focusedContentColor = Color.White
                                ),
                                border = ButtonDefaults.border(
                                    focusedBorder = Border(
                                        border = BorderStroke(2.dp, Color.White),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (uiState.isVerifyingAdultAge) "Verificando..." else "Verificar CPF e liberar addons +18",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (adultUnlocked) {
                                        "✓ Verificado (+18) • 3 addons adultos ativos nos catálogos e busca."
                                    } else {
                                        "Verificado (+18) • Conteúdo adulto oculto e bloqueado em todo o app."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (adultUnlocked) Color(0xFFD1FAE5) else CineAuthTextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { viewModel.setAdultAddonsEnabled(!adultUnlocked) },
                                    modifier = Modifier.height(40.dp),
                                    shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
                                    colors = ButtonDefaults.colors(
                                        containerColor = if (adultUnlocked) Color(0xFF7F1D1D) else Color(0xFF10B981),
                                        contentColor = if (adultUnlocked) Color.White else Color(0xFF042016),
                                        focusedContainerColor = if (adultUnlocked) Color(0xFF991B1B) else Color(0xFF34D399),
                                        focusedContentColor = if (adultUnlocked) Color.White else Color(0xFF042016)
                                    ),
                                    border = ButtonDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, Color.White),
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (adultUnlocked) "Ocultar +18" else "Reativar +18",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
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
private fun ReferralStatCard(
    title: String,
    value: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ReferralCardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextMuted,
                letterSpacing = 0.8.sp
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReferralTutorialStep(
    number: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(CineAuthAccentBlue.copy(alpha = 0.25f))
                .border(1.dp, CineAuthAccentBlueSoft.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthAccentBlueSoft,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = CineAuthTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = CineAuthTextSecondary
            )
        }
    }
}

@Composable
private fun ReferralNoticeBanner(
    text: String,
    isError: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) Color(0xFF2B0F1A) else Color(0xFF0A2620),
        border = BorderStroke(
            1.dp,
            if (isError) Color(0xFFF87171).copy(alpha = 0.55f) else ReferralEmerald.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) Color(0xFFFECACA) else Color(0xFFA7F3D0),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}
