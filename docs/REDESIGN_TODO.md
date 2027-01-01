# Daftar kerja redesign per area

Semua temuan review UX/SaaS (`docs/review/REVIEW-UX-SAAS.md`, lokal) dikelompokkan per **area redesign**, supaya
tiap layar cukup dibongkar sekali. Saat mengerjakan satu area, selesaikan semua item area itu (lihat
"Aturan redesign" di `CLAUDE.md`) dan pakai istilah dari `docs/ISTILAH.md`.

- Path relatif terhadap `app/src/main/java/id/dagara/app/` kecuali disebut lain.
- ID mengikuti review: A = arsitektur menu, B = kelengkapan SaaS, C = kasir, D = tampilan, E = kode.
  Satu ID boleh muncul di lebih dari satu area bila bagiannya berbeda; tiap bagian ditulis sekali saja.
- Prioritas: **🔴 P0** = harus beres sebelum uji coba ke toko (Januari), **P1** = dikerjakan bersama redesign
  area ini, **P2** = setelah uji coba.
- Temuan dibaca dari kode; yang bertanda *(cek di perangkat)* perlu dipastikan saat uji manual.
- Centang `[x]` bila selesai, tulis branch/commit di belakangnya.

## Ringkasan P0

Tidak ada item P0 yang tersisa di daftar ini. Selesai: A8 (keputusan pemilik, 27 Desember 2026); A5 (`feat/redesign-kasir-k1`); B11 (`feat/redesign-kasir-k2b`); C1 (`feat/redesign-kasir-k2`); B9-a (`feat/redesign-profil`); A9-a, B1, B2, B5 (`feat/rapikan-pengaturan`).

Urutan pengerjaan yang disarankan: P0 dulu sebagai perbaikan kecil, lalu (a)+(i) bersamaan, (a) shift & riwayat,
(b), (d), (e), (f), (c), (g). (h) bisa kapan saja sebelum uji coba.

---

## (a) Alur kasir: POS → keranjang → bayar → selesai, shift, dan riwayat kasir

Layar: `ui/checkout/` (POS, keranjang, pembayaran), `ui/cashier/session/`, `ui/cashier/transactions/`,
`ui/cashier/sync/`, `ui/dashboard/cashier/`, `ui/terminal/`, `ui/checkout/components/QuickPinLockOverlay.kt`.

- [x] **🔴 P0 · C1 — Penjualan tunai di HP butuh ±8 ketukan.** Dok "Bayar" membuka Keranjang (deskripsi
  aksesibilitas "Lanjut ke Keranjang"); setelah bayar kasir dibawa ke Detail Struk versi pemilik (berisi tombol
  batalkan/refund); cetak selalu manual.
  Path: `ui/checkout/CashierPosScreen.kt:824-866`, `navigation/CheckoutNavGraph.kt:252-258`,
  `ui/cashier/transactions/CashierReceiptDetailScreen.kt`.
  Saran: dok "Bayar" langsung ke Pembayaran (keranjang dibuka dengan mengetuk ringkasan item); layar **Selesai**
  khusus kasir dengan kembalian besar, Cetak struk, Kirim lewat WhatsApp, tombol utama "Penjualan baru". Target
  4 ketukan di HP. Tablet tetap dari panel keranjang.
  Sebagian di `feat/redesign-kasir-k1`: Bayar di Kasir langsung ke Pembayaran (tunai uang pas 4 → 3 ketukan). Selesai di `feat/redesign-kasir-k2`: lembar
  "Pembayaran berhasil" di atas halaman Kasir dengan kembalian besar, cetak, WhatsApp, faktur, surat jalan, dan "Transaksi baru".
- [x] **🔴 P0 · B11 — "Cetak struk otomatis" tidak berpengaruh.** `autoPrintReceipt` hanya disimpan, checkout
  tidak membacanya.
  Path: `ui/settings/SharedSettingsScreen.kt:2306`, `ui/settings/SettingsViewModel.kt:86,301`,
  `data/local/database/LocalAppSettingsDataSource.kt:38,134,164`, event `CheckoutEvent.NavigateToReceipt`
  di `ui/checkout/CheckoutRoute.kt:158-161`.
  Saran: cetak otomatis saat transaksi sukses bila setelan aktif dan printer terpasang; tampilkan status printer
  dan "Coba cetak lagi" di layar Selesai. Unit test. Bila belum sempat, sembunyikan setelan.
  Setelannya DISEMBUNYIKAN di `feat/rapikan-pengaturan` (nilai tersimpan `autoPrintReceipt` tidak dihapus). Dibuat
  berfungsi di fase kasir K2, dan **bawaannya nanti harus mati** (sekarang `true` di `LocalAppSettingsDataSource`).
  Selesai di `feat/redesign-kasir-k2b`: setelannya tampil lagi di Perangkat & printer dengan bawaan mati (kunci baru
  `device_auto_print_sale`, nilai lama tidak dibaca). Satu nota tercetak otomatis paling banyak sekali.
- [x] **🔴 P0 · B5 — Lembar "Detail Terminal Kasir" berisi status palsu**: "Online · Sinkronisasi Berjalan",
  "ONLINE · Tersambung Cloud Server", "Terminal Android POS (Online)", "(Shift Aktif)", "v1.0.0 (Build 1)".
  Path: `ui/dashboard/cashier/CashierDashboardShell.kt:1560-1760`; dipakai di
  `ui/dashboard/cashier/CashierMenuScreen.kt:272`, `ui/dashboard/cashier/CashierOwnerScreenHost.kt:225`.
  Saran: ikat ke `OfflineStatus`, status shift, nomor perangkat, dan `BuildConfig.VERSION_NAME/VERSION_CODE`
  (data sama dengan halaman Tentang Dagara, area h). Bila belum, hapus baris yang tidak nyata.
  Selesai di `feat/rapikan-pengaturan`: lembar palsu dihapus; versi, nomor perangkat, dan status kirim yang nyata ada di Bantuan & dukungan.
- [x] **🔴 P0 · A5 — Pendaftaran perangkat kasir terlewati.** Kasir mendarat langsung di `cashier/pos`;
  `TerminalGateRoute` hanya ada di route `dashboard`. Error `TERMINAL_NOT_REGISTERED` baru muncul saat bayar.
  *(cek di perangkat)*
  Path: `navigation/AppRoutes.kt` (`resolveLandingRoute`), `navigation/DashboardNavGraph.kt:154-160`,
  `ui/terminal/TerminalGateScreen.kt`, `ui/checkout/CheckoutErrorMapping.kt:26`.
  Saran: gerbang perangkat sebelum POS (landing kasir atau `checkoutGraph`) memakai status perangkat lokal;
  keputusan tetap dari `error.code`. Test navigasi.
  Selesai di `feat/redesign-kasir-k1`: `TerminalGate` membungkus Kasir; perangkat yang pernah terdaftar tetap masuk saat offline.
- [x] **🔴 P0 · A9-a — Pesan error mengarah ke menu yang tidak ada** ("Pengaturan Perangkat"; menu bernama
  "Perangkat & printer") dan memakai "Owner".
  Path: `ui/checkout/CheckoutErrorMapping.kt:27,33`, `data/remote/UserFacingErrorMapper.kt:106`,
  `data/sync/SyncErrorClassifier.kt:169-177`, `ui/cashier/sync/CashierSyncErrorFormatter.kt:88`,
  `ui/terminal/TerminalGateScreen.kt:82`, `ui/settings/TerminalRegistrationCard.kt:356`,
  `ui/onboarding/OwnerOnboardingScreen.kt:809`, `ui/checkout/components/CashierPaymentComponents.kt:1557`.
  Saran: ganti teks sesuai `docs/ISTILAH.md` ("Perangkat & printer", "pemilik", "Nomor perangkat"). Hanya teks;
  pemetaan `error.code` tidak berubah. Sesuaikan test yang memeriksa teks.
  Selesai di `feat/rapikan-pengaturan`: pesannya memakai "Perangkat kasir", "Perangkat & printer", dan "pemilik". Sisa kata
  "terminal" di Panduan memulai dibereskan saat layar itu diredesign.
