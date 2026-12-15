# Splash screen Dagara: catatan untuk pengembang

Layar pembuka Dagara sengaja sederhana: **simbol nota di tengah layar** dan **tulisan "dagara" kecil di bawah**. Susunan ini sama persis dengan cara Android 12 ke atas menampilkan layar pembuka (ikon di tengah, gambar merek di bawah), jadi tampilannya sama di semua HP.

## Tema warna

| Tema | Latar | Simbol | Tulisan | Dipakai untuk |
|---|---|---|---|---|
| `kertas` | `#F4F1EA` | `#1F6B52` | `#12382B` | Mode terang (bawaan) |
| `hijau` | `#1F6B52` | `#F4F1EA` | `#F4F1EA` | Mode gelap (warnanya sama dengan ikon aplikasi) |
| `malam` | `#0E2A21` | `#F4F1EA` | `#F4F1EA` | Cadangan, tidak dipakai di file Android dan iOS |

Pasangan yang dipakai: `kertas` untuk mode terang dan `hijau` untuk mode gelap. File Android, iOS dan contoh Flutter di bawah sudah memakai pasangan ini.

## Ukuran (dalam pt di iOS, dp di Android)

| | HP | Tablet |
|---|---|---|
| Tinggi simbol | 88 | 112 |
| Lebar tulisan "dagara" | 104 | 128 |
| Jarak tulisan dari tepi bawah, tegak | 64 | 72 |
| Jarak tulisan dari tepi bawah, mendatar | 36 | 56 |

Simbol selalu tepat di tengah layar. Jangan diberi bayangan, gradasi atau animasi yang mengubah bentuknya.

## Isi folder

- `png/{tema}/hp/` dan `png/{tema}/tablet/`: gambar layar penuh siap pakai, tegak dan mendatar, untuk iPhone (6.9", 6.7", 6.1", SE), HP Android (1080x2400, 1080x1920, 1440x3200), iPad (13", 12.9", 11", 10.9", 10.2") dan tablet Android (1600x2560, 1200x1920). Nama file memuat ukuran pikselnya.
- `svg/`: versi vektor untuk tiap tema, HP dan tablet, tegak dan mendatar (ukuran dalam pt).
- `potongan/{kertas,hijau}/`: simbol dan tulisan saja dengan latar transparan, dalam SVG dan PNG 1x sampai 4x, plus `android12-ikon-1152.png` dan `android12-branding-800x320.png`.
- `android/res/`: file siap salin untuk Android.
- `ios/Assets.xcassets/`: warna latar dan gambar untuk layar pembuka iOS, lengkap dengan versi gelap.

## Android (semua versi, termasuk Android 12+)

1. Tambahkan `implementation "androidx.core:core-splashscreen:1.0.1"` (atau versi terbaru).
2. Salin isi `android/res/` ke `app/src/main/res/`.
3. Di `AndroidManifest.xml`, pakai `android:theme="@style/Theme.Dagara.Splash"` pada activity pembuka, lalu ganti `postSplashScreenTheme` dengan tema utama aplikasimu.
4. Di `onCreate`, panggil `installSplashScreen()` sebelum `super.onCreate()`.

Catatan Android 12+: ikon (`splash_icon.xml`) berukuran 288dp dengan simbol 88dp di tengah, sehingga aman di dalam lingkaran 192dp yang dipotong sistem. Warnanya diambil dari `values/splash_colors.xml` dan `values-night/splash_colors.xml`, jadi satu file berlaku untuk terang dan gelap. Tulisan "dagara" di bawah (`splash_branding.xml`, 200x80dp) hanya muncul di Android 12 ke atas lewat `values-v31`. Di Android 11 ke bawah, library hanya menampilkan simbol di tengah.

## iOS

Apple mewajibkan layar pembuka dibuat dengan `LaunchScreen.storyboard` (bukan gambar PNG layar penuh).

1. Salin isi `ios/Assets.xcassets/` ke asset catalog proyek. Isinya `SplashBackground` (warna, dengan versi gelap), `SplashSymbol` dan `SplashWordmark` (gambar vektor SVG, dengan versi gelap, tetap tajam di HP dan tablet; butuh Xcode 12 ke atas).
2. Di `LaunchScreen.storyboard`: latar view memakai warna `SplashBackground`.
3. Tambahkan image view `SplashSymbol`, ukuran 78.2 x 88 pt (tablet 99.6 x 112 pt), dikunci di tengah layar (center X dan center Y).
4. Tambahkan image view `SplashWordmark`, ukuran 104 x 29.1 pt (tablet 128 x 35.8 pt), di tengah horizontal, sisi bawahnya 64 pt dari tepi bawah layar (bukan dari safe area). Untuk tablet, 72 pt.

## Flutter (`flutter_native_splash`)

Taruh file dari `potongan/` di `assets/splash/`, lalu di `pubspec.yaml`:

```yaml
flutter_native_splash:
  color: "#F4F1EA"
  image: assets/splash/kertas/simbol-88pt@4x.png
  branding: assets/splash/kertas/tulisan-104pt@4x.png
  branding_mode: bottom
  color_dark: "#1F6B52"
  image_dark: assets/splash/hijau/simbol-88pt@4x.png
  branding_dark: assets/splash/hijau/tulisan-104pt@4x.png
  android_12:
    color: "#F4F1EA"
    image: assets/splash/kertas/android12-ikon-1152.png
    branding: assets/splash/kertas/android12-branding-800x320.png
    color_dark: "#1F6B52"
    image_dark: assets/splash/hijau/android12-ikon-1152.png
    branding_dark: assets/splash/hijau/android12-branding-800x320.png
```

## React Native, Expo, Capacitor, web

Pakai warna latar di atas dan `potongan/{tema}/simbol-88pt@4x.png` sebagai gambar di tengah. Kalau alatnya butuh satu gambar layar penuh, pakai PNG dari folder `png/`.
