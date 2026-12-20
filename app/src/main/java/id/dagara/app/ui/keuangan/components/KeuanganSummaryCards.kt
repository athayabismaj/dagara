package id.dagara.app.ui.keuangan.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.KeuanganActionId
import id.dagara.app.ui.keuangan.KeuanganDimens
import id.dagara.app.ui.keuangan.KeuanganUiState
import id.dagara.app.ui.keuangan.cashDrawerCaption
import id.dagara.app.ui.keuangan.debtSummaryCaption
import id.dagara.app.ui.keuangan.formatCompactRupiahParts
import id.dagara.app.ui.keuangan.formatRupiahSpoken
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/**
 * Ringkasan 3 kartu terpisah yang bisa diketuk, tanpa panah:
 * HP: Kas di laci selebar isi, Piutang & Hutang berdampingan di bawahnya.
 * Tablet: 3 kartu sejajar.
 */
@Composable
internal fun KeuanganSummarySection(
    state: KeuanganUiState,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onCardClick: (KeuanganActionId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = state.capabilities
    val showCash = caps.canViewCashSessions
    val showReceivable = caps.canViewReceivables
    val showPayable = caps.canViewPayables
    if (!showCash && !showReceivable && !showPayable) return

    val cashCard: @Composable (Modifier, Boolean) -> Unit = { cardModifier, isFullWidthHero ->
        val loading = state.cashLoading
        val openCount = state.openShiftCount
        val caption = cashDrawerCaption(state)
        val dotColor = if (!loading && state.hasLoadedCash && openCount > 0) colors.titikHijauSesi else null
        val spoken = when {
            loading -> "Kas di laci, memuat"
            !state.hasLoadedCash -> "Kas di laci, gagal dimuat"
            openCount > 0 -> "Kas di laci, ${formatRupiahSpoken(state.openCashTotal)}, ${caption.replaceFirstChar { it.lowercase() }}"
            else -> "Kas di laci, semua shift tutup, ${caption.replaceFirstChar { it.lowercase() }}"
        }
        KeuanganSummaryCard(
            label = "Kas di laci",
            dotColor = dotColor,
            amount = if (state.hasLoadedCash && openCount > 0) state.openCashTotal else null,
            textValue = when {
                loading -> null
                !state.hasLoadedCash -> "—"
                openCount == 0 -> "Semua shift tutup"
                else -> null
            },
            caption = caption,
            loading = loading,
            isTablet = isTablet,
            isFullWidthHero = isFullWidthHero,
            colors = colors,
            reduceMotion = reduceMotion,
            spokenDescription = spoken,
            dotTestTag = "keuangan-titik-kas",
            onClick = { onCardClick(KeuanganActionId.DAILY_CASH) },
            modifier = cardModifier.testTag("keuangan-kartu-kas"),
        )
    }

    val receivableCard: @Composable (Modifier) -> Unit = { cardModifier ->
        val loading = state.debtLoading
        val loaded = state.hasLoadedDashboard
        val overdue = state.receivablesOverdueCount
        val amount = state.receivablesOutstanding
        val caption = debtSummaryCaption(amount, overdue, loaded, loading)
        val dotColor = if (!loading && loaded && overdue > 0L) colors.merah else null
        val spoken = when {
            loading -> "Piutang, memuat"
            !loaded -> "Piutang, gagal dimuat"
            else -> "Piutang, ${formatRupiahSpoken(amount)}, ${caption.lowercase()}"
        }
        KeuanganSummaryCard(
            label = "Piutang",
            dotColor = dotColor,
            amount = if (loaded) amount else null,
            textValue = if (!loading && !loaded) "—" else null,
            caption = caption,
            loading = loading,
            isTablet = isTablet,
            isFullWidthHero = false,
            colors = colors,
            reduceMotion = reduceMotion,
            spokenDescription = spoken,
            dotTestTag = "keuangan-titik-piutang",
            onClick = { onCardClick(KeuanganActionId.RECEIVABLES) },
            modifier = cardModifier.testTag("keuangan-kartu-piutang"),
        )
    }

    val payableCard: @Composable (Modifier) -> Unit = { cardModifier ->
        val loading = state.debtLoading
        val loaded = state.hasLoadedDashboard
        val overdue = state.payablesOverdueCount
        val amount = state.payablesOutstanding
        val caption = debtSummaryCaption(amount, overdue, loaded, loading)
        val dotColor = if (!loading && loaded && overdue > 0L) colors.merah else null
        val spoken = when {
            loading -> "Hutang, memuat"
            !loaded -> "Hutang, gagal dimuat"
            else -> "Hutang, ${formatRupiahSpoken(amount)}, ${caption.lowercase()}"
        }
        KeuanganSummaryCard(
            label = "Hutang",
            dotColor = dotColor,
            amount = if (loaded) amount else null,
            textValue = if (!loading && !loaded) "—" else null,
            caption = caption,
            loading = loading,
            isTablet = isTablet,
            isFullWidthHero = false,
            colors = colors,
            reduceMotion = reduceMotion,
            spokenDescription = spoken,
            dotTestTag = "keuangan-titik-hutang",
            onClick = { onCardClick(KeuanganActionId.SUPPLIER_DEBTS) },
            modifier = cardModifier.testTag("keuangan-kartu-hutang"),
        )
    }

    if (isTablet) {
        Row(
            modifier = modifier.fillMaxWidth().testTag("keuangan-ringkasan"),
            horizontalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakKartuTablet),
        ) {
            if (showCash) cashCard(Modifier.weight(1f), false)
            if (showReceivable) receivableCard(Modifier.weight(1f))
            if (showPayable) payableCard(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth().testTag("keuangan-ringkasan"),
            verticalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakKartuHP),
        ) {
            if (showCash) {
                cashCard(Modifier.fillMaxWidth(), true)
            }
            if (showReceivable || showPayable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KeuanganDimens.jarakKartuHP),
                ) {
                    if (showReceivable) receivableCard(Modifier.weight(1f))
                    if (showPayable) payableCard(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun KeuanganSummaryCard(
    label: String,
    dotColor: Color?,
    amount: Long?,
    textValue: String?,
    caption: String,
    loading: Boolean,
    isTablet: Boolean,
    isFullWidthHero: Boolean,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    spokenDescription: String,
    dotTestTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(KeuanganDimens.sudutKartu)
    val shadowElevation = if (colors.isDark) 0.dp else 1.dp

    Surface(
        color = if (pressed) colors.disentuh else colors.permukaan,
        shape = shape,
        border = BorderStroke(1.dp, colors.garis),
        shadowElevation = shadowElevation,
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = spokenDescription
                role = Role.Button
            },
    ) {
        Column(
            modifier = Modifier.padding(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 20.dp else 16.dp,
                top = if (isTablet) 18.dp else 14.dp,
                bottom = if (isTablet) 20.dp else 16.dp,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (dotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(KeuanganDimens.titikStatus)
                            .clip(CircleShape)
                            .background(dotColor)
                            .testTag(dotTestTag),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = label,
                    style = keuanganTextStyle(
                        fontSize = if (isTablet) 14.sp else 13.sp,
                        lineHeight = if (isTablet) 20.sp else 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.teksKedua,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            when {
                loading -> {
                    Spacer(modifier = Modifier.height(6.dp))
                    KeuanganSkeleton(colors = colors, reduceMotion = reduceMotion)
                    Spacer(modifier = Modifier.height(2.dp))
                }
                textValue != null -> {
                    Text(
                        text = textValue,
                        style = keuanganTextStyle(
                            fontSize = if (isFullWidthHero) 22.sp else 20.sp,
                            lineHeight = if (isFullWidthHero) 36.sp else if (isTablet) 28.sp else 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                            letterSpacing = (-0.01).em,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                amount != null -> {
                    val parts = formatCompactRupiahParts(amount)
                    val valueSize = when {
                        isTablet -> 28.sp
                        isFullWidthHero -> 28.sp
                        else -> 24.sp
                    }
                    val valueLine = when {
                        isTablet -> 36.sp
                        isFullWidthHero -> 36.sp
                        else -> 32.sp
                    }
                    Row {
                        if (parts.negative) {
                            Text(
                                text = "−",
                                style = keuanganTextStyle(
                                    fontSize = valueSize,
                                    lineHeight = valueLine,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.teks,
                                    tabularNumbers = true,
                                ),
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                        Text(
                            text = "Rp",
                            style = keuanganTextStyle(
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.teksKedua,
                            ),
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = parts.number,
                            style = keuanganTextStyle(
                                fontSize = valueSize,
                                lineHeight = valueLine,
                                fontWeight = FontWeight.Bold,
                                color = colors.teks,
                                letterSpacing = (-0.01).em,
                                tabularNumbers = true,
                            ),
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                        if (parts.unit.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = parts.unit,
                                style = keuanganTextStyle(
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.teksKedua,
                                ),
                                maxLines = 1,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = caption,
                style = keuanganTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.teksKedua,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun KeuanganSkeleton(
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha = if (reduceMotion) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "keuangan_kerangka")
        val pulse by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 1200), RepeatMode.Reverse),
            label = "keuangan_kerangka_alpha",
        )
        pulse
    }
    Box(
        modifier = modifier
            .size(width = KeuanganDimens.kerangkaLebar, height = KeuanganDimens.kerangkaTinggi)
            .alpha(alpha)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.kerangkaMemuat)
            .testTag("keuangan-kerangka"),
    )
}