- [x] P1 · C2 — Scan barcode diam saja bila shift belum dibuka.
  Path: `ui/checkout/CashierPosScreen.kt:238-239`. Saran: pesan "Buka shift dulu" saat scan tanpa shift.
  Selesai di `feat/redesign-kasir-k1`.
- [x] P1 · C7 — Status printer baru diketahui saat cetak gagal.
  Path: chip printer di `ui/dashboard/cashier/CashierDashboardShell.kt:643`. Saran: status printer dan
  "Coba cetak lagi" di layar Selesai (gabung dengan B11).
  Sebagian di `feat/redesign-kasir-k1`: tanda printer belum dipasang di header Kasir dan sidebar. Sisanya K2.
  Selesai di `feat/redesign-kasir-k2b`: status cetak dan "Cetak ulang" di Pembayaran berhasil; ikon printer di header Kasir
  dan titik di Pengaturan juga menyala bila printer gagal saat terakhir dipakai.
- [ ] P1 · B12 / C6 — Dua implementasi kunci layar: kasir memakai `QuickPinLockOverlay` gaya lama, pemilik
  memakai route `pin`; pemilik selalu kembali ke Beranda setelah buka kunci (BACKLOG).
  Path: `ui/checkout/components/QuickPinLockOverlay.kt`, `ui/dashboard/cashier/CashierDashboardShell.kt:175-275`,
  `navigation/AppNavGraph.kt:268-282`, `ui/auth/PinScreen.kt`.
  Saran: satu layar kunci (komponen PinScreen) sebagai overlay di atas back stack untuk kedua peran.
  Bagian kasir selesai di `feat/redesign-kasir-k5`: satu layar kunci (`ui/kasir/kunci/`) di atas semua halaman kasir, jadi setelah
  dibuka kasir kembali ke tempat terakhir; `QuickPinLockOverlay` dihapus. Kunci kedua peran bertahan setelah aplikasi ditutup paksa.
  Cabang kasir di `PinScreen` dihapus di `feat/redesign-kasir-k5b`. Sisa: pemilik masih memakai route `pin` dan kembali ke Beranda.
  Tampilan kedua peran disatukan di `feat/redesign-pin-v2`: `ui/auth/pin/PinPage` dipakai `PinScreen` (pemilik) dan `KasirLockScreen`.
- [x] P1 · C5-a — POS pindah ke tata letak tablet baru di 720dp; spesifikasi 600dp.
  Path: `ui/checkout/CashierPosScreen.kt:250`. Saran: pakai WindowSizeClass Dagara dari area (i).
  Selesai di `feat/redesign-kasir-k1b`: keranjang menetap di kanan mulai 600dp.
- [x] P1 · A4-a — Halaman "Sinkron Data" kasir terpisah dari "Sinkronisasi" pemilik.
  Path: `ui/cashier/sync/CashierSyncScreen.kt`, `ui/dashboard/cashier/CashierMenuScreen.kt:309`.
  Saran: kasir memakai halaman Sinkronisasi yang sama dengan pemilik (area c), difilter data milik kasir.
  Selesai di `feat/rapikan-pengaturan`: satu `ui/sync/SyncPage.kt` untuk kedua peran.
- [ ] P1 · A9-b — Istilah kasir: "Kas" → "Shift", "POS" → "Jual", "Void" → "Batalkan", "Kas Harian & Shift",
  "Sinkron Data", "Terminal Kasir", kapital tidak konsisten.
  Path: `ui/dashboard/cashier/CashierDashboardShell.kt:414-420,985-988,1201-1243`,
  `ui/cashier/session/components/`, `ui/cashier/transactions/TransactionActionDialogs.kt`.
  Sebagian di `feat/redesign-kasir-k1`: Kasir, sidebar, "Tahan transaksi", dan "Transaksi diparkir"; di `feat/redesign-kasir-k1b`:
  Keranjang, diskon, dan pelanggan; di `feat/redesign-kasir-k2`: Pembayaran dan
  "Pembayaran berhasil"; di `feat/redesign-kasir-k3`: baris kas di Rincian, slip, dan WhatsApp. Halaman Kas shift selesai di
  `feat/redesign-kasir-k3b`; Riwayat, Detail struk, Batalkan, dan Refund kasir di `feat/redesign-kasir-k4`; Piutang,
  Bayar piutang, dan bukti bayar kasir di `feat/redesign-kasir-k4b`. Sisa: lembar batalkan dan refund
  milik pemilik (`ui/cashier/transactions/TransactionActionDialogs.kt`, "Void transaksi?" dan "Full refund?"), sengaja belum diubah.
  Pengaturan, Bantuan & tentang, Kunci layar, Notifikasi, dan Kalkulator bahan kasir di `feat/redesign-kasir-k5`; Penawaran dan
  Pelanggan kasir di `feat/redesign-kasir-k5b`.
- [x] P1 · E7-a — Komponen offline siap pakai belum dipasang: `CatalogDiscountOfflineBadge`,
  `CachedCreditLimitInfoRow`, `UnsyncedCustomerBadge`.
  Path: `ui/components/offline/OfflineStatusComponents.kt`. Saran: pasang di item keranjang dan pemilih
  pelanggan POS (panduan di `docs/BACKLOG.md` bagian B3).
  Sebagian di `feat/redesign-kasir-k1b`: "diskon toko" di kartu barang dan "Belum terkirim" di pemilih pelanggan. Batas
  kredit tersimpan beserta waktu datanya di `feat/redesign-kasir-k2` (Tempo dan DP). Selesai di `feat/redesign-kasir-k5b`: halaman
  Pelanggan kasir menandai "Belum terkirim" dan menulis waktu datanya saat offline. Lencana lama tersisa untuk layar pemilik (E7-e).
- [ ] P1 · E3/E4-a — File gemuk di area ini (pecah saat disentuh):
  - `ui/checkout/CheckoutViewModel.kt` (3.240): `CartController`, `CustomerSelectionController`,
    `PaymentController`, `CashSessionGate`, `OnlineCheckoutSubmitter`/`OfflineCheckoutSubmitter`,
    `QuotationController`, `HeldCartController`.
    `CatalogController`, `CustomerSelectionController`, dan `HeldCartController` selesai di `feat/redesign-kasir-k1`;
    `CartController`, `QuotationController`, dan `DiscountApprovalController` di `feat/redesign-kasir-k1b`;
    `PaymentController`, `DeliveryController`, dan pengirim online/offline di `feat/redesign-kasir-k2`;
    buka dan tutup shift pindah ke `data/cash` dan `ui/kasir/shift/` di `feat/redesign-kasir-k3b`
    (1.038 baris di `feat/redesign-kasir-k5b`).
  - ~~`ui/cashier/transactions/CashierTransactionHistoryViewModel.kt` (2.289)~~ dipecah dan dihapus di `feat/redesign-kasir-k4`,
    digantikan `ui/kasir/riwayat/`, `ui/kasir/detail/`, `ui/transaksi/detail/DetailStrukViewModel.kt`, `ReversalController.kt`, dan
    `data/transactions/`.
  - ~~`ui/checkout/components/CashierPaymentComponents.kt` (1.843)~~ dihapus di `feat/redesign-kasir-k2`, digantikan
    `ui/kasir/bayar/` dan `ui/kasir/berhasil/`.
  - ~~`ui/dashboard/cashier/CashierDashboardShell.kt` (1.815)~~ dan ~~`ui/checkout/CashierPosScreen.kt`~~ dihapus di
    `feat/redesign-kasir-k1`, digantikan `ui/kasir/shell/` dan `ui/kasir/jual/`.
  - ~~`ui/salestransactions/AdminReceiptDetailScreen.kt` (2.540)~~ sudah digantikan `ui/transaksi/detail/`, dipakai kasir dan pemilik.
  - `ui/dashboard/owner/OwnerDetailStrukComponents.kt` (1.607): bagian struk, aksi, dialog batalkan/refund.
  - ~~`ui/salestransactions/DeliveryOrderComponents.kt` (1.653): pratinjau surat jalan vs formatter cetak.~~ *(dihapus di `feat/redesign-transaksi-t3`, digantikan paket `ui/transaksi/dokumen/`, `ui/transaksi/faktur/`, dan `ui/transaksi/suratjalan/`)*
