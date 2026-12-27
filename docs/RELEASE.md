# Build, Konfigurasi Server, dan Rilis Android Dagara

## 1. Konfigurasi Server Debug untuk HP Fisik (IP LAN Laptop)

Secara default, build `debug` memakai `http://10.0.2.2:8081/` yang hanya bekerja pada Android Emulator. Untuk menguji build `debug` di **HP fisik** terhadap backend lokal yang berjalan di laptop:

1. Pastikan HP dan laptop terhubung pada **jaringan Wi-Fi yang sama** dan firewall laptop mengizinkan koneksi masuk ke port backend (`8081`).
2. Cek IP LAN laptop:
   - **Linux**: `ip -4 addr show | grep inet` (cari IP LAN seperti `192.168.x.x` atau `10.x.x.x`)
   - **macOS**: `ipconfig getifaddr en0`
   - **Windows**: `ipconfig` (lihat **IPv4 Address** pada adapter Wi-Fi)
3. Tambahkan baris berikut ke file `local.properties` di root repo (**tidak pernah** di-commit ke Git):
   ```properties
   DAGARA_DEV_BASE_URL=http://192.168.1.7:8081/
   ```
4. Build dan pasang aplikasi debug (`id.dagara.app.dev`, bernama **Dagara Dev** — dapat terpasang bersamaan dengan build release `id.dagara.app`):
   ```bash
   ./gradlew :app:installDebug
   ```
5. HTTP lokal hanya diizinkan pada build `debug` melalui `app/src/debug/res/xml/network_security_config.xml`. Pada build `release`, `usesCleartextTraffic=false` dan server wajib HTTPS non-lokal.

---

## 2. Pembuatan Keystore & `keystore.properties` (Di Luar Repository)

**Jangan pernah** membuat atau menyimpan file keystore (`.jks` / `.keystore`) maupun `keystore.properties` di dalam folder repository. Simpan di direktori khusus di luar repo, misalnya `~/.dagara-secrets/` (Linux/macOS) atau `D:\dagara-secrets\` (Windows).

### Langkah Pembuatan Keystore oleh Pemilik Aplikasi

```bash
mkdir -p ~/.dagara-secrets
chmod 700 ~/.dagara-secrets

keytool -genkeypair -v \
  -keystore ~/.dagara-secrets/dagara-release.jks \
  -storetype PKCS12 \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -alias dagara-release
