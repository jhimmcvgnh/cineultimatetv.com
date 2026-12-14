@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import com.nuvio.tv.ui.theme.NuvioPrimitives
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.contentTextDirection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VpnKey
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.core.auth.SavedHostSession
import com.nuvio.tv.domain.model.AuthState
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R

@Composable
fun AccountSettingsContent(
    uiState: AccountUiState,
    viewModel: AccountViewModel,
    onNavigateToAuthQrSignIn: () -> Unit = {},
    initialFocusRequester: FocusRequester? = null
) {
    if (uiState.authState is AuthState.FullAccount) {
        SignedInAccountSettingsContent(
            uiState = uiState,
            viewModel = viewModel,
            initialFocusRequester = initialFocusRequester
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when (val authState = uiState.authState) {
            is AuthState.Loading -> {
                item(key = "account_loading") {
                    Text(
                        text = stringResource(R.string.account_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NuvioTheme.colors.TextSecondary
                    )
                }
            }

            is AuthState.SignedOut -> {
                item(key = "account_signed_out_info") {
                    Text(
                        text = stringResource(R.string.account_sync_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary
                    )
                }
                item(key = "account_sync_note_signed_out") {
                    AccountInlineNote(text = stringResource(R.string.account_sync_restart_note))
                }
                item(key = "account_sign_in_qr") {
                    SettingsActionButton(
                        icon = Icons.Default.VpnKey,
                        title = stringResource(
                            if (viewModel.usesEmailPasswordLogin) R.string.account_signin_email_title else R.string.account_signin_qr_title
                        ),
                        subtitle = stringResource(
                            if (viewModel.usesEmailPasswordLogin) R.string.account_signin_email_subtitle else R.string.account_signin_qr_subtitle
                        ),
                        onClick = onNavigateToAuthQrSignIn,
                        modifier = if (initialFocusRequester != null) {
                            Modifier.focusRequester(initialFocusRequester)
                        } else {
                            Modifier
                        }
                    )
                }
            }

            is AuthState.FullAccount -> Unit

        }
    }
}

@Composable
private fun SignedInAccountSettingsContent(
    uiState: AccountUiState,
    viewModel: AccountViewModel,
    initialFocusRequester: FocusRequester?
) {
    val listState = rememberLazyListState()
    var showSignOutConfirmation by remember { mutableStateOf(false) }
    var referralInput by rememberSaveable { mutableStateOf("") }
    val hostSession by viewModel.hostSession.collectAsState()
    val planInfo = uiState.planInfo

    LaunchedEffect(uiState.authState) {
        if (uiState.authState is AuthState.FullAccount) {
            viewModel.refreshAccountStatus(silent = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = NuvioTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val authState = uiState.authState as AuthState.FullAccount
            item(key = "account_status") {
                StatusCard(label = stringResource(R.string.account_signed_in_label), value = authState.email)
            }
            item(key = "cine_plan_and_vip_status") {
                PlanAndVipStatusCard(
                    hostSession = hostSession,
                    planInfo = planInfo
                )
            }
            item(key = "cine_referral_highlight") {
                ReferralHighlightCard(
                    hostSession = hostSession,
                    discountPercent = planInfo.discountPercent,
                    discountedPrice = planInfo.formattedDiscountedPrice
                )
            }
            item(key = "cine_refresh_status") {
                SettingsActionButton(
                    icon = Icons.Default.Refresh,
                    title = if (uiState.isRefreshingAccountStatus) "Atualizando status..." else "Atualizar status da conta",
                    subtitle = "Sincroniza VIP, preço efetivo, indicações e limite de perfis (/api/auth/me)",
                    onClick = { viewModel.refreshAccountStatus(silent = false) },
                    modifier = if (initialFocusRequester != null) {
                        Modifier.focusRequester(initialFocusRequester)
                    } else {
                        Modifier
                    }
                )
            }

            if (hostSession?.referredByCode.isNullOrBlank()) {
                item(key = "cine_apply_referral_card") {
                    ApplyReferralPostSignupCard(
                        codeInput = referralInput,
                        onCodeChange = {
                            referralInput = it.uppercase()
                            viewModel.clearReferralMessages()
                        },
                        discountPercent = planInfo.discountPercent,
                        discountedPrice = planInfo.formattedDiscountedPrice,
                        vipMaxProfiles = planInfo.vipMaxProfiles,
                        isApplying = uiState.isApplyingReferral,
                        onApply = { viewModel.applyReferralCode(referralInput) }
                    )
                }
            }

            uiState.referralFeedbackMessage?.let { feedback ->
                item(key = "cine_referral_feedback") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF10B981).copy(alpha = 0.14f), RoundedCornerShape(NuvioTheme.radii.sm))
                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.45f), RoundedCornerShape(NuvioTheme.radii.sm))
                            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm)
                    ) {
                        Text(
                            text = feedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF6EE7B7),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            uiState.referralErrorMessage?.let { err ->
                item(key = "cine_referral_error") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x33C62828), RoundedCornerShape(NuvioTheme.radii.sm))
                            .border(1.dp, Color(0x66EF4444), RoundedCornerShape(NuvioTheme.radii.sm))
                            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm)
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFCA5A5),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            item(key = "account_sync_note_signed_in") {
                AccountInlineNote(text = stringResource(R.string.account_sync_restart_note))
            }

            val overview = uiState.syncOverview
            if (overview != null) {
                item(key = "account_sync_overview") { SyncOverviewCard(overview) }
            } else if (uiState.isSyncOverviewLoading) {
                item(key = "account_sync_overview_loading") { SyncOverviewLoadingCard() }
            }
        }

        SignOutSettingsButton(
            onClick = { showSignOutConfirmation = true }
        )
    }

    if (showSignOutConfirmation) {
        AccountSignOutConfirmationDialog(
            onConfirm = {
                viewModel.signOut()
                showSignOutConfirmation = false
            },
            onDismiss = { showSignOutConfirmation = false }
        )
    }
}

