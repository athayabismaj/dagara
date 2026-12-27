package id.dagara.app.ui.kasir.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.jual.KasirSheetTitle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.rememberDagaraColors

/** Pop up kasir: lembar bawah di HP, jendela di tengah di tablet. Isi bisa digulir; tombolnya tetap terlihat di atas keyboard. */
@Composable
internal fun KasirSheet(
    title: String,
    testTag: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isTablet: Boolean = isTabletWidth(),
    fillHeight: Boolean = false,
    colors: DagaraColorTokens = rememberDagaraColors(),
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AdaptiveSheetContainer(isTablet = isTablet, fillHeight = fillHeight, colors = colors, onDismiss = onDismiss, testTag = testTag) {
        Column(modifier = modifier.imePadding().navigationBarsPadding()) {
            KasirSheetTitle(title, testTag, onDismiss, colors)
            Column(
                modifier = Modifier
                    .weight(1f, fill = fillHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            if (footer != null) {
                HorizontalDivider(thickness = 1.dp, color = colors.garis)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    content = footer,
                )
            }
        }
    }
}

@Composable
internal fun isTabletWidth(): Boolean = LocalConfiguration.current.screenWidthDp.dp >= OwnerBerandaDimens.hpBreakpoint

/** Ringkasan di atas isian: yang sedang diubah di kiri, nilainya di kanan. */
@Composable
internal fun KasirSummaryCard(title: String, subtitle: String, amount: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = colors.teks))
                Text(
                    subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = colors.teksKedua, tabularNumbers = true),
                )
            }
            Text(
                amount,
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = colors.teks, tabularNumbers = true),
            )
        }
    }
}

/** Kolom isian kasir: kotak putih bergaris, garis hijau saat diisi, merah saat salah. */
@Composable
internal fun KasirTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** Nama kolom untuk pembaca layar; bawaannya teks contohnya. */
    label: String = placeholder,
    /** Judul yang terlihat di atas kolom. */
    title: String? = null,
    minLines: Int = 1,
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** Kotak berwarna tanpa garis, untuk isian di dalam kartu halaman. */
    isFilled: Boolean = false,
    textStyle: TextStyle = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, color = colors.teks, tabularNumbers = true),
) {
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val border = when {
        isError -> colors.merah
        isFocused -> colors.fokus
        isFilled -> Color.Transparent
        else -> colors.garisKolom
    }
    if (title != null) {
        Text(
            title,
            style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = colors.teksKedua),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = minLines == 1,
        minLines = minLines,
        interactionSource = interaction,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        cursorBrush = SolidColor(colors.fokus),
        textStyle = textStyle,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label }.testTag(testTag),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(if (isFilled) colors.disentuh else colors.permukaan)
                    .border(if (isFocused || isError) 2.dp else 1.dp, border, shape)
                    .padding(start = 14.dp, end = if (trailing == null) 14.dp else 4.dp)
                    .padding(vertical = if (minLines == 1) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                leading?.invoke()
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = textStyle.copy(color = colors.teksContoh, fontWeight = FontWeight.Normal),
                        )
                    }
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

/** Pilihan cepat yang mengisi kolom di atasnya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KasirQuickPicks(
    labels: List<String>,
    testTag: String,
    colors: DagaraColorTokens,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
) {
    // Tiap pil sudah punya area sentuh 48 dp, jadi antarbaris tidak ditambah jarak.
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .selectable(selected = index == selectedIndex, role = Role.Button) { onPick(index) }
                    .testTag("$testTag-$index"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .background(if (index == selectedIndex) colors.tombolHijau else colors.permukaan, RoundedCornerShape(18.dp))
                        .border(1.dp, if (index == selectedIndex) colors.tombolHijau else colors.garisKolom, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = berandaTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (index == selectedIndex) colors.teksTombolHijau else colors.teks,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
internal fun KasirOutlineButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = colors.teks,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garisKolom),
        modifier = modifier.heightIn(min = 48.dp).testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            val tint = if (enabled) contentColor else colors.teksKedua
            if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = tint),
            )
        }
    }
}

/** Tombol untuk tindakan yang tidak bisa dibatalkan lagi. */
@Composable
internal fun KasirDangerButton(label: String, onClick: () -> Unit, testTag: String, colors: DagaraColorTokens, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) colors.tombolMerah else colors.garis,
        modifier = modifier.heightIn(min = 48.dp).testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = if (enabled) colors.teksTombolMerah else colors.teksKedua),
            )
        }
    }
}

/** Keterangan di bawah isian. Pesan salah dibacakan begitu muncul, dan digulirkan ke layar bila berada di bawah lipatan lembar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KasirFieldNote(text: String, testTag: String, colors: DagaraColorTokens, isError: Boolean = false, scrollsIntoView: Boolean = false) {
    val position = remember { BringIntoViewRequester() }
    if (scrollsIntoView) {
        LaunchedEffect(text) {
            withFrameNanos {} // Letaknya baru diketahui setelah digambar.
            position.bringIntoView()
        }
    }
    Text(
        text,
        style = berandaTextStyle(fontSize = 13.sp, lineHeight = 20.sp, color = if (isError) colors.merah else colors.teksKedua, tabularNumbers = true),
        modifier = Modifier
            .bringIntoViewRequester(position)
            .then(if (isError) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .testTag(testTag),
    )
}

/** Huruf depan dua kata pertama; nama tanpa huruf menjadi "?". */
internal fun initialsOf(name: String): String =
    name.split(' ').mapNotNull { word -> word.firstOrNull(Char::isLetterOrDigit)?.uppercaseChar() }.take(2).joinToString("").ifEmpty { "?" }
