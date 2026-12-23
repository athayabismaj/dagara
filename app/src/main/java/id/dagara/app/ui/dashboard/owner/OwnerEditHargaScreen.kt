package id.dagara.app.ui.dashboard.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import id.dagara.app.data.model.Product
import id.dagara.app.data.costing.ProductMargin
import id.dagara.app.data.model.ProductPriceTier
import id.dagara.app.data.model.ProductStock
import id.dagara.app.ui.auth.RingsPattern
import id.dagara.app.ui.common.LocalProductTaxSettings
import id.dagara.app.ui.common.sanitizeIdrDecimalInput
import id.dagara.app.ui.common.sanitizeWholeRupiahInput
import id.dagara.app.ui.common.toIdrDecimalInputText
import id.dagara.app.ui.common.toWholeRupiahInputText
import id.dagara.app.ui.components.SkeletonBox
import id.dagara.app.ui.components.TopFloatingCapsule
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.pricemanagement.PriceManagementUiState
import id.dagara.app.ui.pricemanagement.PriceTierDraft
import id.dagara.app.ui.pricemanagement.formLabel
import id.dagara.app.ui.pricemanagement.formatSignedMarginPercent
import id.dagara.app.ui.pricemanagement.parseCatalogBuyPriceInput
import id.dagara.app.ui.pricemanagement.parseCatalogWholeRupiahInput
import id.dagara.app.ui.pricemanagement.validatePriceTierDrafts
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.BrandTint
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.FieldBorder
import id.dagara.app.ui.theme.FieldErrorColor
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerAmberBg
import id.dagara.app.ui.theme.OwnerAmberInk
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.Placeholder
import id.dagara.app.ui.theme.SurfaceWhite
import id.dagara.app.ui.theme.DagaraTheme
import java.math.BigDecimal

private val NegativeMarginBg = Color(0xFFFDECEF)

private fun ProductMargin?.heroValue(): String = when {
    this == null || !hasCost -> "Belum ada HPP"
    else -> roundedPercent?.takeIf { !isLoss }?.let(::formatSignedMarginPercent) ?: formLabel()
}

/**
 * Halaman terpisah Edit Harga Produk untuk persona Owner.
 */