```

Isi pertanyaan identitas sertifikat (CN, O, L, ST, C) dan masukkan satu kata sandi yang kuat, lalu simpan di password manager.
Keystore PKCS12 hanya punya **satu** kata sandi: `keytool` tidak menanyakan kata sandi kunci terpisah, jadi `storePassword`
dan `keyPassword` di bawah diisi sama. `keytool` ikut terpasang bersama JDK 21 yang dipakai Gradle.

Jangan mengetik kata sandi di baris perintah (`-storepass …`), karena tersimpan di riwayat terminal.

### Lokasi & Format `keystore.properties`

Buat file `~/.dagara-secrets/keystore.properties`:

```properties
storeFile=/home/<USER>/.dagara-secrets/dagara-release.jks
storePassword=<PASSWORD_KEYSTORE>
keyAlias=dagara-release
keyPassword=<PASSWORD_KEYSTORE>
```

Kunci akses file pada Linux/macOS:

```bash
chmod 600 ~/.dagara-secrets/dagara-release.jks ~/.dagara-secrets/keystore.properties
```

> **PERINGATAN KRUSIAL BACKUP KEYSTORE & PASSWORD**
>
> Aplikasi Android ditandatangani secara kriptografis oleh keystore ini. **Jika file keystore (`.jks`) atau password-nya hilang, Anda TIDAK AKAN BISA merilis update aplikasi `id.dagara.app` ke perangkat yang sudah terpasang maupun ke Play Store.** Satu-satunya jalan jika hilang adalah merilis ulang dengan `applicationId` baru (pengguna harus uninstall dan install ulang, berisiko kehilangan data lokal).
>
> Wajib buat **minimal 2 salinan backup terenkripsi** (mis. brankas password manager + media penyimpanan offline terenkripsi yang terpisah lokasi) sebelum merilis APK pertama kali.

### Mencadangkan kunci dan membuktikan cadangannya

Kata sandi dan berkas kunci disimpan di tempat berbeda: siapa pun yang memegang keduanya bisa membuat pembaruan palsu.

1. Buat salinan terenkripsi. `gpg` menanyakan kata sandi khusus cadangan; pakai yang berbeda dari kata sandi keystore:
   ```bash
   gpg --symmetric --cipher-algo AES256 \
     -o ~/dagara-release.jks.gpg ~/.dagara-secrets/dagara-release.jks
   ```
2. Salin `dagara-release.jks.gpg` ke dua tempat terpisah, misalnya flashdisk yang disimpan di rumah dan lampiran di password
   manager. Kata sandi keystore dan kata sandi cadangan masuk password manager, bukan di flashdisk yang sama.
3. Uji cadangannya **sebelum** membagikan APK pertama. Buka dari flashdisk ke folder sementara, lalu bandingkan sidik jarinya
   dengan kunci asli. Kedua baris `SHA256` harus sama persis:
   ```bash
   mkdir -m 700 ~/uji-kunci
   gpg -o ~/uji-kunci/uji.jks -d /media/$USER/<FLASHDISK>/dagara-release.jks.gpg
   keytool -list -v -keystore ~/uji-kunci/uji.jks -alias dagara-release | grep SHA256
   keytool -list -v -keystore ~/.dagara-secrets/dagara-release.jks -alias dagara-release | grep SHA256
   rm -r ~/uji-kunci
   ```
4. Catat sidik jari `SHA256` itu. Setiap APK yang dibagikan harus menunjukkan sidik jari yang sama di `apksigner verify`.

---

## 3. Cara Build Release

### Properti Gradle / Environment yang Digunakan
- `DAGARA_API_BASE_URL` *(wajib)*: URL HTTPS publik non-lokal (contoh: `https://api.dagara.id/`).
- `DAGARA_KEYSTORE_PROPERTIES` *(wajib)*: path absolut ke file `keystore.properties` di **luar** repository.
- `DAGARA_SENTRY_DSN` *(opsional)*: DSN Sentry untuk pelaporan crash release. Jika kosong, SDK Sentry otomatis nonaktif dan build tetap sukses.
- `DAGARA_SENTRY_ENV` *(opsional, default `production`)*: nama environment Sentry (misalnya `-PDAGARA_SENTRY_ENV=staging` untuk APK uji staging). Sentry aktif **hanya di build release** bila DSN terisi, dengan `sendDefaultPii=false`, deteksi ANR aktif, serta scrubbing otomatis terhadap token, header `Authorization`, body/query request, data pelanggan, PIN/password, dan payload transaksi.
- `DAGARA_SUPPORT_WHATSAPP` *(opsional)*: nomor WhatsApp di halaman **Bantuan & dukungan**, misalnya `081234567890`.
- `DAGARA_SUPPORT_EMAIL` *(opsional)*: alamat email di halaman yang sama. Kontak yang kosong atau tidak sah tidak menampilkan tombol.

Build release akan **gagal cepat** dengan pesan error jelas apabila `DAGARA_API_BASE_URL` kosong/bukan HTTPS/menggunakan host lokal, `DAGARA_KEYSTORE_PROPERTIES` kosong/di dalam repo/tidak ditemukan, atau file keystore tidak ada.

```bash
./gradlew clean :app:lint :app:testDebugUnitTest :app:assembleRelease \
  -PDAGARA_API_BASE_URL="https://api.dagara.id/" \
  -PDAGARA_KEYSTORE_PROPERTIES="$HOME/.dagara-secrets/keystore.properties" \
  -PDAGARA_SENTRY_DSN="" \
  -PDAGARA_SENTRY_ENV="production"
```

Atau menggunakan environment variable:

```bash
export DAGARA_API_BASE_URL="https://api.dagara.id/"
export DAGARA_KEYSTORE_PROPERTIES="$HOME/.dagara-secrets/keystore.properties"
./gradlew clean :app:testDebugUnitTest :app:assembleRelease
```

APK hasil build berada di `app/build/outputs/apk/release/app-release.apk`. Verifikasi tanda tangan sebelum distribusi:

