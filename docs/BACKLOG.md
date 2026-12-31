# Backlog Temuan di Luar Scope (Fase B1)

Temuan berikut diidentifikasi saat penyesuaian Fase B1 terhadap security hardening backend, namun tidak diubah di fase ini agar ruang lingkup tetap terisolasi:

- [RENDAH] Refactor file berukuran besar (>2.000 baris) ke komponen UI dan kelas logika terpisah — app/src/main/java/id/dagara/app/ui/checkout/CheckoutViewModel.kt, app/src/main/java/id/dagara/app/ui/checkout/CashierPaymentScreen.kt, app/src/main/java/id/dagara/app/ui/settings/SharedSettingsScreen.kt, app/src/main/java/id/dagara/app/ui/salestransactions/AdminReceiptDetailScreen.kt — Kompleksitas pemeliharaan tinggi dan risiko regresi saat menambah atau menguji fitur baru — Fase B2/B3

## Selesai di Fase B1b

- [SELESAI] Satuan sekunder di sync checkout offline — kini mengirim pasangan `unitId` + `baseQuantity` eksak dengan persistensi Room v5 → v6 dan klasifikasi 409 `OFFLINE_UNIT_CONFLICT` (`OfflineCheckoutSyncService.kt`, `TbTerminalDatabase.kt`, `SyncErrorClassifier.kt`)
- [SELESAI] Peringatan proaktif umur sesi kas offline — banner peringatan pada >= 48 jam dan peringatan keras pada >= 66 jam (batas default 72 jam) di halaman Kas shift (`ui/kasir/shift/`) dan `SyncCenterScreen.kt`

## Temuan di Luar Scope (Fase B1b)

Temuan berikut diidentifikasi saat pengerjaan Fase B1b namun tidak diubah pada fase ini agar ruang lingkup tetap terisolasi:

- [SEDANG] POS membatasi satuan sekunder hanya untuk faktor > 1 sehingga produk dengan faktor konversi pecahan (< 1) tidak dapat dijual dalam satuan sekunder — app/src/main/java/id/dagara/app/ui/checkout/CheckoutUiState.kt, app/src/main/java/id/dagara/app/ui/checkout/CheckoutViewModel.kt — Produk dengan faktor konversi antara 0 dan 1 (valid di ProductInputValidation) tidak menampilkan opsi toggle satuan sekunder di layar kasir — Fase B2

## Selesai di Fase B1c

- [SELESAI] Hidrasi satuan stok dari kontrak backend 5b (`GET /api/inventory/stock`) dengan fallback otomatis v1.0.7 (`/products` + `/units`) serta pembersihan cache satuan sekunder Room saat `secondaryUnitId = null` (`InventoryApi.kt`, `InventoryMappers.kt`, `ProductLocalDataSource.kt`, `InventoryRepository.kt`)
- [SELESAI] Perbaikan pemotongan `.toInt()` pada `previewCheckout` dan `submitCheckout` online menggunakan `BigDecimal` eksak (`<= 2` angka desimal, memblokir `> 2` angka desimal), memasukkan faktor konversi ke fingerprint idempotency, serta memblokir produk duplikat (`productId` sama) sebelum preview/submit online (`CheckoutModels.kt`, `CheckoutRepository.kt`, `OnlineCheckoutQuantityResolver.kt`, `CheckoutViewModel.kt`)
- [SELESAI] Penampilan `unitName` dari respons item transaksi server di struk/riwayat/WhatsApp dengan fallback teks lama hanya saat `unitName` null/kosong, serta pembungkusan baris `"qty unitName"` agar sesuai lebar 32/48 kolom printer ESC/POS (`SalesApi.kt`, `CashReconciliationRepository.kt`, `TransactionItemUnitFormatter.kt`, `AdminReceiptDetailScreen.kt`, `WhatsAppReceiptComponents.kt`, `ReceiptEscPosFormatter.kt`, `DeliveryOrderFormatter.kt`)
- [SELESAI] Penyambungan callback verifikasi/ganti/reset PIN dan force-logout di `CashierProfileScreen.kt` dan `SharedProfileScreen.kt` ke `ProfileViewModel`, validasi 4–6 digit, pembersihan PIN dari memori setelah submit/error/cancel, dan penanganan HTTP 429/423 (`ProfileViewModel.kt`, `CredentialChangeModal.kt`)
- [SELESAI] Migrasi serialisasi payload sync lokal dari string concatenation ke `kotlinx.serialization` pada `LocalCheckoutService.kt`, `LocalCashExpenseService.kt`, dan `LocalCashSessionService.kt`

## Temuan di Luar Scope (Fase B1c)

Temuan berikut diidentifikasi saat pengerjaan Fase B1c namun tidak diubah pada fase ini agar ruang lingkup tetap terisolasi:

- [SELESAI] (dibuktikan `DuaSatuanSatuNotaTest`, `feat/redesign-kasir-k5b`: 1 palet dan 3 sak barang yang sama terjual dalam satu nota, online dan offline; server hanya menolak pasangan produk dan satuan yang sama persis) Menggabungkan baris keranjang dengan `productId` sama (satuan dasar + satuan sekunder) menjadi satu baris satuan dasar pada checkout online — app/src/main/java/id/dagara/app/ui/checkout/OnlineCheckoutQuantityResolver.kt, app/src/main/java/id/dagara/app/ui/checkout/CheckoutViewModel.kt — Saat ini keranjang berisi produk sama dalam satuan dasar + sekunder diblokir sebelum preview/submit online agar sesuai validasi backend online (jalur sync offline `/api/sales/checkout/sync` sudah mendukung item duplikat `productId`) — Fase B2
- [SELESAI di aplikasi] (`fix/rupiah-bulat`) Kebijakan rupiah bulat end-to-end. Aturannya di `CLAUDE.md`, sisa untuk server di bagian "Rupiah bulat".
- [SELESAI] (layarnya sudah diganti Edit harga; "15.000" terbaca 15000, dijaga `EditHargaFormTest`) AdminPriceManagementScreen: input diskon harga katalog kemungkinan membaca '15.000' sebagai 15 — masuk fase rupiah bulat end-to-end.

## Selesai di Fase B2a

- [SELESAI] Ketahanan sync offline untuk sesi kas, pengeluaran kas, dan checkout: error transien (`IOException`/timeout/5xx/429) menjaga status tetap `PENDING` tanpa menghabiskan kuota retry per-item; penghormatan `Retry-After` pada HTTP 429 dengan nama unique work terpisah agar worker tidak membatalkan dirinya sendiri; `recoverStaleSyncing()` + serialisasi `OfflineSyncCoordinator` untuk sesi & pengeluaran; pengurasan antrean > 10 item; propagasi ulang `CancellationException` via `runSuspendCatching` (`OfflineCashSessionSyncService.kt`, `OfflineCashExpenseSyncService.kt`, `OfflineCheckoutSyncService.kt`, `SyncManager.kt`, `SyncWorker.kt`, `OfflineSyncScheduler.kt`, `SyncFailurePolicy.kt`, `SyncErrorClassifier.kt`, `SyncErrorResponseParser.kt`, `SuspendCatching.kt`)
- [SELESAI] Idempotency key pembayaran piutang & pelunasan kasir: satu key per niat bayar di `ReceivableCustomerDetailViewModel.kt` (menghapus string dummy `"idempotency-check"`), serta pelestarian key saat dialog ditutup-buka sebelum jawaban pasti dan rotasi key saat nominal/metode berubah pada `CashierTransactionHistoryViewModel.kt`
- [SELESAI] Standardisasi input uang IDR via `IdrMoneyInputParser.kt`: rupiah bulat pada harga jual/eceran/kontraktor/tier/diskon (`AdminPriceManagementScreen.kt`, `PriceManagementInputParser.kt`), limit kredit pelanggan (`CustomerViewModels.kt`, `AdminCustomerScreens.kt`), ongkos kirim (`CheckoutViewModel.kt`), toleransi kas (`SettingsViewModel.kt`), harga jual produk (`ProductInputValidation.kt`, `ProductFormViewModel.kt`, `ProductFormHelpers.kt`, `ProductFormSections.kt`), serta `parseIdrDecimalInput`/`sanitizeIdrDecimalInput`/`toIdrDecimalInputText` untuk harga beli (`IncomingGoodsState.kt`, `IncomingGoodsViewModel.kt`, form produk, katalog harga), dan penghapusan duplikasi `numericInput()`/`decimalInput()`/`sanitizeMoneyInput()` yang bertentangan bila tidak terpakai
- [SELESAI] Penyelarasan `LocalBackupRepository.kt` menggunakan `TbTerminalDatabase.DATABASE_VERSION` (`6`) serta penolakan versi backup `<= 0` atau lebih baru dari versi database aplikasi