@Composable
internal fun OwnerEditHargaRoute(
    uiState: PriceManagementUiState,
    onSave: (BigDecimal, BigDecimal, BigDecimal, BigDecimal, List<ProductPriceTier>) -> Unit,
    onBack: () -> Unit,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    onPriceHistoryClick: (() -> Unit)? = null,
) {
    val stock = uiState.selectedProductStock ?: return
    val detail = uiState.selectedProductDetail
    val destinationNavigator = LocalAdminDestinationNavigator.current

    val initialBuyStr = remember(stock.productId, detail) {
        (detail?.priceBuy ?: stock.priceBuy).toIdrDecimalInputText()
    }
    val initialRetailStr = remember(stock.productId, detail) {
        (detail?.priceRetail ?: stock.priceRetail).toWholeRupiahInputText()
    }
    val initialContractorStr = remember(stock.productId, detail) {
        (detail?.priceContractor ?: stock.priceContractor).toWholeRupiahInputText()
    }
    val initialDiscountStr = remember(stock.productId, detail) {
        (detail?.discount ?: stock.discount).toWholeRupiahInputText()
    }
    val initialTierDrafts = remember(stock.productId, detail) {
        (detail?.priceTiers ?: stock.priceTiers)
            .sortedBy { it.minQty }
            .map { tier ->
                PriceTierDraft(
                    id = tier.id,
                    minQty = tier.minQty.stripTrailingZeros().toPlainString(),
                    unitPrice = tier.unitPrice.toWholeRupiahInputText()
                )
            }
    }

    var priceBuyStr by remember(stock.productId, detail) { mutableStateOf(initialBuyStr) }
    var priceRetailStr by remember(stock.productId, detail) { mutableStateOf(initialRetailStr) }
    var priceContractorStr by remember(stock.productId, detail) { mutableStateOf(initialContractorStr) }
    var discountStr by remember(stock.productId, detail) { mutableStateOf(initialDiscountStr) }
    var tierDrafts by remember(stock.productId, detail) { mutableStateOf(initialTierDrafts) }

    val hasUnsavedChanges = detail != null && (
        priceBuyStr != initialBuyStr ||
            priceRetailStr != initialRetailStr ||
            priceContractorStr != initialContractorStr ||
            discountStr != initialDiscountStr ||
            tierDrafts != initialTierDrafts
        )

    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingNavAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val navigateAway: (() -> Unit) -> Unit = { action ->
        if (!uiState.isSaving) {
            if (hasUnsavedChanges) {
                pendingNavAction = action
                showDiscardDialog = true
            } else {
                action()
            }
        }
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        val action: () -> Unit = {
            when (destination) {
                DashboardNavDestination.BERANDA ->
                    destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
                DashboardNavDestination.TRANSAKSI ->
                    destinationNavigator?.invoke(AdminDestination.TransactionsHub)
                DashboardNavDestination.KEUANGAN ->
                    destinationNavigator?.invoke(AdminDestination.FinanceHub)
                DashboardNavDestination.STOK -> onBack()
                DashboardNavDestination.MENU ->
                    destinationNavigator?.invoke(AdminDestination.MoreHub)
            }
        }
        navigateAway(action)
    }

    BackHandler {
        navigateAway(onBack)
    }

    OwnerEditHargaScreen(
        stock = stock,
        isDetailLoading = uiState.isDetailLoading,
        hasDetail = detail != null,
        isSaving = uiState.isSaving,
        saveError = uiState.error,
        priceBuyStr = priceBuyStr,
        priceRetailStr = priceRetailStr,
        priceContractorStr = priceContractorStr,
        discountStr = discountStr,
        tierDrafts = tierDrafts,
        onPriceBuyChange = {
            if (uiState.error != null) onClearError()
            priceBuyStr = sanitizeIdrDecimalInput(it)
        },
        onPriceRetailChange = {
            if (uiState.error != null) onClearError()
            priceRetailStr = sanitizeWholeRupiahInput(it)
        },
        onPriceContractorChange = {
            if (uiState.error != null) onClearError()
            priceContractorStr = sanitizeWholeRupiahInput(it)
        },
        onDiscountChange = {
            if (uiState.error != null) onClearError()
            discountStr = sanitizeWholeRupiahInput(it)
        },
        onTierDraftsChange = {
            if (uiState.error != null) onClearError()
            tierDrafts = it
        },
        onDismissError = onClearError,
        onSave = { buy, retail, contractor, discount, tiers ->
            onSave(buy, retail, contractor, discount, tiers)
        },
        onBack = { navigateAway(onBack) },
        onNavSelect = handleNavSelect,
        modifier = modifier,
        onPriceHistoryClick = onPriceHistoryClick
    )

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
            title = "Buang perubahan harga?",
            message = "Perubahan harga yang belum disimpan akan hilang.",
            dialogTestTag = "discard-price-dialog",
            continueTestTag = "discard-price-continue",
            discardTestTag = "discard-price-confirm"
        )
    }
}

