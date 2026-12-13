package com.tbterminal.app.ui.dashboard.owner

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.tbterminal.app.data.media.ImageSize
import com.tbterminal.app.data.model.ProductCategory
import com.tbterminal.app.data.model.ProductUnit
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.ui.auth.RingsPattern
import com.tbterminal.app.ui.common.sanitizeIdrDecimalInput
import com.tbterminal.app.ui.components.SkeletonBox
import com.tbterminal.app.ui.components.TopFloatingCapsule
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.products.ProductFormInput
import com.tbterminal.app.ui.products.ProductFormUiState
import com.tbterminal.app.ui.products.ProductPhotoUploadStatus
import com.tbterminal.app.ui.products.components.ProductPhotoThumbnail
import com.tbterminal.app.ui.products.generateSku
import com.tbterminal.app.ui.products.marginText
import com.tbterminal.app.ui.products.validateProductFormInput
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.BrandTint
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.FieldErrorColor
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.Placeholder
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.io.File

internal enum class TambahProdukErrorTarget {
    NONE,
    NAME,
    SKU,
    CATEGORY,
    BASE_UNIT,
    SECONDARY_UNIT,
    SECONDARY_FACTOR,
    PRICE_BUY,
    PRICE_RETAIL,
    PRICE_CONTRACTOR,
    MIN_STOCK,
    TOP_BANNER
}

internal fun classifyProductFormError(message: String?): TambahProdukErrorTarget {
    if (message.isNullOrBlank()) return TambahProdukErrorTarget.NONE
    val lower = message.lowercase()
    return when {
        UserFacingErrorMapper.isNetworkOrServerMessage(message) ->
            TambahProdukErrorTarget.TOP_BANNER
        "nama produk" in lower -> TambahProdukErrorTarget.NAME
        "sku" in lower -> TambahProdukErrorTarget.SKU
        "kategori" in lower -> TambahProdukErrorTarget.CATEGORY
        "satuan kedua" in lower -> TambahProdukErrorTarget.SECONDARY_UNIT
        "faktor konversi" in lower -> TambahProdukErrorTarget.SECONDARY_FACTOR
        "satuan" in lower -> TambahProdukErrorTarget.BASE_UNIT
        "harga beli" in lower -> TambahProdukErrorTarget.PRICE_BUY
        "harga retail" in lower -> TambahProdukErrorTarget.PRICE_RETAIL
        "harga kontraktor" in lower -> TambahProdukErrorTarget.PRICE_CONTRACTOR
        "stok minimum" in lower -> TambahProdukErrorTarget.MIN_STOCK
        else -> TambahProdukErrorTarget.TOP_BANNER
    }
}

internal fun sanitizeOwnerProductDecimalInput(raw: String): String {
    val sb = StringBuilder(raw.length)
    var seenDecimal = false
    for (ch in raw) {
        when {
            ch.isDigit() -> sb.append(ch)
            (ch == '.' || ch == ',') && !seenDecimal -> {
                sb.append('.')
                seenDecimal = true
            }
        }
    }
    return sb.toString()
}