## Temuan di Luar Scope (Fase B2a)

- [TINGGI] Pembayaran utang supplier (`SupplierDebtViewModel.kt`, `SupplierDebtDetailViewModel.kt`) dan restok barang masuk (`IncomingGoodsViewModel.kt`) belum mengirimkan/mengelola idempotency key — membutuhkan dukungan idempotency di endpoint backend terlebih dahulu (Fase B2/backend) — **[SELESAI DI FASE B2b]**
- [SEDANG] Audit & pembersihan `runCatching` / `catch Throwable` di luar jalur sync dan pembayaran agar tidak menelan `CancellationException` pada ViewModel UI maupun background job lain (Fase B2/B3)
- [SEDANG] Kebijakan retensi / TTL antrean sync offline (`> 72 jam`) dan alur pembersihan/eskalasi permanen jika terminal offline sangat lama atau gagal non-transien berulang kali (Fase B2/B3)

## Selesai di Fase B2b

- [SELESAI] Sinkronisasi `docs/archive/API_CHANGES.md` terhadap kontrak backend `main @ c503509`
- [SELESAI] Migrasi seluruh kolom uang & kuantitas Room dari `REAL`/`Double` ke integer eksak berskala `×100` (`ScaledDecimal2` dengan `ofExact` yang menolak `> 2` desimal; `conversionFactor`, `secondaryUnitFactor`, dan `baseQuantity` tetap `TEXT`), penghapusan `toSafeDouble()` & aritmetika `Double` di jalur offline, perhitungan pajak/diskon/pembulatan `BigDecimal` paritas backend, migrasi eksplisit Room v6 → v7 (`HALF_UP` ke 2 desimal, transaksi, `PRAGMA foreign_key_check`, indeks lengkap, `exportSchema = true` + `app/schemas`), test migrasi `4→7`, `5→7`, `6→7` termasuk antrean sync `PENDING` end-to-end, serta `LocalBackupRepository` v7 yang dapat me-restore backup v6 (`ScaledDecimal2.kt`, `RoomMigration6To7.kt`, `TbTerminalDatabase.kt`, `LocalBackupRepository.kt`, `OfflineExactMoneyAndParityTest.kt`)
- [SELESAI] Idempotency key pembelian (`POST /api/purchasing/purchases`) & pembayaran utang supplier (`POST /api/purchasing/payables/payments`) di `SupplierDebtViewModel.kt`, `SupplierDebtDetailViewModel.kt`, dan `IncomingGoodsViewModel.kt` via `SubmissionIdempotencyTracker.kt`, termasuk pelestarian key saat retry/timeout/dialog ditutup-buka, rotasi saat niat berubah/sukses, dan perlakuan `idempotentReplay = true` sebagai sukses normal
- [SELESAI] Migrasi field angka DTO dashboard & ringkasan penjualan harian di `NetworkModels.kt` (`StockLowSummaryDto`, `DashboardMetricsDto`, `DailySalesSummaryDto`) dari `Double` ke `BigDecimal` dengan `BigDecimalStringSerializer` tanpa mengubah UI

## Temuan di Luar Scope (Fase B2b)

- [SEDANG] Migrasi state tampilan layar Owner & Checkout (`OwnerDashboardScreen.kt` `DashboardUiState`/`DayPoint`, `OwnerKeuanganScreen.kt`, dan `CheckoutUiState.equivalentBaseQuantity`) dari `Double` ke `BigDecimal` — app/src/main/java/id/dagara/app/ui/dashboard/owner/OwnerDashboardScreen.kt, app/src/main/java/id/dagara/app/ui/dashboard/owner/OwnerKeuanganScreen.kt, app/src/main/java/id/dagara/app/ui/checkout/CheckoutUiState.kt — Saat ini konversi `.toDouble()` dipertahankan murni untuk tampilan UI/grafik saja (tidak dipakai menghitung, menyimpan, atau dikirim ke server) agar tidak menyentuh komponen di tengah redesain UI — Pasca redesain UI
- [SEDANG] Persistensi idempotency key lintas process death (`SavedStateHandle` atau draft Room) — app/src/main/java/id/dagara/app/ui/payables/SupplierDebtViewModel.kt, app/src/main/java/id/dagara/app/ui/payables/SupplierDebtDetailViewModel.kt, app/src/main/java/id/dagara/app/ui/incominggoods/IncomingGoodsViewModel.kt — Key idempotency saat ini disimpan di memori selama lifecycle ViewModel agar konsisten dengan pola B2a — Fase B3 — **[SELESAI DI FASE B2c-min]**
- [RENDAH] Audit format tampilan kuantitas stok rendah pada `LowStockWarningCard.kt` (`item.quantity.toString()` / `item.minStock.toString()`) agar disatukan dengan helper `stripTrailingZeros()` jika diperlukan tanpa mengubah tata letak kartu — Pasca redesain UI

## Selesai di Fase B2c-min

- [SELESAI] Skema Room v7 → v8 dengan tabel `pending_submissions` (PK `(ownerUserId, scope)`, TTL lokal 72 jam) dan `checkout_drafts` (PK `ownerUserId`), migrasi eksplisit `MIGRATION_7_8` beserta ekspor `8.json` dan unit test migrasi `6→8` serta `7→8` (`TbTerminalDatabase.kt`, `PendingSubmissionEntity.kt`, `CheckoutDraftEntity.kt`, `PendingSubmissionDao.kt`, `CheckoutDraftDao.kt`, `TbTerminalDatabaseMigrationTest.kt`)
- [SELESAI] Persistensi key idempotensi checkout ambigu & pembayaran lintas process death maupun restart aplikasi: penulisan `IN_FLIGHT` sebelum request dan pembaruan ke `AMBIGUOUS` pada error transien/timeout, pemulihan key yang sama untuk retry tanpa mengubah UI, serta pembersihan saat sukses/non-ambigu/berubah/kedaluwarsa 72 jam/data rusak pada `CheckoutViewModel`, `SupplierDebtViewModel`, `SupplierDebtDetailViewModel`, `IncomingGoodsViewModel`, `ReceivableCustomerDetailViewModel`, serta pelunasan kasir, void, dan refund di `CashierTransactionHistoryViewModel` (`PendingSubmissionStore.kt`, `CheckoutPendingSubmissionPersistence.kt`, `SubmissionIdempotencyTracker.kt`)
- [SELESAI] Persistensi keranjang aktif (item, pelanggan terpilih, diskon item & transaksi, info pengiriman) dan held carts di Room (`checkout_drafts`) secara ringkas dengan snapshot cadangan saat produk/pelanggan tidak tersedia di cache/server, penyimpanan debounce (400ms), serta pembersihan draft keranjang aktif setelah checkout online maupun offline lokal sukses (`CheckoutDraftStore.kt`, `CheckoutCartDraftCodec.kt`, `CheckoutCartDraftRestorer.kt`, `CheckoutCartDraftCoordinator.kt`, `CheckoutViewModel.kt`)
- [SELESAI] Injeksi `SavedStateHandle` via `CreationExtras` tidak diperlukan karena seluruh state ketahanan B2c-min sudah tersimpan persisten di Room

## Temuan di Luar Scope (Fase B2c-min)

Temuan berikut diidentifikasi saat pengerjaan Fase B2c-min namun tidak diubah pada fase ini agar ruang lingkup tetap terisolasi:

