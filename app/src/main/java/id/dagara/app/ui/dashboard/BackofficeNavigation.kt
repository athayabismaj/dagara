package id.dagara.app.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import id.dagara.app.R

enum class BackofficeSection(@param:StringRes val labelRes: Int) {
    HOME(R.string.nav_home),
    TRANSACTIONS(R.string.nav_transactions),
    FINANCE(R.string.nav_finance),
    STOCK(R.string.nav_stock),
    MENU(R.string.nav_menu)
}

@Stable
internal class BackofficeSidebarState(initiallyCollapsed: Boolean = false) {
    var isCollapsed by mutableStateOf(initiallyCollapsed)
        private set

    fun toggle() {
        isCollapsed = !isCollapsed
    }

    companion object {
        val Saver = Saver<BackofficeSidebarState, Boolean>(
            save = { it.isCollapsed },
            restore = { BackofficeSidebarState(it) },
        )
    }
}

@Composable
internal fun rememberBackofficeSidebarState(): BackofficeSidebarState =
    rememberSaveable(saver = BackofficeSidebarState.Saver) { BackofficeSidebarState() }

internal val LocalBackofficeSidebarState = staticCompositionLocalOf { BackofficeSidebarState() }

/** Navigation persona is role based; individual entries remain permission based. */
internal fun isOwnerPersona(role: String?): Boolean = role?.trim()?.equals("owner", ignoreCase = true) == true

internal data class BackofficePageNavigation(val title: String? = null, val onBack: (() -> Unit)? = null)
internal val LocalBackofficePageNavigation = staticCompositionLocalOf { BackofficePageNavigation() }