@Composable
internal fun OwnerTambahProdukRoute(
    uiState: ProductFormUiState,
    onInputChanged: (ProductFormInput) -> Unit,
    onPhotoPicked: (Uri, File?) -> Unit,
    onPhotoSelectionError: (String) -> Unit,
    onRemovePhoto: () -> Unit,
    onRetryPhotoUpload: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit
) {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val isEditMode = uiState.isEditMode

    var baselineCaptured by remember(isEditMode) { mutableStateOf(!isEditMode && !uiState.isLoading) }
    var baselineInput by remember(isEditMode) { mutableStateOf<ProductFormInput?>(null) }

    LaunchedEffect(uiState.isLoading, uiState.errorMessage, uiState.input) {
        if (!baselineCaptured && !uiState.isLoading && uiState.errorMessage == null) {
            baselineInput = uiState.input
            baselineCaptured = true
        }
    }

    val baseline = baselineInput
    val hasUnsavedChanges = when {
        !baselineCaptured -> false
        baseline == null -> {
            uiState.input.name.isNotBlank() ||
                uiState.input.sku.isNotBlank() ||
                uiState.input.priceBuy.isNotBlank() ||
                uiState.input.priceRetail.isNotBlank() ||
                uiState.input.priceContractor.isNotBlank() ||
                uiState.pendingPhoto != null
        }
        else -> uiState.input != baseline || uiState.pendingPhoto != null || uiState.removePhotoRequested
    }

    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var pendingNavAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var validationAttempted by rememberSaveable { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf<ProductPickerKind?>(null) }

    fun requestLeave(target: () -> Unit) {
        val isBusy = uiState.isSaving || uiState.photoStatus is ProductPhotoUploadStatus.Uploading
        if (isBusy) return
        if (hasUnsavedChanges) {
            pendingNavAction = target
            showDiscardDialog = true
        } else {
            target()
        }
    }

    BackHandler(
        enabled = !uiState.isSaving &&
            uiState.photoStatus !is ProductPhotoUploadStatus.Uploading &&
            activePicker == null
    ) {
        requestLeave(onBack)
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        val target: () -> Unit = {
            when (destination) {
                DashboardNavDestination.BERANDA ->
                    destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
                DashboardNavDestination.TRANSAKSI ->
                    destinationNavigator?.invoke(AdminDestination.TransactionsHub)
                DashboardNavDestination.KEUANGAN ->
                    destinationNavigator?.invoke(AdminDestination.FinanceHub)
                DashboardNavDestination.STOK ->
                    destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
                DashboardNavDestination.MENU ->
                    destinationNavigator?.invoke(AdminDestination.MoreHub) ?: onBack()
            }
        }
        requestLeave(target)
    }

    val localValidationMsg = remember(uiState.input, isEditMode, validationAttempted) {
        if (validationAttempted) validateProductFormInput(uiState.input, isEditMode) else null
    }
    val initialLoadError = if (isEditMode && !baselineCaptured && !uiState.isLoading) {
        uiState.errorMessage
    } else {
        null
    }
    val activeErrorMsg = if (initialLoadError == null) {
        localValidationMsg ?: uiState.errorMessage
    } else {
        null
    }
    val errorTarget = classifyProductFormError(activeErrorMsg)

    Box(modifier = Modifier.fillMaxSize()) {
        OwnerTambahProdukScreen(
            uiState = uiState,
            isLoadingInitial = uiState.isLoading && !baselineCaptured,
            initialLoadError = initialLoadError,
            errorTarget = errorTarget,
            errorText = activeErrorMsg,
            hasChanges = hasUnsavedChanges || uiState.createdProductId != null,
            onInputChanged = { next ->
                onInputChanged(next)
            },
            onOpenCategoryPicker = { activePicker = ProductPickerKind.CATEGORY },
            onOpenBaseUnitPicker = { activePicker = ProductPickerKind.BASE_UNIT },
            onOpenSecondaryUnitPicker = { activePicker = ProductPickerKind.SECONDARY_UNIT },
            onPhotoPicked = onPhotoPicked,
            onPhotoSelectionError = onPhotoSelectionError,
            onRemovePhoto = onRemovePhoto,
            onRetryPhotoUpload = onRetryPhotoUpload,
            onBack = { requestLeave(onBack) },
            onSave = {
                validationAttempted = true
                onSave()
            },
            onNavSelect = ::handleNavSelect
        )

        var dismissedTopError by remember(activeErrorMsg) { mutableStateOf(false) }
        if (errorTarget == TambahProdukErrorTarget.TOP_BANNER && activeErrorMsg != null && !dismissedTopError) {
            val isNetwork = UserFacingErrorMapper.isNetworkOrServerMessage(activeErrorMsg)
            TopFloatingCapsule(
                message = null,
                error = activeErrorMsg,
                actionLabel = if (isNetwork) "Coba lagi" else null,
                onAction = if (isNetwork) {
                    {
                        validationAttempted = true
                        onSave()
                    }
                } else {
                    null
                },
                onDismiss = { dismissedTopError = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f)
                    .testTag("product-form-error-toast")
            )
        }
    }

    when (activePicker) {
        ProductPickerKind.CATEGORY -> {
            ProductCategoryPickerModal(
                categories = uiState.categories,
                selectedId = uiState.input.categoryId,
                onSelect = { cat ->
                    onInputChanged(uiState.input.copy(categoryId = cat.id))
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        ProductPickerKind.BASE_UNIT -> {
            ProductUnitPickerModal(
                title = "Pilih satuan",
                units = uiState.units,
                selectedId = uiState.input.baseUnitId,
                onSelect = { unit ->
                    onInputChanged(
                        uiState.input.copy(
                            baseUnitId = unit.id,
                            secondaryUnitId = uiState.input.secondaryUnitId.takeUnless { it == unit.id }.orEmpty()
                        )
                    )
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        ProductPickerKind.SECONDARY_UNIT -> {
            val secondaryOptions = uiState.units.filterNot { it.id == uiState.input.baseUnitId }
            ProductUnitPickerModal(
                title = "Pilih satuan kedua",
                units = secondaryOptions,
                selectedId = uiState.input.secondaryUnitId,
                onSelect = { unit ->
                    onInputChanged(uiState.input.copy(secondaryUnitId = unit.id))
                    activePicker = null
                },
                onDismiss = { activePicker = null }
            )
        }
        null -> Unit
    }

    if (showDiscardDialog) {
        DiscardCustomerDialog(
            onContinueEditing = {
                showDiscardDialog = false
                pendingNavAction = null
            },
            onDiscard = {
                showDiscardDialog = false
                val target = pendingNavAction ?: onBack
                pendingNavAction = null
                target()
            },
            title = if (isEditMode) "Buang perubahan?" else "Buang data produk?",
            message = if (isEditMode) {
                "Perubahan yang belum disimpan akan hilang."
            } else {
                "Data produk yang sudah diisi akan hilang."
            },
            dialogTestTag = "discard-product-dialog",
            continueTestTag = "discard-product-continue",
            discardTestTag = "discard-product-confirm"
        )
    }
}

private enum class ProductPickerKind {
    CATEGORY,
    BASE_UNIT,
    SECONDARY_UNIT
}

@Composable
internal fun OwnerTambahProdukScreen(
    uiState: ProductFormUiState,
    onInputChanged: (ProductFormInput) -> Unit,
    onOpenCategoryPicker: () -> Unit,
    onOpenBaseUnitPicker: () -> Unit,
    onOpenSecondaryUnitPicker: () -> Unit,
    onPhotoPicked: (Uri, File?) -> Unit,
    onPhotoSelectionError: (String) -> Unit,
    onRemovePhoto: () -> Unit,
    onRetryPhotoUpload: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    isLoadingInitial: Boolean = uiState.isLoading,
    initialLoadError: String? = null,
    errorTarget: TambahProdukErrorTarget = TambahProdukErrorTarget.NONE,
    errorText: String? = null,
    hasChanges: Boolean = true
) {
    val isEditMode = uiState.isEditMode
    val pageTitle = if (isEditMode) "Edit produk" else "Tambah produk"
    val buttonLabel = if (isEditMode) "Simpan perubahan" else "Simpan produk"
    val isBusy = uiState.isSaving || uiState.photoStatus is ProductPhotoUploadStatus.Uploading
    val isSaveEnabled = !isLoadingInitial &&
        initialLoadError == null &&
        !isBusy &&
        uiState.input.name.isNotBlank() &&
        (!isEditMode || hasChanges)

    val heroTitle = if (isEditMode) "Perbarui data produk" else "Produk baru"
    val heroSubtitle = if (isEditMode) {
        "Perbarui info, satuan, dan harga jual."
    } else {
        "Atur identitas, satuan, dan harga jual barang."
    }
    val heroChecks = if (isEditMode) {
        listOf(
            "SKU terkunci untuk riwayat stok",
            "Harga baru langsung aktif di kasir",
            "Foto & satuan kedua fleksibel"
        )
    } else {
        listOf(
            "Buat SKU otomatis dari nama",
            "Pantau margin retail instan",
            "Multi-satuan siap pakai"
        )
    }

    OwnerSecondaryFormScaffold(
        title = pageTitle,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = pageTitle,
                onBack = onBack,
                backTestTag = "product-form-back-btn"
            )
        },
        tabletHeroContent = {
            OwnerSecondaryFormHeroPanel(
                icon = OwnerIcons.Box,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroChecks = heroChecks
            )
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.STOK,
        modifier = modifier.testTag("owner-product-form-screen"),
        bottomBar = { isTablet ->
            StickyActionBar(
                enabled = isSaveEnabled,
                isSaving = isBusy,
                onSaveClick = onSave,
                buttonLabel = buttonLabel,
                buttonTestTag = "product-form-save",
                loadingTestTag = "product-form-loading",
                modifier = if (isTablet) {
                    Modifier.padding(start = 36.dp, end = 12.dp)
                } else {
                    Modifier.navigationBarsPadding()
                }
            )
        }
    ) { isTablet ->
        when {
            isLoadingInitial -> ProductFormSkeleton()
            initialLoadError != null -> InitialProductLoadErrorBlock(initialLoadError)
            else -> OwnerProductFormFields(
                uiState = uiState,
                errorTarget = errorTarget,
                errorText = errorText,
                isBusy = isBusy,
                isTablet = isTablet,
                onInputChanged = onInputChanged,
                onOpenCategoryPicker = onOpenCategoryPicker,
                onOpenBaseUnitPicker = onOpenBaseUnitPicker,
                onOpenSecondaryUnitPicker = onOpenSecondaryUnitPicker,
                onPhotoPicked = onPhotoPicked,
                onPhotoSelectionError = onPhotoSelectionError,
                onRemovePhoto = onRemovePhoto,
                onRetryPhotoUpload = onRetryPhotoUpload
            )
        }
    }
}

@Composable
private fun OwnerProductFormFields(
    uiState: ProductFormUiState,
    errorTarget: TambahProdukErrorTarget,
    errorText: String?,
    isBusy: Boolean,
    isTablet: Boolean,
    onInputChanged: (ProductFormInput) -> Unit,
    onOpenCategoryPicker: () -> Unit,
    onOpenBaseUnitPicker: () -> Unit,
    onOpenSecondaryUnitPicker: () -> Unit,
    onPhotoPicked: (Uri, File?) -> Unit,
    onPhotoSelectionError: (String) -> Unit,
    onRemovePhoto: () -> Unit,
    onRetryPhotoUpload: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val input = uiState.input
    val isEditMode = uiState.isEditMode

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. Foto produk (ringkas tanpa kotak bersarang)
        SectionTitle(text = "Foto (opsional)")
        OwnerProductPhotoCard(
            uiState = uiState,
            isBusy = isBusy,
            onPhotoPicked = onPhotoPicked,
            onPhotoSelectionError = onPhotoSelectionError,
            onRemovePhoto = onRemovePhoto,
            onRetryPhotoUpload = onRetryPhotoUpload
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 2. Informasi dasar produk
        SectionTitle(text = "Produk")

        FormField(
            label = "Nama produk",
            value = input.name,
            onValueChange = { onInputChanged(input.copy(name = it)) },
            placeholder = "Contoh: Semen Tiga Roda 50kg",
            errorText = if (errorTarget == TambahProdukErrorTarget.NAME) errorText else null,
            enabled = !isBusy,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            testTag = "product-form-name"
        )

        Spacer(modifier = Modifier.height(16.dp))

        val skuField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "SKU (opsional, kosong = otomatis)",
                value = input.sku,
                onValueChange = { value -> onInputChanged(input.copy(sku = value.uppercase())) },
                placeholder = "Kosongkan untuk PRD-…",
                errorText = if (errorTarget == TambahProdukErrorTarget.SKU) errorText else null,
                enabled = !isEditMode && !isBusy,
                tabularNumbers = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next
                ),
                labelEndAction = if (!isEditMode) {
                    {
                        Text(
                            text = "Buat SKU",
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!isBusy) Brand else Placeholder
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .cssLineBoxHeight(20.dp)
                                .clickable(
                                    enabled = !isBusy,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { onInputChanged(input.copy(sku = generateSku(input.name))) }
                                )
                                .testTag("product-form-generate-sku")
                        )
                    }
                } else {
                    null
                },
                modifier = mod,
                testTag = "product-form-sku"
            )
        }

        val selectedCategoryName = uiState.categories
            .firstOrNull { it.id == input.categoryId }
            ?.name
        val categoryField: @Composable (Modifier) -> Unit = { mod ->
            SelectField(
                label = "Kategori",
                value = selectedCategoryName,
                placeholder = "Pilih kategori",
                onClick = { if (!isBusy) onOpenCategoryPicker() },
                errorText = if (errorTarget == TambahProdukErrorTarget.CATEGORY) errorText else null,
                modifier = mod,
                testTag = "product-form-category"
            )
        }

        if (isTablet) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                skuField(Modifier.weight(1f))
                categoryField(Modifier.weight(1f))
            }
        } else {
            skuField(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            categoryField(Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 3. Satuan & konversi
        SectionTitle(text = "Satuan")

        SelectField(
            label = if (input.usesSecondaryUnit) "Satuan dasar" else "Satuan",
            value = uiState.units.firstOrNull { it.id == input.baseUnitId }?.let { "${it.name} (${it.symbol})" },
            placeholder = "Pilih satuan",
            onClick = { if (!isBusy) onOpenBaseUnitPicker() },
            errorText = if (errorTarget == TambahProdukErrorTarget.BASE_UNIT) errorText else null,
            testTag = "product-form-base-unit"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceWhite)
                .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Satuan kedua (grosir)",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = Ink
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = input.usesSecondaryUnit,
                enabled = !isBusy,
                onCheckedChange = { enabled ->
                    onInputChanged(
                        input.copy(
                            usesSecondaryUnit = enabled,
                            secondaryUnitId = if (enabled) input.secondaryUnitId else "",
                            secondaryUnitFactor = if (enabled) input.secondaryUnitFactor else ""
                        )
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SurfaceWhite,
                    checkedTrackColor = Brand,
                    uncheckedThumbColor = SurfaceWhite,
                    uncheckedTrackColor = OwnerBorder
                ),
                modifier = Modifier.testTag("product-form-secondary-toggle")
            )
        }

        if (input.usesSecondaryUnit) {
            Spacer(modifier = Modifier.height(14.dp))
            val availableSecondary = uiState.units.filterNot { it.id == input.baseUnitId }
            val baseSymbol = uiState.units.firstOrNull { it.id == input.baseUnitId }?.symbol ?: "satuan dasar"
            val secSymbol = uiState.units.firstOrNull { it.id == input.secondaryUnitId }?.symbol ?: "satuan kedua"

            val secSelect: @Composable (Modifier) -> Unit = { mod ->
                SelectField(
                    label = "Satuan kedua",
                    value = availableSecondary.firstOrNull { it.id == input.secondaryUnitId }
                        ?.let { "${it.name} (${it.symbol})" },
                    placeholder = "Pilih satuan",
                    onClick = { if (!isBusy) onOpenSecondaryUnitPicker() },
                    errorText = if (errorTarget == TambahProdukErrorTarget.SECONDARY_UNIT) errorText else null,
                    modifier = mod,
                    testTag = "product-form-secondary-unit"
                )
            }
            val factorInput: @Composable (Modifier) -> Unit = { mod ->
                FormField(
                    label = "Isi per $secSymbol",
                    value = input.secondaryUnitFactor,
                    onValueChange = { raw ->
                        onInputChanged(input.copy(secondaryUnitFactor = sanitizeOwnerProductDecimalInput(raw)))
                    },
                    placeholder = "12",
                    errorText = if (errorTarget == TambahProdukErrorTarget.SECONDARY_FACTOR) errorText else null,
                    enabled = !isBusy,
                    tabularNumbers = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = mod,
                    testTag = "product-form-secondary-factor"
                )
            }

            if (isTablet) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    secSelect(Modifier.weight(1f))
                    factorInput(Modifier.weight(1f))
                }
            } else {
                secSelect(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(14.dp))
                factorInput(Modifier.fillMaxWidth())
            }

            if (!input.secondaryUnitFactor.isBlank()) {
                Text(
                    text = "1 $secSymbol = ${input.secondaryUnitFactor} $baseSymbol",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = Muted,
                        tabularNumbers = true
                    ),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // 4. Harga & stok minimum
        SectionTitle(text = "Harga & stok")

        FormField(
            label = "Harga beli",
            value = input.priceBuy,
            onValueChange = { value -> onInputChanged(input.copy(priceBuy = sanitizeIdrDecimalInput(value))) },
            placeholder = "0",
            prefixText = "Rp",
            errorText = if (errorTarget == TambahProdukErrorTarget.PRICE_BUY) errorText else null,
            enabled = !isBusy,
            tabularNumbers = true,
            visualTransformation = if (input.priceBuy.isNotEmpty() && input.priceBuy.all(Char::isDigit)) {
                ThousandSeparatorVisualTransformation
            } else {
                VisualTransformation.None
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "product-form-price-buy"
        )

        Spacer(modifier = Modifier.height(16.dp))

        val retailField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Harga retail",
                value = input.priceRetail,
                onValueChange = { value ->
                    onInputChanged(input.copy(priceRetail = value.filter(Char::isDigit)))
                },
                placeholder = "0",
                prefixText = "Rp",
                errorText = if (errorTarget == TambahProdukErrorTarget.PRICE_RETAIL) errorText else null,
                enabled = !isBusy,
                tabularNumbers = true,
                visualTransformation = if (input.priceRetail.isNotEmpty() && input.priceRetail.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                labelEndAction = {
                    MarginBadgePill(margin = input.priceRetail.marginText(input.priceBuy))
                },
                modifier = mod,
                testTag = "product-form-price-retail"
            )
        }

        val contractorField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Harga kontraktor",
                value = input.priceContractor,
                onValueChange = { value ->
                    onInputChanged(input.copy(priceContractor = value.filter(Char::isDigit)))
                },
                placeholder = "0",
                prefixText = "Rp",
                errorText = if (errorTarget == TambahProdukErrorTarget.PRICE_CONTRACTOR) errorText else null,
                enabled = !isBusy,
                tabularNumbers = true,
                visualTransformation = if (input.priceContractor.isNotEmpty() && input.priceContractor.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                labelEndAction = {
                    MarginBadgePill(margin = input.priceContractor.marginText(input.priceBuy))
                },
                modifier = mod,
                testTag = "product-form-price-contractor"
            )
        }

        if (isTablet) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                retailField(Modifier.weight(1f))
                contractorField(Modifier.weight(1f))
            }
        } else {
            retailField(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            contractorField(Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(16.dp))

        OwnerProductCatalogDiscountSection(
            input = input,
            isBusy = isBusy,
            onInputChanged = onInputChanged,
        )

        Spacer(modifier = Modifier.height(16.dp))

        FormField(
            label = "Stok minimum",
            value = input.minStock,
            onValueChange = { raw ->
                onInputChanged(input.copy(minStock = sanitizeOwnerProductDecimalInput(raw)))
            },
            placeholder = "0",
            errorText = if (errorTarget == TambahProdukErrorTarget.MIN_STOCK) errorText else null,
            enabled = !isBusy,
            tabularNumbers = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "product-form-min-stock"
        )
    }
}