@Composable
private fun PlanAndVipStatusCard(
    hostSession: SavedHostSession?,
    planInfo: com.nuvio.tv.core.auth.CinePlanInfo
) {
    val vipUnlocked = hostSession?.vipUnlocked == true
    val maxProfiles = hostSession?.resolvedMaxProfiles ?: planInfo.standardMaxProfiles
    val hasDiscount = hostSession?.hasDiscount == true
    val effectivePrice = hostSession?.formattedEffectiveAmount
        ?: if (hasDiscount) planInfo.formattedDiscountedPrice else planInfo.formattedPrice
    val planTitle = when {
        hostSession?.isTrial == true -> {
            val days = hostSession.trialDaysRemaining
            if (days > 0) "Teste Grátis Ativo • Restam $days dia(s)"
            else "Teste Grátis Ativo (30 dias)"
        }
        else -> "Plano Acesso Completo Ativo"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = NuvioTheme.colors.BackgroundCard,
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .border(
                width = 1.dp,
                color = if (vipUnlocked) Color(0xFFFBBF24).copy(alpha = 0.45f) else NuvioTheme.colors.Border,
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = planTitle,
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (hasDiscount) {
                    "$effectivePrice (${hostSession?.discountPercent ?: planInfo.discountPercent}% OFF)"
                } else {
                    effectivePrice
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hasDiscount) Color(0xFF34D399) else Color(0xFF93C5FD),
                fontWeight = FontWeight.Bold
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (vipUnlocked) Color(0xFFFBBF24) else NuvioTheme.colors.TextTertiary
            )
            val maxScreens = hostSession?.resolvedMaxSimultaneousScreens ?: if (vipUnlocked) 4 else 2
            Text(
                text = if (vipUnlocked) {
                    "VIP Liberado • até $maxScreens telas simultâneas • $maxProfiles perfis • Ícones, Cores VIP e +18"
                } else {
                    "Plano Padrão • até $maxScreens telas • $maxProfiles perfis (aplique indicação 50% para liberar VIP completo)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (vipUnlocked) Color(0xFFFDE68A) else NuvioTheme.colors.TextSecondary,
                fontWeight = if (vipUnlocked) FontWeight.SemiBold else FontWeight.Normal
            )
        }

        if (hostSession?.upsellUnlocked == true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CardGiftcard,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = Color(0xFF34D399)
                )
                Text(
                    text = "Brinde Pacote VIP & Extras liberado na conta",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF6EE7B7),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ReferralHighlightCard(
    hostSession: SavedHostSession?,
    discountPercent: Int,
    discountedPrice: String
) {
    val myCode = hostSession?.referralCode
    val usesCount = hostSession?.referralUsesCount ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = NuvioTheme.colors.Secondary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .border(
                width = 1.dp,
                color = NuvioTheme.colors.Secondary.copy(alpha = 0.38f),
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Seu Código de Indicação ($discountPercent% OFF)",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF93C5FD),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Amigos indicados: $usesCount",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF6EE7B7),
                fontWeight = FontWeight.SemiBold
            )
        }

        if (!myCode.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF06080E), RoundedCornerShape(8.dp))
                    .border(1.dp, NuvioTheme.colors.Secondary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(vertical = 8.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = myCode,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = "Compartilhe na TV ou celular: quem usar ganha $discountPercent% OFF ($discountedPrice) + VIP + Brinde Grátis!",
                style = MaterialTheme.typography.labelSmall,
                color = NuvioTheme.colors.TextSecondary
            )
        } else {
            Text(
                text = "Clique em \"Atualizar status da conta\" abaixo para carregar seu código de indicação.",
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextSecondary
            )
        }
    }
}