- [x] P2 · E2-a — Nama `Admin*` di detail struk: `ui/salestransactions/AdminReceiptDetailScreen.kt`
  → nama fitur saat dipindah ke paket `kasir/` atau `transaksi/`. Selesai di `feat/redesign-kasir-k4`
  (`AdminTransactionHistoryViewModel` yang tersisa juga dihapus).

## (b) Tab Transaksi, Keuangan, Stok pemilik

Layar: `ui/dashboard/owner/OwnerTransaksi*`, `OwnerKeuangan*`, `OwnerStok*`, riwayat penjualan & pembelian,
kas harian, cocokkan kas, pengeluaran kas, barang masuk, penawaran.

- [x] P1 · Halaman Stok jadi **Produk** sesuai `docs/design/produk/` (`feat/redesign-produk`): nama di judul, tab bawah,
  sidebar; header Beranda, ringkasan 2 sel yang bisa diketuk (Perlu restok → Kartu stok tersaring
  `admin/reports/stock?lowStock=true`), grup Katalog & Kontrol stok, lembar Kategori & satuan, FAB bundar 56; kode Stok
  lama (`OwnerStok*`) dihapus. Kode baru di paket `ui/produk/`.
- [x] P1 · Produk lanjutan (ditunda dari `feat/redesign-produk`): strip Offline/Online menyatu dengan status bar
  dan tombol bundar sinkron di semua halaman pemilik & kasir (`feat/status-offline-sinkron`, `ui/statussinkron/`);
  angka ringkasan Produk diperbarui otomatis setelah sinkron berhasil (`feat/status-offline-sinkron`).
  *Sisa:* ~~Kategori & Satuan masih dua halaman terpisah (belum halaman bertab).~~ Selesai di
  `feat/redesign-kategori-satuan` (lihat bagian f).
- [ ] P1 · D4 — Hero hijau lama masih dipakai ketiga tab dan Menu kasir; pindah tab dari Beranda terasa
  seperti aplikasi lain. *Stok/Produk selesai di `feat/redesign-produk`; Transaksi selesai di `feat/redesign-transaksi-t1`; Menu kasir menjadi Pengaturan di `feat/redesign-kasir-k5` (`ui/kasir/pengaturan/`); tersisa Keuangan.*
  Path: `ui/dashboard/owner/GreenCollapsingHeader.kt` (2.027), `OwnerTransaksiScreen.kt`,
  `OwnerKeuanganScreen.kt`, `OwnerStokScreen.kt`.
  Saran: header & kartu gaya Beranda; setelah tidak ada pemakai, hapus `GreenCollapsingHeader.kt`
  (termasuk `OwnerDarkStatusBarIcons` yang tak terpakai).
- [ ] P1 · A1-b — Penawaran pindah ke tab Transaksi (dari Pengaturan).
  Path: `ui/dashboard/owner/OwnerTransaksiScreen.kt`, `ui/dashboard/owner/OwnerPenawaranScreen.kt` (1.512),
  `ui/dashboard/owner/OwnerSettingsScreen.kt:160-170`.
  Saran: kartu "Penawaran (RAB)" di tab Transaksi; pecah `OwnerPenawaranScreen.kt` (daftar dan detail).
  Kasir punya halaman sendiri di `feat/redesign-kasir-k5b` (`ui/kasir/penawaran/`), jadi layar ini tinggal milik pemilik.
- [x] P1 · B4 — Pemilik tidak melihat status offline di tab; hanya toast saat berubah dan badge di Pengaturan.
  *Selesai di `feat/status-offline-sinkron`:* strip Offline/Online di status bar semua halaman (pemilik & kasir)
  menggantikan toast koneksi, titik status header hijau, chip jaringan kasir, dan indikator offline lama.
- [x] P1 · Pop up notif — satu pemberitahuan untuk seluruh aplikasi, pemilik dan kasir.
  *Selesai di `feat/popup-notif`:* toast, snackbar, banner status, dan notifikasi akar lama dihapus; berhasil/tertahan/info
  lewat pop up, kegagalan menetap di halaman, dan semua pesan memakai bahasa sehari-hari.
- [ ] P1 · A6 — Sisa tab Menu: `DashboardNavDestination.MENU`, `AdminDestination.MoreHub` → `null` untuk pemilik
  (handler tidak melakukan apa-apa), route `backoffice/more` hanya redirect.
  Path: `ui/dashboard/owner/OwnerDashboardModels.kt:32-38`, `navigation/AppNavGraph.kt:456`,
  `navigation/DashboardNavGraph.kt:211-218`, contoh handler `ui/dashboard/owner/OwnerDetailNotaPembelianScreen.kt:268`.
  Saran: hapus saat layar pemakainya diredesign (P2 bila tersisa setelah area ini).
- [ ] P1 · E7-b — Parameter tak terpakai `onNewTransactionClick` (`ui/dashboard/owner/OwnerDashboardScreen.kt:97`).
- [x] P1 · Dokumen transaksi (profil usaha dokumen, lembar WhatsApp, faktur penjualan A5, dan surat jalan A5/thermal/WhatsApp) selesai di `feat/redesign-transaksi-t3`: utilitas PDF A5 bersama (`ui/transaksi/dokumen/`), faktur A5 fungsi gambar tunggal (`ui/transaksi/faktur/`), surat jalan baru dengan ongkos kirim opsional di bagian Armada (`ui/transaksi/suratjalan/`), dan `androidTest` `PdfDocument` + `PdfRenderer` asli. Kode lama `DeliveryOrderScreen`, `DeliveryOrderComponents`, `DeliveryOrderPrintAdapter`, dan `WhatsAppReceiptDialog` dihapus; `WhatsAppReceiptComponents` (`WhatsAppGreen`/`WhatsAppReceiptHelper`) dan `printTransactionReceiptPdf`/`TransactionReceiptPrintAdapter` tetap disimpan karena masih dipakai `ShiftSettlementDialog` dan `CetakStrukPreviewDialog`.
- [x] P1 · **Barang masuk (T2)** sesuai `docs/design/transaksi/` (`feat/redesign-transaksi-t2`): form catat, nota batal di
  daftar (`includeVoided`) dan detail, Batalkan pembelian, Catat ulang, dan "Catat yang benar dulu" di `ui/transaksi/`.
  Simpan dan batal memakai kunci idempotensi dengan "Periksa lagi"; kiriman yang belum pasti terpisah per usaha dan pengguna.
  Layar lama (`OwnerBarangMasuk*`, `ui/incominggoods`) dan "Buat nomor" dihapus.
- [ ] P1 · E3-b — File gemuk:
  - [x] `ui/salestransactions/TransactionHistoryContent.kt` (2.120): dihapus bersama layar lama T1 Transaksi (`feat/redesign-transaksi-t1`).
  - [x] `ui/dashboard/owner/OwnerDashboardComponents.kt` (1.778 → 1.270): bilah navigasi ke `OwnerNavigationBars.kt`,
    pemilih periode ke `OwnerSelectorComponents.kt` (`feat/redesign-produk`). Kartu & grafik bisa dipisah lagi nanti.
  - `ui/dashboard/owner/OwnerSecondaryTemplateComponents.kt` (1.852): bagian yang masih berguna jadi
    `ui/designsystem` (area i), sisanya hapus bersama hero hijau.
  - [x] ~~`ui/cash/CashReconciliationViewModel.kt`~~: buka, tutup, kas keluar, dan hitungan kas pindah ke `data/cash` di
    `feat/redesign-kasir-k3`; sisanya dihapus di `feat/redesign-kasir-k3b`, digantikan `ui/kasir/shift/`.
- [ ] P1 · A9-c — Istilah tab: "Rekonsiliasi", "Kas Harian", "HPP", "Total nilai aset (HPP)" → sesuai ISTILAH.
  *"Total nilai aset (HPP)" sudah hilang dari halaman Produk (`feat/redesign-produk`); Barang masuk memakai "Harga beli (HPP)" (`feat/redesign-transaksi-t2`); tersisa Transaksi/Keuangan. Layar "Rekonsiliasi" lama yang tidak bisa dibuka dihapus di `feat/redesign-kasir-k3`, dan layar kasirnya di `feat/redesign-kasir-k3b`.*