@Composable
internal fun MarginBadgePill(
    margin: String,
    backgroundColor: Color = BrandTint,
    textColor: Color = Brand
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = "Margin $margin",
            style = ownerTextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                tabularNumbers = true
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun OwnerProductPhotoCard(
    uiState: ProductFormUiState,
    isBusy: Boolean,
    onPhotoPicked: (Uri, File?) -> Unit,
    onPhotoSelectionError: (String) -> Unit,
    onRemovePhoto: () -> Unit,
    onRetryPhotoUpload: () -> Unit
) {
    val context = LocalContext.current
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPhotoPicked(uri, null)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val uriText = pendingCameraUri
        val filePath = pendingCameraFilePath
        pendingCameraUri = null
        pendingCameraFilePath = null
        val file = filePath?.let(::File)
        if (captured && uriText != null) {
            onPhotoPicked(Uri.parse(uriText), file)
        } else {
            file?.delete()
        }
    }

    val launchCamera: () -> Unit = {
        runCatching {
            val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
            val tempFile = File.createTempFile("product_photo_", ".jpg", cameraDir)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraFilePath = tempFile.absolutePath
            pendingCameraUri = uri.toString()
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            onPhotoSelectionError(err.message ?: "Gagal membuka kamera")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            onPhotoSelectionError("Izin kamera diperlukan untuk mengambil foto produk")
        }
    }

    val activePreview = when {
        uiState.pendingPhoto != null -> uiState.pendingPhoto.previewUri
        uiState.removePhotoRequested -> null
        else -> uiState.photoUrl
    }
    val hasActivePhoto = !activePreview.isNullOrBlank()
    val canPick = uiState.isOnline && !isBusy

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ChipBg)
                    .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp))
                    .testTag("product-photo-preview"),
                contentAlignment = Alignment.Center
            ) {
                ProductPhotoThumbnail(
                    photoUrl = activePreview,
                    imageSize = ImageSize.FULL,
                    contentDescription = "Preview foto produk",
                    modifier = Modifier.fillMaxSize(),
                    fallback = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            OwnerVectorIcon(
                                imageVector = OwnerIcons.PhotoGallery,
                                tint = Muted,
                                size = 26.dp
                            )
                        }
                    }
                )

                if (uiState.photoStatus is ProductPhotoUploadStatus.Uploading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = OnBrand,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PhotoActionButton(
                        icon = OwnerIcons.PhotoGallery,
                        label = "Galeri",
                        enabled = canPick,
                        testTag = "product-photo-gallery-btn",
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PhotoActionButton(
                        icon = OwnerIcons.Camera,
                        label = "Kamera",
                        enabled = canPick,
                        testTag = "product-photo-camera-btn",
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                launchCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (hasActivePhoto) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                enabled = !isBusy && uiState.isOnline,
                                role = Role.Button,
                                onClick = {
                                    if (uiState.isEditMode && uiState.pendingPhoto == null && !uiState.photoUrl.isNullOrBlank()) {
                                        showRemoveConfirm = true
                                    } else {
                                        onRemovePhoto()
                                    }
                                }
                            )
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("product-photo-remove-btn"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OwnerVectorIcon(
                            imageVector = OwnerIcons.Trash,
                            tint = FieldErrorColor,
                            size = 15.dp
                        )
                        Text(
                            text = "Hapus foto",
                            style = ownerTextStyle(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FieldErrorColor
                            )
                        )
                    }
                } else if (!uiState.isOnline) {
                    Text(
                        text = "Aktif saat online",
                        style = ownerTextStyle(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = Muted
                        ),
                        modifier = Modifier.testTag("product-photo-offline-hint")
                    )
                }
            }
        }

        if (uiState.photoStatus is ProductPhotoUploadStatus.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FieldErrorColor.copy(alpha = 0.08f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = uiState.photoStatus.message,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = FieldErrorColor
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (uiState.createdProductId != null || uiState.isEditMode) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Coba lagi",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isBusy, role = Role.Button, onClick = onRetryPhotoUpload)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("product-photo-retry")
                    )
                }
            }
        }
    }

    if (showRemoveConfirm) {
        DiscardCustomerDialog(
            onContinueEditing = { showRemoveConfirm = false },
            onDiscard = {
                showRemoveConfirm = false
                onRemovePhoto()
            },
            title = "Hapus foto produk?",
            message = "Foto akan dihapus permanen saat perubahan produk disimpan.",
            dialogTestTag = "remove-product-photo-dialog",
            continueTestTag = "remove-product-photo-cancel",
            discardTestTag = "remove-product-photo-confirm"
        )
    }
}

