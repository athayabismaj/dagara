package id.dagara.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.dashboard.LocalBackofficePageNavigation
import id.dagara.app.ui.dashboard.admin.AdminDestination
import id.dagara.app.ui.dashboard.admin.LocalAdminDestinationNavigator
import id.dagara.app.ui.theme.OnBrand
import id.dagara.app.ui.theme.OwnerHeroGreen
import id.dagara.app.ui.theme.OwnerTextMuted

@Composable
internal fun rememberCatalogBackHandler(
    onBack: (() -> Unit)?,
    onStockClick: () -> Unit,
    onDashboardClick: () -> Unit,
    activeNavDestination: DashboardNavDestination
): Pair<() -> Unit, (DashboardNavDestination) -> Unit> {
    val destinationNavigator = LocalAdminDestinationNavigator.current
    val pageBack = LocalBackofficePageNavigation.current.onBack
    val navigateBack: () -> Unit = pageBack ?: onBack ?: {
        destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
    }

    val handleNavSelect: (DashboardNavDestination) -> Unit = { destination ->
        when (destination) {
            DashboardNavDestination.BERANDA ->
                destinationNavigator?.invoke(AdminDestination.Dashboard) ?: onDashboardClick()
            DashboardNavDestination.TRANSAKSI ->
                destinationNavigator?.invoke(AdminDestination.TransactionsHub)
            DashboardNavDestination.KEUANGAN ->
                destinationNavigator?.invoke(AdminDestination.FinanceHub)
            DashboardNavDestination.STOK ->
                if (activeNavDestination == DashboardNavDestination.STOK) navigateBack()
                else destinationNavigator?.invoke(AdminDestination.StockHub) ?: onStockClick()
            DashboardNavDestination.MENU ->
                if (activeNavDestination == DashboardNavDestination.MENU) navigateBack()
                else destinationNavigator?.invoke(AdminDestination.MoreHub)
        }
    }
    return navigateBack to handleNavSelect
}

@Composable
internal fun OwnerCatalogEmptyScreen(
    headerBar: @Composable () -> Unit,
    summaryStats: @Composable (isTablet: Boolean) -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    centerPanelContent: Boolean,
    panelContent: @Composable (isTablet: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.STOK,
    title: String = "",
    statsContent: (@Composable (isTablet: Boolean) -> Unit)? = null,
    initialPhoneHeaderCollapsed: Boolean = false,
    phoneFloatingActions: List<OwnerSpeedDialAction> = emptyList(),
    showPhoneFloatingActions: Boolean = true,
    phoneFloatingSpeedDialTestTag: String = "secondary-speed-dial-fab",
    phoneFloatingSpeedDialContentDescription: String = "Menu aksi",
) {
    OwnerSecondaryEmptyScaffold(
        title = title,
        topBar = headerBar,
        summaryContent = summaryStats,
        statsContent = statsContent,
        onNavSelect = onNavSelect,
        centerPanelContent = centerPanelContent,
        panelContent = panelContent,
        activeNavDestination = activeNavDestination,
        initialPhoneHeaderCollapsed = initialPhoneHeaderCollapsed,
        phoneFloatingActions = phoneFloatingActions,
        showPhoneFloatingActions = showPhoneFloatingActions,
        phoneFloatingSpeedDialTestTag = phoneFloatingSpeedDialTestTag,
        phoneFloatingSpeedDialContentDescription = phoneFloatingSpeedDialContentDescription,
        modifier = modifier
    )
}

@Composable
internal fun CatalogErrorPanel(
    message: String,
    retryTestTag: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message,
            style = ownerTextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = OwnerTextMuted
            ),
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(OwnerHeroGreen)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onRetry
                )
                .padding(horizontal = 20.dp)
                .testTag(retryTestTag),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Muat ulang",
                style = ownerTextStyle(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnBrand
                )
            )
        }
    }
}

@Composable
internal fun OwnerCatalogFormScaffold(
    pageTitle: String,
    buttonLabel: String,
    heroIcon: ImageVector,
    heroTitle: String,
    heroSubtitle: String,
    heroChecks: List<String>,
    isSaveEnabled: Boolean,
    isSaving: Boolean,
    backTestTag: String,
    saveButtonTestTag: String,
    loadingTestTag: String,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onNavSelect: (DashboardNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    activeNavDestination: DashboardNavDestination = DashboardNavDestination.STOK,
    formContent: @Composable (isTablet: Boolean) -> Unit
) {
    OwnerSecondaryFormScaffold(
        title = pageTitle,
        topBar = {
            OwnerSecondaryBackTopBar(
                title = pageTitle,
                onBack = onBack,
                backTestTag = backTestTag
            )
        },
        tabletHeroContent = {
            OwnerSecondaryFormHeroPanel(
                icon = heroIcon,
                heroTitle = heroTitle,
                heroSubtitle = heroSubtitle,
                heroChecks = heroChecks
            )
        },
        onNavSelect = onNavSelect,
        activeNavDestination = activeNavDestination,
        modifier = modifier,
        bottomBar = { isTablet ->
            if (isTablet) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp, top = 12.dp, end = 32.dp, bottom = 24.dp)
                ) {
                    SaveCustomerButton(
                        enabled = isSaveEnabled,
                        isSaving = isSaving,
                        onClick = onSubmit,
                        label = buttonLabel,
                        buttonTestTag = saveButtonTestTag,
                        loadingTestTag = loadingTestTag
                    )
                }
            } else {
                StickyActionBar(
                    enabled = isSaveEnabled,
                    isSaving = isSaving,
                    onSaveClick = onSubmit,
                    buttonLabel = buttonLabel,
                    buttonTestTag = saveButtonTestTag,
                    loadingTestTag = loadingTestTag
                )
            }
        }
    ) { isTablet ->
        formContent(isTablet)
    }
}