- [ ] P2 · E2-b — Nama `Admin*`: `AdminTransactionHistoryScreen/ViewModel`, ~~`AdminCashReconciliationScreen`~~ (dihapus di `feat/redesign-kasir-k3`),
  ~~`AdminIncomingGoodsScreen`~~ (dihapus di `feat/redesign-transaksi-t2`) → nama fitur; hapus cabang non-pemilik yang tak terjangkau (BACKLOG).

## (c) Halaman Pengaturan, laci, dan halaman turunannya

Layar: `ui/dashboard/owner/OwnerSettingsScreen.kt`, `OwnerSidebar.kt`, `ui/settings/` (identitas toko,
tampilan struk, perangkat & printer, profil), pengguna & akses (`ui/users/`, `OwnerUser*`, `OwnerTambahUser*`,
`OwnerDetailUser*`), sesi login aktif (`ui/security/`), Sinkronisasi (`ui/sync/`, `OwnerSyncReview*`).

- [x] **🔴 P0 · B9-a — Dialog "Keluar semua perangkat" gaya lama** (KawanSans, warna lama) padahal dibuka dari
  Pengaturan baru; tidak sesuai spesifikasi jendela konfirmasi (lebar 340, sudut 20, isi 24, tombol 48).
  Path: `navigation/AppNavGraph.kt:380-420` (`feat/redesign-profil`).
  Saran: pakai pola konfirmasi spesifikasi beranda dan token Dagara (gelap & terang). Bila `DagaraConfirmDialog`
  (area i) belum ada, buat di sini sebagai komponen pertama.
- [x] P1 · A1-a / A2 — Pelanggan & Supplier di Pengaturan; laci HP hampir kosong.
  Path: `ui/dashboard/owner/OwnerSettingsScreen.kt:137-171`, `ui/dashboard/owner/OwnerSidebar.kt:141-235`.
  Saran: grup **Kelola** (Pelanggan, Supplier) di laci, tambah "Bantuan & dukungan" (area h) di laci.
  Perlu persetujuan pemilik desain karena membalik putaran 12 spesifikasi beranda.
  Selesai di `feat/rapikan-pengaturan`: Pelanggan, Supplier, dan Penawaran di laci (HP) dan sidebar (tablet).
- [x] P1 · A3 — Pengelompokan Pengaturan: Riwayat aktivitas di "Akun", Ekspor di "Aplikasi".
  Path: `ui/dashboard/owner/OwnerSettingsScreen.kt:214-292`.
  Saran: Toko (Identitas, Struk, Pengguna & akses, Perangkat & printer, Riwayat aktivitas) · Data
  (Sinkronisasi, Ekspor, Impor) · Akun (Profil, Kata sandi & PIN, Sesi login aktif, Keluar semua perangkat) ·
  Aplikasi (Bantuan & dukungan, Tentang Dagara, Server dev).
  Selesai di `feat/rapikan-pengaturan`: susunan akhir Toko · Karyawan & perangkat · Data · Akun · Bantuan · Tindakan berbahaya.
  Disusun ulang di `feat/pengaturan-ringkas`: Toko · Penjualan · Struk & printer · Karyawan · Akun & keamanan · Data & bantuan, dengan
  nilai sekarang di tiap baris. Menu kasir menjadi satu daftar tanpa kelompok.
  Sejak `feat/pengaturan-tiga-kelompok` kedua menu memakai Operasional · Akun · Aplikasi, dengan Keluar di baris terakhir.
  Menu pemilik kemudian dipisah per fitur: Toko · Pembayaran · Struk & printer · Karyawan · Akun · Aplikasi; menu kasir tetap tiga kelompok.
  Identitas toko menjadi daftar (Logo, Profil toko, Lainnya) yang diubah per baris; logo hanya diatur di sana.
- [x] P1 · A4-b — Empat pintu urusan sinkron (Sinkronisasi, Perlu ditinjau, Sinkron Data kasir, aksi toast).
  Path: `ui/sync/SyncCenterScreen.kt` (1.720), `ui/dashboard/owner/OwnerSyncReviewScreen.kt`,
  `ui/cashier/sync/CashierSyncScreen.kt`.
  Saran: satu halaman **Sinkronisasi** dengan tab "Belum terkirim" dan "Perlu ditinjau", difilter per peran;
  pecah `SyncCenterScreen.kt` sekalian.
  Selesai di `feat/rapikan-pengaturan`: `SyncCenterScreen` dan halaman sinkron kasir diganti satu halaman. "Perlu ditinjau" sengaja
  tetap halaman sendiri di sebelah Sinkronisasi (keputusan pemilik), dengan tautan dari halaman Sinkronisasi.
  Halaman "Perlu ditinjau" (daftar, filter, rincian, konfirmasi) diredesain di `feat/tinjauan-terima` mengikuti pola
  Keuangan dan Transaksi, pindah ke `ui/syncreviews/`. Tidak ada desain acuannya di docs/design.
- [x] P1 · A10 — Panduan memulai hanya dari banner Beranda.
  Path: `navigation/DashboardNavGraph.kt:100`, `ui/onboarding/OwnerOnboardingScreen.kt`.
  Saran: baris "Panduan memulai" di Pengaturan selama syarat belum lengkap.
  Selesai di `feat/rapikan-pengaturan`: baris "Panduan memulai" di Pengaturan, Bantuan. Sejak `feat/pengaturan-ringkas` ada di dalam
  halaman Bantuan.
- [x] P1 · B13 — Dua implementasi profil (pemilik vs kasir). Disatukan ke `ProfileScreen` + `EditProfileScreen` + `ProfileCredentialSheets` adaptif per peran; layar profil lama dihapus (`feat/redesign-profil`).
- [ ] P1 · E5 — `OwnerSettingsRoute` memuat data langsung di composable dengan `runCatching` (menelan
  `CancellationException`); notifikasi dihitung ulang di sini dan di Beranda.
  Path: `ui/dashboard/owner/OwnerSettingsScreen.kt:367-395`.
  Saran: `OwnerSettingsViewModel` + `runSuspendCatching`; notifikasi dari ViewModel bersama (lihat g).
  Sebagian di `feat/pengaturan-ringkas`: `OwnerSettingsViewModel` memuat isi menu dan `CancellationException` tidak ditelan lagi.
  Sisa: notifikasi masih dihitung di menu ini dan di Beranda.
- [x] P1 · E3/E4-c — File gemuk:
  - `ui/settings/SharedSettingsScreen.kt` (2.906): `StoreIdentityScreen`, `ReceiptAppearanceScreen`
    (+ `ReceiptPreview`), `DevicePrinterScreen` (printer, perangkat keras, perangkat kasir, PIN kunci).
  - `ui/settings/SettingsViewModel.kt` (1.616): `StoreSettingsViewModel`, `ReceiptSettingsViewModel`,
    `DeviceSettingsViewModel` + `TerminalRegistrationController`, `BankAccountsController`, `ReceiptMediaController`.
  Selesai di `feat/rapikan-pengaturan`: `SharedSettingsScreen` dan `SettingsViewModel` dipecah ke `ui/settings/pages/` dan satu ViewModel
  per urusan.
- [x] P1 · D3-c — Warna hardcoded: `ui/settings/SharedSettingsScreen.kt` (43), ~~`SharedProfileScreen.kt` (30)~~ (dihapus di `feat/redesign-profil`);
  token `Tb*` di `BankAccountsSection.kt`, `OwnerTerminalManagementSection.kt`, `ReceiptMediaSection.kt`,
  `StoreSettingsExtraCards.kt`, `TerminalDeviceHistoryDialog.kt`, `TerminalRegistrationCard.kt`,
  `ui/security/ActiveSessionsScreen.kt`.
  Selesai di `feat/rapikan-pengaturan`: berkas di atas dipecah atau ditulis ulang dengan token Dagara. Sisa `CredentialChangeModal.kt`.
