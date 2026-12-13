package com.tbterminal.app.ui.dashboard.owner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tbterminal.app.TbTerminalApplication
import com.tbterminal.app.data.model.Customer
import com.tbterminal.app.data.remote.UserFacingErrorMapper
import com.tbterminal.app.data.sync.BackendStatus
import com.tbterminal.app.data.sync.OfflineStatus
import com.tbterminal.app.ui.auth.AlertType
import com.tbterminal.app.ui.auth.AppAlert
import com.tbterminal.app.ui.auth.DotsPattern
import com.tbterminal.app.ui.auth.RingsPattern
import com.tbterminal.app.ui.components.SkeletonBox
import com.tbterminal.app.ui.customers.CUSTOMER_REACTIVATE_ENABLED
import com.tbterminal.app.ui.customers.CustomerDetailUiState
import com.tbterminal.app.ui.dashboard.admin.AdminDestination
import com.tbterminal.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.ChipBg
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OnBrand
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.OwnerHeroGreen
import com.tbterminal.app.ui.theme.OwnerOnGreenMuted
import com.tbterminal.app.ui.theme.SurfaceWhite
import com.tbterminal.app.ui.theme.TbterminalappTheme
import java.math.BigDecimal

private val CustomerDangerColor = Color(0xFFB3123F)
private val CustomerDangerBorderColor = Color(0xFFF5C6D3)
private val CustomerActiveDotColor = Color(0xFF1F9D63)

private enum class DetailCustomerMutationAction {
    DEACTIVATE,
    ACTIVATE,
    UNDO_ACTIVATE
}