@Composable
internal fun OwnerEditHargaScreen(
    stock: ProductStock,
    isDetailLoading: Boolean,
    hasDetail: Boolean,
    isSaving: Boolean,
    saveError: String?,
    priceBuyStr: String,
    priceRetailStr: String,
    priceContractorStr: String,
    discountStr: String,
    tierDrafts: List<PriceTierDraft>,
    onPriceBuyChange: (String) -> Unit,
    onPriceRetailChange: (String) -> Unit,
    onPriceContractorChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onTierDraftsChange: (List<PriceTierDraft>) -> Unit,
    onDismissError: () -> Unit,
    onSave: (BigDecimal, BigDecimal, BigDecimal, BigDecimal, List<ProductPriceTier>) -> Unit,
    onBack: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    onPriceHistoryClick: (() -> Unit)? = null,
) {
    val tierValidation = remember(tierDrafts) { validatePriceTierDrafts(tierDrafts) }
    val parsedTiers = tierValidation.first
    val tierError = tierValidation.second

    val buyValue = parseCatalogBuyPriceInput(priceBuyStr)
    val retailValue = parseCatalogWholeRupiahInput(priceRetailStr)
    val contractorValue = parseCatalogWholeRupiahInput(priceContractorStr)
    val discountValue = parseCatalogWholeRupiahInput(discountStr)

    val validInput = hasDetail &&
        !isDetailLoading &&
        buyValue != null &&
        retailValue != null &&
        contractorValue != null &&
        discountValue != null &&
        tierError == null

    val taxSettings = LocalProductTaxSettings.current
    // Selama isian diskon belum diubah, jenis aslinya (persen atau rupiah) tetap berlaku untuk harga kontraktor.
    val keepsSavedDiscount = stock.catalogDiscountType != null &&
        discountValue != null && discountValue.compareTo(stock.discount) == 0
    fun marginOf(price: BigDecimal?): ProductMargin? = if (buyValue != null && price != null) {
        ProductMargin.of(
            price = price,
            discountType = if (keepsSavedDiscount) stock.catalogDiscountType else "FIXED_AMOUNT",
            discountValue = if (keepsSavedDiscount) stock.catalogDiscountValue else discountValue,
            cost = buyValue,
            tax = taxSettings,
        )
    } else {
        null
    }
    val retailMargin = marginOf(retailValue)
    val contractorMargin = marginOf(contractorValue?.takeIf { it.signum() > 0 })

    val isRetailErrorMessage = !saveError.isNullOrBlank() && (
        saveError.contains("harga", ignoreCase = true) ||
            saveError.contains("jual", ignoreCase = true) ||
            saveError.contains("retail", ignoreCase = true) ||
            saveError.contains("modal", ignoreCase = true)
        )
    val retailFieldError = if (isRetailErrorMessage) saveError else null
    val bannerError = if (!isRetailErrorMessage) saveError else null

    val submitSave: () -> Unit = {
        val buy = buyValue
        val retail = retailValue
        val contractor = contractorValue
        val discount = discountValue
        if (buy != null && retail != null && contractor != null && discount != null && tierError == null) {
            onSave(buy, retail, contractor, discount, parsedTiers)
        }
    }

    val skuDisplay = stock.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryDisplay = stock.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitDisplay = stock.unitName.trim().ifEmpty { "pcs" }
    val heroChecks = buildList {
        add("HPP saat ini: ${buyValue?.let(::formatRupiahWhole) ?: "\u2014"}")
        add("Margin retail: ${retailMargin.heroValue()}")
        add(
            "Margin kontraktor: " +
                if (contractorValue?.signum() == 0) "Ikut harga retail" else contractorMargin.heroValue()
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("owner-edit-harga-screen")
    ) {
        OwnerSecondaryFormScaffold(
            title = "Edit harga",
            topBar = {
                OwnerSecondaryBackTopBar(
                    title = "Edit harga",
                    onBack = onBack,
                    backTestTag = "price-edit-back-btn"
                )
            },
            tabletHeroContent = {
                OwnerSecondaryFormHeroPanel(
                    icon = OwnerIcons.PriceTag,
                    heroTitle = stock.productName,
                    heroSubtitle = "$skuDisplay \u00B7 $categoryDisplay \u00B7 $unitDisplay",
                    heroChecks = heroChecks
                )
            },
            onNavSelect = onNavSelect,
            activeNavDestination = DashboardNavDestination.STOK,
            bottomBar = { isTablet ->
                StickyActionBar(
                    enabled = validInput && !isSaving,
                    isSaving = isSaving,
                    onSaveClick = submitSave,
                    buttonLabel = "Simpan harga",
                    buttonTestTag = "price-edit-save",
                    loadingTestTag = "price-edit-loading",
                    modifier = if (isTablet) {
                        Modifier.padding(start = 36.dp, end = 12.dp)
                    } else {
                        Modifier.navigationBarsPadding()
                    }
                )
            }
        ) { isTablet ->
            if (!isTablet) {
                EditHargaProductBanner(stock = stock)
                Spacer(modifier = Modifier.height(24.dp))
            }
            if (onPriceHistoryClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Lihat riwayat harga",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Brand
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onPriceHistoryClick)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("price-edit-history-btn")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            when {
                isDetailLoading -> EditHargaFormSkeleton()
                hasDetail -> EditHargaFormFields(
                    stock = stock,
                    isTablet = isTablet,
                    isSaving = isSaving,
                    priceBuyStr = priceBuyStr,
                    priceRetailStr = priceRetailStr,
                    priceContractorStr = priceContractorStr,
                    discountStr = discountStr,
                    retailValue = retailValue,
                    discountValue = discountValue,
                    retailMargin = retailMargin,
                    contractorMargin = contractorMargin,
                    retailFieldError = retailFieldError,
                    tierDrafts = tierDrafts,
                    tierError = tierError,
                    onPriceBuyChange = onPriceBuyChange,
                    onPriceRetailChange = onPriceRetailChange,
                    onPriceContractorChange = onPriceContractorChange,
                    onDiscountChange = onDiscountChange,
                    onTierDraftsChange = onTierDraftsChange
                )
            }
        }

        if (bannerError != null) {
            TopFloatingCapsule(
                message = null,
                error = bannerError,
                onDismiss = onDismissError,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
                    .zIndex(99f)
                    .testTag("price-edit-error-toast")
            )
        }
    }
}

@Composable
private fun EditHargaProductBanner(stock: ProductStock) {
    val skuDisplay = stock.sku.trim().ifEmpty { "Tanpa SKU" }
    val categoryDisplay = stock.categoryName.trim().ifEmpty { "Tanpa kategori" }
    val unitDisplay = stock.unitName.trim().ifEmpty { "pcs" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ChipBg)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerProductThumbnail(
            productId = stock.productId,
            photoUrl = stock.photoUrl,
            productName = stock.productName,
            isActive = stock.isActive,
            iconTint = if (stock.isActive) Brand else Muted,
            dotColor = Brand,
            statusDescription = if (stock.isActive) "Aktif" else "Nonaktif",
            size = 44.dp,
            cornerRadius = 10.dp,
            iconSize = 20.dp,
            showStatusDot = false
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stock.productName,
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$skuDisplay \u00B7 $categoryDisplay \u00B7 Satuan $unitDisplay",
                style = ownerTextStyle(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Muted,
                    tabularNumbers = true
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditHargaFormFields(
    stock: ProductStock,
    isTablet: Boolean,
    isSaving: Boolean,
    priceBuyStr: String,
    priceRetailStr: String,
    priceContractorStr: String,
    discountStr: String,
    retailValue: BigDecimal?,
    discountValue: BigDecimal?,
    retailMargin: ProductMargin?,
    contractorMargin: ProductMargin?,
    retailFieldError: String?,
    tierDrafts: List<PriceTierDraft>,
    tierError: String?,
    onPriceBuyChange: (String) -> Unit,
    onPriceRetailChange: (String) -> Unit,
    onPriceContractorChange: (String) -> Unit,
    onDiscountChange: (String) -> Unit,
    onTierDraftsChange: (List<PriceTierDraft>) -> Unit
) {
    val unitDisplay = stock.unitName.trim().ifEmpty { "pcs" }

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(text = "Harga & diskon")

        val buyField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Harga beli (HPP)",
                value = priceBuyStr,
                onValueChange = onPriceBuyChange,
                placeholder = "0",
                prefixText = "Rp",
                enabled = !isSaving,
                tabularNumbers = true,
                visualTransformation = if (priceBuyStr.isNotEmpty() && priceBuyStr.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = mod,
                testTag = "price-edit-buy"
            )
        }

        val retailField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Harga retail",
                value = priceRetailStr,
                onValueChange = onPriceRetailChange,
                placeholder = "0",
                prefixText = "Rp",
                errorText = retailFieldError,
                enabled = !isSaving,
                tabularNumbers = true,
                visualTransformation = if (priceRetailStr.isNotEmpty() && priceRetailStr.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                labelEndAction = {
                    if (retailMargin?.hasCost == true) {
                        MarginStatusPill(margin = retailMargin)
                    }
                },
                modifier = mod,
                testTag = "price-edit-retail"
            )
        }

        val contractorField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Harga kontraktor",
                value = priceContractorStr,
                onValueChange = onPriceContractorChange,
                placeholder = "0",
                prefixText = "Rp",
                enabled = !isSaving,
                tabularNumbers = true,
                visualTransformation = if (priceContractorStr.isNotEmpty() && priceContractorStr.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                labelEndAction = {
                    if (contractorMargin?.hasCost == true) {
                        MarginStatusPill(margin = contractorMargin)
                    }
                },
                modifier = mod,
                testTag = "price-edit-contractor"
            )
        }

        val netRetailHelper = remember(retailValue, discountValue) {
            when {
                discountValue == null || discountValue.compareTo(BigDecimal.ZERO) <= 0 -> null
                retailValue != null && discountValue >= retailValue ->
                    "Diskon melebihi atau sama dengan harga retail."
                retailValue != null ->
                    "Harga jual bersih: ${formatRupiahWhole(retailValue.subtract(discountValue))}"
                else -> null
            }
        }

        val discountField: @Composable (Modifier) -> Unit = { mod ->
            FormField(
                label = "Diskon",
                value = discountStr,
                onValueChange = onDiscountChange,
                placeholder = "0",
                prefixText = "Rp",
                helperText = netRetailHelper,
                enabled = !isSaving,
                tabularNumbers = true,
                visualTransformation = if (discountStr.isNotEmpty() && discountStr.all(Char::isDigit)) {
                    ThousandSeparatorVisualTransformation
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = mod,
                testTag = "price-edit-discount"
            )
        }

        if (isTablet) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                buyField(Modifier.weight(1f))
                retailField(Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                contractorField(Modifier.weight(1f))
                discountField(Modifier.weight(1f))
            }
        } else {
            buyField(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            retailField(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            contractorField(Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
            discountField(Modifier.fillMaxWidth())
        }

        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Harga grosir bertingkat",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink
                    ),
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Berlaku saat qty \u2265 minimal qty ($unitDisplay)",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )
            }

            if (tierDrafts.size < 10) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = !isSaving,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = { onTierDraftsChange(tierDrafts + PriceTierDraft()) }
                        )
                        .padding(horizontal = 8.dp)
                        .testTag("price-edit-add-tier"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OwnerVectorIcon(
                        imageVector = OwnerIcons.Plus,
                        tint = if (!isSaving) Brand else Placeholder,
                        size = 16.dp
                    )
                    Text(
                        text = "Tambah",
                        style = ownerTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!isSaving) Brand else Placeholder
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (tierDrafts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Belum ada harga grosir bertingkat.",
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = Muted
                    )
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tierDrafts.forEachIndexed { index, draft ->
                    PriceTierDraftRow(
                        draft = draft,
                        unitDisplay = unitDisplay,
                        enabled = !isSaving,
                        index = index,
                        onMinQtyChange = { next ->
                            onTierDraftsChange(
                                tierDrafts.toMutableList().apply {
                                    this[index] = draft.copy(minQty = next)
                                }
                            )
                        },
                        onUnitPriceChange = { next ->
                            onTierDraftsChange(
                                tierDrafts.toMutableList().apply {
                                    this[index] = draft.copy(unitPrice = sanitizeWholeRupiahInput(next))
                                }
                            )
                        },
                        onRemove = {
                            onTierDraftsChange(
                                tierDrafts.toMutableList().apply { removeAt(index) }
                            )
                        }
                    )
                }
            }

            if (!tierError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = tierError,
                    style = ownerTextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Normal,
                        color = FieldErrorColor
                    ),
                    modifier = Modifier.testTag("price-edit-tier-error")
                )
            }
        }
    }
}