@Composable
private fun ApplyReferralPostSignupCard(
    codeInput: String,
    onCodeChange: (String) -> Unit,
    discountPercent: Int,
    discountedPrice: String,
    vipMaxProfiles: Int,
    isApplying: Boolean,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NuvioTheme.colors.BackgroundCard, RoundedCornerShape(NuvioTheme.radii.sm))
            .border(1.dp, NuvioTheme.colors.Border, RoundedCornerShape(NuvioTheme.radii.sm))
            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Aplicar Código de Indicação ($discountPercent% OFF + VIP)",
            style = MaterialTheme.typography.labelMedium,
            color = NuvioTheme.colors.TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Ganhe $discountPercent% OFF ($discountedPrice), até $vipMaxProfiles perfis + Temas VIP e Brinde Grátis no PIX.",
            style = MaterialTheme.typography.labelSmall,
            color = NuvioTheme.colors.TextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InputField(
                value = codeInput,
                onValueChange = onCodeChange,
                placeholder = "Digite o código de indicação",
                imeAction = ImeAction.Done,
                onImeAction = onApply,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onApply,
                enabled = !isApplying && codeInput.trim().length >= 3,
                shape = ButtonDefaults.shape(RoundedCornerShape(NuvioTheme.radii.sm)),
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.Secondary,
                    focusedContainerColor = NuvioTheme.colors.SecondaryVariant,
                    contentColor = NuvioTheme.colors.OnSecondary,
                    focusedContentColor = NuvioTheme.colors.OnSecondaryVariant
                ),
                border = ButtonDefaults.border(
                    focusedBorder = Border(
                        border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                        shape = RoundedCornerShape(NuvioTheme.radii.sm)
                    )
                )
            ) {
                Text(
                    text = if (isApplying) "Aplicando..." else "Aplicar",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AccountInlineNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = NuvioTheme.colors.TextTertiary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = NuvioTheme.spacing.md)
    )
}

@Composable
private fun SyncOverviewCard(overview: SyncOverview) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = NuvioTheme.colors.BackgroundCard,
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .padding(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Totals row — layout matches ProfileSyncRow columns
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = NuvioTheme.colors.BackgroundElevated,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = NuvioTheme.spacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.account_total_label),
                    style = MaterialTheme.typography.bodySmall,
                    color = NuvioTheme.colors.Secondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(100.dp)
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStatValue(overview.totalAddons, stringResource(R.string.account_stat_addons))
                    ProfileStatValue(overview.totalPlugins, stringResource(R.string.account_stat_plugins))
                    ProfileStatValue(overview.totalLibrary, stringResource(R.string.account_stat_library))
                    ProfileStatValue(overview.totalWatchProgress, stringResource(R.string.account_stat_progress))
                    ProfileStatValue(overview.totalWatchedItems, stringResource(R.string.account_stat_watched))
                }
            }

            // Per-profile breakdown
            if (overview.perProfile.isNotEmpty()) {
                overview.perProfile.forEach { profile ->
                    ProfileSyncRow(profile)
                }
            }
        }
    }
}