@Composable
internal fun OwnerDetailPelangganRoute(
    uiState: CustomerDetailUiState,
    canManage: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEditCustomerClick: (String) -> Unit,
    onDeactivateConfirm: () -> Unit,
    onClearActionError: () -> Unit,
    onDeactivatedReset: () -> Unit,
    onDashboardClick: () -> Unit,
    onActivateClick: () -> Unit = {},
    onUndoActivateClick: () -> Unit = {},
    onReactivatedReset: () -> Unit = {},
    reactivateEnabled: Boolean = CUSTOMER_REACTIVATE_ENABLED,
    isOnlineOverride: Boolean? = null
) {
    val context = LocalContext.current
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val appContainer = (context.applicationContext as? TbTerminalApplication)?.appContainer
    val offlineStatusFlow = remember(appContainer) { appContainer?.offlineStatusRepository?.status }
    val offlineStatus by (
        offlineStatusFlow?.collectAsState(initial = OfflineStatus())
            ?: remember { mutableStateOf(OfflineStatus()) }
        )
    val isOnline = isOnlineOverride ?: (
        offlineStatus.isInternetOnline &&
            offlineStatus.backendStatus != BackendStatus.UNREACHABLE
        )

    var showDeactivateConfirm by remember { mutableStateOf(false) }
    var copiedPhoneValue by remember { mutableStateOf<String?>(null) }
    var reactivatedToastName by remember { mutableStateOf<String?>(null) }
    var lastAction by remember { mutableStateOf<DetailCustomerMutationAction?>(null) }

    BackHandler(enabled = !uiState.isMutating, onBack = onBack)

    LaunchedEffect(uiState.isDeactivated) {
        if (uiState.isDeactivated) {
            showDeactivateConfirm = false
            OwnerCustomerToastBridge.setPendingSuccess("Pelanggan dinonaktifkan")
            onDeactivatedReset()
            onBack()
        }
    }

    LaunchedEffect(uiState.isReactivated) {
        if (uiState.isReactivated) {
            reactivatedToastName = uiState.customer?.name ?: "Pelanggan"
            onReactivatedReset()
        }
    }

    LaunchedEffect(uiState.actionErrorMessage) {
        if (uiState.actionErrorMessage != null) {
            showDeactivateConfirm = false
        }
    }

    fun handleCopyPhone(rawPhone: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor HP", rawPhone))
        copiedPhoneValue = rawPhone
    }

    fun handleNavSelect(destination: DashboardNavDestination) {
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                destinationNavigator?.invoke(AdminDestination.StockHub)
            DashboardNavDestination.MENU -> onBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        OwnerDetailPelangganScreen(
            uiState = uiState,
            canManage = canManage,
            reactivateEnabled = reactivateEnabled,
            isOnline = isOnline,
            onBack = onBack,
            onRetry = onRetry,
            onEditClick = { uiState.customer?.let { onEditCustomerClick(it.id) } },
            onCopyPhone = ::handleCopyPhone,
            onDeactivateClick = { showDeactivateConfirm = true },
            onActivateClick = {
                reactivatedToastName = null
                lastAction = DetailCustomerMutationAction.ACTIVATE
                onActivateClick()
            },
            onNavSelect = ::handleNavSelect
        )

        AppAlert(
            type = AlertType.Success,
            title = "Nomor HP disalin",
            message = copiedPhoneValue.orEmpty(),
            visible = copiedPhoneValue != null,
            onDismiss = { copiedPhoneValue = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("detail-pelanggan-copy-toast")
        )

        AppAlert(
            type = AlertType.Success,
            title = "Pelanggan diaktifkan kembali",
            message = reactivatedToastName?.let { "$it kini berstatus aktif." }.orEmpty(),
            actionLabel = if (canManage && isOnline) "Batalkan" else null,
            onAction = {
                reactivatedToastName = null
                lastAction = DetailCustomerMutationAction.UNDO_ACTIVATE
                onUndoActivateClick()
            },
            visible = copiedPhoneValue == null && uiState.actionErrorMessage == null && reactivatedToastName != null,
            onDismiss = { reactivatedToastName = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .testTag("detail-pelanggan-reactivated-toast")
        )

        val actionError = uiState.actionErrorMessage
        if (copiedPhoneValue == null && actionError != null) {
            val isNetwork = UserFacingErrorMapper.isNetworkOrServerMessage(actionError)
            val errorTitle = when {
                uiState.isNotFoundError -> "Pelanggan tidak ditemukan"
                isNetwork -> "Tidak dapat terhubung"
                lastAction == DetailCustomerMutationAction.ACTIVATE -> "Gagal mengaktifkan"
                else -> "Gagal menonaktifkan"
            }
            AppAlert(
                type = AlertType.Error,
                title = errorTitle,
                message = actionError,
                actionLabel = when {
                    uiState.isNotFoundError -> "Kembali"
                    isNetwork -> "Coba lagi"
                    else -> null
                },
                onAction = {
                    onClearActionError()
                    if (uiState.isNotFoundError) {
                        onBack()
                    } else {
                        when (lastAction) {
                            DetailCustomerMutationAction.ACTIVATE -> onActivateClick()
                            DetailCustomerMutationAction.UNDO_ACTIVATE -> onUndoActivateClick()
                            DetailCustomerMutationAction.DEACTIVATE, null -> onDeactivateConfirm()
                        }
                    }
                },
                visible = true,
                onDismiss = onClearActionError,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .testTag("detail-pelanggan-action-error-toast")
            )
        }
    }

    if (showDeactivateConfirm && uiState.customer != null) {
        DeactivateCustomerConfirmDialog(
            customerName = uiState.customer.name,
            isBusy = uiState.isMutating,
            onDismiss = { if (!uiState.isMutating) showDeactivateConfirm = false },
            onConfirm = {
                lastAction = DetailCustomerMutationAction.DEACTIVATE
                onDeactivateConfirm()
            }
        )
    }
}

@Composable
internal fun OwnerDetailPelangganScreen(
    uiState: CustomerDetailUiState,
    canManage: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEditClick: () -> Unit,
    onCopyPhone: (String) -> Unit,
    onDeactivateClick: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    reactivateEnabled: Boolean = CUSTOMER_REACTIVATE_ENABLED,
    isOnline: Boolean = true,
    onActivateClick: () -> Unit = {}
) {
    OwnerSecondaryDetailScaffold(
        title = "Detail pelanggan",
        topBar = {
            OwnerSecondaryBackTopBar(
                title = "Detail pelanggan",
                onBack = onBack,
                backTestTag = "detail-pelanggan-back-btn",
                trailingContent = if (canManage && uiState.customer != null) {
                    {
                        OwnerSecondaryHeaderEditPill(
                            onClick = onEditClick,
                            contentDescription = "Edit pelanggan",
                            testTag = "detail-pelanggan-edit-btn"
                        )
                    }
                } else null
            )
        },
        summaryContent = {
            CustomerIdentityHeader(
                customer = uiState.customer,
                isLoading = uiState.isLoading
            )
        },
        onNavSelect = onNavSelect,
        activeNavDestination = DashboardNavDestination.MENU,
        modifier = modifier
    ) {
        DetailPelangganSheetContent(
            uiState = uiState,
            canManage = canManage,
            reactivateEnabled = reactivateEnabled,
            isOnline = isOnline,
            onRetry = onRetry,
            onCopyPhone = onCopyPhone,
            onDeactivateClick = onDeactivateClick,
            onActivateClick = onActivateClick
        )
    }
}

@Composable
private fun CustomerIdentityHeader(
    customer: Customer?,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    if (customer == null) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.UserSingle,
                    tint = OnBrand,
                    size = 28.dp
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoading) "Memuat pelanggan..." else "Data tidak tersedia",
                    style = ownerTextStyle(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnBrand
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isLoading) "Mengambil info kontak & kredit" else "Silakan muat ulang halaman",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = OwnerOnGreenMuted
                    )
                )
            }
        }
        return
    }

    val initials = formatProfileTwoLetterInitials(customer.name)
    val typeLabel = if (customer.isContractor) "Kontraktor" else "Umum"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(64.dp)) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = ownerTextStyle(
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnBrand
                    ),
                    modifier = Modifier.cssLineBoxHeight(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-2).dp, y = (-2).dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(if (customer.isActive) CustomerActiveDotColor else Color(0xFFE11D48))
                    .border(width = 2.dp, color = OwnerHeroGreen, shape = CircleShape)
                    .testTag("detail-pelanggan-status-dot")
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = customer.name,
                style = ownerTextStyle(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = OnBrand,
                    letterSpacing = (-0.01).em
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 26.dp)
                    .testTag("detail-pelanggan-name")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(24.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp)
                        .testTag("detail-pelanggan-type-badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = typeLabel,
                        style = ownerTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OnBrand
                        ),
                        maxLines = 1,
                        modifier = Modifier.cssLineBoxHeight(16.dp)
                    )
                }
                customer.code?.takeIf(String::isNotBlank)?.let { customerCode ->
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = 10.dp)
                            .testTag("detail-pelanggan-code-badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = customerCode,
                            style = ownerTextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OnBrand
                            ),
                            maxLines = 1,
                            modifier = Modifier.cssLineBoxHeight(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailPelangganSheetContent(
    uiState: CustomerDetailUiState,
    canManage: Boolean,
    reactivateEnabled: Boolean,
    isOnline: Boolean,
    onRetry: () -> Unit,
    onCopyPhone: (String) -> Unit,
    onDeactivateClick: () -> Unit,
    onActivateClick: () -> Unit
) {
    when {
        uiState.isLoading && uiState.customer == null -> DetailPelangganSkeleton()
        uiState.errorMessage != null && uiState.customer == null -> DetailPelangganErrorBlock(
            message = uiState.errorMessage,
            onRetry = onRetry
        )
        uiState.customer != null -> DetailPelangganBody(
            customer = uiState.customer,
            canManage = canManage,
            reactivateEnabled = reactivateEnabled,
            isOnline = isOnline,
            isMutating = uiState.isMutating,
            onCopyPhone = onCopyPhone,
            onDeactivateClick = onDeactivateClick,
            onActivateClick = onActivateClick
        )
    }
}

@Composable
private fun DetailPelangganBody(
    customer: Customer,
    canManage: Boolean,
    reactivateEnabled: Boolean,
    isOnline: Boolean,
    isMutating: Boolean,
    onCopyPhone: (String) -> Unit,
    onDeactivateClick: () -> Unit,
    onActivateClick: () -> Unit
) {
    val rawPhone = customer.phone?.trim().orEmpty()
    val hasPhone = rawPhone.isNotEmpty()
    val phoneDisplay = if (hasPhone) formatCustomerPhoneDisplay(rawPhone) else "Belum diisi"
    val addressDisplay = customer.address?.trim()?.takeIf { it.isNotEmpty() } ?: "Belum diisi"
    val creditLimitDisplay = if (customer.creditLimit > BigDecimal.ZERO) {
        formatRupiahSpaced(customer.creditLimit.toDouble())
    } else {
        "Rp 0 (tunai)"
    }
    val termDisplay = if (customer.paymentTermDays > 0) {
        "${customer.paymentTermDays} hari"
    } else {
        "0 hari (tunai)"
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Kontak & alamat",
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            modifier = Modifier
                .padding(bottom = 12.dp)
                .cssLineBoxHeight(20.dp)
                .semantics { heading() }
        )

        InfoRow(
            label = "Nomor HP",
            value = phoneDisplay,
            tabularValue = true,
            onCopyClick = if (hasPhone) {
                { onCopyPhone(rawPhone) }
            } else {
                null
            },
            copyContentDescription = "Salin nomor HP",
            copyTestTag = "detail-pelanggan-copy-phone-btn",
            valueTestTag = "detail-pelanggan-phone"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        MultilineInfoRow(
            label = "Alamat",
            value = addressDisplay,
            isPlaceholder = customer.address.isNullOrBlank(),
            valueTestTag = "detail-pelanggan-address"
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "Ketentuan kredit",
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            modifier = Modifier
                .padding(bottom = 12.dp)
                .cssLineBoxHeight(20.dp)
                .semantics { heading() }
        )

        InfoRow(
            label = "Limit kredit",
            value = creditLimitDisplay,
            tabularValue = true,
            valueTestTag = "detail-pelanggan-credit-limit"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        InfoRow(
            label = "Termin pembayaran",
            value = termDisplay,
            tabularValue = true,
            valueTestTag = "detail-pelanggan-term"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(OwnerDivider)
        )

        InfoRow(
            label = "Status",
            value = if (customer.isActive) "Aktif" else "Nonaktif",
            tabularValue = false,
            valueTestTag = "detail-pelanggan-status"
        )

        Spacer(modifier = Modifier.height(32.dp))

        if (!customer.isActive) {
            InactiveCustomerBanner(
                canManage = canManage,
                reactivateEnabled = reactivateEnabled,
                isOnline = isOnline,
                isMutating = isMutating,
                onActivateClick = onActivateClick
            )
        } else if (canManage) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceWhite)
                    .border(1.dp, CustomerDangerBorderColor, RoundedCornerShape(16.dp))
                    .clickable(
                        enabled = !isMutating,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onDeactivateClick
                    )
                    .testTag("detail-pelanggan-deactivate-btn"),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OwnerVectorIcon(
                    imageVector = OwnerIcons.UserSlash,
                    tint = CustomerDangerColor,
                    size = 20.dp
                )
                Text(
                    text = if (isMutating) "Menonaktifkan..." else "Nonaktifkan pelanggan",
                    style = ownerTextStyle(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CustomerDangerColor
                    ),
                    maxLines = 1,
                    modifier = Modifier.cssLineBoxHeight(20.dp)
                )
            }
        }
    }
}