- [ ] P2 · E2-c / E7-c — `AdminSettingsScreen.kt` cabang non-pemilik tak terjangkau (kasir tidak punya
  `BACKOFFICE`), `onSecurityLogClick = {}` (`navigation/DashboardNavGraph.kt:743`); konstanta selalu-true
  `USER_REACTIVATE_ENABLED` (`ui/dashboard/owner/OwnerDetailUserScreen.kt:93`); `ADMIN_ROLE_NAME`
  (`ui/users/EditUserViewModel.kt:278`, `ui/users/UserManagementViewModel.kt:781`); label "ADMIN"
  (`ui/dashboard/BackofficeAccountBottomSheet.kt:177,372`).
- [ ] P2 · B8-c — Sisakan tempat "Paket & tagihan" di Akun (isi butuh backend, area j).

## (d) Sisa layar masuk akun

Layar: `ui/auth/ForceChangePasswordScreen`, `ResetPinScreen`, `TenantSelectionScreen`, `AccountSuspendedScreen`
(pola dari Login, Lupa kata sandi, PIN yang sudah baru).

- [ ] P1 · D6 — Keempat layar masih gaya lama padahal satu alur dengan login/PIN baru (`ResetPinScreen` selesai di `feat/redesign-lupa-pin`; tersisa `ForceChangePasswordScreen`, `TenantSelectionScreen`, `AccountSuspendedScreen`, dan `AuthAdaptiveScaffold.kt`).
  Path: `ui/auth/` (layar di atas), `ui/auth/AuthAdaptiveScaffold.kt` (footer versi dengan warna hardcoded,
  baris 121-123).
  Saran: pakai kepala halaman, kolom, tombol, panel merek tablet, dan mode gelap dari spesifikasi login.
- [ ] P1 · E3/E4-d — File gemuk:
  - [x] `ui/auth/PinScreen.kt` (2.194 → 861): pecah ke `PinKeypad`, `PinUserChip`, `PinLockedView`, `PinIcons`,
    preview ke file sendiri (`feat/redesign-pin-mode-gelap`). Tinggal 184 baris di `feat/redesign-pin-v2`: isinya pindah ke
    `ui/auth/pin/`, dan komponen PIN lama dihapus. Tampilan Lupa PIN disamakan (`PinRecoveryLayout`).
  - `ui/auth/AuthViewModel.kt` (1.437, `ForgotPinViewModel` dipisah di `feat/redesign-lupa-pin`; tersisa `LoginViewModel`, `ForgotPasswordViewModel`, `TenantSwitchViewModel`,
    `LogoutController`).
- [x] P1 · A9-d — Teks "Owner" di alur auth (mis. lupa sandi kasir, pesan peran tidak didukung) → "pemilik" (`feat/redesign-lupa-pin`).

## (e) Pelanggan/Piutang, Supplier/Hutang

Layar: `OwnerPelanggan*`, `OwnerDetailPelanggan*`, `OwnerTambahPelanggan*`, `OwnerPiutangPelanggan*`,
`OwnerDetailPiutang*`, `OwnerPembayaranPiutang*`, `OwnerSaldoAwalPiutang*`, `OwnerPenyesuaianPiutang*`,
`OwnerSupplier*`, `OwnerDetailSupplier*`, `OwnerTambahSupplier*`, `OwnerHutangSupplier*`, `OwnerDetailHutang*`,
`OwnerSaldoAwalHutang*`, `OwnerPenyesuaianHutang*`; logika di `ui/customers`, `ui/receivables`,
`ui/receivablepayments`, `ui/suppliers`, `ui/payables`.

- [ ] P1 · A1-c — Pastikan halaman Pelanggan/Supplier mendukung pintu masuk baru dari laci (Kelola) dan tab
  Keuangan (Piutang/Hutang) tanpa daftar ganda. Tambah pelanggan maksimal 3 ketukan.
- [x] P1 · E3-e — `ui/dashboard/owner/OwnerPembayaranPiutangScreen.kt` (1.578): dihapus & digantikan paket `ui/piutang/` (`feat/redesign-keuangan-k2`).
- [x] P1 · R-3, R-19, R-20, R-21 — Piutang kasir: bukti bayar di kertas struk, shift diperiksa sebelum mengisi, pesan Tagih cepat dari nota
  yang baru dimuat, dan pembatalan pembayaran dengan kunci yang disimpan di HP. Alur bayar lama di `ReceivableViewModel` dan
  `ReceivablePaymentValidation.kt` dihapus (`feat/redesign-kasir-k4b`).
- [ ] P1 · D3-e — Warna hardcoded & tema per fitur: ~~`ui/receivables/ReceivablePaymentDialog.kt` (30)~~,
  ~~`ReceivableCustomerDetailScreen.kt` (27)~~, ~~`ReceivablePaymentScreen.kt` (21)~~, ~~`SlidingCustomerSheetViews.kt` (20)~~,
  ~~`ui/receivables/ReceivableStyle.kt`~~ (dihapus di `feat/redesign-keuangan-k2`),
  `ui/suppliers/SupplierComponents.kt` (21), `ui/suppliers/SupplierTheme.kt`, `ui/customers/CustomerTheme.kt`,
  ~~`ui/payables/SupplierDebtStyle.kt`~~, ~~`ui/payables/SupplierDebtDetailScreen.kt` (16)~~ (dihapus di `feat/redesign-keuangan-k3`).
  Saran: hapus berkas tema per fitur, pakai token Dagara.
- [ ] P1 · E7-e — Pasang `UnsyncedCustomerBadge` di daftar/detail pelanggan dan ~~`CachedCreditLimitInfoRow` di
  detail piutang saat offline~~ (terpasang di `ui/piutang/PiutangDetailScreen.kt` pada `feat/redesign-keuangan-k2`;
  Pelanggan kasir selesai di `feat/redesign-kasir-k5b`; tersisa `UnsyncedCustomerBadge` untuk Pelanggan pemilik) (`ui/components/offline/OfflineStatusComponents.kt`).
- [ ] P1 · A9-e — Istilah: "Utang" → "Hutang" *(layar Hutang supplier/Detail/Bayar selesai di `feat/redesign-keuangan-k3`)*, "Khusus Owner untuk koreksi saldo…" → "pemilik".
- [ ] P2 · E2-e / E7-e — Ganti nama `AdminCustomerScreens.kt`, `AdminOpeningReceivableScreen.kt`,
  `AdminAdjustmentReceivableScreen.kt`, `AdminOpeningSupplierDebtScreen.kt`, `AdminAdjustmentSupplierDebtScreen.kt`;
  hapus konstanta selalu-true `CUSTOMER_REACTIVATE_ENABLED` (`ui/customers/CustomerState.kt:7`) dan
  `SUPPLIER_REACTIVATE_ENABLED` (`ui/dashboard/owner/OwnerDetailSupplierScreen.kt:88`).

## (f) Produk & stok

Layar: ~~`OwnerDaftarProduk*`, `OwnerDetailProduk*`~~ (→ `ui/produk/daftar/`, `ui/produk/detail/`), ~~`OwnerTambahProduk*`~~ (→ `ui/produk/form/`),
~~`OwnerEditHarga*`, `OwnerHargaProduk*`, `OwnerRiwayatHarga*`~~ (→ `ui/produk/harga/` dan tab Harga & margin),
~~`OwnerKategoriProduk*`, `OwnerSatuanProduk*`~~ (→ `ui/kategorisatuan/`), ~~`OwnerKartuStok*`, `OwnerMutasiStok*`~~ (→ `ui/produk/stok/`,
`ui/produk/mutasi/`), ~~`OwnerSesuaikanStok*`~~ (→ `ui/produk/sesuaikan/`),
~~`OwnerBarangMasuk*`~~ (→ `ui/transaksi/barangmasuk/`), label harga; logika di `ui/products`, ~~`ui/stockopname`~~ (dihapus di `feat/redesign-produk-p3b`),
~~`ui/stockreport`~~ (dihapus di `feat/redesign-produk-p3`), ~~`ui/incominggoods`~~ (dihapus di `feat/redesign-transaksi-t2`).

