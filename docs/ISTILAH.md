# Istilah baku Dagara

Dipakai di semua teks yang dilihat pengguna: label, judul, tombol, pesan error, toast, notifikasi, struk, dan
teks bantuan. Identifier kode tetap bahasa Inggris. Keputusan UI tetap berdasarkan `error.code` dan `details`,
bukan teks; dokumen ini hanya mengatur kata yang ditampilkan.

Sumber: review `docs/review/REVIEW-UX-SAAS.md` (lampiran C, temuan A9) dan spesifikasi di `docs/design/`.

## Cara menulis

- **Huruf kapital gaya kalimat**: hanya huruf pertama dan nama diri. Tulis "Kas harian", "Sesuaikan stok",
  "Tutup shift", bukan "Kas Harian", "Sesuaikan Stok", "Tutup Shift".
- **Sapaan "kamu"** dan akhiran -mu, mengikuti spesifikasi login ("Catatan dagang tokomu"). Jangan pakai "Anda".
- **Singkat dan langsung.** Satu kalimat per pesan bila bisa. Pesan error menyebut apa yang terjadi lalu apa yang
  bisa dilakukan, dan menyebut nama menu persis seperti di layar.
- **Tanpa istilah backend**: tenant, terminal ID, endpoint, queue, payload, session, capability, sync, void,
  owner, admin tidak boleh muncul di teks pengguna.
- Angka rupiah: `Rp 15.000`; mulai 1.000.000 boleh "Rp 1,02 juta" di ringkasan (aturan spesifikasi beranda).

## Peran dan akun

| Pakai | Jangan pakai | Catatan |
|---|---|---|
| Pemilik | Owner, Admin, Manager | Juga di pesan persetujuan: "Perlu persetujuan pemilik". |
| Kasir | Cashier, Kasir Bertugas | |
| Usaha | Tenant, Bisnis | Akun usaha secara keseluruhan; "Pindah usaha", "Kode usaha". |
| Toko | Outlet, Cabang | Tempat berjualan; "Identitas toko". |
| Nama cabang | Label cabang | Baris di Identitas toko; tercetak di bawah nama toko pada faktur dan surat jalan. |
| Nama pengguna | Username | Untuk masuk kasir. |
| Kata sandi | Password, Sandi | "Lupa kata sandi?" |
| PIN | Pin, PIN manager | "Lupa PIN?", "Atur ulang PIN". |
| Profil | Akun saya, Profil saya | |
| Karyawan | Pengguna & akses, Pengguna, Manajemen user, User | Nama menu, judul, dan isi halaman pengelolaan kasir. "Nama pengguna" untuk masuk tetap. Baris menunya di Pengaturan "Daftar karyawan" karena judul kelompoknya sudah "Karyawan". |
| HP yang sedang dipakai masuk | Device session, Sesi perangkat, Sesi login aktif | Daftar di detail karyawan; tombolnya "Keluarkan". |
| Keluar | Logout, Log out, Sign out | |
| Setelah diganti, HP lain harus masuk lagi. | Logout all, Keluar semua perangkat | Kalimat di Ubah kata sandi dan Lupa sandi. Ganti kata sandi adalah cara mengeluarkan HP lain. |
| Kunci layar | Lock, Kunci Layar (PIN) | Di layar kunci: "Lupa PIN", lalu menu pengguna berisi "Masuk dengan akun lain" dan "Keluar". PIN diperiksa sendiri di angka ke-6. |
| Ganti pengguna | Switch user, Ganti akun | |

## Penjualan dan kasir

