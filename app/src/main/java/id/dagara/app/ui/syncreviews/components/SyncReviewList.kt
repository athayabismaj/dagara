package id.dagara.app.ui.syncreviews.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.data.repository.v1.OwnerSyncReviewItem
import id.dagara.app.ui.keuangan.formatRupiahFull
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.KeuanganDateTile
import id.dagara.app.ui.syncreviews.SyncReviewKind
import id.dagara.app.ui.syncreviews.cashierLabel
import id.dagara.app.ui.syncreviews.isPending
import id.dagara.app.ui.syncreviews.syncReviewStatusLabel
import id.dagara.app.ui.theme.DagaraColorTokens
import java.time.LocalDate

@Composable
internal fun SyncReviewRow(
    review: OwnerSyncReviewItem,
    today: LocalDate,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .background(if (pressed) colors.disentuh else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp)
            .testTag("sync-review-row-${review.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KeuanganDateTile(date = review.summary.recordedTime?.date, today = today, colors = colors)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    SyncReviewKind.of(review.kind).label,
                    style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                review.summary.amount?.let {
                    Text(
                        formatRupiahFull(it),
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true),
                        maxLines = 1,
                    )
                }
            }
            Text(
                review.summary.reason.label,
                style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, if (review.isPending) colors.teksPeringatan else colors.teksKedua),
            )
            Text(
                review.cashierLabel() + if (review.isPending) "" else " · ${syncReviewStatusLabel(review.status)}",
                style = keuanganTextStyle(13.sp, 18.sp, color = colors.teksKedua),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