- [x] P1 · Kategori & Satuan jadi satu halaman bertab **"Kategori & satuan"** sesuai `docs/design/kategori-satuan/`
  (`feat/redesign-kategori-satuan`): header putih + tab dengan pil jumlah (tab terakhir diingat), cari satu kata untuk
  kedua tab (satuan juga lewat singkatan, bagian cocok digarisbawahi), HP daftar dua baris + FAB, tablet tabel di samping
  rel/sidebar, keadaan memuat/kosong/tidak ketemu/gagal muat, lembar (HP) / dialog 440 (tablet) tambah-ubah dengan contoh
  harga dan penghitung, dialog hapus 3 kasus, toast + nyala baris baru. Route tunggal
  `admin/products/kategori-satuan?tab=` (tautan halaman lain membuka tab yang cocok); baris Produk langsung membuka
  halaman (lembar `ProdukKategoriSatuanSheet` dihapus). Halaman lama `OwnerKategoriProduk*`, `OwnerTambahKategori*`,
  `OwnerSatuanProduk*`, `OwnerTambahSatuan*`, `ProductCategory*`/`ProductUnit*` (route, ViewModel, tema) dihapus.
  Kode baru di paket `ui/kategorisatuan/`. Jumlah produk dari `productCount` server: HP "24 produk" / "Belum dipakai"
  ("kg · 18 produk"), tablet kolom "Dipakai di"; hapus yang masih dipakai langsung dialog "masih dipakai" tanpa DELETE;
  tablet tombol Tambah tetap tampil saat mencari.
  - **Sengaja memakai tampilan ini (keputusan pemilik, `feat/tinjauan-terima`).** Perubahan tampilan dari P4 dikembalikan ke
    keadaan sebelumnya (commit `d18c4c82`). Jangan ubah lagi mengikuti `docs/design/produk-dagara/`. Acuan tampilannya kode
    halaman ini dan screenshot `ks_*`. Perilaku P4 tetap ada: "Periksa lagi" saat jawaban hilang, tidak ada data ganda, dan
    yang masih dipakai tidak bisa dihapus beserta alasannya.
- [x] P1 · **Produk tahap 1** sesuai `docs/design/produk/` (`feat/redesign-produk-p1`): Beranda Produk, Daftar produk, Detail
  produk, dan Riwayat harga (lembar di Detail). Angka, filter, dan urutan dari server; data tersimpan saat offline diberi
  keterangan waktu; sakelar "Tampil di kasir"; Kartu stok/Mutasi stok, Sesuaikan stok, dan Edit harga dibuka langsung untuk
  satu produk; notifikasi restok memakai stok minimum server. Layar, ViewModel, tema, dan dialog label massal lama dihapus.
- [x] P1 · **Produk tahap 2a** sesuai `docs/design/produk-dagara/` (`feat/redesign-produk-p2`): tab "Semua produk | Harga &
  margin" di Daftar produk (baris "Harga & margin" di Beranda Produk dihapus) dan Edit harga dengan satu
  `PUT /inventory/products/{id}/pricing`. Cacat lama tertutup: harga beli tersimpan, diskon bisa diubah dan dihapus
  (`null` benar-benar terkirim), grosir ikut dalam simpan yang sama. Layar harga lama, halaman Riwayat harga lama, dan
  route `admin/products/price-history/{productId}` dihapus; `admin/price-management` membuka tab Harga & margin.
- [x] P1 · **Produk tahap 2b** (`feat/redesign-produk-p2b`): Tambah produk dan Edit produk di `ui/produk/form/`. Form lama
  dihapus; tujuan tiap field dan aksinya ada di `docs/archive/FORM_PRODUK_LAMA_KE_BARU.md`.
  - Grosir ada di Tambah produk; stok awal di kartu Stok (tanggal hari ini, catatan "Stok awal"); tombol "Buat SKU"
    dihapus (server memberi `PRD-…`); harga di Edit produk tetap bisa diubah, dan bila bentrok dengan grosir simpan
    ditahan lalu diarahkan ke Edit harga; "Tampil di kasir" ikut tombol Simpan.
  - Timeout saat Tambah produk: isian terkunci sampai status dipastikan, supaya mengubah nama lalu menyimpan tidak membuat
    produk ganda. Berlaku juga setelah aplikasi ditutup sistem dan dibuka lagi.
  - `PUT /products` menganggap diskon, satuan kedua, atau harga kontraktor yang tidak dikirim sebagai dihapus. Edit produk
    selalu mengirim nilai yang ada. Uji: ganti nama saja, semua field lain, grosir, dan harga beli tetap.
  - Harga beli awal tercatat satu kali di riwayat, tidak dobel dari produk dan stok awal.
  - Kolom SKU menerima alat pemindai; Enter tidak menekan Simpan.
- [x] P1 · **Produk tahap 3a** (`feat/redesign-produk-p3`): halaman Stok (tab Kartu stok dan Opname) di `ui/produk/stok/` dan
  Mutasi stok di `ui/produk/mutasi/`. Saringan, urutan, ringkasan, dan jumlah dari server. Beranda Produk punya satu baris
  "Stok"; Detail produk punya tombol "Barang masuk". Layar Kartu stok dan Mutasi lama dihapus; tempat baru tiap field dan
  aksinya ada di `docs/archive/STOK_LAMA_KE_BARU.md`.
  - Form Sesuaikan stok lama membuka produk dan outlet yang diminta, tidak lagi jatuh ke produk pertama.
  - Daftar mutasi yang bergeser saat ada mutasi baru dimuat ulang, jadi tidak ada yang ganda atau terlewat (diuji 120, 310,
    dan 450 mutasi).
  - Memilih outlet tertentu tidak lagi menimpa stok katalog kasir di perangkat.
- [x] P1 · **Produk tahap 3b** (`feat/redesign-produk-p3b`): form Sesuaikan stok baru di `ui/produk/sesuaikan/`. Layar lama,
  `ui/stockopname/`, dan fungsi stok di `InventoryRepository` yang tidak punya pemanggil dihapus; tempat baru tiap field ada
  di `docs/archive/STOK_LAMA_KE_BARU.md`.
  - Stok berubah selagi mengisi: isian tetap ada, tidak ada kirim ulang otomatis, dan mutasi yang terjadi disebutkan.
  - "Belum pasti tersimpan" tidak menahan barang lain dan tetap terlihat di form, halaman Stok, dan pusat sinkron.
  - Hanya kasir yang bisa punya penjualan offline, dan sinkron hanya mengirim milik akun yang sedang masuk. Bila penjualan itu
    milik akun lain, form menjelaskan untuk masuk sebagai kasirnya di HP itu.
  - Penjualan belum terkirim di perangkat ini, untuk Opname dan Koreksi: tombol utama "Sinkronkan dulu". Menyimpan tanpa
    sinkron hanya lewat konfirmasi yang menjelaskan akibatnya: stok 9, terjual offline 2, dihitung 7, setelah sinkron
    menjadi 5. Untuk Rusak cukup peringatan.
  - Kirim ulang aman, sudah diperiksa di kode `dagara-be`: jawaban `POST /inventory/stock/opname` dan baris
    `GET /inventory/stock/adjustments` memuat `expectedVersion`, jumlah sebelum dan sesudah, jenis, pembuat, dan waktu;
    opname berselisih 0 juga menaikkan versi. Versi diperiksa saat baris stok terkunci, jadi kiriman kedua dengan versi yang
    sama ditolak. Saldo awal tidak membawa versi, tetapi hanya bisa sekali per produk dan outlet.
  - Koreksi dan Rusak mewajibkan alasan minimal 3 huruf di aplikasi; server baru akan mewajibkannya nanti (lihat BACKLOG).
  - Retur ke supplier: jelaskan bahwa stok berkurang, tetapi hutang ke supplier tidak ikut berkurang.
  - Contoh Rusak di teks bantuan dan test: stok awal 20, masuk 10, pecah 2, sisa 28, lalu pembelian dibatalkan, sisa 18.
    Jangan memakai contoh tanpa stok awal (masuk 10, pecah 2, sisa 8): pembatalan yang menarik 10 ditolak karena stok kurang.
  - Sudah disetujui: peringatan jumlah tidak wajar, konfirmasi bila stok berubah selagi mengisi, harga beli boleh kosong
    kecuali Saldo awal, isian dengan satuan kedua, kembali ke daftar setelah simpan, dan "Simpan dan hitung berikutnya".