@Composable
private fun InactiveCustomerBanner(
    canManage: Boolean,
    reactivateEnabled: Boolean,
    isOnline: Boolean,
    isMutating: Boolean,
    onActivateClick: () -> Unit
) {
    val showActivateAction = reactivateEnabled && canManage
    val message = when {
        showActivateAction && !isOnline -> "Butuh koneksi internet untuk mengaktifkan pelanggan."
        showActivateAction -> "Pelanggan nonaktif dan tidak tampil pada transaksi kredit."
        else -> "Pelanggan ini berstatus nonaktif dan tidak tampil pada pilihan transaksi kredit."
    }
    val actionEnabled = isOnline && !isMutating

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ChipBg)
            .border(1.dp, OwnerBorder, RoundedCornerShape(16.dp))
            .padding(
                start = 16.dp,
                top = 12.dp,
                end = if (showActivateAction) 10.dp else 16.dp,
                bottom = 12.dp
            )
            .testTag("detail-pelanggan-inactive-banner"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OwnerVectorIcon(
            imageVector = OwnerIcons.AlertCircle,
            tint = if (showActivateAction && !isOnline) CustomerDangerColor else Muted,
            size = 20.dp
        )
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = if (showActivateAction && !isOnline) Ink else Muted
            ),
            modifier = Modifier.weight(1f)
        )
        if (showActivateAction) {
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        enabled = actionEnabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onActivateClick
                    )
                    .padding(horizontal = 12.dp)
                    .testTag("detail-pelanggan-activate-btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isMutating) "Memproses..." else "Aktifkan",
                    style = ownerTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (actionEnabled) Brand else Muted
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun MultilineInfoRow(
    label: String,
    value: String,
    isPlaceholder: Boolean,
    valueTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = label,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            maxLines = 1,
            modifier = Modifier.cssLineBoxHeight(20.dp)
        )

        Text(
            text = value,
            style = ownerTextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = if (isPlaceholder) FontWeight.Normal else FontWeight.Medium,
                color = if (isPlaceholder) Muted else Ink
            ),
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .let { if (valueTestTag != null) it.testTag(valueTestTag) else it }
        )
    }
}