@Composable
private fun PhotoActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(if (enabled) SurfaceWhite else ChipBg)
            .border(1.dp, if (enabled) OwnerBorder else OwnerDivider, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = icon,
            tint = if (enabled) Ink else Placeholder,
            size = 16.dp
        )
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Ink else Placeholder
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ProductCategoryPickerModal(
    categories: List<ProductCategory>,
    selectedId: String,
    onSelect: (ProductCategory) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(categories, query) {
        val q = query.trim()
        if (q.isEmpty()) categories else categories.filter { it.name.contains(q, ignoreCase = true) }
    }

    PickerSheetContainer(
        title = "Pilih kategori",
        searchQuery = query,
        searchPlaceholder = "Cari kategori",
        onSearchChange = { query = it },
        onDismiss = onDismiss,
        emptyText = "Kategori tidak ditemukan",
        itemCount = filtered.size,
        modalTestTag = "product-category-picker-modal"
    ) {
        itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
            if (index > 0) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(OwnerDivider))
            }
            PickerOptionRow(
                title = item.name,
                subtitle = null,
                selected = item.id == selectedId,
                onClick = { onSelect(item) },
                testTag = "product-category-picker-item-${item.id}",
                titleFontSize = 16.sp
            )
        }
    }
}

@Composable
private fun ProductUnitPickerModal(
    title: String,
    units: List<ProductUnit>,
    selectedId: String,
    onSelect: (ProductUnit) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(units, query) {
        val q = query.trim()
        if (q.isEmpty()) units else units.filter {
            it.name.contains(q, ignoreCase = true) || it.symbol.contains(q, ignoreCase = true)
        }
    }

    PickerSheetContainer(
        title = title,
        searchQuery = query,
        searchPlaceholder = "Cari satuan",
        onSearchChange = { query = it },
        onDismiss = onDismiss,
        emptyText = "Satuan tidak ditemukan",
        itemCount = filtered.size,
        modalTestTag = "product-unit-picker-modal"
    ) {
        itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
            if (index > 0) {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(OwnerDivider))
            }
            PickerOptionRow(
                title = item.name,
                subtitle = item.symbol,
                selected = item.id == selectedId,
                onClick = { onSelect(item) },
                testTag = "product-unit-picker-item-${item.id}",
                titleFontSize = 16.sp
            )
        }
    }
}

