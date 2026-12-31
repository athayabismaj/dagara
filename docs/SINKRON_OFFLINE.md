# Sinkron offline: apa yang terjadi bila data gagal terkirim

Acuan untuk aplikasi Android. Aturan server ada di `dagara-be/docs/ARCHITECTURE.md` §7. Tindakan aplikasi
diputuskan dari status HTTP, `error.code`, dan `details.retryable`, tidak pernah dari teks pesan.

## Aturan dasar

- Data yang belum terkirim tidak pernah dihapus, baik otomatis maupun lewat tombol.
- Isi kiriman dibekukan saat data dibuat dan dikirim apa adanya dengan identitas yang sama. Yang boleh berbeda hanya pelanggan umum
  (`GeneralCustomerFallback`) dan rujukan shift yang ternyata sudah dibuka online (`OnlineShiftOpenings`).
- **Jangan menyarankan mencatat ulang sebagai penjualan baru.** Setelah backend diperbaiki, data lama bisa
  diterima dan penjualannya tercatat dua kali.
- Isi kiriman mentah hanya bisa dibagikan dari build debug. Pengguna mendapat ringkasan tanpa data pelanggan.

- Layar hanya menulis penjelasan sehari-hari. `error.code`-nya ada di log (`adb logcat -s DagaraSync`) dan di teks "Bagikan ringkasan".

## Batas stok saat offline

- Menjual melebihi stok dilarang, sama seperti saat online. Batasnya stok terakhir di HP, yang sudah dikurangi penjualan yang belum
  terkirim (`UnsentStockReader`), jadi penjualan itu tidak terpotong dua kali setelah terkirim. Semua satuan barang yang sama digabung.
- Aturannya hanya di `ui/checkout/StockLimit.kt`: dipakai saat barang masuk atau jumlahnya berubah, saat transaksi parkir, nota lama, atau
  penawaran dimuat, dan sekali lagi saat menekan bayar. Penjualan yang sudah tersimpan di HP tidak pernah diperiksa ulang atau diubah.
- Dua HP yang sama-sama offline masih bisa menjual barang yang sama. Kekurangannya baru diketahui server, jadi "Stok kurang" tetap ada
  di "Perlu ditinjau".
- Barang yang stoknya belum pernah diterima HP (`stockUpdatedAt` kosong dan stok 0) tetap bisa dijual saat offline. Saat online server
  menolaknya, jadi HP juga menolaknya.

## Urutan dan jeda

| Keadaan | Yang dilakukan aplikasi |
|---|---|
| Jaringan putus, 408, 429, 502, 503, 504 | Putaran berhenti, semua data dicoba lagi. `Retry-After` dihormati. Jeda 30 detik sampai 15 menit |
| 500 atau jawaban tidak terbaca pada satu data | Data itu ditunda, data lain tetap dikirim. Jeda 30 detik, makin panjang sampai 6 jam |
| Tiga data yang sebelumnya sehat gagal 500 dalam satu putaran | Dianggap gangguan server, putaran berhenti |
| 409 karena data yang ditunggu belum ada | Ditunda 30 detik sampai 1 jam, dipercepat begitu induknya tersinkron |
| "Sinkronkan sekarang" (termasuk data yang gagal) | Melewati jeda, kecuali server meminta menunggu (429, 503) |

Yang saling bergantung tetap berurutan (`SyncDependencyGate`):

- Buka shift, lalu penjualan, kas masuk, dan kas keluarnya, lalu tutup shift.
- Pelanggan baru, lalu notanya. Saat online, pelanggan baru dikirim sendiri sebelum pembayarannya (`NewCustomerSender`) dengan
  isi dan `clientGeneratedId` dari antrean. Server tidak terjangkau: penjualannya disimpan di HP. Sebab lain (ditolak, 429,
  500, dibuat kasir lain) ditampilkan, dan isian pembayarannya tetap.
- Tutup shift menunggu penjualannya paling lama sampai penjualan itu gagal 5 kali (sekitar 15 menit).
  Setelah itu penutupan dikirim supaya shift berikutnya tidak ikut tertahan. Penjualan susulan tetap
  diterima server pada shift yang sudah tutup, lalu kasnya dihitung ulang.

## Buka shift di toko yang memakai jam buka

Selama jam buka mati, shift dibuka seperti biasa: ditulis ke HP, lalu dikirim lewat `/sync/cash-sessions/open`. Jalur itu tidak
pernah menolak karena jam, hanya menandai shiftnya. Karena itu, bila jam buka nyala dan server terjangkau, `ShiftOpener` bertanya
dulu lewat `/sales/cash-sessions/open`.

