package id.dagara.app.ui.auth.pin

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.dagara.app.data.validation.CredentialValidator
import id.dagara.app.ui.auth.PIN_ERROR_DOTS_DURATION_MS
import id.dagara.app.ui.auth.PinCircleCheckIcon
import id.dagara.app.ui.auth.WarningStrokeIcon
import id.dagara.app.data.remote.ApiErrorCodes
import id.dagara.app.data.remote.UserFacingErrorMapper
import id.dagara.app.ui.auth.formatPinLockoutCountdown
import id.dagara.app.ui.auth.formatWrongPinPolicyMessage
import id.dagara.app.ui.auth.loginTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Pesan di bawah titik. Hanya PIN salah yang memerahkan titik; gagal koneksi tidak dianggap salah. */
@Immutable
internal data class PinPageMessage(val text: String, val isWrongPin: Boolean = false)

internal fun wrongPinMessage(attemptsLeft: Int?): PinPageMessage =
    PinPageMessage(formatWrongPinPolicyMessage(attemptsLeft), isWrongPin = true)

/** Pesan untuk PIN yang gagal diperiksa. Gagal koneksi dan server yang bermasalah tidak dianggap PIN salah. */
internal fun pinErrorMessage(code: String?, message: String): PinPageMessage = when {
    code == ApiErrorCodes.INVALID_PIN || code == ApiErrorCodes.VALIDATION_ERROR -> wrongPinMessage(null)
    code in SERVER_DOWN_CODES -> PinPageMessage("Dagara sedang gangguan. Coba lagi sebentar lagi.")
    code?.startsWith("OFFLINE_VERIFIER_") == true -> PinPageMessage(message)
    UserFacingErrorMapper.isNetworkErrorCode(code) -> PinPageMessage(
        // Pendek, supaya judul halaman PIN tidak bergeser di HP kecil.
        if (UserFacingErrorMapper.hasInternet(assumed = code != ApiErrorCodes.NETWORK_UNAVAILABLE)) UserFacingErrorMapper.TROUBLE else "Tidak ada internet. Coba lagi.",
    )
    else -> PinPageMessage(message)
}

private val SERVER_DOWN_CODES = setOf("HTTP_502", "HTTP_503", "HTTP_504", ApiErrorCodes.SERVICE_UNAVAILABLE)

/** Isi halaman PIN. Yang dikirim ke tampilan hanya banyaknya angka, bukan PIN-nya. */
@Immutable
internal data class PinPageState(
    val userName: String,
    val roleLabel: String,
    val filled: Int = 0,
    val message: PinPageMessage? = null,
    /** Kabar Lupa PIN. Tampil juga saat terkunci, menggantikan pesan PIN, dan tinggal sampai PIN diketik lagi. */
    val notice: String? = null,
    val lockedSeconds: Long = 0L,
    val isChecking: Boolean = false,
    val isUnlocked: Boolean = false,
    val isSendingCode: Boolean = false,
    val codeCooldownSeconds: Int = 0,
) {
    val isLocked: Boolean get() = lockedSeconds > 0L
    val isBusy: Boolean get() = isChecking || isUnlocked
    val canType: Boolean get() = !isLocked && !isBusy
}

/** Tinggi judul, titik, dan tautan mengikuti huruf besar sistem, supaya tata letaknya bisa dipilih sebelum digambar. */
@Immutable
internal data class PinStatusSize(val titleSize: TextUnit, val titleLine: TextUnit, val regionHeight: Dp, val totalHeight: Dp)