@Composable
private fun ProductFormSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product-form-skeleton"),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        SkeletonBox(modifier = Modifier.fillMaxWidth().height(108.dp), shape = RoundedCornerShape(16.dp))
        repeat(4) {
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(12.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SkeletonBox(modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(12.dp))
            SkeletonBox(modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(12.dp))
        }
    }
}

@Composable
private fun InitialProductLoadErrorBlock(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp)
            .testTag("product-form-load-error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Gagal memuat data produk",
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = FieldErrorColor
            ),
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )
    }
}

internal fun sampleOwnerFormUiState(isEditMode: Boolean = false): ProductFormUiState = ProductFormUiState(
    input = if (isEditMode) {
        ProductFormInput(
            sku = "SMN-50",
            name = "Semen Gresik 50kg",
            categoryId = "k1",
            baseUnitId = "u1",
            usesSecondaryUnit = false,
            priceBuy = "54000",
            priceRetail = "63000",
            priceContractor = "60000",
            minStock = "10"
        )
    } else {
        ProductFormInput(
            sku = "SMN-001",
            name = "Semen Tiga Roda 50kg",
            categoryId = "k1",
            baseUnitId = "u1",
            priceBuy = "54000",
            priceRetail = "63000",
            priceContractor = "60000",
            minStock = "10"
        )
    },
    categories = listOf(
        ProductCategory("k1", "Semen & Perekat", "2026-11-18T10:00:00Z"),
        ProductCategory("k2", "Besi & Baja", "2026-11-18T10:00:00Z"),
        ProductCategory("k3", "Cat & Pelapis", "2026-11-18T10:00:00Z")
    ),
    units = listOf(
        ProductUnit("u1", "Sak", "Sak", "2026-11-18T10:00:00Z"),
        ProductUnit("u2", "Batang", "Btg", "2026-11-18T10:00:00Z"),
        ProductUnit("u3", "Dus", "Dus", "2026-11-18T10:00:00Z")
    ),
    isEditMode = isEditMode,
    isLoading = false
)