- [SEDANG] Idempotency key untuk aksi `void` dan `refund` di `CashierTransactionHistoryViewModel` (`voidIdempotencyKey`, `refundIdempotencyKey`) masih disimpan di memori dan belum dipersistenkan ke `pending_submissions` — app/src/main/java/id/dagara/app/ui/cashier/transactions/CashierTransactionHistoryViewModel.kt — Jika aplikasi ditutup/mati saat void/refund masih ambigu, retry setelah dibuka ulang akan membuat key baru — Fase B3 — **[SELESAI DI FASE B2c-min]**
- [SELESAI] `LocalBackupRepository` sudah tidak ada; satu-satunya salinan lokal adalah salinan darurat dan salinan penyelamatan.
- [RENDAH] Ekstraksi logika B2c-min sudah dipisahkan ke kelas helper teruji, namun `CheckoutViewModel` masih berukuran > 2.900 baris — app/src/main/java/id/dagara/app/ui/checkout/CheckoutViewModel.kt — Dekomposisi penuh tetap ditunda mengikuti item backlog B1/redesain UI

## Selesai di Fase B2e1 (Isolasi Sesi Kas, Urutan Sync Kronologis & Multi-User)

- [SELESAI] Proteksi baris `local_cash_sessions` yang memiliki perubahan lokal belum tersinkron agar tidak tertimpa mirror server (`hasUnsyncedLocalChanges()` di `LocalCashSessionMappers.kt`, `CashSessionLocalDataSource.kt`), serta rekonsiliasi mirror `OPEN/SYNCED` menjadi `CLOSED/SYNCED` ketika `closeSession()` online sukses atau `getActiveSession()` mengembalikan `null` (`CashSessionDao.markMirroredOpenSessionsClosed`, `CashReconciliationViewModel`, `CheckoutViewModel`).
- [SELESAI] Refresh status sesi kas saat kembali aktif (`ON_RESUME`) di POS/Cart/Payment (`CheckoutViewModel.refreshCashSessionOnResume`, `CheckoutRoute.kt`) dan penolakan transaksi lokal/pengeluaran kas ke sesi lokal yang bukan `OPEN` atau sesi offline (`serverId == null`) berumur > 72 jam (`LocalCheckoutService`, `LocalCashExpenseService`, `OfflineSessionAgePolicy`).
- [SELESAI] Urutan sinkronisasi kronologis per sesi per kasir (`buka S1 -> transaksi & pengeluaran S1 -> tutup S1 -> baru buka S2`) di `SyncManager` dan `SyncMonitoringRepository.orderedForSync`, plus auto-recovery sesi baru yang tertahan karena sesi lama belum tutup di server tanpa terkunci ke `FAILED`/`CONFLICT` (`CashSessionActiveBlockingMatcher`, `OfflineCashSessionSyncService.requeueBlockedOpenSessionsForCashier`).
- [SELESAI] Isolasi multi-user pada satu perangkat bersama: hapus `allowAnyCashier = true` di `CashReconciliationViewModel`, batasi `validateSingleOpenSession` per kasir, filter eksekusi sync & visibilitas queue/indikator ke user aktif tanpa mengubah status data user lain, flush draft keranjang & pending submission sebelum sesi dihapus pada logout dan reset `PosReorderBridge` (`SessionManager`, `CheckoutDraftStore`, `PendingSubmissionStore`, `CheckoutCartDraftCoordinator`, `CheckoutPendingSubmissionPersistence`), serta tampilan ringkas jumlah antrean kasir lain pada teks indikator sync yang sudah ada (Opsi 2).

## Spesifikasi Backend Go (Wajib untuk Migrasi Backend)

- **[WAJIB / KONTRAK API]** Endpoint `POST /api/sales/sessions/sync/open` pada backend Go baru **wajib** mengembalikan **kode error terstruktur khusus** (mis. `code: "ACTIVE_CASH_SESSION_EXISTS"`; lihat daftar kode pada `CashSessionActiveBlockingMatcher.BACKEND_ERROR_CODES` di Android) bersama status HTTP 4xx (disarankan 409 atau 400) ketika pembukaan sesi kasir baru terblokir oleh sesi kasir lain yang masih `OPEN` di server untuk akun tersebut. Android saat ini memiliki fallback pencocokan teks pesan berbahasa Indonesia di satu konstanta terpusat (`CashSessionActiveBlockingMatcher`), namun kontrak backend final tidak boleh bergantung pada redaksi kalimat error.
- **[WAJIB / KONTRAK API]** Endpoint pengeluaran kas `POST /api/sales/sessions/expenses` pada backend Go **wajib** mendukung `idempotencyKey` (8–100 karakter `[A-Za-z0-9._:-]`), mengembalikan hasil transaksi pertama dengan `idempotentReplay: true` bila key + payload (`amount`, `description` yang dinormalisasi) sama, serta menjawab HTTP 400 `VALIDATION_ERROR` bila key yang sama dipakai untuk payload berbeda (pola sama dengan `/api/sales/transactions/{id}/pay` dan `/api/purchasing/payables/payments`). Disarankan dukungan `idempotencyKey` yang sama juga untuk `POST /api/sales/sessions/open` agar retry setelah timeout/504 aman dari duplikasi.
- **[WAJIB / KONTRAK API]** Endpoint refund `POST /api/sales/transactions/{id}/refund` pada backend Go **wajib** menjawab konflik refund (transaksi sudah direfund dengan `idempotencyKey` berbeda, termasuk tabrakan unique constraint `uq_transaction_refund_transaction` / SQLState `23505`) dengan error bisnis terstruktur **HTTP 409 Conflict** `code: "TRANSACTION_ALREADY_REFUNDED"` dan pesan `"Transaksi sudah pernah direfund"` — bukan unique violation generik (`DUPLICATE_DATA`) atau `VALIDATION_ERROR` 400. Selain itu, replay idempoten pada `idempotencyKey` yang sama **tidak boleh gagal** semata-mata karena `managerApprovalId` berbeda setelah approval lama kedaluwarsa atau terpakai (validasi kesamaan cukup pada aktor, `transactionId`, `reason`, dan `returnDisposition`).
- **[WAJIB / KONTRAK API]** Padanan untuk endpoint void `POST /api/sales/transactions/{id}/void` pada backend Go: konflik void (transaksi sudah di-void dengan `idempotencyKey` berbeda, termasuk tabrakan unique constraint transaksi void) **wajib** dijawab dengan error bisnis terstruktur **HTTP 409 Conflict** `code: "TRANSACTION_ALREADY_VOIDED"` dan pesan `"Transaksi sudah pernah dibatalkan"` — bukan unique violation generik (`DUPLICATE_DATA`) atau `VALIDATION_ERROR` 400. Replay idempoten pada `idempotencyKey` yang sama juga **tidak boleh gagal** semata-mata karena `managerApprovalId` berbeda setelah approval lama kedaluwarsa atau terpakai.
- **[WAJIB / OTORISASI]** Hanya 2 role (`OWNER`, `KASIR`); persetujuan manager hanya `OWNER`; pertimbangkan izin tambahan per kasir (setujui refund/void, terima barang) bila owner sering tidak di toko; putuskan apakah owner boleh membuka sesi kas & berjualan.
- **[WAJIB / KEAMANAN]** Log keamanan per tenant dengan event khusus (login berhasil/gagal, PIN salah, lockout, ganti password/PIN, perubahan role, registrasi terminal, sesi/perangkat aktif & cabut sesi), tanpa detail teknis tabel.
- **[WAJIB / SAAS PLATFORM]** Backup otomatis dikelola platform (snapshot harian/PITR, uji restore) dan ekspor data lengkap per tenant (CSV/Excel) untuk owner.

## Temuan di Luar Scope (Fase B2e1)

- [RENDAH] Penghapusan/pemangkasan retensi baris `sync_queue` berstatus `SYNCED` dan arsip transaksi lama (`SYNC_RETENTION`) tetap ditangani terpisah sesuai backlog reliabilitas disk/performa.
- [RENDAH] Pembersihan atau pengecualian tabel `pending_submissions` dan `checkout_drafts` saat restore backup lokal lintas perangkat tetap mengikuti item backlog B2c-min.

## Catatan Arsitektur Refund & Void (Fase B2e-2)

- **[CATATAN WAJIB]** `CashierTransactionHistoryViewModel` saat ini memakai ulang `refundIdempotencyKey` dan `voidIdempotencyKey` per `transactionId` selama hasil permintaan sebelumnya belum pasti (meskipun `reason`, `returnDisposition`, atau `managerApprovalId` berubah) karena setiap transaksi hanya dapat direfund penuh atau di-void penuh satu kali. **Jika kelak fitur refund sebagian (partial refund) ditambahkan, aturan pemakaian ulang key per `transactionId` ini wajib ditinjau ulang.**
- **[DIPERBARUI di `feat/redesign-kasir-k4`]** Aturan kunci batalkan dan refund sekarang ada di `data/transactions/TransactionReversalSubmitter`: satu catatan per nota, disimpan sebelum dikirim, dan isinya terkunci sampai jawabannya pasti. `CashierTransactionHistoryViewModel`, `AdminTransactionHistoryViewModel`, dan `ReceivableCustomerDetailViewModel` yang disebut di dokumen ini sudah dihapus.

