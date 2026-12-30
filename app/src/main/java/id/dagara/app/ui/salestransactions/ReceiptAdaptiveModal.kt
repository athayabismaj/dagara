package id.dagara.app.ui.salestransactions

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.dagara.app.ui.components.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.dagara.app.ui.dashboard.owner.FilterModalScrimColor
import id.dagara.app.ui.dashboard.owner.FilterSheetHandleColor
import id.dagara.app.ui.theme.SurfaceWhite

private val RECEIPT_MODAL_TABLET_BREAKPOINT = 840.dp
private val ReceiptModalScrimColor = FilterModalScrimColor
private val ReceiptSheetHandleColor = FilterSheetHandleColor

/**
 * Kontainer modal adaptif untuk seluruh aksi detail struk:
 * - Ponsel (< 840.dp): menempel penuh ke dasar layar tanpa celah transparan (pola OwnerSelectorDialog).
 * - Tablet (>= 840.dp): tampil terpusat di tengah layar dengan lebar terkontrol.
 */
@Composable
internal fun ReceiptAdaptiveModalContainer(
    onDismiss: () -> Unit,
    containerColor: Color = SurfaceWhite,
    tabletMaxWidth: Dp = 480.dp,
    fillMaxHeightOnExpanded: Boolean = false,
    modalTestTag: String? = null,
    content: @Composable ColumnScope.(isTablet: Boolean) -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = if (configuration.screenHeightDp != Configuration.SCREEN_HEIGHT_DP_UNDEFINED) {
        configuration.screenHeightDp.dp
    } else {
        800.dp
    }
    val isTablet = screenWidth >= RECEIPT_MODAL_TABLET_BREAKPOINT

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ReceiptModalScrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onDismiss
                    )
                    .semantics { contentDescription = "Tutup modal" }
            )

            if (isTablet) {
                val maxDialogHeight = (screenHeight - 48.dp).coerceAtLeast(360.dp)
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .imePadding()
                        .padding(horizontal = 24.dp, vertical = 24.dp)
                        .widthIn(max = tabletMaxWidth)
                        .fillMaxWidth()
                        .then(
                            if (fillMaxHeightOnExpanded) {
                                Modifier.height((screenHeight * 0.88f).coerceAtMost(maxDialogHeight))
                            } else {
                                Modifier.heightIn(max = maxDialogHeight)
                            }
                        )
                        .pointerInput(Unit) { detectTapGestures { } }
                        .let { base -> if (modalTestTag != null) base.testTag(modalTestTag) else base },
                    shape = RoundedCornerShape(24.dp),
                    color = containerColor,
                    shadowElevation = 10.dp
                ) {
                    Column(
                        modifier = if (fillMaxHeightOnExpanded) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    ) {
                        content(true)
                    }
                }
            } else {
                val density = LocalDensity.current
                val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
                val minTopClearance = maxOf(72.dp, statusBarTopDp + 16.dp)
                val maxSheetHeight = (screenHeight - minTopClearance).coerceAtLeast(340.dp)

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .imePadding()
                        .then(
                            if (fillMaxHeightOnExpanded) {
                                Modifier.height(maxSheetHeight)
                            } else {
                                Modifier.heightIn(max = maxSheetHeight)
                            }
                        )
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(containerColor)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .navigationBarsPadding()
                        .let { base -> if (modalTestTag != null) base.testTag(modalTestTag) else base }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(ReceiptSheetHandleColor)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (fillMaxHeightOnExpanded) Modifier.weight(1f) else Modifier)
                    ) {
                        content(false)
                    }
                }
            }
        }
    }
}