@Composable
internal fun rememberPinStatusSize(isCompact: Boolean): PinStatusSize {
    val density = LocalDensity.current
    val titleSize = if (isCompact) 24.sp else 28.sp
    val titleLine = if (isCompact) 32.sp else 36.sp
    return with(density) {
        val messageLines = if (fontScale > LARGE_FONT_SCALE) 2 else 1
        val dotsAndMessage = TITLE_TO_DOTS + DOT_SIZE + DOTS_TO_MESSAGE + lineHeight(MESSAGE_SIZE, MESSAGE_LINE) * messageLines
        val countdown = TITLE_TO_COUNTDOWN + maxOf(COUNTDOWN_SPACE, lineHeight(COUNTDOWN_SIZE, COUNTDOWN_LINE))
        val region = maxOf(dotsAndMessage, countdown)
        val link = LINK_TOP + LINK_PADDING * 2 + lineHeight(LINK_SIZE, LINK_LINE)
        PinStatusSize(titleSize, titleLine, region, lineHeight(titleSize, titleLine) + region + link)
    }
}

/** Tinggi satu baris. Huruf besar Android membesarkan huruf kecil lebih banyak, dan jarak barisnya mengikuti ukuran hurufnya. */
private fun Density.lineHeight(size: TextUnit, line: TextUnit): Dp = ceil(size.toPx() * (line.value / size.value)).toDp()

/** Judul, titik atau hitung mundur, dan Lupa PIN. Ruang di antara judul dan Lupa PIN tetap, jadi keduanya tidak bergeser. */
@Composable
internal fun PinStatus(
    state: PinPageState,
    size: PinStatusSize,
    colors: DagaraColorTokens,
    reduceMotion: Boolean,
    onForgotPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (state.isLocked) "PIN terkunci" else "Masukkan PIN",
            style = loginTextStyle(size.titleSize, size.titleLine, FontWeight.Bold, colors.teks, (-0.02).em),
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }.testTag("pin-title"),
        )
        Column(
            modifier = Modifier.heightIn(min = size.regionHeight).testTag("pin-region"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.isLocked) {
                PinCountdown(state.lockedSeconds, colors)
                if (state.notice != null) PinMessage(state, colors, Modifier.padding(top = DOTS_TO_MESSAGE))
            } else {
                PinPageDots(state, colors, reduceMotion, Modifier.padding(top = TITLE_TO_DOTS))
                PinMessage(state, colors, Modifier.padding(top = DOTS_TO_MESSAGE))
            }
        }
        ForgotPinLink(state, colors, onForgotPin, Modifier.padding(top = LINK_TOP))
    }
}

@Composable
private fun PinPageDots(state: PinPageState, colors: DagaraColorTokens, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val isWrongPin = state.message?.isWrongPin == true
    var isRedOver by remember(isWrongPin) { mutableStateOf(false) }
    val isRed = isWrongPin && !isRedOver && state.filled == 0
    val shake = remember { Animatable(0f) }
    LaunchedEffect(isWrongPin) {
        if (!isWrongPin) return@LaunchedEffect
        delay(PIN_ERROR_DOTS_DURATION_MS)
        isRedOver = true
    }
    LaunchedEffect(isRed, reduceMotion) {
        shake.snapTo(0f)
        if (!isRed || reduceMotion) return@LaunchedEffect
        shake.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = 320
                (-7f) at 64
                6f at 144
                (-4f) at 224
            },
        )
    }
    val filled = if (state.isUnlocked) PIN_LENGTH else state.filled.coerceIn(0, PIN_LENGTH)
    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier
            .offset { IntOffset(shake.value.dp.roundToPx(), 0) }
            .semantics(mergeDescendants = true) {
                contentDescription = "PIN, $filled dari $PIN_LENGTH angka"
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("pin-dots-row"),
    ) {
        repeat(PIN_LENGTH) { index ->
            val target = when {
                isRed -> colors.merah
                index < filled -> colors.hijau
                else -> Color.Transparent
            }
            val fill by animateColorAsState(target, if (reduceMotion) snap() else tween(120), label = "pin-dot")
            Box(
                modifier = Modifier
                    .size(DOT_SIZE)
                    .background(fill, CircleShape)
                    .border(2.dp, if (target == Color.Transparent) colors.titikPinKosong else target, CircleShape)
                    .testTag("pin-dot-$index"),
            )
        }
    }
}