## Catatan Go-Live (Fase B2e-2)

- **[WAJIB OPERASIONAL]** Setelah update APK B2e-2, verifier PIN offline lama yang belum memiliki anchor jam monotonik (`verifiedAtElapsedMillis` & `highWaterWallClockMillis`) ditolak secara *fail closed* (`"Butuh koneksi untuk membuka kunci"`). Setiap kasir/user wajib login atau verifikasi PIN secara **online sekali** setelah update sebelum fitur unlock PIN offline kembali aktif di perangkat tersebut.
- **[WAJIB GO-LIVE — TERMINAL & NOMOR NOTA]** Device ID (`ANDROID_ID`) berubah bila kunci tanda tangan APK berganti (debug → release) atau HP di-reset pabrik. Daftarkan terminal SETELAH APK release terpasang; pastikan antrean offline kosong sebelum berganti versi/kunci.
- **[GO-LIVE]** VACUUM berkala via WorkManager (`requiresDeviceIdle` + `requiresCharging`) bila ruang kosong DB (`freelist_count × page_size`) > 20 MB atau > 25%.

## Temuan Pengujian (Fase B2e-2 / B2g)

- Go-live: logout menghapus token secara sinkron (commit di Dispatchers.IO) sebelum navigasi ke login.
- Redesain: setelah buka PIN kembali ke layar terakhir (sekarang selalu Dashboard).
- Redesain: indikator "sedang memeriksa PIN" agar keypad tidak terasa macet.
- Redesain: pertimbangkan gabung halaman Sinkronisasi (SyncCenter) dengan Sinkron Data.
- Redesain: perapian UI kasir (B2g-B).
- Backend Go: saat online setelah reboot, sisa lockout PIN mengikuti server (423 + sisa detik).
- Owner dengan kunci Mati: tindakan sensitif (manajemen user, pengaturan terminal, ubah harga massal) meminta PIN/biometrik ulang — pertimbangkan setelah stabil.

## Backlog Pasca-Hapus Role Admin

- [RENDAH] Setelah redesain masuk main: hapus cabang legacy non-owner (unreachable) di `AdminPriceManagementScreen`, `Product*Route`, `PurchaseHistoryRoute`, `AdminReceiptDetailScreen`, `AdminTransactionHistoryScreen`.

## Catatan Reliabilitas Pengujian

- [SELESAI] `BackendHealthMonitorTest` memakai jam test (`fix/wajib-sebelum-uji-coba`; 200 ulangan berbeban tanpa gagal).
- [SELESAI] `PutPatchDtoSerializationAuditTest`: server tiruan menjawab menurut alamat, bukan urutan datang (`fix/wajib-sebelum-uji-coba`; 200 ulangan).
- [SELESAI] `CloseShiftOnceTest` dan `CashOutOnceTest`: test yang rapuh, bukan celah di aplikasi. Sebagian kerja latar memakai jam sungguhan,
  jadi test memeriksa sebelum kabar dari Room tiba. Semua kerja latar sekarang memakai jam test (`fix/wajib-sebelum-uji-coba`).
- [SELESAI] `FrameAfterReturnTest` gagal 6 di jalan penuh, juga di `main` `3bbdc377` (`feat/popup-notif`). Bergantung urutan: `Choreographer`
  Robolectric dibuat sekali per ruang dan membawa tiruan milik test yang lebih dulu jalan. Gradle menjalankan kelas yang baru gagal lebih
  dulu, jadi jalan berikutnya lulus dan menutupi masalahnya. Test ini sekarang punya ruang sendiri. Test lain yang memasang tiruan
  (`shadows = [...]`) untuk kelas Android yang hidup terus juga perlu begitu.


## Kontrak Backend & Android — Identitas & Pembayaran Toko Bagian B (Desain Terkunci)

### 1. Kondisi Baseline Saat Ini
- **Tabel Ktor (`V6` + `V37` + `V40` + `V46`)**: `system.store_settings` (singleton row) menyimpan `store_name`, `address`, `phone`, `receipt_header`, `receipt_footer`, `tax_enabled`, `tax_rate`, `tax_mode`, `tax_label`, `store_npwp`, `cashier_discount_limit_percent`, `cash_rounding_unit`, `cash_rounding_rule`. Migrasi terakhir backend Ktor adalah `V49__pos_terminals_and_receipt_sequence.sql`.
- **RBAC**: `GET /api/system/settings` dan `/api/system/store-profile` menggunakan `Permission.READ_STORE_PROFILE` (semua role termasuk `KASIR`); `PUT` menggunakan `Permission.UPDATE_STORE_PROFILE` (`OWNER` / `ADMIN`; pada redesain hanya `OWNER`).
- **Infrastruktur Unggah Gambar**: `CloudinaryMediaStorage` (`inventory/CloudinaryMediaStorage.kt`) memakai konfigurasi `PRODUCT_PHOTO_ENABLED` dan `CLOUDINARY_*` (signed multipart upload + destroy via `public_id`), dapat dipakai ulang tanpa infrastruktur baru untuk `logo` dan `qris` toko (disimpan di folder Cloudinary terpisah, mis. `tbterminal/store`).

### 2. Migrasi & Aturan Skema (Ktor V50+ & Go Multi-Tenant)
- **[WAJIB]** Buat migrasi **baru** `V50__store_payment_and_media.sql` (jangan mengubah migrasi lama `V1`–`V49`).
- Tabel baru `system.store_bank_accounts`:
  - `id UUID PRIMARY KEY DEFAULT gen_random_uuid()`
  - `bank_name VARCHAR(60) NOT NULL`
  - `account_number VARCHAR(50) NOT NULL`
  - `account_holder VARCHAR(120) NOT NULL`
  - `is_active BOOLEAN NOT NULL DEFAULT TRUE`
  - `sort_order INT NOT NULL DEFAULT 0`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`, `updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- Tambahan kolom pada `system.store_settings`:
  - `qris_image_url TEXT NULL`, `qris_image_public_id VARCHAR(255) NULL`, `qris_merchant_name VARCHAR(120) NULL`
  - `logo_image_url TEXT NULL`, `logo_image_public_id VARCHAR(255) NULL`
- **[ATURAN BACKEND GO MULTI-TENANT]**:
  - `store_bank_accounts` **wajib** memiliki kolom `tenant_id` (`NOT NULL`), index `(tenant_id, is_active, sort_order)`, serta unique/lookup scoped per `tenant_id`. `tenant_id` **selalu** diambil dari konteks token/session server — dilarang mempercayai `tenant_id` dari payload klien.
  - Kunci/folder unggah gambar media wajib terisolasi per tenant (`tenants/{tenant_id}/store/...`).

### 3. Kontrak Endpoint & Validasi Media
- `GET /api/system/settings` (`Permission.READ_STORE_PROFILE`): sertakan `bankAccounts: List<StoreBankAccountDto>` (terurut `sortOrder ASC`), `qrisImageUrl`, `qrisMerchantName`, dan `logoImageUrl`.
- Manajemen rekening (`Permission.UPDATE_STORE_PROFILE` / `OWNER` only):
  - `POST /api/system/settings/bank-accounts` `{ bankName, accountNumber, accountHolder, isActive, sortOrder }`
  - `PUT /api/system/settings/bank-accounts/{id}` (update field/urutan/status aktif)
  - `DELETE /api/system/settings/bank-accounts/{id}`
- Manajemen gambar (`Permission.UPDATE_STORE_PROFILE` / `OWNER` only; multipart `file` PNG/JPG/WebP maks. 2 MB; kembalikan error terstruktur jika `PRODUCT_PHOTO_ENABLED=false` / storage nonaktif):
  - `POST /api/system/settings/qris-image` (+ optional field `qrisMerchantName`): deteksi opsional kode QR menggunakan decoder ZXing di server. **Jika gambar tidak terbaca memiliki kode QR, kembalikan response sukses `warnings: ["QR_NOT_DETECTED"]` (peringatan non-blocking di UI pemilik, BUKAN penolakan upload).**
  - `DELETE /api/system/settings/qris-image`
  - `POST /api/system/settings/logo-image` & `DELETE /api/system/settings/logo-image`

