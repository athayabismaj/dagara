# Aturan kerja — Android Dagara (satu aplikasi owner + kasir)
- Backend Go = sumber kebenaran API: /home/athayabj/Projek/dagara-be/docs/openapi/v1.yaml (HANYA BACA repo itu).
- Rencana dulu, tunggu persetujuan. Satu fase = satu branch. Commit TANPA trailer/atribusi AI. Push. JANGAN merge.
- UI sedang diredesain pemilik: JANGAN ubah tampilan kecuali yang diizinkan eksplisit di prompt fase.
- Keputusan UI/sync berdasarkan error.code & details, DILARANG menebak dari teks pesan.
- Jangan baca/commit keystore, local.properties, atau rahasia.
- Verifikasi: ./gradlew :app:lint :app:testDebugUnitTest :app:assembleDebug hijau.
- Laporan akhir: endpoint, perubahan UI, test, hasil uji manual APLIKASI, file terpanjang, temuan OpenAPI.

---

# CLAUDE.md — dagara

Aplikasi Android POS toko bangunan (repo `athayabismaj/dagara`), klien untuk backend `dagara-be`.
Bahasa UI: Indonesia. Identifier kode: Inggris.

## Stack

Kotlin · Jetpack Compose (Material 3) · Room · Retrofit + OkHttp · kotlinx.serialization ·
WorkManager · DI manual lewat `data/di/AppContainer.kt` · minSdk 26 · Roborazzi untuk screenshot test.

## Perintah

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug   # wajib lulus sebelum selesai
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`. Prosedur release ada di `docs/RELEASE.md`.

## Struktur

```
app/src/main/java/id/dagara/app/
  data/remote/      Retrofit API + DTO, NetworkInterceptors (Auth, Unauthorized, RefreshTokenAuthenticator)
  data/local/       Room (entity, dao, mapper) untuk offline
  data/repository/  jembatan remote/local → UI
  data/sync/        offline queue & sync; v1/ = V1SyncEngine, SyncOutcomeClassifier, SyncPayloads
  data/session/     SessionManager, TokenStore (terenkripsi)
  data/di/          AppContainer (DI manual)
  ui/<fitur>/       Route + Screen + ViewModel per fitur
  navigation/
