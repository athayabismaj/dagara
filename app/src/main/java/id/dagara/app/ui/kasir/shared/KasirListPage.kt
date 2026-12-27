package id.dagara.app.ui.kasir.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.owner.OwnerBerandaDimens
import id.dagara.app.ui.dashboard.owner.OwnerIcons
import id.dagara.app.ui.dashboard.owner.berandaTextStyle
import id.dagara.app.ui.kasir.shell.KasirPageHeader
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance

internal class EmptyText(val icon: ImageVector, val title: String, val body: String)

/** Halaman daftar kasir: kolom cari yang tetap di atas, lalu satu kartu berisi baris yang disambung saat digulir. */
@Composable
internal fun <T> KasirListPage(
    title: String,
    testTag: String,
    list: PagedState<T>,
    query: String,
    searchHint: String,
    empty: EmptyText,
    keyOf: (T) -> Any,
    onQueryChanged: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    /** Di kanan kolom cari, misalnya tombol filter. */
    searchAction: (@Composable () -> Unit)? = null,
    /** Di bawah kolom cari. */
    belowSearch: (@Composable () -> Unit)? = null,
    /** Jalan keluar saat daftarnya kosong. */
    emptyAction: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit,
) {
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(colors.latar)) {
        val isTablet = maxWidth >= OwnerBerandaDimens.hpBreakpoint
        val gutter = if (isTablet) 32.dp else 16.dp
        val content = Modifier.widthIn(max = LIST_MAX_WIDTH).fillMaxWidth()
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            KasirPageHeader(title = title, isTablet = isTablet, onBack = onBack, colors = colors)
            Column(
                modifier = content.padding(start = gutter, end = gutter, top = if (isTablet) 20.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KasirTextField(
                        value = query,
                        onValueChange = onQueryChanged,
                        placeholder = searchHint,
                        testTag = "$testTag-cari",
                        colors = colors,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                        leading = { Icon(OwnerIcons.Search, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(20.dp)) },
                        trailing = if (query.isEmpty()) {
                            null
                        } else {
                            { SheetIconButton(OwnerIcons.CloseX, "Hapus kata cari", colors.teksKedua, colors, { onQueryChanged("") }, "$testTag-cari-hapus") }
                        },
                    )
                    searchAction?.invoke()
                }
                belowSearch?.invoke()
            }
            LazyColumn(
                modifier = content.weight(1f).testTag("$testTag-daftar"),
                contentPadding = PaddingValues(start = gutter, end = gutter, top = 12.dp, bottom = 24.dp),
            ) {
                list.note?.let { text -> item(key = "catatan") { ListNote(text, testTag, colors) } }
                when {
                    list.items.isNotEmpty() -> itemsIndexed(list.items, key = { _, item -> keyOf(item) }) { index, item ->
                        ListCardSlice(index, list.items.size, colors) { row(item) }
                    }
                    list.isLoading -> items(SKELETON_COUNT) { index ->
                        ListCardSlice(index, SKELETON_COUNT, colors) { SkeletonRow(testTag, colors) }
                    }
                    list.error == null -> item(key = "kosong") {
                        val shown = if (query.isBlank()) empty else EmptyText(
                            OwnerIcons.SearchNotFound, "Tidak ditemukan", "Tidak ada yang cocok dengan \"${query.trim()}\".",
                        )
                        EmptyBlock(shown, testTag, colors, emptyAction)
                    }
                }
                list.error?.let { text ->
                    item(key = "gagal") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("$testTag-gagal"),
                        ) {
                            Text(text, style = berandaTextStyle(14.sp, 20.sp, color = colors.merah), modifier = Modifier.weight(1f))
                            KasirOutlineButton("Coba lagi", onRetry, "$testTag-coba-lagi", colors)
                        }
                    }
                }
                if (list.hasMore && list.error == null && list.items.isNotEmpty()) {
                    item(key = "berikutnya") {
                        LaunchedEffect(list.items.size, list.isLoading) { onLoadMore() }
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = colors.tautan, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Tombol ikon 48 dp di samping kolom cari; titiknya tampil saat ada yang disaring. */
@Composable
internal fun ListFilterButton(isActive: Boolean, onClick: () -> Unit, testTag: String, colors: DagaraColorTokens) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, if (isActive) colors.fokus else colors.garisKolom),
        modifier = Modifier.size(48.dp).semantics { contentDescription = if (isActive) "Filter, aktif" else "Filter" }.testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(OwnerIcons.FilterSliders, contentDescription = null, tint = colors.teks, modifier = Modifier.size(20.dp))
            if (isActive) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).background(colors.tautan, CircleShape))
        }
    }
}