@Composable
private fun MarginStatusPill(margin: ProductMargin) {
    val (bg, fg) = when {
        margin.isLoss -> NegativeMarginBg to FieldErrorColor
        margin.isLow -> OwnerAmberBg to OwnerAmberInk
        else -> BrandTint to Brand
    }
    MarginBadgePill(
        text = margin.formLabel(signed = true),
        backgroundColor = bg,
        textColor = fg
    )
}

@Composable
private fun PriceTierDraftRow(
    draft: PriceTierDraft,
    unitDisplay: String,
    enabled: Boolean,
    index: Int,
    onMinQtyChange: (String) -> Unit,
    onUnitPriceChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactTierInputBox(
            label = "Min qty",
            value = draft.minQty,
            onValueChange = onMinQtyChange,
            placeholder = "10",
            prefix = null,
            enabled = enabled,
            keyboardType = KeyboardType.Decimal,
            modifier = Modifier.weight(0.85f),
            testTag = "price-edit-tier-qty-$index"
        )

        CompactTierInputBox(
            label = "Harga / $unitDisplay",
            value = draft.unitPrice,
            onValueChange = onUnitPriceChange,
            placeholder = "0",
            prefix = "Rp",
            enabled = enabled,
            keyboardType = KeyboardType.Number,
            visualTransformation = if (draft.unitPrice.isNotEmpty() && draft.unitPrice.all(Char::isDigit)) {
                ThousandSeparatorVisualTransformation
            } else {
                VisualTransformation.None
            },
            modifier = Modifier.weight(1.45f),
            testTag = "price-edit-tier-price-$index"
        )

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onRemove
                )
                .testTag("price-edit-tier-delete-$index"),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.Trash,
                tint = if (enabled) FieldErrorColor else Placeholder,
                size = 20.dp
            )
        }
    }
}

