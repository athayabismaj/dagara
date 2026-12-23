package id.dagara.app.ui.produk.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.produk.ProdukDimens
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** [key] dipakai sebagai akhiran test tag. */
internal data class ProdukTabItem(val key: String, val label: String)

/** Tab bergaris bawah di bawah header (tinggi 48): HP berbagi lebar rata, tablet selebar isinya. */
@Composable
internal fun ProdukTabBar(
    tabs: List<ProdukTabItem>,
    selectedKey: String,
    isTablet: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = if (isTablet) ProdukDimens.tepiTablet else ProdukDimens.tepiHP)
            .selectableGroup(),
        horizontalArrangement = if (isTablet) Arrangement.spacedBy(32.dp) else Arrangement.Start,
    ) {
        tabs.forEach { tab ->
            ProdukTab(
                tab = tab,
                selected = tab.key == selectedKey,
                reduceMotion = reduceMotion,
                colors = colors,
                onSelect = { onSelect(tab.key) },
                modifier = if (isTablet) Modifier else Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ProdukTab(
    tab: ProdukTabItem,
    selected: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val indicatorScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 200),
        label = "produk_tab_indicator",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            )
            .padding(horizontal = 2.dp)
            .testTag("produk-tab-${tab.key}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tab.label,
            style = produkTextStyle(
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected || pressed) colors.teks else colors.teksKedua,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Garis penanda menutupi garis bawah header dan tidak ikut menentukan lebar tab.
        Box(modifier = Modifier.matchParentSize().offset(y = 1.dp), contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .graphicsLayer { scaleX = indicatorScale }
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(colors.tautan),
            )
        }
    }
}
