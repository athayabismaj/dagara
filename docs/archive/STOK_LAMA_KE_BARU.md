# Kartu stok, Mutasi stok, dan daftar Sesuaikan stok lama → halaman Stok baru

Ditulis sebelum `OwnerKartuStok*`, `OwnerMutasiStokScreen`, dan `ui/stockreport/` dihapus (P3a, `feat/redesign-produk-p3`),
supaya tidak ada field atau aksi yang hilang tanpa disadari. Layar baru: `ui/produk/stok/` (tab Kartu stok dan Opname) dan
`ui/produk/mutasi/`. Form Sesuaikan stok lama masih dipakai; tabelnya ditulis di P3b (`feat/redesign-produk-p3b`).

## Kartu stok

| Lama | Tempat baru | Yang berubah |
|---|---|---|
| Cari nama atau SKU | Header Stok → cari | Dicari di server, di semua produk |
| Kondisi stok: Semua, Menipis, Stok habis, Stok aman | Lembar Filter → Kondisi stok | Disaring server; ada "Perlu restok" (Menipis dan Habis) |
| Kategori produk | Lembar Filter | Disaring server |
| Urutan: Nama, Stok terendah, Stok tertinggi, Nilai tertinggi | Lembar Filter → Urutkan | "Stok terendah" menjadi "Stok paling tipis": dibandingkan dengan stok minimum masing-masing |
| Periode mutasi | Mutasi stok → pilihan periode | Tidak ada artinya di daftar stok, jadi pindah ke halaman mutasi |
| Chip outlet | Tombol outlet di header | Tampil hanya bila outlet lebih dari satu |
| Chip "Filter stok rendah" | Baris ringkasan "Perlu restok" dan Lembar Filter | Ketuk untuk menyaring |
| Total produk, Menipis, Stok habis | Kartu ringkasan | Angka dari server untuk semua produk; dulu dihitung dari baris yang sudah termuat |
| Nilai stok | Kartu ringkasan | Dari server; tidak tampil untuk yang tidak boleh melihat harga beli |
| Baris: nama, stok, stok minimum, nilai stok, status, Nonaktif | Baris Kartu stok | Produk nonaktif tampil lewat filter "Status produk" |
| Baris: foto, SKU, kategori, HPP / unit | Mutasi stok | Tidak ada di baris sesuai desain; SKU tetap bisa dicari |
| Ketuk baris | Membuka Mutasi stok | Sama; outlet yang dipilih ikut terbawa |
| Reset filter | "Hapus filter" | Sama |
| Saat offline menampilkan stok tersimpan di perangkat | Pesan "Stok butuh internet…" | **Berubah.** Isi yang sudah dimuat tetap tampil dengan keterangan waktunya; stok tersimpan tetap ada di Daftar produk |

## Mutasi stok

| Lama | Tempat baru | Yang berubah |
|---|---|---|
| Nama, foto, SKU, kategori, Nonaktif | Kepala halaman | Sama |
| Stok saat ini, Stok min., Nilai stok, status | Kartu "Stok saat ini" | Sama |
| HPP rata-rata | Kartu "Stok saat ini" → "Harga beli (HPP) … per {satuan}" | Kosong ditulis "belum diisi" |
| Rekonsiliasi: stok sistem dan saldo buku | Satu kalimat di bawah judul Riwayat mutasi | Bila berbeda, menyebut saldo buku dan menyarankan hitung ulang |
| Periode: Semua, Hari ini, Minggu ini, Bulan ini, Tanggal | Pilihan periode | Batas hari memakai zona waktu usaha, bukan selalu WIB |
| – | Total perubahan, masuk, dan keluar pada periode | Baru, dari server |
| Baris: jenis, waktu, nomor, perubahan | Baris mutasi | Pembatalan pembelian dan koreksi harga beli punya nama sendiri |
| Baris: stok sebelum → sesudah | "Sisa …" di baris; lengkapnya di rincian | |
| Baris: oleh dan catatan | Rincian (ketuk baris) | |

## Daftar Sesuaikan stok

| Lama | Tempat baru | Yang berubah |
|---|---|---|
| Cari, kategori, outlet, urutan | Header dan Lembar Filter tab Opname | Disaring server |
| Status hitung, stok fisik, selisih | Baris tab Opname | Dari server, untuk opname bulan ini |
| Nomor penyesuaian dan catatan | Mutasi stok → baris dan rincian | |
| Tombol buat penyesuaian | Tombol "Sesuaikan stok" | Form terbuka dengan pilihan produk kosong; dulu terisi produk pertama |
| Ketuk baris | Form Sesuaikan stok | Produk dan outlet baris itu sudah terpilih |

## Pintu masuk

| Dari | Tujuan sekarang |
|---|---|
| Notifikasi, lonceng, dan kotak Perlu restok | Daftar produk tersaring Perlu restok (tidak berubah) |
| Beranda Produk → "Kartu stok" dan "Sesuaikan stok" | Satu baris "Stok" |
| Detail produk → Mutasi stok | Mutasi stok baru |
| Detail produk → Sesuaikan | Form dengan produk itu |
| Detail produk → Kartu stok | Diganti "Barang masuk" dengan produk itu terpilih |
| Tombol + Beranda → Sesuaikan stok | Form, produk dipilih sendiri |
| Hasil pembatalan pembelian → Sesuaikan stok | Form dengan produk dan outlet nota itu |
| Tambah produk, stok awal gagal | Form dengan produk itu |
| `admin/reports/stock`, `?lowStock=true` | Halaman Stok tab Kartu stok (tersaring Perlu restok) |
| `admin/stock-opname` | Halaman Stok tab Opname |