| Pakai | Jangan pakai | Catatan |
|---|---|---|
| Kasir | POS, Jual, Transaksi kasir (POS) | Nama halaman untuk berjualan. "Penjualan" untuk riwayat dan laporan. |
| Transaksi baru | Penjualan baru, New sale | Tombol setelah "Pembayaran berhasil"; mengosongkan keranjang untuk pembeli berikutnya. |
| Keranjang | Cart, Daftar pesanan | |
| Bayar | Checkout, Proses | Tombol yang benar-benar membuka pembayaran. |
| Selesaikan pembayaran | Submit, Proses pembayaran | |
| Pembayaran berhasil | Sukses, Transaksi selesai | Judul lembar setelah penjualan tersimpan. |
| Uang pas | Exact cash | |
| Uang diterima | Tendered, Bayar | Uang tunai dari pembeli, sebelum kembalian. |
| Uang sudah masuk | Konfirmasi, Sudah dibayar | Tombol selesai untuk QRIS; kasir yang memastikan uangnya masuk. |
| Kembalian | Change | |
| DP | Down payment, Uang muka | Di Pembayaran cukup "DP"; di dokumen untuk pembeli boleh "Uang muka (DP)". |
| Bayar campur | Split payment | Tunai dan sisanya lewat transfer atau QRIS. |
| Tempo | Kredit, Termin | Sisa tagihan yang dibayar nanti menjadi piutang. Tanggalnya "Jatuh tempo". |
| Sisa batas kredit | Limit kredit, Plafon | Batas dikurangi piutang, termasuk penjualan yang belum terkirim. |
| Tahan transaksi | Hold, Tunda, Parkir pesanan | Menyimpan keranjang sementara. Tombol pendeknya "Tahan"; membukanya lagi "Muat". |
| Transaksi diparkir | Pesanan terparkir, Tertunda | Daftar transaksi yang ditahan. |
| Diskon item, Diskon nota | Diskon transaksi, Item discount | Tombol di kartu barang: "Diskon & catatan"; judul lembarnya "Diskon dan catatan". |
| Diskon toko | Diskon katalog, Master discount | Diskon tetap dari pemilik yang ikut harga produk. |
| Pembulatan tunai | Rounding, Pembulatan saja | Baris di Rincian. |
| Pajak / label pajak toko | Tax | Ikuti `taxLabel` dari toko (mis. "PPN"). |
| Struk | Receipt, Nota penjualan | |
| Cetak struk | Print, Cetak Struk | |
| Cetak ulang | Reprint, Coba cetak lagi | Tombol sekaligus tanda di kertas kasir bila struk yang sama mungkin sudah pernah keluar dari HP ini. |
| Cetak struk otomatis | Auto print | Setelan di Printer & pemindai. |
| Laci | Cash drawer, Laci kasir | Laci uang yang tersambung ke printer. |
| Kirim lewat WhatsApp | Share WA | |
| Surat jalan | Delivery order, DO | |
| Kirim dengan armada | Delivery, Pengantaran | "Armada" untuk kendaraannya, "Sopir" untuk pengantarnya. |
| Ongkos kirim (di luar total) | Ongkir, Biaya kirim | Selalu ditulis di luar total. |
| Shift | Sesi kas, Sesi kasir, Cash session | "Buka shift", "Tutup shift", "Shift aktif". |
| Jam buka toko | Business hours, Jam operasional | Nama halaman pengaturan. "Libur" untuk hari tutup, "sampai besok" bila tutup lewat tengah malam. |
| Izinkan kasir buka di luar jam | Shift permit | Izin sementara dari pemilik: 1 jam, 2 jam, atau sampai shift ditutup. Tombolnya "Izinkan" dan "Cabut izin". |
| Dibuka di luar jam tanpa izin / Dibuka di luar jam, diizinkan … | Outside business hours | Label shift di Kas harian. Hanya di shift, tidak di nota. |
| Jualan lewat jam tutup | Pelanggaran, Terlambat tutup | Shift yang dibuka pada jam buka lalu masih melayani pembeli. Hal biasa: tanpa warna peringatan. |
| Di luar jam buka | Outside business hours | Satu-satunya tulisan di detail nota ("Waktu jual"). |
| Toko sedang tutup | OUTSIDE_BUSINESS_HOURS | Kartu di Kas shift, diikuti "Buka lagi Jumat, 08.00." atau "Belum ada jadwal buka." |
| Kas harian | Kas Harian & Shift, Rekonsiliasi | Nama halaman pemilik untuk semua shift. |
| Cocokkan kas | Rekonsiliasi kas | |
| Pengeluaran kas | Expense | Nama halaman dan laporan pemilik. Catatan laci di shift kasir disebut "Kas keluar". |
| Uang awal | Modal kas, Modal awal, Opening cash | Uang di laci saat shift dibuka. |
| Kas masuk | Cash in, Kas In | Uang masuk laci di luar penjualan dan cicilan piutang. Bukan omzet. |
| Kas keluar | Cash out, Kas Out, Petty cash | Uang yang diambil dari laci. |
| Cicilan piutang tunai | Kas masuk (untuk cicilan) | Selalu baris sendiri, tidak digabung dengan kas masuk. |
| Uang dikembalikan | Uang keluar batal/refund, Pembatalan tunai | Uang tunai yang kembali ke pelanggan. Barisnya tampil bila lebih dari 0. |
| Kas di laci | Saldo laci | Uang yang seharusnya ada sekarang, saat shift masih buka. |
| Kas seharusnya | Kas sistem, Kas diharapkan, Expected cash | Hasil hitungan saat shift ditutup. |
| Kas dihitung | Kas fisik, Kas aktual | Yang dihitung orang. Kosong bukan 0. |
| Selisih | Difference, Variance | "Kurang Rp …", "Lebih Rp …", atau "Kas cocok". |
| Perkiraan | Estimasi | Angka yang dihitung HP karena ada data yang belum masuk server. |
| Sedang mencocokkan | Rp 0, angka lama | Pengganti nominal kas selama HP belum tahu data mana yang sudah masuk server. |
| Penyebab selisih | Alasan selisih | Wajib bila kas dihitung tidak sama dengan kas seharusnya. |
| Batalkan catatan | Void, Hapus catatan | Untuk kas masuk/keluar yang salah catat. Statusnya "Dibatalkan". |
| Tunai diterima | Kas masuk (di Beranda) | Penjualan tunai ditambah cicilan piutang tunai di Beranda pemilik. |
| Batalkan | Void, Batal / Void | Aksi: "Batalkan transaksi". Status: "Dibatalkan". Alasan: "Alasan pembatalan". |
| Refund | Retur dana, Pengembalian | Aksi: "Refund", status "Direfund", "Alasan refund", "Nomor refund". |
| Kembalikan ke pembeli | Uang refund, Dana kembali | Uang yang harus diserahkan kasir setelah batalkan atau refund, satu baris per cara bayar. |
| Barangnya | Disposisi, Return disposition | Pilihan saat refund: "Kembali ke stok", "Rusak", "Tidak kembali". Dua yang terakhir tidak menambah stok. |
| Koreksi (di Detail struk) | Aksi transaksi | Bagian berisi Batalkan transaksi dan Refund, atau sebab belum bisa. |
| Semua shift saya / Shift ini | Semua shift, Shift saya | Pilihan shift di Riwayat penjualan kasir. Kasir hanya melihat transaksinya sendiri. |
| Perlu persetujuan pemilik | Manager approval, Otorisasi | |
| Kalkulator bahan | Estimator, Estimasi material | Hasilnya "Perkiraan kebutuhan". |
| Cadangan potongan | Waste | Tambahan persen untuk keramik yang terpotong. |
| Penawaran (RAB) | RAB saja, Quotation | Tulis "Penawaran (RAB)" pada judul dan kemunculan pertama, lalu "Penawaran". |
| Draf / Terkirim / Jadi penjualan / Dibatalkan / Kedaluwarsa | Draft, Sent, Converted, Expired | Status penawaran di halaman kasir. "Terkirim" berarti sudah dibagikan ke pelanggan. |
| Muat ke keranjang | Proses transaksi kasir (POS), Konversi | Penawaran menjadi isi keranjang. Keranjang yang berisi ditahan dulu dan tidak hilang. |
| Pakai di keranjang | Pilih pelanggan (di halaman Pelanggan) | Memasang pelanggan ke keranjang yang sedang dibuat. |
| Belanja terakhir lewat kamu | Total belanja, Riwayat pelanggan | Kasir hanya melihat transaksinya sendiri, jadi jangan disebut total. |

