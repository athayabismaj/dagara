package id.dagara.app.ui.produk.shared

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.theme.DagaraColorTokens

/** Sakelar berlabel; seluruh barisnya bisa diketuk. */
@Composable
internal fun ProdukSwitchRow(
    label: String,
    hint: String,
    checked: Boolean,
    enabled: Boolean,
    reduceMotion: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .then(modifier)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            Text(text = hint, style = produkTextStyle(13.sp, 18.sp, color = colors.teksKedua))
        }
        val knob by animateDpAsState(
            targetValue = if (checked) 21.dp else 3.dp,
            animationSpec = if (reduceMotion) snap() else tween(180),
            label = "sakelar",
        )
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 26.dp)
                .alpha(if (enabled) 1f else 0.5f)
                .clip(CircleShape)
                .background(if (checked) colors.tombolHijau else colors.garisHeader),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = knob, y = 3.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(colors.teksTombolHijau),
            )
        }
    }
}