@Composable
private fun PinMessage(state: PinPageState, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    val lineHeight = with(LocalDensity.current) { lineHeight(MESSAGE_SIZE, MESSAGE_LINE) }
    Box(modifier = modifier.heightIn(min = lineHeight), contentAlignment = Alignment.TopCenter) {
        when {
            state.notice != null -> MessageRow(state.notice, colors.merah, "pin-notice-text", LiveRegionMode.Assertive) {
                WarningStrokeIcon(colors.merah)
            }
            state.isChecking -> MessageRow("Memeriksa…", colors.teksKedua, "pin-verifying-message") {
                CircularProgressIndicator(color = colors.teksKedua, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            }
            state.isUnlocked -> MessageRow("PIN benar", colors.hijau, "pin-success-message") { PinCircleCheckIcon(colors.hijau) }
            state.message != null -> MessageRow(state.message.text, colors.merah, "pin-error-text", LiveRegionMode.Assertive) {
                WarningStrokeIcon(colors.merah)
            }
        }
    }
}

@Composable
private fun MessageRow(
    text: String,
    color: Color,
    testTag: String,
    announce: LiveRegionMode = LiveRegionMode.Polite,
    icon: @Composable () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = announce }.testTag(testTag),
    ) {
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) { icon() }
        Text(text = text, style = loginTextStyle(MESSAGE_SIZE, MESSAGE_LINE, FontWeight.Medium, color), modifier = Modifier.weight(1f, fill = false))
    }
}

/** Sisa waktu dibacakan setiap 15 detik, bukan setiap detik. */
@Composable
private fun PinCountdown(seconds: Long, colors: DagaraColorTokens) {
    var spoken by remember { mutableStateOf(seconds) }
    LaunchedEffect(seconds) { if (seconds % SPOKEN_EVERY_SECONDS == 0L) spoken = seconds }
    Text(
        text = formatPinLockoutCountdown(seconds),
        style = loginTextStyle(COUNTDOWN_SIZE, COUNTDOWN_LINE, FontWeight.Bold, colors.teks, (-0.02).em, tabularNumbers = true),
        maxLines = 1,
        modifier = Modifier.padding(top = TITLE_TO_COUNTDOWN).semantics { hideFromAccessibility() }.testTag("pin-lockout-countdown"),
    )
    Box(
        modifier = Modifier
            .size(1.dp)
            .semantics {
                contentDescription = "PIN terkunci. Coba lagi dalam $spoken detik."
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("pin-lockout-live-region"),
    )
}

@Composable
private fun ForgotPinLink(state: PinPageState, colors: DagaraColorTokens, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = when {
        state.isSendingCode -> "Mengirim kode…"
        state.codeCooldownSeconds > 0 -> "Lupa PIN (${state.codeCooldownSeconds} detik)"
        else -> "Lupa PIN"
    }
    Text(
        text = label,
        style = loginTextStyle(LINK_SIZE, LINK_LINE, FontWeight.SemiBold, if (state.isSendingCode) colors.teksKedua else colors.hijau),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .alpha(if (state.isBusy) PIN_DIMMED_ALPHA else 1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !state.isBusy && !state.isSendingCode, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = LINK_PADDING)
            .testTag("pin-forgot-link"),
    )
}

internal const val PIN_LENGTH = CredentialValidator.PIN_MAX_LENGTH
internal const val PIN_DIMMED_ALPHA = 0.45f
private const val LARGE_FONT_SCALE = 1.15f
private const val SPOKEN_EVERY_SECONDS = 15L
private val DOT_SIZE = 18.dp
private val TITLE_TO_DOTS = 28.dp
private val DOTS_TO_MESSAGE = 16.dp
private val MESSAGE_SIZE = 14.sp
private val MESSAGE_LINE = 20.sp
private val TITLE_TO_COUNTDOWN = 12.dp
private val COUNTDOWN_SPACE = 70.dp
private val COUNTDOWN_SIZE = 44.sp
private val COUNTDOWN_LINE = 52.sp
private val LINK_TOP = 2.dp
private val LINK_PADDING = 12.dp
private val LINK_SIZE = 15.sp
private val LINK_LINE = 20.sp