### 4. Kontrak Tampilan Android & Cache Lokal (Tahap Implementasi Bagian B)
- **Pengaturan Toko (`SharedSettingsScreen` / `SettingsViewModel`)**: tab/seksi khusus pemilik untuk kelola daftar rekening bank (tambah/edit/hapus/aktif/urut), unggah/hapus QRIS statis (+ tampilkan banner peringatan bila `warnings` berisi `QR_NOT_DETECTED`), dan unggah/hapus logo struk. Simpan cache JSON rekening + URL/file lokal QRIS & logo agar tetap tampil saat offline.
- **Layar Pembayaran Kasir (`CashierPaymentScreen`)**:
  - Metode **Transfer**: tampilkan daftar rekening aktif berurutan (`bankName`, `accountNumber`, `accountHolder`, tombol salin nomor rekening). Bila kosong, tampilkan pesan netral belum diatur.
  - Metode **QRIS (`QrisPaymentDialog`)**: tampilkan gambar QRIS statis + `qrisMerchantName` dari `StoreSettings`/cache bila tersedia (fallback ke generator QR lokal yang ada hanya bila belum diunggah).
- **Struk, PDF, WhatsApp, dan Surat Jalan**:
  - **PDF Faktur (`AdminReceiptDetailScreen`) & Surat Jalan (`DeliveryOrderFormatter` / `DeliveryOrderComponents`)**: cetak logo toko di header kanan/kiri bila bitmap cache tersedia.
  - **WhatsApp / Bagikan teks (`WhatsAppReceiptComponents`, `QuickBillBottomSheet`)**: gunakan teks nama usaha + catatan rekening transfer aktif dari cache bila metode transfer/hutang relevan.
  - **Printer Thermal 58mm / 80mm (`ThermalPrinterManager`, `ReceiptEscPosFormatter`, `EscPosBuilder`)**: **cetak logo pada struk thermal default OFF (opt-in per perangkat lewat `DevicePreferences.printLogoOnThermal = false`)**. Batasan printer: membutuhkan rasterisasi ESC/POS `GS v 0`, konversi ke bitmap monokrom 1-bit *dithered* (Floyd-Steinberg/threshold), lebar maks. 384 px (58mm) / 576 px (80mm), dan transmisi BLE/USB lebih lambat dibanding teks polos.

## Panduan Komponen Siap Pakai B3 (`OfflineStatusComponents.kt`)

File komponen: `app/src/main/java/id/dagara/app/ui/components/offline/OfflineStatusComponents.kt`
Preview debug: `app/src/debug/java/id/dagara/app/ui/components/offline/OfflineStatusComponentsPreviews.kt`

Komponen berikut **siap dipakai** (belum dipasang ke layar bisnis selain label B2h yang sudah ada):
1. **`CatalogDiscountOfflineBadge(modifier)`**: Badge `"Diskon katalog"` untuk item keranjang/katalog yang mendapat diskon dari cache saat offline.
   - Pemakaian: letakkan di baris badge item produk/keranjang POS.
2. **`CachedCreditLimitInfoRow(remainingLimit, cachedAtMillis, modifier)`**: Menampilkan `"Batas kredit: Rp… · data per DD MMM HH:mm"` dari cache batas kredit pelanggan.
   - Pemakaian: letakkan di panel pilih pelanggan checkout atau detail piutang saat offline.
3. **`UnsyncedCustomerBadge(modifier)`**: Badge `"Belum tersinkron"` untuk pelanggan baru yang dibuat lokal saat offline.
   - Pemakaian: letakkan di samping nama pelanggan pada daftar/detail pelanggan & pemilih pelanggan POS.
4. **`OfflineDataTimestampLabel(label, modifier, color)`** & overload **`OfflineDataTimestampLabel(timestampMillis, modifier, color)`**: Menampilkan `"Data per DD MMM HH:mm"` (atau teks `offlineDataLabel` terformat dari B2h; formatter timestamp bersama `formatOfflineTimestamp(timestampMillis)` dipakai juga oleh `OfflineTransactionHistoryLoader.kt`).

## Mode Gelap / Tema Aplikasi (Pasca-Redesain PIN & Penyatuan Tema Dagara)

- [SELESAI] Penyatuan token warna ke satu tema `DagaraColorTokens` (`LightDagaraColors` / `DarkDagaraColors` di `ui/theme/DagaraColors.kt`, menghapus `LoginTheme.kt` dan `OwnerBerandaTheme.kt`), pembaruan mode gelap abu-abu netral (`#121212` / `#1E1E1E` / `#1A1A1A`) beserta splash mode gelap (`values-night/splash_colors.xml`), serta dukungan penuh pada `LoginScreen`, `ForgotPasswordScreen`, `PinScreen`, `OwnerDashboardScreen`, `OwnerSidebar`, `OwnerSettingsScreen`, header, dan bilah bawah.
- [RENDAH] Layar yang belum di-redesign tetap memakai mode terang (`DagaraTheme` dengan `MaterialTheme.colorScheme` terang) sampai masing-masing layar diredesain:
  - Tab/hub & layar pemilik turunan: `OwnerTransaksiScreen`, `OwnerKeuanganScreen`, `OwnerStokScreen`, daftar/form/detail produk (`OwnerDaftarProdukScreen`, `OwnerDetailProdukScreen`, `OwnerTambahProdukScreen`), pelanggan, supplier, piutang, hutang, kas harian, pengeluaran kas, cocokkan kas, barang masuk, sesuaikan stok, penawaran, riwayat transaksi/pembelian/aktivitas, laporan bisnis, ekspor/impor data, manajemen user, sesi aktif, `OwnerProfileDetailScreen`, `SyncCenterScreen`, `OwnerOnboardingScreen`.
  - Layar kasir & POS: `TerminalGateScreen`, `CashierPosScreen`, `CashierPaymentScreen`, `CashierMenuScreen`, `CashierSyncScreen`, `CashierTransactionHistoryScreen`, `CashierReceivableScreen`, `QuickPinLockOverlay`.
  - Layar auth & pengaturan belum di-redesign: `ResetPinScreen`, `ForceChangePasswordScreen`, `TenantSelectionScreen`, `AccountSuspendedScreen`, `SharedSettingsScreen`, `SharedProfileScreen`, `SharedEditProfileScreen`, `CredentialChangeModal`.

## Lupa Kata Sandi (Redesain)

- [SEDANG] Backend: endpoint periksa kode reset (token sekali pakai) agar langkah 2 memvalidasi kode langsung.

## Profil Dagara (Redesain)

- [SEDANG] Backend: ubah email pemilik sendiri (dengan kode verifikasi ke email baru/lama).
- [SEDANG] Backend: kasir ubah profil sendiri (endpoint `auth/me` atau pembaruan nama/nama pengguna oleh kasir).
- [SEDANG] Backend: foto profil pengguna (unggah/ambil/hapus foto dan field `photoUrl` di `/api/v1/auth/me`).
- [SEDANG] Backend: kebijakan kata sandi `"huruf + angka"` di validasi server (saat ini baru diperiksa di klien).

## Beranda Pemilik (Redesain)

- [SEDANG] Mode gelap tab pemilik lain: `Beranda`, sidebar pemilik, dan halaman `Pengaturan` sudah mengikuti mode gelap sistem memakai token spesifikasi; tab `Transaksi`, `Keuangan`, `Stok`, dan layar turunan pemilik lainnya tetap terang sampai masing-masing diredesain.
- [SEDANG] Backend: `/api/v1/reports/dashboard` dan `/api/v1/reports/sales` belum menyediakan total kas masuk yang benar-benar diterima (pembayaran tunai/transfer/QRIS + pembayaran piutang semua metode), serta `/api/v1/reports/dashboard` belum menyertakan nominal kas masuk sesi kas terbuka (`openSessionsCashIn`); kolom `Kas masuk` di kartu `Penjualan bersih` menampilkan `"—"` agar tidak memakai `totalBilled`.
- [RENDAH] Halaman khusus `"Lihat semua notifikasi"` belum tersedia; dropdown notifikasi saat ini menyembunyikan tautan footer tersebut.