- [x] P1 · **Produk tahap 4** (`feat/redesign-produk-p4`): lembar Cetak label dan halaman Label massal di `ui/produk/label/`,
  serta Kategori & satuan mengikuti desain terbaru. Layar dan pembuat label lama dihapus; tempat baru tiap field ada di
  `docs/archive/LABEL_LAMA_KE_BARU.md`.
  - Harga di label sama dengan harga satu barang di kasir (pajak dan diskon ikut), selalu dengan satuannya. Harga beli tidak
    pernah tampil di label atau pratinjau.
  - Barcode EAN-13 hanya untuk SKU 13 angka dengan angka pemeriksa benar; selain itu Code 128 yang terbaca persis SKU.
  - Cetak per label: ada kemajuan, bisa dihentikan, dan sisanya bisa dilanjutkan selama 24 jam. Antrean terpisah per usaha dan
    pengguna, dan dihapus saat keluar akun. Data yang berubah sejak terputus diberitahukan dan sisanya memakai data terbaru.
  - Label dicetak sebagai gambar; "Pakai cara teks" untuk printer yang tidak mendukung gambar, tanpa kehilangan antrean.
  - Kategori & satuan: ~~tujuh perbedaan desain diikuti~~ dibatalkan di `feat/tinjauan-terima`, halaman ini sengaja memakai
    tampilan sebelum P4 (lihat catatan di butir "Kategori & satuan" di atas).
  - Jawaban simpan atau hapus yang hilang diperiksa dari daftar dulu, baru boleh dikirim lagi. Berlaku juga untuk "Tambah baru"
    di formulir produk.
- [x] P1 · E3-f — File gemuk: ~~`ui/dashboard/owner/OwnerSesuaikanStokScreen.kt` (1.838)~~ dihapus di `feat/redesign-produk-p3b`; ~~`OwnerKartuStokScreen.kt`
  (1.661)~~ dihapus di `feat/redesign-produk-p3`.
- [x] P1 · D3-f — Tema per fitur & warna hardcoded: ~~`ui/products/ProductTheme.kt`~~ (dihapus di `feat/redesign-produk-p1`), ~~`ProductCategoryTheme.kt`~~,
  ~~`ProductUnitTheme.kt`~~ (dihapus di `feat/redesign-kategori-satuan`), ~~`ui/stockopname/StockOpnameStyle.kt`~~ (dihapus di `feat/redesign-produk-p3b`),
  ~~`ui/products/components/BatchPriceTagDialog.kt` (17)~~ (dihapus di `feat/redesign-produk-p1`).
- [x] P1 · A9-f — Istilah: aksi "Stok opname" → "Sesuaikan stok" (jenis mutasi tetap "Opname"), harga beli per satuan
  "HPP" → "Harga beli (HPP)", "Restok" → "Barang masuk" (status "Perlu restok" tetap). *Selesai di Beranda, Daftar, Detail,
  Riwayat harga, dan Kartu stok (`feat/redesign-produk-p1`); layar harga selesai (`feat/redesign-produk-p2`); form produk selesai (`feat/redesign-produk-p2b`); Stok dan Mutasi stok selesai
  (`feat/redesign-produk-p3`); form Sesuaikan stok selesai (`feat/redesign-produk-p3b`).*
- [x] P2 · E2-f — ~~`ui/pricemanagement/AdminPriceManagementScreen.kt` → nama fitur~~ (dihapus di `feat/redesign-produk-p2`); `ProductFormRoute`
  dihapus di `feat/redesign-produk-p2b` (BACKLOG; `ProductListRoute`/`ProductDetailRoute` dihapus di `feat/redesign-produk-p1`).

## (g) Laporan, riwayat aktivitas, ekspor/impor, notifikasi

Layar: `OwnerLaporanBisnis*`, `OwnerLaporan*`, `OwnerRiwayatAktivitas*`, `OwnerDataExport*`,
`OwnerDataImportScreen`, `OwnerFullDataExportSection`, `OwnerNotificationDropdown`, `OwnerNotifications`;
logika di `ui/reports`, `ui/audit`, `ui/export`, `ui/csvimport`.

- [ ] P2 · B6 — Notifikasi hanya dropdown; belum ada halaman "Lihat semua notifikasi"; dihitung di dua tempat.
  Path: `ui/dashboard/owner/OwnerSettingsScreen.kt:367-395`, `ui/dashboard/owner/OwnerNotifications.kt`,
  `OwnerNotificationDropdown.kt`.
  Saran: `OwnerNotificationsViewModel` bersama + halaman Notifikasi (riwayat dari server: area j).
- [ ] P1 · A9-g — Istilah: "Audit log", "Log operasional" → "Riwayat aktivitas"; "Report" → "Laporan".
- [ ] P2 · E2-g — Ganti nama `AdminReportsScreen/Route/ViewModel`, `AdminOperationalAuditRoute/ViewModel`.
- [ ] P2 · E3-g — Pantau `OwnerLaporanBisnisComponents.kt` (1.402), `OwnerRiwayatAktivitasScreen.kt` (1.364),
  `OwnerLaporanBisnisScreen.kt` (1.256); pecah bila melewati 1.500 saat disentuh.

## (h) Halaman baru: Bantuan & Tentang aplikasi

- [x] **🔴 P0 · B1 — Tidak ada Bantuan / kontak dukungan.**
  Saran: halaman "Bantuan & dukungan" (tautan WhatsApp/telepon dukungan, FAQ singkat) dari Pengaturan › Aplikasi,
  laci pemilik, dan Menu kasir. Tanpa backend; nomor dukungan dari konfigurasi build, bukan hardcoded di layar.
  Selesai di `feat/rapikan-pengaturan`: info yang bisa disalin; kontak dari konfigurasi build, tombol tidak tampil bila kosong. FAQ belum ada.
- [x] **🔴 P0 · B2 — Tidak ada "Tentang Dagara" / versi untuk pemilik; kasir melihat versi palsu.**
  Path: versi hanya di `ui/auth/AuthAdaptiveScaffold.kt:123`; versi palsu di
  `ui/dashboard/cashier/CashierDashboardShell.kt:1713-1733` (diperbaiki bersama B5, area a).
  Saran: halaman "Tentang Dagara": versi (`BuildConfig.VERSION_NAME`/`VERSION_CODE`), ID perangkat, nomor
  perangkat kasir, nama usaha.
  Selesai di `feat/rapikan-pengaturan`: versi di Tentang Dagara; nomor perangkat dan kode usaha di Bantuan & dukungan.
- [ ] P1 · B3 — Kebijakan privasi & Syarat belum ada (disebut di spesifikasi daftar).
  Saran: dua tautan di halaman Tentang Dagara ke halaman web statis (bukan API).

## (i) Fondasi tema dan komponen bersama

Dikerjakan bersamaan dengan area (a) supaya layar berikutnya tinggal merakit.

- [ ] P1 · D1 — Huruf global masih KawanSans; Plus Jakarta Sans hanya dipakai 3 file, KawanSans dirujuk 27 file.
  Path: `ui/theme/Type.kt:46` (`AppFont = KawanSans`), `res/font/kawansans_*.ttf`.
  Saran: `AppFont = PlusJakartaSans`, hapus rujukan langsung KawanSans, lalu hapus font KawanSans; perbarui
  screenshot Roborazzi.
- [ ] P1 · D2 — `MaterialTheme.colorScheme` selalu terang (`darkTheme = false`) sedangkan `LocalDagaraColors`
  ikut mode gelap sistem; background Material `#F8FAFC` ≠ Kertas `#F4F1EA`, `Ink #14201B` ≠ teks `#12382B`.
  Path: `ui/theme/Theme.kt:18-95`, `ui/theme/Color.kt`.
  Saran: bangun `lightColorScheme`/`darkColorScheme` dari `DagaraColorTokens`, `darkTheme = isSystemInDarkTheme()`;
  layar yang belum diredesign dikunci terang secara eksplisit sampai gilirannya.