@Composable
private fun CompactTierInputBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    prefix: String?,
    enabled: Boolean,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    testTag: String
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                color = Muted
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (enabled) SurfaceWhite else ChipBg)
                .border(1.dp, FieldBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!prefix.isNullOrBlank()) {
                Text(
                    text = prefix,
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Muted
                    )
                )
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = ownerTextStyle(
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = Placeholder,
                            tabularNumbers = true
                        ),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    textStyle = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = Ink,
                        tabularNumbers = true
                    ),
                    cursorBrush = SolidColor(Brand),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
        }
    }
}

@Composable
private fun EditHargaFormSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        repeat(4) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(
                    modifier = Modifier
                        .width(120.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(6.dp)
                )
                SkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

private fun sampleEditHargaUiState(): PriceManagementUiState {
    val stock = sampleReferenceOwnerPriceProducts().first()
    val detail = Product(
        id = stock.productId,
        categoryId = "k1",
        baseUnitId = "u1",
        sku = stock.sku,
        name = stock.productName,
        priceBuy = stock.priceBuy,
        priceRetail = stock.priceRetail,
        priceContractor = stock.priceContractor,
        discount = stock.discount,
        minStock = stock.minStock,
        isActive = stock.isActive,
        priceTiers = stock.priceTiers
    )
    return PriceManagementUiState(
        products = listOf(stock),
        isLoading = false,
        selectedProductStock = stock,
        selectedProductDetail = detail,
        isDetailLoading = false
    )
}

@Preview(
    name = "Owner Edit Harga Screen - Ponsel (390x844)",
    widthDp = 390,
    heightDp = 844,
    showBackground = true
)
@Composable
internal fun OwnerEditHargaScreenPhonePreview() {
    DagaraTheme {
        val state = sampleEditHargaUiState()
        OwnerEditHargaRoute(
            uiState = state,
            onSave = { _, _, _, _, _ -> },
            onBack = {},
            onStockClick = {},
            onDashboardClick = {},
            onClearError = {}
        )
    }
}

@Preview(
    name = "Owner Edit Harga Screen - Tablet (1024x768)",
    widthDp = 1024,
    heightDp = 768,
    showBackground = true
)
@Composable
internal fun OwnerEditHargaScreenTabletPreview() {
    DagaraTheme {
        val state = sampleEditHargaUiState()
        OwnerEditHargaRoute(
            uiState = state,
            onSave = { _, _, _, _, _ -> },
            onBack = {},
            onStockClick = {},
            onDashboardClick = {},
            onClearError = {}
        )
    }
}