- **Ditolak `OUTSIDE_BUSINESS_HOURS`:** tidak ada shift di HP maupun di antrean. Penolakannya diingat untuk toko di HP itu
  (`BusinessHoursStore`), jadi tidak hilang dengan ganti akun, menutup aplikasi, atau memutus internet. Ingatan itu dihapus begitu
  server menerima pembukaan shift, pemilik mematikan jam buka, atau shift berikutnya sudah boleh dibuka (`shiftOpenFrom`, 30 menit
  sebelum jam buka).
- **Tanpa internet dan belum pernah ditolak:** shift tetap bisa dibuka di HP. Di luar jam, kasir diberi tahu bahwa ini dicatat
  untuk pemilik.
- **Penutupan shift sebelumnya belum terkirim:** penutupan itu dikirim dulu. Bila belum bisa, shift baru hanya dibuka di HP selama jam
  buka atau selama izin pemilik berlaku.

Penangkal shift ganda (`OnlineShiftOpenings`): server tidak menyimpan identitas dari HP untuk shift yang dibuka online. Bila jawabannya
hilang dan shift lalu dibuka di HP, kunci kiriman online dipakai sebagai `clientGeneratedId` shift itu. Saat antrean dikirim:

1. `/sync/cash-sessions/open` selalu dicoba lebih dulu. Bila berhasil, kiriman online memang tidak pernah sampai.
2. Bila dijawab `ACTIVE_CASH_SESSION_EXISTS`, kiriman online diulang dengan kunci yang sama. Server mengembalikan shift yang sudah
   ada, dan shift di HP disambungkan ke sana.
3. Penjualan, kas, dan penutupannya dibekukan dengan `sessionRef.clientGeneratedId`, yang tidak dikenal server. Rujukannya diganti
   dengan `serverId` hanya pada kiriman; `payloadJson` di antrean tidak berubah.

Urutan 1 dan 2 tidak boleh ditukar: mengulang kiriman online lebih dulu bisa membuat shift baru yang waktu bukanya setelah
penjualannya.

## Penyelesaian tiap kegagalan

| Kegagalan | Masuk "Perlu ditinjau"? | Penyelesaian |
|---|---|---|
| Jaringan, server sibuk | Tidak | Dikirim ulang otomatis |
| Usaha ditangguhkan, wajib update, atau wajib ganti sandi | Tidak | Antrean dijeda, lanjut setelah beres |
| Shift lama masih terbuka di server | Tidak | Tutup shift itu, atau pemilik menutup paksa |
| Peran kasir berubah (403) | Tidak | Pemilik mengembalikan peran, lalu coba lagi |
| Harga, satuan, pajak, diskon manual | Ya | "Terima": dicatat memakai nilai kasir |
| Waktu tidak cocok, shift terlalu lama | Ya | "Terima": konfirmasi menampilkan tanggal yang dipakai server |
| Stok kurang (misalnya dua HP offline menjual barang yang sama) | Ya | Pemilik menyesuaikan stok dari tautan di rincian, lalu "Terima" |
| Perangkat dinonaktifkan | Ya | Pemilik mengaktifkan lagi bila perlu, lalu "Terima" |
| Tutup shift, padahal sudah ditutup di server | Ya | Pemilik memilih "Terima" atau "Jangan catat" |
| Pelanggan baru ditolak karena isinya | Tidak | Dicegah saat mengetik. Yang terlanjur tersimpan belum bisa diperbaiki di aplikasi |

"Terima" dan "Jangan catat" hanya untuk pemilik. Keduanya meminta catatan dan menampilkan nominal, tanggal, kasir,
serta akibatnya pada omzet, stok, dan kas shift. Hanya bagian tunai yang mengubah kas. "Buka shift" juga boleh tidak
dicatat; penjualan shift itu lalu masuk tinjauan satu per satu.

Bila barang sudah diopname setelah terjual, stoknya perlu dinaikkan dulu supaya tidak terpotong dua kali. Bila riwayat
opname gagal dimuat, aplikasi mengatakan belum bisa diperiksa.

Bila jawaban server tidak sampai, keputusan dikunci dan pemilik menekan "Periksa lagi" (membaca keadaan terbaru).
Jika ternyata belum tercatat, keputusan bisa dikirim lagi. Server hanya mencatat satu keputusan, termasuk saat dua
perangkat pemilik memutuskan bersamaan.

Pilihan "Jangan catat":
Datanya disimpan dengan status `DISMISSED`: tidak dikirim lagi dan tidak dihitung "belum terkirim".

## Empat jalan buntu lama (sudah ditangani backend)

Dulu empat kejadian ini tidak punya penyelesaian. Sejak backend punya `POST /sync/reviews/{id}/accept`, semuanya
masuk "Perlu ditinjau" dan pemilik memutuskan "Terima" atau "Jangan catat".