@Composable
private fun DetailPelangganSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail-pelanggan-loading-skeleton"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SkeletonBox(modifier = Modifier.width(130.dp).height(18.dp), shape = RoundedCornerShape(6.dp))
        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(modifier = Modifier.width(88.dp).height(14.dp), shape = RoundedCornerShape(6.dp))
                SkeletonBox(modifier = Modifier.width(150.dp).height(16.dp), shape = RoundedCornerShape(6.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SkeletonBox(modifier = Modifier.width(130.dp).height(18.dp), shape = RoundedCornerShape(6.dp))
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(modifier = Modifier.width(110.dp).height(14.dp), shape = RoundedCornerShape(6.dp))
                SkeletonBox(modifier = Modifier.width(120.dp).height(16.dp), shape = RoundedCornerShape(6.dp))
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        SkeletonBox(modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp))
    }
}

@Composable
private fun DetailPelangganErrorBlock(
    message: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp)
            .testTag("detail-pelanggan-error-block"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(ChipBg),
            contentAlignment = Alignment.Center
        ) {
            OwnerVectorIcon(
                imageVector = OwnerIcons.ErrorCircle,
                tint = CustomerDangerColor,
                size = 28.dp
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Gagal memuat detail pelanggan",
            style = ownerTextStyle(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = Muted
            ),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brand)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 24.dp)
                .testTag("detail-pelanggan-retry-btn"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Coba lagi",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

@Composable
internal fun DeactivateCustomerConfirmDialog(
    customerName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    com.tbterminal.app.ui.components.AppAlertDialog(
        title = "Nonaktifkan pelanggan?",
        message = "$customerName tidak akan lagi tampil pada daftar aktif atau pilihan transaksi kredit.",
        onDismiss = onDismiss,
        confirmText = if (isBusy) "Memproses..." else "Nonaktifkan",
        onConfirm = onConfirm,
        dismissText = "Batal",
        isDestructive = true,
        confirmEnabled = !isBusy,
        isLoading = isBusy,
        dismissOnClickOutside = !isBusy,
        dialogTestTag = "detail-pelanggan-deactivate-dialog",
        dismissTestTag = "detail-pelanggan-deactivate-cancel",
        confirmTestTag = "detail-pelanggan-deactivate-confirm"
    )
}

internal fun sampleDetailPelangganCustomer(isActive: Boolean = true): Customer = Customer(
    id = "cust-01",
    name = "Pelanggan Contoh",
    phone = "081234567890",
    address = "Jl. Raya Sudirman No. 45, Kel. Kebon Jeruk, Jakarta Barat",
    isContractor = true,
    creditLimit = BigDecimal("5000000"),
    paymentTermDays = 14,
    isActive = isActive,
    createdAt = "2026-01-10T08:00:00Z",
    updatedAt = "2026-02-15T10:30:00Z"
)

@Preview(
    name = "OwnerDetailPelangganPhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 880
)
@Composable
internal fun OwnerDetailPelangganPhonePreview() {
    TbterminalappTheme {
        OwnerDetailPelangganScreen(
            uiState = CustomerDetailUiState(
                customer = sampleDetailPelangganCustomer(isActive = true),
                isLoading = false
            ),
            canManage = true,
            onBack = {},
            onRetry = {},
            onEditClick = {},
            onCopyPhone = {},
            onDeactivateClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerDetailPelangganTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerDetailPelangganTabletPreview() {
    TbterminalappTheme {
        OwnerDetailPelangganScreen(
            uiState = CustomerDetailUiState(
                customer = sampleDetailPelangganCustomer(isActive = true),
                isLoading = false
            ),
            canManage = true,
            onBack = {},
            onRetry = {},
            onEditClick = {},
            onCopyPhone = {},
            onDeactivateClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerDetailPelangganInactivePhone",
    showBackground = true,
    widthDp = 390,
    heightDp = 880
)
@Composable
internal fun OwnerDetailPelangganInactivePhonePreview() {
    TbterminalappTheme {
        OwnerDetailPelangganScreen(
            uiState = CustomerDetailUiState(
                customer = sampleDetailPelangganCustomer(isActive = false),
                isLoading = false
            ),
            canManage = true,
            reactivateEnabled = true,
            isOnline = true,
            onBack = {},
            onRetry = {},
            onEditClick = {},
            onCopyPhone = {},
            onDeactivateClick = {},
            onNavSelect = {}
        )
    }
}

@Preview(
    name = "OwnerDetailPelangganInactiveTablet",
    showBackground = true,
    widthDp = 1024,
    heightDp = 768
)
@Composable
internal fun OwnerDetailPelangganInactiveTabletPreview() {
    TbterminalappTheme {
        OwnerDetailPelangganScreen(
            uiState = CustomerDetailUiState(
                customer = sampleDetailPelangganCustomer(isActive = false),
                isLoading = false
            ),
            canManage = true,
            reactivateEnabled = true,
            isOnline = true,
            onBack = {},
            onRetry = {},
            onEditClick = {},
            onCopyPhone = {},
            onDeactivateClick = {},
            onNavSelect = {}
        )
    }
}