/** Dua baris teks di kiri, nominal dan keterangannya di kanan; pada huruf besar nominalnya turun ke bawah teks. */
@Composable
internal fun KasirListRow(
    title: String,
    subtitle: String,
    amount: String,
    caption: String,
    testTag: String,
    colors: DagaraColorTokens,
    onClick: () -> Unit,
    captionColor: Color = colors.teksKedua,
    subtitleColor: Color = colors.teksKedua,
    leading: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val isLargeText = density.fontScale >= LARGE_TEXT_SCALE
    val figures: @Composable () -> Unit = {
        if (amount.isNotEmpty()) {
            Text(amount, style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks, tabularNumbers = true))
        }
        if (caption.isNotEmpty()) Text(caption, style = berandaTextStyle(13.sp, 18.sp, FontWeight.Medium, captionColor))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Huruf depan dan tanggal berada di kotak berukuran tetap, jadi tidak ikut membesar.
        leading?.let { CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f), it) }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = berandaTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks),
            )
            Text(subtitle, style = berandaTextStyle(13.sp, 18.sp, color = subtitleColor, tabularNumbers = true))
            if (isLargeText) figures()
        }
        if (!isLargeText && (amount.isNotEmpty() || caption.isNotEmpty())) Column(horizontalAlignment = Alignment.End) { figures() }
    }
}

/** Potongan kartu untuk satu baris, supaya kartu panjang tetap dimuat baris demi baris. */
@Composable
private fun ListCardSlice(index: Int, count: Int, colors: DagaraColorTokens, content: @Composable () -> Unit) {
    val top = if (index == 0) CARD_CORNER else 0.dp
    val bottom = if (index == count - 1) CARD_CORNER else 0.dp
    val shape: Shape = if (top == 0.dp && bottom == 0.dp) RectangleShape else RoundedCornerShape(top, top, bottom, bottom)
    Surface(shape = shape, color = colors.garis, modifier = Modifier.fillMaxWidth()) {
        Surface(
            shape = shape,
            color = colors.permukaan,
            modifier = Modifier.padding(start = 1.dp, end = 1.dp, top = if (index == 0) 1.dp else 0.dp, bottom = 1.dp),
        ) { content() }
    }
}

@Composable
private fun SkeletonRow(testTag: String, colors: DagaraColorTokens) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp).testTag("$testTag-memuat"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(6.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Box(Modifier.size(160.dp, 14.dp).background(colors.kerangkaMemuat, shape))
            Box(Modifier.size(110.dp, 12.dp).background(colors.kerangkaMemuat, shape))
        }
        Box(Modifier.size(80.dp, 14.dp).background(colors.kerangkaMemuat, shape))
    }
}

@Composable
private fun ListNote(text: String, testTag: String, colors: DagaraColorTokens) {
    Text(
        text,
        style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua),
        modifier = Modifier.padding(bottom = 10.dp).testTag("$testTag-waktu-data"),
    )
}

@Composable
private fun EmptyBlock(text: EmptyText, testTag: String, colors: DagaraColorTokens, action: (@Composable () -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 40.dp).testTag("$testTag-kosong"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).background(colors.hover, CircleShape), contentAlignment = Alignment.Center) {
            Icon(text.icon, contentDescription = null, tint = colors.teksKedua, modifier = Modifier.size(24.dp))
        }
        Text(
            text.title,
            textAlign = TextAlign.Center,
            style = berandaTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text.body,
            textAlign = TextAlign.Center,
            style = berandaTextStyle(14.sp, 20.sp, color = colors.teksKedua),
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )
        action?.invoke()
    }
}

/** Kartu di dalam pop up detail; barisnya dipisah garis tipis. */
@Composable
internal fun DetailCard(rows: List<@Composable () -> Unit>, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.garis)
                row()
            }
        }
    }
}

/** Nama di kiri dan isinya di kanan; isi yang panjang turun baris. */
@Composable
internal fun DetailLine(
    label: String,
    value: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    valueColor: Color = colors.teks,
    isTotal: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val weight = if (isTotal) FontWeight.Bold else FontWeight.Medium
        Text(label, style = berandaTextStyle(14.sp, 20.sp, if (isTotal) weight else FontWeight.Normal, if (isTotal) colors.teks else colors.teksKedua))
        Text(
            value,
            textAlign = TextAlign.End,
            style = berandaTextStyle(if (isTotal) 16.sp else 14.sp, 20.sp, weight, valueColor, tabularNumbers = true),
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) Icon(OwnerIcons.ChevronRight, contentDescription = null, tint = colors.teksContoh, modifier = Modifier.size(16.dp))
    }
}

/** Ikon atau huruf depan, nama, dan keterangan di kepala pop up detail. */
@Composable
internal fun DetailHeading(title: String, subtitle: String, colors: DagaraColorTokens, mark: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).background(colors.latarHijau, CircleShape), contentAlignment = Alignment.Center) { mark() }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = berandaTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks))
            Text(subtitle, style = berandaTextStyle(13.sp, 18.sp, color = colors.teksKedua, tabularNumbers = true))
        }
    }
}

private const val LARGE_TEXT_SCALE = 1.5f
private val LIST_MAX_WIDTH = 840.dp
private val CARD_CORNER = 14.dp
private const val SKELETON_COUNT = 6