| # | Kejadian | Sekarang |
|---|---|---|
| 1 | Isi penjualan, pengeluaran, atau shift ditolak | Dijawab `202 IN_REVIEW` dengan alasan `OFFLINE_CONTENT_REJECTED`. 400 hanya untuk kiriman yang tidak bisa dibaca sama sekali |
| 2 | `RECEIPT_NUMBER_CONFLICT`, `CASH_SESSION_NOT_FOUND`, `CUSTOMER_NOT_FOUND`, `PRODUCT_NOT_FOUND` | Bisa diterima. Nomor nota yang bentrok diganti berakhiran `-S1`, shift yang tidak ada dibuatkan shift susulan, nota DP/kredit meminta pelanggan. Barang yang tidak ada di server tetap tidak bisa diterima |
| 3 | `TERMINAL_DEVICE_MISMATCH` | Bisa diterima bila HP itu pernah memakai perangkat kasir tersebut |
| 4 | "Buka shift" tidak dicatat pemilik | Penjualannya masuk tinjauan satu per satu dengan alasan `OFFLINE_SESSION_DISMISSED` |

Data yang terlanjur gagal di versi lama (400/404/409/422) dikirim ulang otomatis satu kali dengan isi dan identitas yang
sama (`RejectedContentResend`). Kesempatan itu baru habis setelah server menjawab dengan penolakan lagi; koneksi putus
atau gangguan server tidak menghabiskannya. Setelah itu kasir masih bisa memakai "Sinkronkan sekarang".

Yang tetap tidak bisa diterima dijawab `422 SYNC_REVIEW_NOT_ACCEPTABLE` beserta sebabnya di `details.problems`.

## Batas panjang teks

Server menghitung per karakter Unicode (code point) setelah spasi di awal dan akhir dibuang, jadi "é" dan "🧱"
masing-masing bernilai 1. Aplikasi memakai hitungan yang sama (`ServerTextLimit`), membatasi saat mengetik, dan
menolak sebelum menyimpan bila masih kelebihan. Teks tidak pernah dipotong diam-diam saat dikirim. Kata sandi
tetap dihitung per byte (8–72).

## Angka shift yang ditutup offline

HP tidak menyimpan penjualan online. Shift yang sudah dikenal server lalu ditutup offline ditulis "Perkiraan"
beserta alasannya, dan selisihnya "Belum pasti". Angka pasti dihitung server saat sinkron.

Data yang mungkin sudah diterima server tetapi jawabannya hilang tidak dihitung dua kali: selama HP belum bisa
memastikannya, kas ditulis "Sedang mencocokkan" tanpa angka. Shift tetap bisa ditutup, dan selisihnya dihitung server.
Penjualan, kas masuk, dan kas keluar yang menyusul setelah shift ditutup tetap masuk ke shift itu.

## Catatan belum pasti

Kiriman langsung yang jawabannya hilang (penjualan, kas, bayar dan batal bayar piutang/hutang, batalkan dan refund nota,
barang masuk dan pembatalannya, sesuaikan stok, simpan produk) disimpan di `pending_submissions` tanpa batas waktu. Hanya
jawaban server lewat "Periksa lagi" yang menghapusnya. Umurnya dihitung dari kiriman pertama.

- Halaman Sinkronisasi menulis "sudah N hari" setelah lewat sehari, beserta tempat menekan "Periksa lagi".
- Pemilik juga melihat akun mana di HP itu yang masih punya catatan lama: nama, jumlah, dan umur terlama, tanpa isinya.
  Catatan di HP lain tidak terlihat dari sini, karena server tidak pernah menerimanya.
- Server mengingat kunci kiriman 30 hari. Sesudahnya penolakan atau galat 500 tidak membuktikan apa pun, jadi "Periksa lagi"
  menyelesaikan catatannya dan meminta pengguna melihat riwayat dulu sebelum mencatat lagi (`judgedByKeyAge`).

## Pindah usaha dan salinan darurat

Pindah usaha di HP yang sama ditahan selama masih ada data yang belum selesai: menunggu, sedang dikirim, gagal,
bentrok, menunggu tinjauan, catatan belum pasti, shift terbuka, atau transaksi diparkir. Transaksi diparkir hanya ada di
HP itu, jadi pemberitahuannya menyebut jumlah dan nama kasirnya (tanpa isinya) supaya kasirnya masuk dan menyelesaikan atau
menghapusnya. Keranjang yang sedang diisi dan belum diparkir tidak menahan. Bila usaha lama tidak bisa dimasuki lagi, pemilik memakai "Simpan salinan lalu hapus":

1. Masukkan PIN pengguna usaha lama.
2. Simpan salinan. Aplikasi membuka lagi berkasnya dan mencocokkan isinya.
3. Ketik HAPUS. Sebelum menghapus, berkas dibaca sekali lagi dan dicocokkan dengan data di HP. Bila berkas
   hilang, rusak, atau datanya sudah berubah, tidak ada yang dihapus dan salinan harus disimpan ulang.