## Kategori & Satuan (Redesain)

- [SEDANG] Backend: `details` terstruktur pada `409 RESOURCE_IN_USE` (mis. `{ "transactions": n, "conversions": n }`)
  supaya dialog "masih dipakai" bisa menyebut penyebab selain produk (jumlah produk sudah dari `productCount`, dan
  Android tidak memanggil DELETE bila `productCount > 0`), dan pada `409 DUPLICATE_NAME`
  (mis. `{ "field": "name" | "symbol" }`) supaya galat satuan ditempel di kolom yang benar. Saat ini Android menebak
  kolom dari daftar lokal (perbandingan tanpa beda huruf besar/kecil); bila daftar lokal tidak memuat pemicunya,
  tampil pesan umum "Nama atau singkatan ini sudah dipakai satuan lain." lalu daftar dimuat ulang.
- [SELESAI] Panjang nama kategori, nama satuan, dan singkatan dihitung per karakter di server dan di Android
  (`feat/tinjauan-terima`).

## Stok & Sesuaikan stok (Redesain)

Temuan kontrak dan kode `dagara-be` saat P3a dan P3b (`feat/redesign-produk-p3`, `feat/redesign-produk-p3b`). Android tidak menunggu perbaikannya.

- [SEDANG] Backend: Koreksi dan Rusak masih diterima tanpa alasan. OpenAPI memang menunda kewajiban minimal 3 karakter sampai
  semua perangkat memakai aplikasi yang mewajibkannya. Aplikasi sudah mewajibkannya sejak P3b. Setelah P3b terpasang di semua perangkat: naikkan `minSupportedVersion`, lalu aktifkan di server.
- [RENDAH] Backend: catatan penyesuaian dibatasi 500 dengan `len()` (byte) di `ValidateAdjustmentNotes`, sedangkan OpenAPI
  menulis `maxLength: 500` (karakter). Teks dengan huruf non-ASCII bisa ditolak walau belum 500 karakter.
- [SEDANG] Backend: `VALIDATION_ERROR` pada penyesuaian stok tidak membawa `details.field` (koreksi harga beli sudah), jadi
  Android tidak bisa menempelkan galat di kolom yang salah.
- [RENDAH] OpenAPI: daftar 409 `POST /inventory/stock/opname` memuat `OPENING_BALANCE_EXISTS` yang tidak pernah dikirim endpoint itu.

## Label harga (Redesain)

Temuan saat P4 (`feat/redesign-produk-p4`), tidak diubah di sana.

- [SELESAI] Kasir: barcode yang tidak cocok bisa memasukkan **produk lain** ke keranjang (`fix/barcode-kasir`).
  - Penyebab: bila tidak ada SKU yang sama persis, `onScanBarcode` mengambil hasil pencarian server yang **pertama**, padahal
    server mencocokkan sebagian nama atau SKU.
  - Sekarang: hanya SKU yang sama persis milik satu produk aktif yang masuk (`BarcodeProductLookup.kt`). Selain itu tampil
    "Barcode … tidak ditemukan", atau alasannya bila produknya nonaktif, stoknya habis, atau server tidak menjawab.
- [RENDAH] Pemindai kamera kasir: bila dua barcode terlihat sekaligus di gambar, yang dipakai adalah yang pertama dilaporkan ML Kit,
  bukan yang paling tengah (`BarcodeCameraPreview.kt`). Barangnya selalu sesuai salah satu barcode itu.
- [RENDAH] Pindai di Barang Masuk, Sesuaikan Stok, dan Hitung stok hanya memeriksa halaman pertama hasil pencarian dan tidak mengenali
  UPC-A 12 angka sebagai EAN-13 berawalan nol. Tidak pernah memilih barang yang salah, tetapi bisa menjawab "tidak ditemukan" untuk
  SKU pendek yang ada. Kasir sudah memakai `BarcodeProductLookup`; bisa dipakai bersama.
- [RENDAH] `CategoryLocalDataSource` dan `UnitLocalDataSource` (beserta fungsi baca di `CategoryDao`/`UnitDao`) tidak dipakai layar mana
  pun. Tabelnya tetap diisi sinkron katalog. Putuskan: dipakai untuk pilihan saat offline, atau dihapus.

## Daftar lengkap & pembayaran belum pasti (`fix/piutang-lengkap`)

Daftar lain yang masih berhenti sebelum data terakhir, dan sisa temuan saat memperbaiki piutang. Tidak diubah di sana.

- [SEDANG] Pelanggan: filter Umum/Kontraktor dan jumlahnya hanya menghitung halaman yang sudah termuat (`OwnerPelangganScreen`), jadi
  daftar bisa tampak kosong padahal halaman berikutnya berisi. Perlu filter kategori di `GET /customers`; server belum punya.
- [SEDANG] Pilih pelanggan di kasir (`CustomerSelectionController`) hanya memuat 50 pelanggan pertama. Yang lain tetap ditemukan lewat
  pencarian, karena pencariannya ke server. Perlu muat halaman berikutnya saat digulir.
- [SEDANG] Tab Pembayaran di Piutang dan Hutang, serta Kas harian, berhenti di 1.000 baris (`MAX_AUTO_PAGES`). Ada catatannya di layar,
  tetapi totalnya hanya dari baris yang termuat. Perlu total per filter dari server.
- [SEDANG] Backend: `GET /receivables/summary/customers` tidak punya `search`, `sort`, maupun total menurut filter. Akibatnya aplikasi harus
  memuat semua pelanggan dulu sebelum bisa mencari nama atau menghitung hasil filter.
- [SELESAI] (`fix/rupiah-bulat`) Cicilan tunai yang belum pasti lalu diperiksa saat shift lain sudah dibuka tetap dicatat di shift yang
  menerima uangnya. Bila shift itu sudah ditutup lebih dari 48 jam, kasir memilih mencatatnya di shift terbuka atau tidak mencatatnya.
- [SELESAI] (`fix/wajib-sebelum-uji-coba`) Kiriman yang lebih tua dari ingatan server (30 hari) diputuskan lewat riwayat, tidak lagi dijawab "tidak tersimpan".
- [RENDAH] Daftar Piutang dan Hutang digambar sebagai satu bagian `LazyColumn`, dan pemilih pelanggan di Tagih WhatsApp digambar sekaligus.
  Terasa berat bila pelanggannya ratusan.
- [RENDAH] `DetailNotaPembelianViewModel` mencari hutang nota di 50 baris pertama, hanya untuk server lama yang tidak mengirim id hutangnya.
- [SELESAI] (`feat/pengaturan-ringkas`) Kode mati: `OwnerKeuanganScreen.kt` (`OwnerKeuanganRoute`).

## Piutang kasir & batalkan pembayaran (`feat/redesign-kasir-k4b`)

- [SELESAI] Batalkan pembayaran hutang supplier memakai kiriman yang disimpan di HP, jadi bertahan setelah aplikasi mati
  (`feat/redesign-kasir-k5`).
- [SEDANG] Backend: selama shift penerima masih terbuka, `POST /receivable-payments/{id}/reversal` tanpa `cashSessionId` selalu mengambil dari laci
  itu. Jadi "Bukan dari laci" hanya bisa ditawarkan setelah shiftnya ditutup.
- [RENDAH] Backend: `receivableRemaining` di `GET /receivable-payments/{id}/receipt` hanya sisa nota yang dibayar, bukan seluruh piutang
  pelanggan. Tidak dijelaskan di OpenAPI; aplikasi menghitung sisa pelanggan dari `GET /receivables`.
- [RENDAH] Printer yang lewat layanan cetak Android tidak bisa mencetak kertas struk, jadi bukti bayar kasir keluar sebagai halaman A5.
- [RENDAH] `WhatsAppReceiptHelper.buildWhatsAppReceiptText` dan `ReceivableRepository.createReceivablePayment` (bayar satu nota) hanya dipakai test.

## Branch kecil setelah K5: pembaruan database tidak pernah menghapus data

- [SELESAI] (`fix/wajib-sebelum-uji-coba`) Tidak ada jalur yang mengosongkan database. Versi 15 menjadi awal, setiap kenaikan wajib punya `Migration`. Bila
  migrasi gagal, versinya turun, atau berkasnya rusak, aplikasi berhenti dan menawarkan salinan data. Isi salinan dan cara
  memulihkannya di `docs/PENYELAMATAN_DATA.md`.

