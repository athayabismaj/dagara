package id.dagara.app.ui.kategorisatuan

/** Data contoh untuk @Preview dan screenshot (nama dan jumlah produk dari desain). */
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
        "Alat Tukang" to 31L, "Atap & Seng" to 14L, "Bata & Batako" to 6L, "Besi & Baja" to 24L,
        "Cat & Pelapis" to 42L, "Kayu & Triplek" to 19L, "Keramik & Lantai" to 27L, "Listrik" to 38L,
        "Paku & Baut" to 22L, "Pasir & Batu" to 5L, "Pipa & Sanitasi" to 33L, "Semen & Mortar" to 0L,
    ).mapIndexed { index, (name, count) -> KategoriSatuanItem(id = "k$index", name = name, productCount = count) },
)

internal fun sampleKategoriSatuanUnits(): List<KategoriSatuanItem> = sortKategoriSatuan(
    listOf(
        Triple("Batang", "btg", 26L), Triple("Buah", "bh", 64L), Triple("Dus", "dus", 21L),
        Triple("Kaleng", "klg", 30L), Triple("Kilogram", "kg", 18L), Triple("Lembar", "lbr", 15L),
        Triple("Lusin", "lusin", 0L), Triple("Meter", "m", 12L), Triple("Meter kubik", "m³", 4L),
        Triple("Pail", "pail", 9L), Triple("Roll", "roll", 7L), Triple("Sak", "sak", 18L),
    ).mapIndexed { index, (name, symbol, count) ->
        KategoriSatuanItem(id = "s$index", name = name, symbol = symbol, productCount = count)
    },
)
