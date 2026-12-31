package id.dagara.app.ui.settings.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import id.dagara.app.data.hours.ShiftPermit
import id.dagara.app.data.hours.ShiftPermitDuration
import id.dagara.app.ui.settings.ShiftPermitUiState
import id.dagara.app.ui.settings.clockLabel
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LightDagaraColors
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Izin sementara dari akun pemilik. Hanya tampil bila jam buka sudah tersimpan nyala. */
@Composable
internal fun ShiftPermitCard(
    state: ShiftPermitUiState,
    colors: DagaraColorTokens,
    onChoose: (ShiftPermitDuration) -> Unit,
    onGrant: () -> Unit,
    onRevoke: () -> Unit,
) {
    val permit = state.activePermit
    SettingsCard(
        title = "Izinkan kasir buka di luar jam",
        description = "Untuk hari yang butuh buka lebih awal atau lebih malam.".takeIf { permit == null },
        colors = colors,
        modifier = Modifier.testTag("settings-section-shift-permit"),
    ) {
        if (permit == null) {
            SettingsChoices(
                options = listOf(
                    ShiftPermitDuration.ONE_HOUR to "1 jam",
                    ShiftPermitDuration.TWO_HOURS to "2 jam",
                    ShiftPermitDuration.UNTIL_SHIFT_CLOSED to "Sampai shift ditutup",
                ),
                selected = state.choice,
                onSelect = onChoose,
                colors = colors,
                enabled = !state.isBusy,
                optionTestTag = { "settings-shift-permit-${it.name}" },
            )
            SettingsOutlineButton(
                text = "Izinkan",
                onClick = onGrant,
                colors = colors,
                isLoading = state.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("settings-shift-permit-grant"),
            )
        } else {
            Column {
                SettingsLabel(permit.remainingLabel(state.now, state.zone), colors)
                if (permit.duration == ShiftPermitDuration.UNTIL_SHIFT_CLOSED) {
                    SettingsHint("Izin selesai lebih cepat bila shift ditutup.", colors)
                }
                SettingsHint("Shift yang sudah dibuka tetap berjalan.", colors)
            }
            SettingsOutlineButton(
                text = "Cabut izin",
                onClick = onRevoke,
                colors = colors,
                isLoading = state.isBusy,
                modifier = Modifier.fillMaxWidth().testTag("settings-shift-permit-revoke"),
            )
        }
        SettingsError(state.error, colors)
    }
}

/** "Sisa 1 jam 20 menit, sampai besok 00.15". Menit yang belum habis dihitung utuh. */
internal fun ShiftPermit.remainingLabel(now: Instant, zone: ZoneId): String {
    val totalMinutes = Duration.between(now, expiresAt).plusSeconds(59).toMinutes().coerceAtLeast(1)
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    val remaining = listOfNotNull("$hours jam".takeIf { hours > 0 }, "$minutes menit".takeIf { minutes > 0 }).joinToString(" ")
    val end = expiresAt.atZone(zone)
    val dayPrefix = if (end.toLocalDate() > now.atZone(zone).toLocalDate()) "besok " else ""
    return "Sisa $remaining, sampai $dayPrefix${end.toLocalTime().clockLabel()}"
}

private const val MINUTES_PER_HOUR = 60

@Preview(widthDp = 390)
@Composable
private fun ShiftPermitCardPreview() {
    ShiftPermitCard(ShiftPermitUiState(isAvailable = true), LightDagaraColors, {}, {}, {})
}