## Kunci layar, notifikasi, dan kalkulator kasir (`feat/redesign-kasir-k5`)

- [SELESAI] Keputusan pemilik (27 Desember 2026): isi aplikasi di daftar aplikasi terakhir tidak disembunyikan.
- [SELESAI] Cabang kasir di `PinScreen` dihapus (`feat/redesign-kasir-k5b`).
- [RENDAH] Kode mati: `ui/payables/SupplierDebtDetailViewModel.kt` hanya dipakai test dan masih memakai kunci di memori.
- [RENDAH] `CLAUDE.md` menulis PIN 4–6 angka, sedangkan server mewajibkan PIN baru tepat 6 angka dan menolak yang mudah ditebak. PIN lama
  4–5 angka tetap bisa membuka kunci.

## Penawaran, Pelanggan, dan pembersihan kasir (`feat/redesign-kasir-k5b`)

- [SEDANG] Backend: `POST /sales/quotations` belum menerima kunci pencegah ganda. Aplikasi mencegah ketuk dua kali dan tidak mengirim ulang
  sendiri; setelah jawaban hilang kasir diminta memeriksa daftar Penawaran dulu.
- [SELESAI di aplikasi] (`fix/wajib-sebelum-uji-coba`) Piutang 0 dari jawaban `PATCH /customers/{id}` dan mengaktifkan pelanggan tidak lagi disimpan. Backend-nya
  sudah diperbaiki juga.
- [SELESAI] (`fix/wajib-sebelum-uji-coba`) Isian jumlah "1.500" dibaca 1.500 di seluruh aplikasi, dan artinya ditulis di bawah kolom (`NumberInput`).
- [RENDAH] Backend: ringkasan penawaran tidak membawa jumlah barang, dan daftarnya tidak bisa diurutkan di server. Untuk "Terlama" dan
  "Nilai terbesar" aplikasi memuat semua halaman dulu.
- [RENDAH] Backend: `VALIDATION_ERROR` pelanggan tidak membawa `details`, jadi pesan tidak bisa ditempel ke kolomnya.
- [RENDAH] Penawaran pemilik masih menulis "Jadi Transaksi" dan "menu POS"; menyusul saat layar pemilik diredesain (A1-b).

## Wajib sebelum uji coba (`fix/wajib-sebelum-uji-coba`)

Backend, kontrak terkecil yang diusulkan:

- [SELESAI di backend] `PATCH /customers/{id}` dan `PATCH /customers/{id}/activate` mengirim `outstandingAmount` yang dihitung, sama dengan `GET /customers/{id}`.
  Bentuk jawabannya tidak berubah.
- [SELESAI di backend dan aplikasi] `POST /receivable-payments` dan `/receivable-payments/batch` menerima `cashSessionId` opsional (kasir, `method: CASH`): shift yang
  menerima uangnya. Kunci kiriman tetap dicari lebih dulu. Shift itu masih terbuka: sama seperti sekarang. Sudah ditutup: cicilan menyusul ke
  shift itu dan kas seharusnya dihitung ulang, sama dengan kas masuk susulan di `sync_cash_entry.go`. Bukan shift kasir itu atau tidak
  ada: `409 CASH_SESSION_NOT_FOUND`. Tanpa isian ini perilakunya tidak berubah, dan sidik isi kiriman lama tidak boleh ikut berubah.
  Aplikasi menyimpan `cashSessionId` bersama kiriman pertama dan mengirimnya lagi saat "Periksa lagi". Lewat 48 jam setelah ditutup,
  server menjawab `409 CASH_SESSION_CLOSED_TOO_LONG`.
- [SELESAI di backend dan aplikasi] Kunci kiriman yang sudah dilupakan (lewat 30 hari) lalu bentrok dengan `*_tenant_idempotency_unique`
  dijawab `409 IDEMPOTENCY_KEY_REUSED`. Aplikasi berhenti mengirim dan memberi tombol ke riwayatnya.

Aplikasi:

- [RENDAH] Kolom rupiah yang hanya menerima angka (bayar piutang/hutang, kas harian, batas kredit, ongkos surat jalan) menolak tempelan yang
  tidak terbaca tanpa menuliskan alasannya. Angkanya tidak pernah salah, isiannya hanya tidak berubah.
- [RENDAH] Keranjang yang sedang diisi dan belum diparkir ikut terhapus saat pindah usaha.
- [RENDAH] Pemilik hanya melihat catatan belum pasti di HP yang sedang dipakainya. Yang ada di HP kasir tidak pernah sampai ke server.
- [RENDAH] Nama akun di pemberitahuan baru tercatat setelah akun itu masuk memakai versi ini. Sebelumnya ditulis "akun lain".
- [RENDAH] Kode mati: `openPayment` di `SupplierDebtViewModel` dan `SupplierDebtDetailViewModel`, beserta lingkup `supplier-pay:payable:`.

## Rupiah bulat (`fix/rupiah-bulat`)

Keputusan pemilik:

- Total yang akan dibulatkan menjadi Rp 0 ditagih nilai aslinya.
- HPP rata-rata tetap rupiah bulat.
- [DITUNDA] "Selisih nota" pada barang masuk: total nota pemasok bisa berbeda beberapa rupiah dari jumlah kali harga satuan. Contoh:
  110 × Rp 50.909 = Rp 5.599.990, sedangkan notanya Rp 5.600.000. Butuh isian total nota atau baris selisih di server (B-004).

Backend, kontrak yang diusulkan. Bentuk permintaan dan jawaban tidak berubah:

- [SELESAI di backend, dirilis berdekatan dengan aplikasi] `ComputeCashRounding` (`internal/pricing/rounding.go`): bila `rounded == 0` dan
  `totalBeforeRounding > 0`, jawab `roundingAmount = 0` dan `total = totalBeforeRounding`. Berlaku untuk preview, checkout, dan sync.
  Selama salah satu sisi masih memakai rumus lama, nota tunai offline yang sangat kecil (misalnya Rp 200 dengan pembulatan 500) masuk
  tinjauan pemilik dengan `OFFLINE_TAX_CONFLICT` (`clientRoundingAmount` berbeda dengan `serverRoundingAmount`). Nota online selalu
  mengikuti jawaban server. Contoh hasilnya di `CashRoundingTest`, contoh keranjang acak di `app/src/test/resources/harga/`.
- [SELESAI di backend] Diskon `FIXED_AMOUNT` berpecahan ditolak `VALIDATION_ERROR`: diskon nota dan barang (`computeManualDiscount`) serta diskon
  katalog (`NormalizeCatalogDiscount`). Aplikasi sudah tidak mengirimnya.
- [SELESAI di backend] Isi satuan kedua lebih dari 2 angka di belakang koma ditolak di `POST` dan `PUT /inventory/products`, dan impor CSV,
  begitu juga isi yang tidak lebih dari 1. Produk lama tetap bisa disimpan selama isinya tidak diubah.

## PIN setiap aplikasi dibuka (`fix/pin-berulang`)

- [SELESAI] PIN diminta setiap aplikasi dibuka dari awal (masuk akun, ditutup, HP menyala ulang, pembaruan) untuk pemilik dan kasir, juga
  saat kunci otomatis "Mati". Yang dipulihkan Android setelah dimatikan di tengah WhatsApp, kamera, atau cetak mengikuti batas waktu.
- [SEDANG] Backend Go: login dan `/auth/me` tidak memberi tahu apakah pemilik sudah punya PIN. Aplikasi hanya bisa bertanya "Belum punya
  PIN?" selama PIN belum pernah diterima di HP itu. Usul: kolom `hasPin`.
- [RENDAH] Sidik jari pemilik tidak bisa dinyalakan saat kunci otomatis "Mati", padahal PIN kini tetap diminta setiap aplikasi dibuka.
- [RENDAH] Kunci otomatis "Mati": aplikasi yang lama di belakang lalu dimatikan Android sendiri tetap terbuka tanpa PIN, karena tidak ada
  batas waktu yang bisa dipakai.

## Muat ganda saat membuka halaman (`fix/muat-ganda`)

Ditunda ke fase terpisah karena menyangkut kas, versi stok, dan hasil pembayaran:

