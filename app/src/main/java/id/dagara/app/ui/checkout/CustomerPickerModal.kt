package id.dagara.app.ui.checkout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.dagara.app.data.model.Customer
import id.dagara.app.data.repository.CustomerRepository
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.checkout.components.PosMetrics
import id.dagara.app.ui.checkout.components.PosTypography
import id.dagara.app.ui.components.AppSheetFooter
import id.dagara.app.ui.components.AppSheetModal
import id.dagara.app.ui.theme.Brand
import id.dagara.app.ui.theme.ChipBg
import id.dagara.app.ui.theme.Ink
import id.dagara.app.ui.theme.Muted
import id.dagara.app.ui.theme.OwnerBorder
import id.dagara.app.ui.theme.OwnerDivider
import id.dagara.app.ui.theme.OwnerGreenInk
import id.dagara.app.ui.theme.OwnerPageBg
import id.dagara.app.ui.theme.OwnerTextMuted
import id.dagara.app.ui.theme.OwnerTextPrimary
import id.dagara.app.ui.theme.SurfaceWhite
import kotlinx.coroutines.delay

/**
 * Dialog/sheet pemilih pelanggan bergaya SaaS untuk POS tablet, keranjang HP, dan halaman pembayaran.
 */
@Composable
internal fun CustomerModalBottomSheet(
    customerRepository: CustomerRepository?,
    initialCustomers: List<Customer>,
    currentSelectedCustomer: Customer?,
    onCustomerSelected: (Customer?) -> Unit,
    onAddNewCustomerClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(false) }
    var customersList by remember { mutableStateOf(initialCustomers) }
    var tempSelectedCustomer by remember { mutableStateOf<Customer?>(currentSelectedCustomer) }
    var isGeneralSelected by remember { mutableStateOf(currentSelectedCustomer == null) }

    LaunchedEffect(searchQuery, customerRepository) {
        if (customerRepository != null) {
            if (searchQuery.isNotBlank()) delay(250)
            when (
                val result = customerRepository.getCustomers(
                    page = 1,
                    limit = 50,
                    search = searchQuery.trim().takeIf(String::isNotBlank)
                )
            ) {
                is RepositoryResult.Success -> customersList = result.data.data
                else -> Unit
            }
        } else {
            val trimmed = searchQuery.trim()
            customersList = if (trimmed.isEmpty()) {
                initialCustomers
            } else {
                initialCustomers.filter {
                    it.name.contains(trimmed, ignoreCase = true) ||
                        (it.phone?.contains(trimmed, ignoreCase = true) == true) ||
                        (it.address?.contains(trimmed, ignoreCase = true) == true)
                }
            }
        }
    }

    AppSheetModal(
        title = "Pilih Pelanggan",
        subtitle = "Pilih pelanggan atau lanjut sebagai transaksi umum",
        onDismiss = onDismiss,
        scrollable = false,
        maxPhoneHeightFraction = 0.85f,
        headerEndContent = {
            IconButton(
                onClick = { isSearchVisible = !isSearchVisible },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Buka pencarian pelanggan",
                    tint = if (isSearchVisible) Brand else Muted,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        footer = { isTablet ->
            AppSheetFooter(
                isTablet = isTablet,
                primaryText = "Pilih",
                onPrimaryClick = {
                    if (isGeneralSelected || tempSelectedCustomer == null) {
                        onCustomerSelected(null)
                    } else {
                        onCustomerSelected(tempSelectedCustomer)
                    }
                    onDismiss()
                },
                secondaryText = "Batal",
                onSecondaryClick = onDismiss
            )
        }
    ) { isTablet ->
        val horizontalPad = if (isTablet) 24.dp else 20.dp

        AnimatedVisibility(visible = isSearchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Cari nama, telepon, atau alamat...",
                        style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = OwnerTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hapus",
                                tint = OwnerTextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    null
                },
                textStyle = PosTypography.body(Ink),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceWhite,
                    unfocusedContainerColor = OwnerPageBg,
                    focusedBorderColor = Brand,
                    unfocusedBorderColor = OwnerBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .padding(top = 8.dp, bottom = 12.dp)
            )
        }

        HorizontalDivider(color = OwnerDivider)

        val totalDataCount = customersList.size + (if (searchQuery.isBlank()) 1 else 0)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Daftar pelanggan",
                style = PosTypography.caption(OwnerTextMuted, FontWeight.SemiBold)
            )
            Text(
                text = "$totalDataCount data",
                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPad),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (searchQuery.isBlank()) {
                CustomerOptionCard(
                    initials = "PU",
                    name = "Pelanggan Umum",
                    category = "Biasa",
                    phoneOrDesc = "Transaksi tunai tanpa member",
                    address = null,
                    isSelected = isGeneralSelected,
                    onClick = {
                        isGeneralSelected = true
                        tempSelectedCustomer = null
                    }
                )
            }

            customersList.forEach { customer ->
                val isSelected = !isGeneralSelected && tempSelectedCustomer?.id == customer.id
                CustomerOptionCard(
                    initials = customer.name.take(2).uppercase(),
                    name = customer.name,
                    category = if (customer.isContractor) "Kontraktor" else "Biasa",
                    phoneOrDesc = customer.phone?.takeIf { it.isNotBlank() } ?: "Tanpa telepon",
                    address = customer.address?.takeIf { it.isNotBlank() },
                    isSelected = isSelected,
                    onClick = {
                        isGeneralSelected = false
                        tempSelectedCustomer = customer
                    }
                )
            }

            Surface(
                onClick = onAddNewCustomerClick,
                shape = RoundedCornerShape(PosMetrics.CardRadius),
                color = OwnerPageBg,
                border = BorderStroke(1.dp, OwnerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = Brand,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Tambah Pelanggan Baru",
                        style = PosTypography.bodyMedium(Brand)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CustomerOptionCard(
    initials: String,
    name: String,
    category: String,
    phoneOrDesc: String,
    address: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(PosMetrics.CardRadius),
        color = SurfaceWhite,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) Brand else OwnerBorder
        ),
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OwnerPageBg,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) Brand else OwnerBorder
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = PosTypography.caption(
                                color = if (isSelected) OwnerGreenInk else OwnerTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = name,
                        style = PosTypography.bodyMedium(OwnerTextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$category · $phoneOrDesc",
                        style = PosTypography.caption(
                            color = if (category.equals("Kontraktor", ignoreCase = true)) {
                                OwnerGreenInk
                            } else {
                                OwnerTextMuted
                            },
                            fontWeight = FontWeight.Normal
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!address.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = OwnerTextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = address,
                                style = PosTypography.caption(OwnerTextMuted, FontWeight.Normal),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            Surface(
                shape = CircleShape,
                color = SurfaceWhite,
                border = BorderStroke(
                    width = 2.dp,
                    color = if (isSelected) Brand else ChipBg
                ),
                modifier = Modifier.size(20.dp)
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                            .background(Brand, CircleShape)
                    )
                }
            }
        }
    }
}
