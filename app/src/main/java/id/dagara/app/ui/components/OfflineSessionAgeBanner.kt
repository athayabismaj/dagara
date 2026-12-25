package id.dagara.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.sync.OfflineSessionAgeAlert
import id.dagara.app.data.sync.OfflineSessionAgeSeverity
import id.dagara.app.ui.theme.DagaraTheme
import id.dagara.app.ui.theme.LocalDagaraColors

@Composable
fun OfflineSessionAgeBanner(
    alert: OfflineSessionAgeAlert,
    modifier: Modifier = Modifier
) {
    val isCritical = alert.severity == OfflineSessionAgeSeverity.CRITICAL
    val colors = LocalDagaraColors.current
    val accent = if (isCritical) colors.merah else colors.teksPeringatan
    val tag = if (isCritical) {
        "offline-session-age-critical-banner"
    } else {
        "offline-session-age-warning-banner"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(14.dp),
        color = if (isCritical) colors.latarMerah else colors.latarKuning,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isCritical) Icons.Outlined.ErrorOutline else Icons.Outlined.Warning,
                contentDescription = if (isCritical) "Peringatan penting" else "Peringatan",
                tint = accent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = alert.title,
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp
                )
                Text(
                    text = alert.message,
                    color = colors.teks,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (alert.affectedSessionCount > 1) {
                    Text(
                        text = "${alert.affectedSessionCount} shift belum terkirim.",
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewOfflineSessionAgeBannerWarning() {
    DagaraTheme {
        OfflineSessionAgeBanner(
            alert = OfflineSessionAgeAlert(
                severity = OfflineSessionAgeSeverity.WARNING,
                ageHours = 50,
                remainingHours = 22,
                title = "Shift sudah 50 jam belum terkirim",
                message = "Shift offline harus terkirim dalam 72 jam (tersisa sekitar 22 jam). Segera sambungkan internet supaya transaksinya terkirim."
            ),
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewOfflineSessionAgeBannerCritical() {
    DagaraTheme {
        OfflineSessionAgeBanner(
            alert = OfflineSessionAgeAlert(
                severity = OfflineSessionAgeSeverity.CRITICAL,
                ageHours = 68,
                remainingHours = 4,
                title = "Shift hampir melewati batas 72 jam",
                message = "Shift ini sudah 68 jam belum terkirim (tersisa sekitar 4 jam). Segera sambungkan internet supaya transaksinya terkirim.",
                affectedSessionCount = 2
            ),
            modifier = Modifier.padding(16.dp)
        )
    }
}
