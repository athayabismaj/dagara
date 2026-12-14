package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerGreenInk

@Composable
internal fun OwnerOnboardingBannerCard(
    completedRequired: Int,
    totalRequired: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTotal = totalRequired.coerceAtLeast(1)
    val safeDone = completedRequired.coerceIn(0, safeTotal)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BrandTint)
            .border(1.dp, Brand.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("owner-dashboard-onboarding-banner"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Lanjutkan penyiapan toko ($safeDone/$safeTotal)",
                style = ownerTextStyle(14.sp, 20.sp, FontWeight.SemiBold, OwnerGreenInk),
            )
            Text(
                text = "Lengkapi profil usaha, pajak, kasir, dan terminal agar toko siap beroperasi",
                style = ownerTextStyle(12.sp, 17.sp, FontWeight.Normal, OwnerGreenInk),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Brand)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Lanjut",
                style = ownerTextStyle(12.sp, 16.sp, FontWeight.SemiBold, OnBrand),
            )
        }
    }
}
