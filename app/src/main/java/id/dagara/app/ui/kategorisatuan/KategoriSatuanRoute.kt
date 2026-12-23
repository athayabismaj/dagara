package id.dagara.app.ui.kategorisatuan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.dagara.app.DagaraApplication
import id.dagara.app.data.local.database.LocalAppSettingsDataSource
import id.dagara.app.data.repository.InventoryRepository
import id.dagara.app.ui.produk.shared.ProdukSidebarHost
import id.dagara.app.ui.theme.rememberDagaraColors

/** Tab terakhir disimpan di tabel app_settings (bukan data rahasia). */
internal class LocalKategoriSatuanTabPreference(
    private val dataSource: LocalAppSettingsDataSource,
) : KategoriSatuanTabPreference {
    override suspend fun read(): String? = dataSource.getKategoriSatuanLastTab()
    override suspend fun write(key: String) = dataSource.setKategoriSatuanLastTab(key)
}

/**
 * Route halaman "Kategori & satuan". [tabArg] dari tautan halaman lain (`kategori`/`satuan`);
 * null = buka tab terakhir (pertama kali Kategori).
 */
@Composable
internal fun KategoriSatuanRoute(
    inventoryRepository: InventoryRepository,
    name: String,
    role: String,
    tabArg: String?,
    onBack: () -> Unit,
    onProfileClick: () -> Unit,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val appContainer = (context.applicationContext as? DagaraApplication)?.appContainer
    val settingsDataSource = remember(appContainer) { appContainer?.localAppSettingsDataSource }
    val viewModel: KategoriSatuanViewModel = viewModel(
        factory = KategoriSatuanViewModel.factory(
            inventoryRepository = inventoryRepository,
            tabPreference = settingsDataSource?.let(::LocalKategoriSatuanTabPreference),
            initialTab = KategoriSatuanTab.fromKey(tabArg),
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val colors = rememberDagaraColors()
    val actions = remember(viewModel, onBack) { viewModel.toActions(onBack) }

    ProdukSidebarHost(
        name = name,
        role = role,
        onBack = onBack,
        onProfileClick = onProfileClick,
        onLogout = onLogout,
        colors = colors,
    ) { sidebar ->
        KategoriSatuanScreen(state = state, actions = actions, colors = colors, sidebar = sidebar)
    }
}

/** Menghubungkan aksi layar ke ViewModel (dipakai route dan test perilaku). */
internal fun KategoriSatuanViewModel.toActions(onBack: () -> Unit): KategoriSatuanActions =
    KategoriSatuanActions(
        onBack = onBack,
        onSelectTab = ::selectTab,
        onOpenSearch = ::openSearch,
        onCloseSearch = ::closeSearch,
        onQueryChange = ::onQueryChange,
        onSearchEscape = ::onSearchEscape,
        onAdd = ::openAdd,
        onEdit = ::openEdit,
        onRetry = ::retry,
        onNameChange = ::onNameChange,
        onSymbolChange = ::onSymbolChange,
        onSubmit = ::submit,
        onDismissForm = ::dismissForm,
        onRequestDelete = ::requestDelete,
        onConfirmDelete = ::confirmDelete,
        onDismissDeleteDialog = ::dismissDeleteDialog,
        onConsumeToast = ::consumeToast,
        onConsumeHighlight = ::consumeHighlight,
    )