- [SEDANG] `KasShiftRoute` (`app/src/main/java/id/dagara/app/ui/kasir/shift/KasShiftRoute.kt`): `KasShiftViewModel.init` dan `LifecycleEventEffect(ON_RESUME)` dapat memuat ulang shift aktif dan catatan aktivitas kas dua kali saat dibuka. Ditunda karena menyangkut kas/shift kasir.
- [SEDANG] `SesuaikanStokRoute` (`app/src/main/java/id/dagara/app/ui/produk/sesuaikan/SesuaikanStokRoute.kt`): `SesuaikanStokViewModel.init` dan `OnScreenResumed(viewModel::refresh)` dapat memuat posisi stok dua kali saat dibuka dengan `productId`. Ditunda karena menyangkut versi stok dan deteksi perubahan stok saat mengisi.
- [SEDANG] `HutangDetailRoute` (`app/src/main/java/id/dagara/app/ui/hutang/HutangDetailRoute.kt`): `HutangDetailViewModel.init`, `OnScreenResumed(viewModel::refreshOnResume)`, dan `viewModel.load()` di `LaunchedEffect(pendingFeedback)` dapat memicu pemuatan ganda saat dibuka maupun saat kembali setelah bayar. Ditunda karena menyangkut hasil pembayaran.
- [RENDAH] `KasirJualRoute` & `KeranjangRoute` (`CheckoutViewModel.refreshCashSessionOnResume`): pengecekan shift aktif dan sinkronisasi terminal dapat terpanggil lagi pada `ON_RESUME` pertama. Tidak disentuh karena berbagi `CheckoutViewModel` dengan alur pembayaran dan sinkronisasi offline.

## Halaman PIN (`feat/redesign-pin-v2`, `fix/pin-kembali`)

- [TINGGI] Setelah PIN benar, aplikasi masuk ke halaman lalu kembali ke halaman PIN. **Penyebab aslinya BELUM terbukti.** Setelah
  redesain PIN, bug ini tidak muncul lagi di HP (dilaporkan 30 Desember 2026), jadi tidak ada rekaman kejadiannya. Rekaman hari itu hanya
  memuat penguncian yang benar, dan HP tidak dinyalakan ulang selama direkam.
  - `fix/pin-kembali` menutup lima kelemahan yang terbukti lewat test, bukan lewat kejadian di HP: catatan aktivitas yang gagal
    disimpan setelah HP menyala ulang, pemeriksaan kunci yang terlambat selesai (dua arah), tanda terkunci kasir yang tertinggal, crash saat
    gagal menyimpan, serta sentuhan di dialog dan lembar dan ketikan yang tidak dihitung sebagai aktivitas. Belum tentu salah satunya penyebabnya.
  - Bila muncul lagi: pakai versi debug, catat jamnya, lalu baca `adb logcat -s KunciAplikasi SessionPinState PinUnlock`. Setiap
    penguncian menulis satu baris alasan (`LockReason`). Bila tidak ada baris baru, layarnya tidak terkunci dan hanya terlihat sekejap.
  - `KasirLockHost.kt` membuat ulang jendela kunci kasir 250 ms setelah kehilangan fokus, misalnya saat panel notifikasi ditarik. Sesinya
    tidak berubah dan isian PIN tetap ada; sengaja tidak diubah.
- [INFO] Layar kosong sepulang dari aplikasi lain sampai disentuh (HP Xiaomi, Android 12): diperbaiki di `fix/pin-kembali`. Penyebabnya
  MIUI tidak menjadwalkan frame yang dipesan sebelum jendela punya permukaan (`persist.sys.disable_bganimate`), jadi penutup kunci yang
  sudah dilepas tidak tergambar ulang. Sudah ada sebelum redesain PIN; terbukti di HP dengan versi `dea05d4d`.
  `ui/components/window/FrameAfterReturn.kt` memesan satu frame lagi, dan `FrameAfterReturnTest` meniru penjadwal MIUI.
- [RENDAH] Sentuhan di menu kecil (`DropdownMenu`, `Popup`) tidak dihitung sebagai aktivitas. Ketukan yang membuka menunya dihitung.
- [SEDANG] Hitungan PIN salah online dan offline terpisah: server dan HP masing-masing menghitung sendiri, jadi jatah percobaan orang yang
  berpindah online dan offline lebih banyak. Perlu keputusan bersama backend.
- [RENDAH] Keluar akun menghapus hitungan salah yang tersimpan di HP. Hitungan di server tetap berjalan.
- [RENDAH] `AuthViewModel` menyimpan hitung mundur pemilik di memori tanpa membedakan akun.
- [RENDAH] PIN lama 4–5 angka tidak bisa lagi dimasukkan di layar kunci kasir karena tombol "Buka" dihapus. Kasirnya memakai Lupa PIN.

## Pop up notif dan bahasa mudah (`feat/popup-notif`)

- [TINGGI] Backend Go: kesalahan per baris impor CSV (`/api/v1/inventory/imports/products/*` dan `/api/v1/imports/*`) hanya berisi nomor baris,
  SKU atau pengenal, dan teks dari server, tanpa kode. Aplikasi terpaksa menampilkan teks itu apa adanya. Usul: `code` per baris (dan
  `field` bila ada), supaya aplikasi memilih kalimatnya sendiri. **Wajib sebelum toko mengimpor barang.**
- [INFO] "PIN terkunci" cukup pesan di layar kunci, tanpa pop up (keputusan pemilik, 30 Desember 2026).

## Batas stok saat offline (`fix/stok-offline`)

- [TINGGI] Pengaturan "Jual saat stok habis" untuk pemilik: dilarang, ditanya dulu, atau boleh. **Sebelum rilis Play Store.** Sekarang
  selalu dilarang. Aturan di HP sudah di satu tempat (`ui/checkout/StockLimit.kt`), tetapi server juga perlu menerima pilihannya karena
  penjualan online yang melebihi stok ditolak server.
- [INFO] Backend tidak punya tanda "stok barang ini tidak dicatat". Barang tanpa baris stok dijawab 0 dan ditolak saat dijual online,
  sedangkan saat offline HP membolehkannya dan server memasukkannya ke "Perlu ditinjau".

## Pengaturan ringkas (`feat/pengaturan-ringkas`)

- [SEDANG] Cetak NPWP di faktur untuk toko yang memungut PPN. Isian NPWP disembunyikan dari Pajak dan Panduan memulai karena belum tercetak
  di mana pun. Nilai yang tersimpan di server tetap ada dan dikirim kembali apa adanya (`V1StoreSettingsRepository`). Isiannya
  ditampilkan lagi bersama fitur ini.
- [INFO] Masa berlaku PIN offline dan batas waktu persetujuan tidak lagi bisa diubah dari aplikasi. Nilai di server tetap berlaku.
- [RENDAH] Layar "HP ini belum terdaftar" menyuruh kasir menyebutkan nomor perangkat ke pemilik, tetapi halaman HP kasir hanya bisa
  mendaftarkan HP yang sedang dipegang. Usul: isian nomor perangkat di halaman HP kasir.
- [RENDAH] Setiap kali menu Pengaturan pemilik dibuka, nilainya diminta lewat sampai delapan permintaan kecil. Bila terasa berat, minta satu
  ringkasan dari server.

## Pengaturan tiga kelompok (`feat/pengaturan-tiga-kelompok`)

- [SEDANG] Baris "Pembaruan aplikasi" dengan tombol Cek di Bantuan & info belum ditampilkan karena pemeriksaannya belum berfungsi.
  `AppConfigChecker` hanya memblokir versi di bawah `minSupportedVersion` dan tidak membandingkan `latestVersion`. Di server,
  `APP_LATEST_VERSION_DAGARA` kosong secara bawaan, dan belum ada alamat untuk mengunduh versi baru. Yang diperlukan: server mengisi versi
  terbaru setiap rilis, tempat mengunduhnya (Play Store), lalu perbandingan versi di aplikasi.
- [RENDAH] "Perlu ditinjau" di halaman Sinkronisasi hanya tampil bila ada yang menunggu, jadi keputusan yang sudah lewat tidak bisa dibuka saat
  tidak ada yang menunggu.
- [RENDAH] Isi halaman Karyawan masih menyebut "pengguna" ("Tambah pengguna", "Cari pengguna").