## Data, stok, dan pembelian

| Pakai | Jangan pakai | Catatan |
|---|---|---|
| Pelanggan | Customer, Member | Tanpa data pelanggan: "Pelanggan umum". Jenisnya "Biasa" atau "Kontraktor". |
| Supplier | Pemasok, Vendor | |
| Piutang | Piutang pelanggan saja bila konteks jelas; jangan "Receivable" | Uang yang belum dibayar pelanggan. |
| Pembayaran piutang | Pelunasan, Bayar hutang (untuk pelanggan) | |
| Bukti bayar | Kuitansi, Receipt | Bukti pembayaran piutang. Kasir di kertas struk, pemilik di A5. Cetakan berikutnya bertanda "Cetak ulang". |
| Tagih cepat | Quick bill, Penagihan | Menyusun pesan tagihan WhatsApp untuk satu pelanggan. |
| Uang diambil dari | Sumber dana, Refund source | Pilihan saat pemilik membatalkan pembayaran piutang tunai: shift yang terbuka, atau "Bukan dari laci". |
| Bukan dari laci | Di luar laci, Outside drawer | Uang yang dikembalikan tanpa mengurangi kas shift mana pun. Selalu dengan peringatan. |
| Hutang | Utang, Payable | Uang toko ke supplier; nama menu "Hutang supplier". |
| Pembayaran hutang | Pelunasan supplier | |
| Saldo awal | Opening balance | "Saldo awal piutang", "Saldo awal hutang". Untuk stok: jenis penyesuaian untuk stok pertama satu produk. |
| Penyesuaian | Adjustment, Koreksi saldo | |
| Barang masuk | Penerimaan barang, Incoming goods, Restok | "Catat barang masuk". |
| Pembelian | Purchase | Riwayat dan nota pembelian. |
| Nota pembelian | Faktur supplier, Invoice | |
| Produk | Item, SKU, Barang (di judul) | "SKU" hanya sebagai label kolom kode produk. |
| Sesuaikan stok | Stok opname, Stock adjustment | Nama aksi dan halaman. |
| Stok | Laporan stok, Inventory | Halaman berisi tab "Kartu stok" dan "Opname". |
| Opname | Stok opname, Stock opname | Nama jenis mutasi (hasil hitung fisik) dan nama tab di halaman Stok. Aksinya tetap "Sesuaikan stok". |
| Kartu stok | Stock card, Laporan stok | Tab daftar sisa stok per produk. |
| Mutasi stok | Stock movement, Pergerakan | Catatan keluar-masuk stok **satu** produk, dibuka dari Kartu stok atau Detail produk. |
| Pembatalan penjualan / Pembatalan pembelian | Void | Jenis mutasi. |
| Koreksi, Koreksi harga beli | Correction, Cost adjustment | Jenis mutasi. Koreksi harga beli tidak mengubah jumlah: "Stok tetap". |
| Rusak atau retur | Damage, Return | Jenis mutasi barang rusak atau dikembalikan ke supplier. Di pilihan jenis ditulis "Rusak / retur". |
| Belum pasti tersimpan | Pending, Timeout | Kiriman yang jawabannya tidak sampai. Di daftar cukup "Belum pasti" atau "Pembayaran belum pasti". Tombolnya "Periksa lagi". |
| Belum dihitung / Sesuai / Ada selisih | Pending, Match, Variance | Hasil opname bulan ini per produk. |
| Perlu restok | Stok kritis, Stok rendah, Low stock | Gabungan Menipis dan Habis. Hitungannya dari server: stok ≤ stok minimum. Kartu di Beranda masih "Stok kritis", menyusul saat Beranda disentuh. |
| Menipis / Habis | Low, Out of stock | Status per produk: Habis bila stok 0 atau kurang. |
| Tampil di kasir | Aktif/Nonaktif (sebagai sakelar) | Sakelar Detail produk. Status di daftar tetap "Nonaktif". |
| Kategori, Satuan | Category, Unit | |
| Singkatan di struk | Simbol, Symbol | Kolom di lembar satuan. Di baris daftar ditulis "Singkatan kg". |
| Cetak label | Price tag, Label harga (sebagai aksi) | Aksi mencetak label **satu** produk. |
| Label massal | Batch label, Cetak massal | Halaman mencetak label banyak produk sekaligus. |
| Cara gambar / Cara teks | Raster, ESC/POS mode | Cara mencetak label thermal. Cara teks untuk printer yang tidak mendukung gambar. |
| Harga & margin | Manajemen harga | |
| Harga beli (HPP) | HPP saja, Cost | Harga beli **per satuan** satu produk. Nilai 0 ditulis "Belum diisi", bukan Rp 0. |
| Modal (HPP) | HPP saja, COGS | **Total** modal barang terjual di laporan. Tulis "Modal (HPP)" pada kemunculan pertama. |
| Margin | Markup, Profit margin | Persen: (harga jual bersih − harga beli) ÷ harga jual bersih. |
| Laba | Profit, Margin (untuk nilai rupiah) | "Margin" hanya untuk persen. |
| Laporan | Report, Analitik | |