```bash
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

### Memeriksa isi APK rilis tanpa keystore

Alat pengembang (ganti server, data kiriman mentah, pencatat lalu lintas jaringan) hanya ditulis di `app/src/debug`,
jadi tidak ikut terpasang di APK rilis. Buktikan dengan build tanpa tanda tangan dan alamat contoh; APK ini tidak
bisa dipasang dan tidak membutuhkan keystore:

```bash
./gradlew :app:assembleRelease -PDAGARA_RELEASE_CHECK=true -PDAGARA_API_BASE_URL="https://api.contoh.id/"
python3 scripts/periksa-apk-rilis.py app/build/outputs/apk/release/app-release-unsigned.apk
```

Skrip berhenti dengan kode bukan 0 bila menemukan sisa alat pengembang atau alamat lokal. Jalankan juga terhadap
`app-release.apk` yang sudah ditandatangani sebelum dibagikan.

---

### Urutan rilis ke toko

1. Naikkan `VERSION_CODE` di `version.properties` pada **setiap** APK yang dibagikan, juga bila hanya perbaikan kecil. Android menolak
   memasang angka yang lebih kecil. `VERSION_NAME` diubah sesuai isi perubahannya.
2. Bila `TbTerminalDatabase.DATABASE_VERSION` naik, pastikan migrasi dan testnya ada (`docs/PENYELAMATAN_DATA.md`).
3. Build, `apksigner verify`, dan `scripts/periksa-apk-rilis.py` seperti di atas.
4. Pasang di HP sendiri dengan cara memperbarui aplikasi yang sudah terpasang (`adb install -r app-release.apk`), bukan menghapus lalu
   memasang ulang. Buka, pastikan antrean dan transaksi diparkir masih ada, baru bagikan ke toko.
5. Pertama kali beralih dari build debug ke rilis: kunci tanda tangan berganti, jadi identitas perangkat ikut berganti. Kirim semua
   antrean dulu, pasang APK rilis, **baru** daftarkan HP sebagai perangkat kasir.
6. Simpan setiap APK yang dibagikan beserta `app/build/outputs/mapping/release/mapping.txt`-nya. Tanpa berkas itu laporan galat dari
   toko tidak bisa dibaca.

---

## 4. Identifier Penyimpanan Permanen (JANGAN DIGANTI TANPA MIGRASI)

Sejak `applicationId` berubah ke `id.dagara.app`, seluruh identifier penyimpanan lokal telah diseragamkan ke nama Dagara:

| Komponen | Identifier Final |
| --- | --- |
| Database Room (`DATABASE_NAME`) | `dagara_local.db` |
| Preferensi sesi (`SharedPreferencesTokenStore.PREFERENCES_NAME`) | `dagara_session` |
| KeyStore alias sesi (`SharedPreferencesTokenStore.KEY_ALIAS`) | `dagara_session_key_v1` |
| Preferensi verifier PIN offline (`PREFERENCES_NAME`) | `dagara_pin_verifier_secure` |
| KeyStore alias verifier PIN offline (`KEY_ALIAS`) | `dagara_pin_verifier_key_v1` |
| Preferensi server dev (`DevServerConfigStore.PREFS_NAME`, hanya di `src/debug`) | `dagara_dev_server_config` |
| Unique work sync (`SyncWorker`) | `dagara_sync_worker`, `dagara_sync_worker_delayed`, `dagara_sync_now` |
| Unique work delta sync katalog (`CatalogSyncWorker`) | `dagara_catalog_delta_sync_periodic`, `dagara_catalog_delta_sync_now` |
| Unique work & channel notifikasi stok (`StockAlertWorker`) | `dagara_stock_alert_worker` / `dagara_stock_alerts` |
| MediaSize & file PDF uji printer (`AndroidPrintLauncher`) | `DAGARA_<paperSize>` / `dagara-printer-test.pdf` |

> **PERINGATAN:** Setelah rilis perdana `id.dagara.app`, seluruh identifier penyimpanan di atas (khususnya `dagara_local.db`, `dagara_session`, `dagara_session_key_v1`, `dagara_pin_verifier_secure`, `dagara_pin_verifier_key_v1`, dan unique work names) **TIDAK BOLEH diganti** tanpa kode migrasi eksplisit. Mengubahnya tanpa migrasi akan menyebabkan data transaksi/antrean lokal, sesi login, atau verifier PIN pengguna yang sudah terpasang tidak terbaca setelah update aplikasi.