- [ ] P1 · D3 — 1.117 literal `Color(0x…)` di 116 file; token lama `Tb*` (mis. `TbGreen #256B57`) di 25 file;
  palet ganda `ui/dashboard/DashboardPalette.kt`, `ui/theme/NotificationTheme.kt`, token login/owner lama di
  `ui/theme/Color.kt`.
  Saran: aturan "nol warna baru" (lihat CLAUDE.md); hapus token lama setelah pemakainya habis. Pertimbangkan
  pemeriksaan grep/lint di CI.
- [ ] P1 · D5 / B9-b — Komponen ganda: 27 top bar/header, 27 badge/chip/pill, 14 kolom isian, 11 tombol,
  10 dialog konfirmasi, 9 empty state, 19 filter modal/sheet, 24 toast/banner. `AppEmptyState` dipakai 2 file,
  `AppErrorState` 3 file, `AlertDialog` mentah 33 file.
  Path: `ui/components/` (`AppFeedbackComponents.kt`, `AppModalComponents.kt`, `TBTopAppBar.kt`,
  `TbPagination.kt`, `TbMobileListControls.kt`, `notifications/`).
  Saran: paket `ui/designsystem/`: `DagaraTopBar`, `DagaraButton` (utama/kedua/bahaya), `DagaraTextField`
  (+ uang, PIN), `DagaraCard`, `DagaraListRow` (dari Pengaturan), `DagaraStatusDot`/`StatusLabel`,
  `DagaraConfirmDialog`, `DagaraEmptyState`/`ErrorState`/`Loading`, `DagaraFilterSheet`, satu `Toast`.
- [ ] P1 · C5 — Breakpoint tersebar: 520, 600, 700, 720, 760, 768, 840, 900, 1000; 26 konstanta `*_BREAKPOINT`
  (23 bernilai 840).
  Path: `ui/components/AdaptiveLayout.kt` dan konstanta di layar.
  Saran: satu WindowSizeClass Dagara (HP < 600, tablet tegak 600–999, tablet mendatar ≥ 1000) sesuai spesifikasi.
- [ ] P1 · A7 — Menu memakai `AppAccessPolicy.can(role, …)` (capability bawaan peran, 67 pemanggilan), penjaga
  halaman memakai capability dari server.
  Path: `navigation/AppRouteAccessPolicy.kt`, `navigation/AppNavGraph.kt:133`, contoh menu
  `ui/dashboard/owner/OwnerSettingsScreen.kt:137-292`, `ui/settings/SharedSettingsScreen.kt:158-164`.
  Saran: satu sumber izin (`effectiveCapabilities(sessionUser)`) lewat `LocalCapabilities`; menu dan penjaga
  halaman memanggil fungsi yang sama. Unit test untuk capability server yang berbeda dari bawaan.
- [ ] P1 · E6 — Ledakan callback navigasi (±25 callback laci per route lama) vs `LocalAdminDestinationNavigator`.
  Path: `navigation/DashboardNavGraph.kt` (1.332), `navigation/InventoryNavGraph.kt` (1.105),
  `ui/dashboard/admin/AdminDashboardShell.kt` (kerangkanya sudah dihapus di `feat/redesign-kasir-k5b`; tinggal daftar tujuan).
  Saran: satu `DagaraNavigator` yang di-inject; layar hanya memanggil `navigate(Destination)`.
  Sisa dari Produk: alias route lama dan callback `onStockOpnameFormClick` di layar laci, serta nama berkas
  `OwnerCatalogComponents.kt`, dibereskan di sini.
- [ ] P1 · A9 — Istilah global: `docs/ISTILAH.md` berlaku untuk semua area; teks dipindah ke `strings.xml`
  saat layarnya diredesign.
- [ ] P1 · E1 — Paket tidak per fitur: `ui/dashboard/owner/` 119 file / 82.047 baris, ViewModel fitur yang sama
  di paket lain.
  Saran: pindahkan file per fitur saat area itu diredesign ke struktur target (`designsystem`, `auth`, `beranda`,
  `transaksi`, `keuangan`, `stok`, `kontak`, `kasir`, `pengaturan`, `onboarding`), tanpa mengubah perilaku.
- [ ] P2 · E7-i — Kode mati: ~~`ui/offline/OfflineStatusIndicator.kt`~~ (dihapus di `feat/status-offline-sinkron`),
  `BackofficeGlobalStatusBanner` (`ui/dashboard/BackofficeTopBarComponents.kt`, hanya dipakai preview),
  `StatusBannerHost` di `ui/components/notifications/StatusBanner.kt` (pemakai terakhir, shell kasir, dilepas di
  `feat/status-offline-sinkron`; tinggal banner di atas), `OwnerGreetingRow` (`ui/dashboard/owner/OwnerDashboardComponents.kt`), `ui/dashboard/RootScreenTitle.kt`,
  `ui/dashboard/DashboardPalette.kt` (sebagian), ~~`BackofficeAccountPopoverOverlay`~~, ~~`CashierShellSidebar`~~
  (dihapus di `feat/rapikan-pengaturan`), `ownerMenuParentRoute` selalu `null`
  (`navigation/BackofficeNavigationFlow.kt:58`). `AdminDashboardShell`, `CashierOwnerScreenHost`, `CameraBarcodeScannerDialog`, dan
  `PosTokens` dihapus di `feat/redesign-kasir-k5b`. `BackofficeAdaptiveShell`, `BackofficeTopBarComponents.kt`,
  `RoleHeaderComponents.kt`, `AccountSheet.kt`, dan `OwnerKeuangan*.kt` dihapus di `feat/pengaturan-ringkas`. Sisa milik pemilik tanpa pemakai:
  `GreenCollapsingHeader.kt` (sebagian), `OwnerPhoneBottomNav` (`OwnerNavigationBars.kt`),
  `ui/dashboard/offline/OfflineDashboardSection.kt`, `ui/dashboard/owner/OwnerDashboardReportCards.kt`, `ui/components/AdaptiveLayout.kt`,
  `ui/components/TBTopAppBar.kt`, `ui/components/TbMobileListControls.kt`, `ui/components/TbPagination.kt`, `ui/auth/AuthAdaptiveScaffold.kt`.
- [ ] P2 · E8 — Nama `Tb*`: komponen (`TbPagination`, `TbMobileListControls`, `TBTopAppBar`, `TbWindowWidthClass`,
  `TbLayoutInfo`, `TbAdaptiveBox`) diganti saat disatukan ke `designsystem`. `TbTerminalDatabase`
  (`data/local/database/TbTerminalDatabase.kt`, 41 rujukan) → `DagaraDatabase` hanya bersama pemindahan folder
  `app/schemas/id.dagara.app.data.local.database.TbTerminalDatabase/` dan test migrasi; file DB sudah
  `dagara_local.db`.

## (j) Butuh backend

Tidak dikerjakan di Android sebelum kontrak backend ada di `dagara-be/docs/openapi/v1.yaml`.

- [x] **🔴 P0 (keputusan) · A8 — Pemilik tidak bisa berjualan** (OWNER tanpa `POS`/`CASH_SESSION`).
  Keputusan pemilik (27 Desember 2026): pemilik BELUM bisa berjualan. Bila ikut menjaga kasir, ia memakai akun kasir. Izin peran tidak berubah.
  Path: `navigation/AppRouteAccessPolicy.kt:35-56`, `ui/dashboard/owner/OwnerTransaksiScreen.kt:253-259`,
  backend `dagara-be/internal/entity/role.go:15`.
  Saran: putuskan sebelum uji coba. Tanpa backend: tombol "Masuk sebagai kasir" (ganti pengguna lewat PIN, area a).
  Dengan backend: capability jual untuk pemilik atau peran ganda.
- [ ] P2 · B7 — Daftar mandiri pemilik: `LoginFeatureFlags.ENABLE_SELF_REGISTRATION = false`
  (`ui/auth/AuthTokens.kt:38`), tidak ada endpoint daftar di OpenAPI.
- [ ] P2 · B8 — Paket & tagihan (langganan).
- [ ] P2 · B6-j — Riwayat notifikasi dari server untuk halaman Notifikasi (opsional; versi lokal bisa duluan).
