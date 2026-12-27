package id.dagara.app.ui.settings.pages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.ui.dashboard.owner.OwnerSidebarActiveItem
import id.dagara.app.ui.kasir.pengaturan.KasirSettingsShell
import id.dagara.app.ui.kasir.pengaturan.KasirSettingsUser
import id.dagara.app.ui.produk.shared.ProdukPageShell
import id.dagara.app.ui.produk.shared.ProdukSidebarModel
import id.dagara.app.ui.produk.shared.guardedBy
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileDimens
import id.dagara.app.ui.settings.ProfileErrorMessageRow
import id.dagara.app.ui.settings.ProfileModalSheetOrDialog
import id.dagara.app.ui.settings.ProfilePrimaryButton
import id.dagara.app.ui.settings.ProfileToastBanner
import id.dagara.app.ui.settings.ProfileToastState
import id.dagara.app.ui.settings.ProfileToastTone
import id.dagara.app.ui.settings.ProfileTopHeader
import id.dagara.app.ui.settings.profileTextStyle
import id.dagara.app.ui.settings.rememberProfileReduceMotion
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.DagaraSystemBarAppearance

private val CardShape = RoundedCornerShape(ProfileDimens.cardRadius)
private val ButtonShape = RoundedCornerShape(ProfileDimens.buttonCorner)

/**
 * Kerangka satu halaman pengaturan. Bila [hasUnsavedChanges], semua jalan keluar (tombol kembali dan
 * menu samping) meminta konfirmasi dulu. [sidebar] untuk pemilik, [kasir] untuk kasir.
 */
@Composable
internal fun SettingsPageFrame(
    title: String,
    sidebar: ProdukSidebarModel?,
    colors: DagaraColorTokens,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    kasir: KasirSettingsUser? = null,
    message: String? = null,
    onMessageShown: () -> Unit = {},
    hasUnsavedChanges: Boolean = false,
    content: @Composable ColumnScope.(isTablet: Boolean) -> Unit,
) {
    var pendingLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    val leave: (() -> Unit) -> Unit = { action -> if (hasUnsavedChanges) pendingLeave = action else action() }
    val scrollState = rememberScrollState()

    BackHandler { leave(onBack) }
    DagaraSystemBarAppearance(lightStatusBars = !colors.isDark, lightNavigationBars = !colors.isDark)

    val page: @Composable () -> Unit = {
        ProdukPageShell(
            sidebar = sidebar?.copy(activeItem = OwnerSidebarActiveItem.PENGATURAN)?.guardedBy(leave),
            colors = colors,
            modifier = modifier,
        ) { isTablet ->
            Column(modifier = Modifier.fillMaxSize()) {
                ProfileTopHeader(
                    title = title,
                    isTablet = isTablet,
                    isScrolled = scrollState.value > 0,
                    colors = colors,
                    onBack = { leave(onBack) },
                    backTestTag = "settings-back",
                    titleTestTag = "settings-title",
                )
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().imePadding().verticalScroll(scrollState),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = ProfileDimens.portraitMaxWidth)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                start = ProfileDimens.phoneHorizontalPadding,
                                end = ProfileDimens.phoneHorizontalPadding,
                                top = 16.dp,
                                bottom = ProfileDimens.bottomPadding,
                            )
                            .testTag("settings-content"),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) { content(isTablet) }
                }
            }
            ProfileToastBanner(
                toast = remember(message) {
                    message?.let { ProfileToastState(id = System.nanoTime(), message = it, tone = ProfileToastTone.SUCCESS) }
                },
                onDismiss = onMessageShown,
                colors = colors,
                reduceMotion = rememberProfileReduceMotion(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                    .zIndex(1f),
                testTag = "settings-toast",
            )
        }
    }
    if (kasir == null) page() else KasirSettingsShell(kasir, colors, leave, page)

    pendingLeave?.let { action ->
        ProfileConfirmDialog(
            title = "Buang perubahan?",
            message = "Perubahan yang belum disimpan akan hilang.",
            confirmLabel = "Buang",
            dismissLabel = "Lanjut ubah",
            isDanger = true,
            colors = colors,
            onDismiss = { pendingLeave = null },
            onConfirm = {
                pendingLeave = null
                action()
            },
            dialogTestTag = "settings-discard-dialog",
            confirmTestTag = "settings-discard-confirm",
        )
    }
}

@Composable
internal fun SettingsCard(
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = colors.permukaan,
        shape = CardShape,
        border = BorderStroke(1.dp, colors.garis),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (title != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = profileTextStyle(16.sp, 24.sp, FontWeight.Bold, colors.teks),
                        modifier = Modifier.semantics { heading() },
                    )
                    if (description != null) SettingsHint(description, colors)
                }
            }
            content()
        }
    }
}

@Composable
internal fun SettingsHint(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Text(text = text, style = profileTextStyle(13.sp, 18.sp, color = colors.teksKedua), modifier = modifier)
}

@Composable
internal fun SettingsLabel(text: String, colors: DagaraColorTokens) {
    Text(text = text, style = profileTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks))
}