@Preview(name = "Tambah Produk - Ponsel (390x844)", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
internal fun OwnerTambahProdukPhonePreview() {
    TbterminalappTheme {
        OwnerTambahProdukScreen(
            uiState = sampleOwnerFormUiState(),
            onInputChanged = {},
            onOpenCategoryPicker = {},
            onOpenBaseUnitPicker = {},
            onOpenSecondaryUnitPicker = {},
            onPhotoPicked = { _, _ -> },
            onPhotoSelectionError = {},
            onRemovePhoto = {},
            onRetryPhotoUpload = {},
            onBack = {},
            onSave = {},
            onNavSelect = {}
        )
    }
}

@Preview(name = "Tambah Produk - Tablet (1024x768)", widthDp = 1024, heightDp = 768, showBackground = true)
@Composable
internal fun OwnerTambahProdukTabletPreview() {
    TbterminalappTheme {
        OwnerTambahProdukScreen(
            uiState = sampleOwnerFormUiState(),
            onInputChanged = {},
            onOpenCategoryPicker = {},
            onOpenBaseUnitPicker = {},
            onOpenSecondaryUnitPicker = {},
            onPhotoPicked = { _, _ -> },
            onPhotoSelectionError = {},
            onRemovePhoto = {},
            onRetryPhotoUpload = {},
            onBack = {},
            onSave = {},
            onNavSelect = {}
        )
    }
}
