package id.dagara.app.ui.products

import androidx.compose.ui.graphics.Color
import id.dagara.app.data.model.ProductUnit
import id.dagara.app.ui.theme.TbBackground
import id.dagara.app.ui.theme.TbGreen
import id.dagara.app.ui.theme.TbGreenDark
import id.dagara.app.ui.theme.TbOutline
import id.dagara.app.ui.theme.TbSurfaceMuted
import id.dagara.app.ui.theme.TbText
import id.dagara.app.ui.theme.TbTextMuted

internal val UnitWhite = Color.White
internal val UnitSurfaceBg = TbBackground
internal val UnitSlate50 = TbSurfaceMuted
internal val UnitSlate100 = TbSurfaceMuted
internal val UnitSlate200 = TbOutline
internal val UnitSlate400 = TbTextMuted
internal val UnitSlate500 = TbTextMuted
internal val UnitSlate600 = TbTextMuted
internal val UnitSlate900 = TbText
internal val UnitEmerald50 = TbGreen.copy(alpha = 0.10f)
internal val UnitEmerald100 = TbGreen.copy(alpha = 0.18f)
internal val UnitEmerald600 = TbGreen
internal val UnitEmerald700 = TbGreenDark
internal val UnitEmerald800 = TbGreenDark

internal fun ProductUnit.initial(): String {
    return name.firstOrNull()?.uppercase() ?: symbol.firstOrNull()?.uppercase() ?: "?"
}