@Composable
internal fun SettingsValue(
    label: String,
    value: String,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    valueTestTag: String = "",
) {
    Column(modifier = modifier) {
        SettingsHint(label, colors)
        Text(
            text = value,
            style = profileTextStyle(14.sp, 20.sp, FontWeight.SemiBold, colors.teks),
            modifier = if (valueTestTag.isEmpty()) Modifier else Modifier.testTag(valueTestTag),
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SettingsLabel(title, colors)
            if (description != null) SettingsHint(description, colors)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.teksTombol,
                checkedTrackColor = colors.tombol,
                checkedBorderColor = colors.tombol,
                uncheckedThumbColor = colors.teksKedua,
                uncheckedTrackColor = colors.disentuh,
                uncheckedBorderColor = colors.garisKolom,
            ),
        )
    }
}

/** Pilihan tunggal berjajar; lebih dari [perRow] pilihan turun ke baris berikutnya. */
@Composable
internal fun <T> SettingsChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    perRow: Int = 3,
    enabled: Boolean = true,
    optionTestTag: (T) -> String = { "" },
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(perRow).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowOptions.forEach { (value, label) ->
                    val isSelected = value == selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(ButtonShape)
                            .background(if (isSelected) colors.pilihanTerpilih else colors.permukaan)
                            .border(1.dp, if (isSelected) colors.tautan else colors.garisKolom, ButtonShape)
                            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                            .testTag(optionTestTag(value))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            textAlign = TextAlign.Center,
                            style = profileTextStyle(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) colors.tautan else colors.teks,
                            ),
                        )
                    }
                }
                repeat(perRow - rowOptions.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** Kolom beberapa baris; kolom satu baris memakai `ProfileFormField`. */
@Composable
internal fun SettingsMultilineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: DagaraColorTokens,
    fieldTestTag: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helperText: String? = null,
    errorMessage: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsLabel(label, colors)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            minLines = 2,
            maxLines = 5,
            isError = errorMessage != null,
            placeholder = { Text(placeholder, style = profileTextStyle(14.sp, 20.sp, color = colors.teksContoh)) },
            textStyle = profileTextStyle(14.sp, 20.sp, color = colors.teks),
            shape = RoundedCornerShape(ProfileDimens.fieldCorner),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.permukaan,
                unfocusedContainerColor = colors.permukaan,
                errorContainerColor = colors.permukaan,
                focusedBorderColor = colors.fokus,
                unfocusedBorderColor = colors.garisKolom,
                errorBorderColor = colors.salah,
                cursorColor = colors.fokus,
            ),
            modifier = Modifier.fillMaxWidth().testTag(fieldTestTag),
        )
        when {
            errorMessage != null -> ProfileErrorMessageRow(message = errorMessage, colors = colors)
            helperText != null -> SettingsHint(helperText, colors)
        }
    }
}

@Composable
internal fun SettingsOutlineButton(
    text: String,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    contentColor: Color = colors.teks,
) {
    val isEnabled = enabled && !isLoading
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(ButtonShape)
            .border(1.dp, colors.garisKolom, ButtonShape)
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .alpha(if (isEnabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) CircularProgressIndicator(Modifier.size(16.dp), color = contentColor, strokeWidth = 2.dp)
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = profileTextStyle(13.sp, 18.sp, FontWeight.SemiBold, contentColor),
        )
    }
}

@Composable
internal fun SettingsSaveButton(
    isSaving: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    colors: DagaraColorTokens,
    testTag: String,
    text: String = "Simpan",
) {
    ProfilePrimaryButton(
        text = text,
        loadingText = "Menyimpan…",
        isLoading = isSaving,
        enabled = enabled,
        colors = colors,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        testTag = testTag,
    )
}

@Composable
internal fun SettingsError(message: String?, colors: DagaraColorTokens) {
    if (message != null) ProfileErrorMessageRow(message = message, colors = colors, testTag = "settings-error")
}

@Composable
internal fun SettingsLoading(colors: DagaraColorTokens) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("settings-loading"),
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator(color = colors.tautan) }
}

@Composable
internal fun SettingsLoadFailed(message: String, onRetry: () -> Unit, colors: DagaraColorTokens) {
    SettingsCard(colors = colors, modifier = Modifier.testTag("settings-load-error")) {
        SettingsLabel(message, colors)
        SettingsOutlineButton("Coba lagi", onRetry, colors, Modifier.testTag("settings-retry"))
    }
}

@Composable
internal fun SettingsWarning(text: String, colors: DagaraColorTokens, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = profileTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksPeringatan),
        modifier = modifier
            .fillMaxWidth()
            .clip(ButtonShape)
            .background(colors.latarKuning)
            .padding(12.dp),
    )
}

/** Lembar isian: dari bawah di HP, dialog di tablet. */
@Composable
internal fun SettingsFormSheet(
    title: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    testTag: String,
    submitText: String = "Simpan",
    isBusy: Boolean = false,
    error: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ProfileModalSheetOrDialog(
        isTablet = isTablet,
        dismissEnabled = !isBusy,
        colors = colors,
        onDismiss = onDismiss,
        testTag = testTag,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = title,
                style = profileTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.semantics { heading() },
            )
            content()
            SettingsError(error, colors)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsOutlineButton("Batal", onDismiss, colors, Modifier.weight(1f).testTag("$testTag-cancel"), enabled = !isBusy)
                ProfilePrimaryButton(
                    text = submitText,
                    loadingText = "Memproses…",
                    isLoading = isBusy,
                    enabled = true,
                    colors = colors,
                    onClick = onSubmit,
                    modifier = Modifier.weight(1f),
                    testTag = "$testTag-submit",
                )
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.5f
