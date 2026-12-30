# Penyelamatan data saat database HP tidak bisa dibuka

Aplikasi tidak pernah mengosongkan database. Bila database tidak bisa dibuka, seluruh aplikasi diganti layar
"Data di HP ini belum bisa dibuka" sampai masalahnya selesai, dan sinkron di latar berhenti.

| Sebab di layar | Artinya | Langkah |
|---|---|---|
| Pembaruan gagal (`UPDATE_FAILED`) | Migrasi gagal atau jalurnya tidak ada. Isinya kembali seperti sebelum pembaruan. | Cara A |
| Versi lebih baru (`NEWER_VERSION`) | APK lama dipasang di atas data yang baru. | Pasang lagi APK terbaru |
| Rusak (`DAMAGED`) | SQLite menemukan berkas rusak. Berkasnya dibiarkan apa adanya. | Cara B |
| Hilang (`MISSING`) | Database pernah dibuat, tetapi berkasnya tidak ada atau 0 byte. | Tidak ada yang bisa disalin. Cari salinan lama, lalu hapus data aplikasi lewat Pengaturan Android |
| Tidak bisa dibuka (`CANNOT_OPEN`) | Biasanya penyimpanan HP penuh. | Kosongkan ruang, tekan **Coba lagi** |

**Jangan** hapus aplikasi, hapus datanya, atau catat ulang transaksi sebelum salinannya dipastikan terbaca.

## Isi salinan

**Simpan salinan** menulis satu berkas `dagara-penyelamatan-TANGGAL-JAM.zip`, lalu membacanya lagi dan mencocokkannya.

| Isi | Kegunaan |
|---|---|
| `database/dagara_local.db` (dan `-wal`, `-journal` bila ada) | Database utuh, sama sampai byte terakhir |
| `data.json` | `belumTerkirim`, `transaksiDiparkir`, `belumPasti`, dan `shift` dalam bentuk teks. Tidak ada bila database tidak terbaca |
| `info.json` | Versi aplikasi dan database, nomor perangkat, waktu, dan sebabnya |
| `BACA-DULU.txt` | Peringatan singkat |

Token, kata sandi, dan PIN tidak pernah disimpan di database, jadi tidak ada di salinan. Isinya tetap rahasia toko:
penjualan, harga beli (bila pemilik pernah masuk di HP itu), dan data pelanggan. PIN diminta sebelum menyimpan bila HP
mengenalnya; PIN pemilik didahulukan.

## Memeriksa salinan

```bash
python3 -I scripts/salinan-penyelamatan.py lihat dagara-penyelamatan-….zip
```

Perintah ini tidak memakai jaringan. Cocokkan jumlahnya dengan yang tertulis di layar HP.

## Cara A: pembaruan gagal

1. Simpan salinan dan periksa isinya.
2. Perbaiki migrasinya. Uji dengan `database/` dari salinan itu, jangan hanya dengan `versi-15.db`.
3. Rilis dengan kunci tanda tangan yang sama dan `VERSION_CODE` lebih tinggi, lalu pasang **di atas** aplikasi yang ada.
4. Aplikasi terbuka dengan semua datanya, lalu mengirim antreannya sendiri. Salinan tidak perlu dikirim.

## Cara B: berkas rusak, atau HP-nya tidak bisa dipakai lagi

1. Simpan salinan dan jalankan `lihat`. Bila database di dalamnya tidak terbaca, perbaiki dulu:
   ```bash
   unzip dagara-penyelamatan-….zip -d salinan
   sqlite3 salinan/database/dagara_local.db ".recover" | sqlite3 pulih.db
   python3 -I scripts/salinan-penyelamatan.py lihat pulih.db
   ```
2. Pastikan perangkat lama masih terdaftar di toko itu, karena server mengenali kiriman dari nomor perangkatnya.
3. Kirim milik tiap kasir. Kata sandinya ditanyakan dan tidak disimpan:
   ```bash
   python3 -I scripts/salinan-penyelamatan.py kirim dagara-penyelamatan-….zip \
     --server https://ALAMAT-SERVER --usaha KODE-USAHA --kasir NAMA-PENGGUNA
   ```
   Untuk `pulih.db`, tambahkan `--perangkat` dengan nomor dari `info.json`. Isi, kunci, dan nomor perangkatnya sama dengan
   yang dikirim aplikasi, jadi menjalankannya dua kali tidak mencatat dua kali.
4. Baca hasilnya. `GAGAL 409` berarti server menolak isinya; selesaikan bersama pemilik, jangan ubah angkanya. Shift yang
   dibuka lebih dari 72 jam lalu ditolak (`OFFLINE_OPENED_AT_INVALID`); admin server bisa menaikkan
   `OFFLINE_MAX_SESSION_AGE_HOURS` sementara (paling lama 168 jam).
5. **Belum pasti**: cari dulu di riwayat server menurut waktu, nominal, dan kasirnya. Catat ulang hanya bila memang tidak ada.
6. **Transaksi diparkir** belum menjadi penjualan. Susun ulang dari daftar `lihat` bila pembelinya masih menunggu.
7. Setelah semuanya ada di server, hapus data aplikasi lewat Pengaturan Android (atau pakai HP baru), masuk, lalu daftarkan
   perangkatnya. Shift yang masih terbuka di server ditutup dari sana.
8. Simpan salinannya sampai kas hari itu cocok, kemudian hapus.

## Ganti HP

Tidak ada data Dagara yang ikut lewat cadangan Google atau alat pindah HP. Ini disengaja: antrean dan kunci kiriman yang
hidup di dua HP bisa mencatat penjualan yang sama dua kali. HP baru mulai kosong, lalu mengambil semua yang sudah terkirim
dari server. Yang belum terkirim, transaksi diparkir, dan catatan belum pasti hanya ada di HP lama.

Sebelum HP lama direset, dijual, atau aplikasinya dihapus:

1. Setiap akun yang pernah dipakai di HP lama masuk, lalu buka Pengiriman data sampai tertulis "Semua data sudah terkirim".
2. Selesaikan atau hapus transaksi diparkir, tuntaskan yang "Belum pasti tersimpan" lewat "Periksa lagi", lalu tutup shift.
3. Pasang aplikasi di HP baru, masuk, dan daftarkan HP itu sebagai perangkat kasir. Identitas perangkat ikut HP-nya, jadi
   HP baru selalu dianggap perangkat lain.

HP lama yang rusak sebelum langkah 1 selesai: data yang belum terkirim tidak bisa diambil dari server maupun cadangan Google.

## Untuk pengembang

- Menaikkan `DATABASE_VERSION` wajib disertai `Migration` di `TbTerminalDatabase.MIGRATIONS`, skema `N.json`, dan contoh isi
  HP toko `app/src/test/resources/database/versi-N.db`. `DatabaseVersionGuardTest` gagal bila salah satunya kurang.
- `DatabaseKeepsDataTest` membuka `versi-15.db`, yaitu database sungguhan berisi antrean, transaksi diparkir, catatan belum
  pasti, dan shift terbuka. Jangan mengubah berkas contoh lama.
- Hanya `DatabaseGate` yang boleh membuka database lebih dulu. Pekerjaan latar baru harus memanggil `databaseGate.open()`.
- Penanda "database pernah dibuat" ada di `noBackupFilesDir`, sehingga terhapus bersama datanya dan tidak ikut cadangan
  maupun pindah HP.
