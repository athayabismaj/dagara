package id.dagara.app.ui.components.offline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

private const val PREVIEW_TIMESTAMP_MILLIS = 1_764_384_900_000L

@Preview(name = "B3 - Badge Diskon Katalog Offline", showBackground = true)
@Composable
private fun CatalogDiscountOfflineBadgePreview() {
    TbterminalappTheme {
        Row(modifier = Modifier.padding(12.dp)) {
            CatalogDiscountOfflineBadge()
        }
    }
}

@Preview(name = "B3 - Info Batas Kredit Cache", showBackground = true)
@Composable
private fun CachedCreditLimitInfoRowPreview() {
    TbterminalappTheme {
        Column(modifier = Modifier.padding(12.dp)) {
            CachedCreditLimitInfoRow(
                remainingLimit = BigDecimal("4250000"),
                cachedAtMillis = PREVIEW_TIMESTAMP_MILLIS,
            )
        }
    }
}

@Preview(name = "B3 - Badge Pelanggan Belum Tersinkron", showBackground = true)
@Composable
private fun UnsyncedCustomerBadgePreview() {
    TbterminalappTheme {
        Row(modifier = Modifier.padding(12.dp)) {
            UnsyncedCustomerBadge()
        }
    }
}

@Preview(name = "B3 - Label Data Offline Timestamp", showBackground = true)
@Composable
private fun OfflineDataTimestampLabelPreview() {
    TbterminalappTheme {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OfflineDataTimestampLabel(timestampMillis = PREVIEW_TIMESTAMP_MILLIS)
            OfflineDataTimestampLabel(label = "Data offline per 29 Nov 10:15")
        }
    }
}