## Sistem dan perangkat

| Pakai | Jangan pakai | Catatan |
|---|---|---|
| Sinkronisasi | Pengiriman data, Sync, Sinkron Data, Status data, Antrean Sync | Nama halaman dan menu untuk kedua peran; tombolnya "Sinkronkan sekarang". Kalimat penjelasnya tetap memakai "terkirim" dan "belum terkirim". |
| Belum terkirim (n) / Terkirim | Pending sync, Menunggu sync, Tersinkron | Status data di perangkat. |
| Perlu ditinjau | Konflik, Sync review | Data yang ditolak server dan butuh keputusan pemilik. |
| Offline / Online | Terputus dari cloud, Tersambung cloud server | Kata serapan yang dipahami toko. |
| Data per 10.32 | Cache, Last synced | Penanda data lama saat offline. |
| Printer & pemindai | Perangkat & printer, Device settings | Nama menu; pesan error harus menyebut nama ini. |
| Kunci aplikasi | Kunci otomatis di halaman printer, Auto lock | Nama menu: kunci otomatis dan sidik jari. |
| HP kasir | Perangkat kasir, Terminal, Terminal Kasir | Nama menu dan sebutan HP yang didaftarkan untuk berjualan. |
| Kode perangkat | ID terminal, Kode terminal | Dua digit 01–99, bagian dari nomor nota. |
| Nomor perangkat | Device ID, ID perangkat | Pengenal HP (`android-…`) yang disebutkan saat meminta bantuan. |
| Daftarkan perangkat | Registrasi terminal | |
| Identitas toko | Store profile | |
| Tampilan struk | Receipt settings | |
| Faktur & surat jalan | Pengaturan dokumen, Document settings | |
| Cara bayar | Pembayaran, Payment settings | Nama menu: QRIS dan rekening transfer. |
| Diskon kasir | Aturan kasir, Batas diskon, POS policy | Nama menu. Nilainya "Maks. 10%" atau "Selalu perlu izin". |
| Printer bawaan Android | Spooler OS, Android print spooler | |
| Kabel USB | USB OTG | |
| Riwayat aktivitas | Audit log, Log operasional | |
| Impor & ekspor data | Export, Import | Nama menu; dua halamannya "Impor data" dan "Ekspor data". |
| Notifikasi | Alert, Pemberitahuan | Untuk kasir hanya berisi barang yang stoknya habis atau menipis. |
| Bantuan & info | Bantuan, Help, Support, Bantuan & dukungan, Tentang Dagara | Satu daftar untuk kedua peran: versi, HP ini, kode usaha, nomor kasir, hubungi kami, dan info untuk bantuan. Untuk pemilik juga Panduan memulai dan "HP hilang?". |
| Nomor kasir | Kode terminal | Sebutan kode perangkat (01–99) di Bantuan & info. |
| Panduan memulai | Onboarding, Setup wizard | |
