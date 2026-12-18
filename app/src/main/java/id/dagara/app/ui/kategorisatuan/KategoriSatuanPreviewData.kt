package id.dagara.app.ui.kategorisatuan

/** Data contoh untuk @Preview dan screenshot (nama dari desain; jumlah produk tidak ada di server). */
internal fun sampleKategoriSatuanUiState(
    activeTab: KategoriSatuanTab = KategoriSatuanTab.KATEGORI,
    categoryStatus: KategoriSatuanLoadStatus = KategoriSatuanLoadStatus.LOADED,
    unitStatus: KategoriSatuanLoadStatus = KategoriSatuanLoadStatus.LOADED,
    empty: Boolean = false,
    query: String? = null,
): KategoriSatuanUiState {
    val categories = if (empty) emptyList() else sampleKategoriSatuanCategories()
    val units = if (empty) emptyList() else sampleKategoriSatuanUnits()
    return KategoriSatuanUiState(
        activeTab = activeTab,
        categories = KategoriSatuanTabData(
            items = if (categoryStatus == KategoriSatuanLoadStatus.LOADED) categories else emptyList(),
            total = if (categoryStatus == KategoriSatuanLoadStatus.LOADED) categories.size.toLong() else 0,
            status = categoryStatus,
            loadErrorMessage = if (categoryStatus == KategoriSatuanLoadStatus.FAILED) {
                KategoriSatuanErrorMapper.LOAD_CONNECTION
            } else {
                null
            },
        ),
        units = KategoriSatuanTabData(
            items = if (unitStatus == KategoriSatuanLoadStatus.LOADED) units else emptyList(),
            total = if (unitStatus == KategoriSatuanLoadStatus.LOADED) units.size.toLong() else 0,
            status = unitStatus,
        ),
        searchOpen = query != null,
        query = query.orEmpty(),
    )
}

internal fun sampleKategoriSatuanCategories(): List<KategoriSatuanItem> = sortKategoriSatuan(
    listOf(
        "Alat Tukang", "Atap & Seng", "Bata & Batako", "Besi & Baja", "Cat & Pelapis", "Kayu & Triplek",
        "Keramik & Lantai", "Listrik", "Paku & Baut", "Pasir & Batu", "Pipa & Sanitasi", "Semen & Mortar",
    ).mapIndexed { index, name -> KategoriSatuanItem(id = "k$index", name = name) },
)

internal fun sampleKategoriSatuanUnits(): List<KategoriSatuanItem> = sortKategoriSatuan(
    listOf(
        "Batang" to "btg", "Buah" to "bh", "Dus" to "dus", "Kaleng" to "klg", "Kilogram" to "kg",
        "Lembar" to "lbr", "Lusin" to "lusin", "Meter" to "m", "Meter kubik" to "m³", "Pail" to "pail",
        "Roll" to "roll", "Sak" to "sak",
    ).mapIndexed { index, (name, symbol) -> KategoriSatuanItem(id = "s$index", name = name, symbol = symbol) },
)
