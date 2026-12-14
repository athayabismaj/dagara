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

## 2. Prasyarat Signing & Build Release

Gunakan keystore milik pemilik aplikasi yang disimpan di **luar repository** (misalnya `~/.dagara-secrets/` + password manager), **bukan** di dalam repo Git.

### Daftar Properti Build Release
- `DAGARA_API_BASE_URL` (wajib): URL HTTPS publik non-lokal, mis. `https://api.dagara.id/`
- `DAGARA_KEYSTORE_PROPERTIES` (wajib): path ke file `keystore.properties` di **luar** repository
- `DAGARA_SENTRY_DSN` (opsional): DSN Sentry; bila kosong, SDK Sentry tidak aktif namun build tetap sukses
- `DAGARA_SENTRY_ENV` (opsional, default `production`): environment Sentry (mis. `staging` untuk APK uji)

Build release akan **gagal cepat** bila `DAGARA_API_BASE_URL` kosong/HTTP/host lokal, `DAGARA_KEYSTORE_PROPERTIES` kosong/di dalam repo/tidak ditemukan, atau file keystore tidak ada.

```bash
./gradlew clean :app:lint :app:testDebugUnitTest :app:assembleRelease \
  -PDAGARA_API_BASE_URL="https://api.dagara.id/" \
  -PDAGARA_KEYSTORE_PROPERTIES="$HOME/.dagara-secrets/keystore.properties"
```

APK berada di `app/build/outputs/apk/release/app-release.apk`. Verifikasi tanda tangan sebelum distribusi:

```bash
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```