@Composable
private fun SyncStatChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = NuvioTheme.colors.Secondary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            fontSize = 9.sp,
            color = NuvioTheme.colors.TextTertiary
        )
    }
}

@Composable
private fun ProfileSyncRow(profile: ProfileSyncStats) {
    val color = runCatching { Color(android.graphics.Color.parseColor(profile.avatarColorHex)) }
        .getOrDefault(NuvioPrimitives.blue500)
    val rowShape = RoundedCornerShape(6.dp)
    var isFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .background(
                color = if (isFocused) NuvioTheme.colors.FocusBackground else NuvioTheme.colors.BackgroundElevated,
                shape = rowShape
            )
            .border(
                width = NuvioTheme.spacing.xxs,
                color = if (isFocused) NuvioTheme.colors.FocusRing else Color.Transparent,
                shape = rowShape
            )
            .padding(horizontal = NuvioTheme.spacing.sm, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.profileName.firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))

        Text(
            text = profile.profileName,
            style = MaterialTheme.typography.bodySmall.copy(
                textDirection = profile.profileName.contentTextDirection()
            ),
            color = NuvioTheme.colors.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(70.dp)
        )

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            ProfileStatValue(profile.addons, stringResource(R.string.account_stat_addons))
            ProfileStatValue(profile.plugins, stringResource(R.string.account_stat_plugins))
            ProfileStatValue(profile.library, stringResource(R.string.account_stat_library))
            ProfileStatValue(profile.watchProgress, stringResource(R.string.account_stat_progress))
            ProfileStatValue(profile.watchedItems, stringResource(R.string.account_stat_watched))
        }
    }
}

@Composable
private fun ProfileStatValue(count: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            fontSize = 12.sp,
            color = if (count > 0) NuvioTheme.colors.TextPrimary else NuvioTheme.colors.TextTertiary,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = label,
            fontSize = 8.sp,
            color = NuvioTheme.colors.TextTertiary
        )
    }
}

@Composable
private fun SyncOverviewLoadingCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = NuvioTheme.colors.BackgroundCard,
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.account_loading_sync),
            style = MaterialTheme.typography.bodySmall,
            color = NuvioTheme.colors.TextSecondary
        )
    }
}

@Composable
private fun SettingsActionButton(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        colors = CardDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
        ),
        shape = CardDefaults.shape(shape = RoundedCornerShape(NuvioTheme.radii.sm)),
        scale = CardDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (isFocused) NuvioTheme.colors.Primary else NuvioTheme.colors.TextSecondary
            )
            Spacer(modifier = Modifier.width(NuvioTheme.spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = NuvioTheme.colors.TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = NuvioTheme.colors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun StatusCard(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = NuvioTheme.colors.Secondary.copy(alpha = 0.1f),
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
            .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(NuvioTheme.spacing.lg),
            tint = NuvioTheme.colors.Secondary
        )
        Spacer(modifier = Modifier.width(NuvioTheme.spacing.sm))
        Text(
            text = "$label  ",
            style = MaterialTheme.typography.labelSmall,
            color = NuvioTheme.colors.TextTertiary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = NuvioTheme.colors.TextPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun SignOutSettingsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.colors(
            containerColor = NuvioPrimitives.red600.copy(alpha = 0.12f),
            focusedContainerColor = NuvioPrimitives.red600.copy(alpha = 0.25f)
        ),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(NuvioTheme.spacing.xxs, Color(0xFFF44336).copy(alpha = 0.5f)),
                shape = RoundedCornerShape(NuvioTheme.radii.sm)
            )
        ),
        shape = CardDefaults.shape(shape = RoundedCornerShape(NuvioTheme.radii.sm)),
        scale = CardDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = NuvioTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = Color(0xFFF44336)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.account_sign_out),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFF44336),
                fontWeight = FontWeight.Medium
            )
        }
    }
}