docs/UI_DESIGN_RULES.md   acuan wajib untuk layar baru dan refactor UI
```

## Aturan wajib

### Backend adalah sumber kebenaran
- Harga, diskon, batas diskon kasir, kebutuhan approval, pajak, dan total final berasal dari backend
  (`/checkout/preview`, `/checkout`). Perhitungan di aplikasi hanya estimasi UX.
- Sync offline mengirim harga lokal, dan backend memvalidasinya (HTTP 409 berkode `OFFLINE_*`:
  `PRICE`/`ROUNDING`/`TAX_CONFLICT`, `OCCURRED_AT`/`OPENED_AT`/`CLOSED_AT_INVALID`). `SyncOutcomeClassifier`
  memutuskan tindakan dari status HTTP + `error.code`/`details.retryable` (bukan teks pesan). Jangan
  "memperbaiki" angka di klien agar lolos validasi.
- Menjual melebihi stok dilarang saat online maupun offline. Batas di HP hanya ditentukan `ui/checkout/StockLimit.kt` (stok terakhir di
  HP dikurangi penjualan yang belum terkirim); jangan menulis aturan stok di tempat lain. "Perlu ditinjau" tetap menangani dua HP offline
  yang menjual barang yang sama. Rincian di `docs/SINKRON_OFFLINE.md`.
- Sesi offline yang tersambung lebih lama dari `OFFLINE_MAX_SESSION_AGE_HOURS` (default 72 jam) ditolak server.
- Hanya role KASIR yang boleh membuka sesi kas (online maupun sync). OWNER/ADMIN tidak.
- Kontrak API mengikuti backend Go (`/home/athayabj/Projek/dagara-be/docs/openapi/v1.yaml`). Catatan historis era Ktor diarsipkan di `docs/archive/SECURITY_HARDENING.md`.

### Rupiah bulat
- Uang selalu rupiah bulat: `Long`, atau `BigDecimal` bila dihitung bersama jumlah barang atau persen. `Double` dan
  `Float` dilarang untuk uang; `MoneyTypeSourceTest` gagal bila ada yang baru. Pengecualian (persen, ukuran layar,
  angka ringkas yang hanya ditampilkan) ditulis di daftar test itu beserta alasannya.
- Yang boleh berpecahan hanya jumlah barang, isi satuan kedua (keduanya paling banyak 2 angka di belakang koma), dan persen.
- Hasil kali dibulatkan sekali per baris, HALF_UP. HPP rata-rata juga rupiah bulat.
- Nominal yang disimpan atau dikirim lewat `requireWholeRupiah`/`wholeRupiahOrNull` (`data/validation/WholeRupiah.kt`).
  Pecahan ditolak dengan pesan, tidak dibulatkan diam-diam.
- Pembulatan tunai mengikuti pengaturan toko. Bila hasilnya menjadi 0, total sebelum pembulatan yang ditagih.
- `PricingEngine` harus menjawab sama persis dengan `internal/pricing` di server, dijaga 600 contoh dari server
  (`PricingEngineServerExamplesTest`). Contohnya hanya dibuat ulang bila rumus server berubah.
- Struk, WhatsApp, PDF, dan pratinjau memakai `receiptTotals()`. Subtotal dan diskon diambil dari yang tercatat; diskon
  yang tidak tercatat tidak ditampilkan, bukan ditebak dari harga kali jumlah.

### Sesi & kredensial
- Refresh token SEKALI PAKAI. Hanya `RefreshTokenAuthenticator` (yang di-synchronize) yang boleh
  memanggil `/api/auth/refresh`. Worker/WorkManager tidak boleh me-refresh sendiri.
  Pemakaian ganda dianggap pencurian dan mencabut sesi di SEMUA perangkat user tersebut.
- HTTP 401 yang tidak bisa dipulihkan → bersihkan sesi lalu kembali ke login. Pengecualian:
  `/api/auth/unlock` dengan kode `INVALID_PIN`/`PIN_LOCKED`.
- PIN, password, dan PIN manager hanya hidup di memory. Jangan disimpan ke Room, DataStore,
  SharedPreferences, log, atau analytics. Bersihkan input setelah submit, error, atau batal.
- Pengecualian resmi untuk unlock offline: verifier PIN terenkripsi (`PBKDF2WithHmacSHA256` + salt acak 16 byte, dienkripsi AES-GCM lewat `AndroidKeyStore`, terikat ke `userId`, kedaluwarsa 1–30 hari sejak verifikasi online terakhir sesuai pengaturan, bawaan 7 hari) serta state lockout lokal terenkripsi diizinkan khusus di `PinUnlockService`/`OfflinePinVerifierStore` untuk unlock offline (`PinScreen` dan kunci layar POS); PIN mentah tetap dilarang disimpan di mana pun.
- Setelah ganti password sukses, perangkat ini tetap masuk dengan `TokenPair` baru sementara sesi di perangkat lain dicabut di server.
- HTTP 429 (`RATE_LIMITED`, `TOO_MANY_ATTEMPTS`, `MANAGER_APPROVER_LOCKED`) dan 423 (`PIN_LOCKED`)
  → tampilkan pesan tunggu dan hormati header `Retry-After`.
- Validasi lokal harus sama dengan backend: password 8–72 karakter, PIN 4–6 digit angka.
- Jangan commit URL production, token, password, atau signing key.

### Offline & idempotensi
- Offline queue hanya untuk `TRANSACTION`, `CASH_SESSION`, `CASH_EXPENSE`, `CASH_IN`, dan `CUSTOMER` (pelanggan baru
  offline → `POST /customers` dengan `deviceId` + `clientGeneratedId`). Data lain wajib online.
- Sinkron lewat `data/sync/v1/V1SyncEngine` (`/api/v1/sync/…`); payload dibekukan di `sync_queue.payloadJson`.
  Item FAILED/IN_REVIEW tidak pernah dihapus otomatis.
- Request yang bisa di-retry (checkout, pembayaran, void, refund, sync) memakai idempotency key yang
  dibuat sekali dan DIPAKAI ULANG saat retry. Jangan membuat key baru untuk percobaan ulang.
- Timeout pada checkout/pembayaran: cek histori dulu sebelum mengirim ulang.
- `deviceId` dari `DeviceIdProvider` (`android-<ANDROID_ID>`); jangan diganti formatnya.

### UI
- Ikuti `docs/UI_DESIGN_RULES.md`: Material 3, spacing 4/8dp, touch target ≥ 48dp, state loading/
  error/empty/offline yang jelas, satu implementasi adaptif phone/tablet.
- Referensi desain resmi ada di docs/brand/ dan docs/design/ (lokal, tidak di-commit). Wajib dibaca untuk tugas tampilan.
- Refactor UI tidak boleh mengubah API, validasi, role guard, atau aturan bisnis.
- Pola layar: `<Fitur>Route` (ambil state dari ViewModel) → `<Fitur>Screen` (stateless) →
  `components/`. Composable stateless publik diberi `@Preview`.

### Aturan redesign
Setiap tugas redesign layar/area WAJIB:
1. Mengerjakan semua item area tersebut di `docs/REDESIGN_TODO.md` (P0 lebih dulu), lalu mencentangnya
   dengan nama branch. Item yang sengaja ditunda ditulis alasannya di laporan akhir.
2. Memakai istilah dari `docs/ISTILAH.md` untuk semua teks yang dilihat pengguna (Pemilik, Shift, Batalkan, …).
3. Hanya memakai warna dari tema Dagara (`LocalDagaraColors` / `DagaraColorTokens`); tidak menambah warna
   hardcoded baru (`Color(0x…)`, token `Tb*`, atau berkas tema per fitur).
4. Memakai huruf Plus Jakarta Sans (bukan KawanSans).
5. Mendukung mode gelap sesuai tema Dagara, terang dan gelap sama-sama diuji (preview/screenshot).
6. Memecah file > 1.500 baris yang disentuh ke komponen/kelas yang bisa diuji (usulan pemecahan di
   `docs/REDESIGN_TODO.md`).
7. Membuang nama `Tb*`/`TB*` di file yang disentuh (kecuali `TbTerminalDatabase`, yang hanya boleh diganti
   bersama folder skema Room dan test migrasi).
8. Menu, tombol, dan penjaga halaman memakai sumber izin yang sama (capability efektif dari sesi/server).
   Menyamakan sumber izin bukan mengubah aturan: izin bawaan tiap peran harus tetap sama.

## Cara bekerja

1. Baca file yang akan diubah, termasuk test terkait di `app/src/test`.
2. Beberapa file sudah sangat besar (> 2.000 baris), misalnya `CheckoutViewModel`,
   `CashierPaymentScreen`, `SharedSettingsScreen`, `AdminReceiptDetailScreen`. Jangan ditambah;
   ekstrak logika ke kelas yang bisa diuji dan pecah UI ke komponen.
3. Room: versi 15 adalah awal data toko. Perubahan skema wajib migrasi, tanpa `fallbackToDestructiveMigration` atau jalur lain
   yang mengosongkan database, disertai skema dan contoh isinya (`docs/PENYELAMATAN_DATA.md`).
4. Tambah unit test untuk setiap perubahan perilaku; jalankan perintah build di atas sebelum selesai
   dan laporkan hasilnya apa adanya.
