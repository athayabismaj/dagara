# Form produk lama → Tambah produk dan Edit produk

Ditulis sebelum `OwnerTambahProduk*` dan `ProductForm*` dihapus (tahap 2b, `feat/redesign-produk-p2b`), supaya tidak ada
field atau aksi yang hilang tanpa disadari. Layar baru: `ui/produk/form/`.

## Field

| Form lama | Tempat baru | Yang berubah |
|---|---|---|
| Nama produk | Kartu Produk → Nama produk | Batas 200 byte, sama dengan server |
| SKU | Kartu Produk → SKU | Menerima alat pemindai; di Edit sekarang bisa diubah (dulu terkunci) |
| Kategori | Kartu Produk → Kategori | Tidak lagi terisi otomatis dengan kategori pertama |
| Satuan / Satuan dasar | Kartu Satuan → Satuan dasar | Tidak lagi terisi otomatis; terkunci bila produk punya riwayat |
| Sakelar Satuan kedua (grosir) | Kartu Satuan → Satuan kedua untuk grosir | Isian tetap ada bila sakelar dimatikan lalu dinyalakan lagi |
| Satuan kedua | Kartu Satuan → Satuan kedua | Satuan dasar tidak ikut ditawarkan |
| Isi per satuan kedua | Kartu Satuan → Isi per … | Harus lebih dari 1 (dulu cukup lebih dari 0) |
| Harga beli | Kartu Harga → Harga beli (HPP) | Dulu diketik tetapi tidak pernah dikirim; sekarang tersimpan. Edit meminta alasan |
| Harga retail + margin | Kartu Harga → Harga retail | Margin memakai rumus yang sama dengan Daftar dan Edit harga |
| Harga kontraktor + margin | Kartu Harga → Harga kontraktor | Kosong tetap berarti "Ikut harga retail" |
| Diskon katalog: jenis dan nilai | Kartu Harga → Diskon katalog | "Tidak ada" sekarang benar-benar menghapus diskon |
| Stok minimum | Kartu Stok → Stok minimum | Sama |
| Foto | Kartu foto paling atas | Tersimpan di berkas sementara, jadi tidak hilang bila aplikasi ditutup sistem |
| – | Kartu Harga → Harga grosir | Baru di Tambah produk; di Edit produk hanya ringkasan dan tautan ke Edit harga |
| – | Kartu Stok → Stok awal | Baru, hanya di Tambah produk |
| – | Tampil di kasir | Baru di Edit produk; ikut tombol Simpan |

## Aksi

| Aksi lama | Tempat baru |
|---|---|
| Galeri, Kamera | Ketuk kartu foto → lembar "Pilih dari galeri" / "Ambil foto" |
| Hapus foto, dengan dialog konfirmasi | Lembar foto → "Hapus foto"; baru berlaku setelah Simpan, jadi dialognya tidak perlu |
| Coba lagi unggah foto | "Lanjutkan" (Tambah) atau Simpan lagi (Edit); hanya fotonya yang dikirim ulang |
| Keterangan "Aktif saat online" | Petunjuk di atas tombol: "Menyimpan butuh internet. Isian tetap ada." |
| Buat SKU | Dihapus: SKU kosong diberi nomor `PRD-…` oleh server |
| Cari kategori / satuan | Lembar pilihan; kolom cari muncul bila isinya 9 atau lebih |
| – | "Tambah baru" kategori dan satuan tanpa meninggalkan formulir |
| Simpan produk / Simpan perubahan | Bilah bawah, tombol yang sama |
| Coba lagi saat simpan gagal | Tombol Simpan (pasti belum tersimpan) atau "Periksa lagi" (belum pasti) |
| Coba lagi saat gagal memuat | "Coba lagi" di layar gagal memuat |
| Kembali dengan dialog "Buang data produk?" | Dialog "Buang isian produk?" / "Buang perubahan produk?" |
| Menu samping tablet dengan dialog yang sama | Menu samping Produk, lewat pemeriksaan yang sama |
| Kartu "Produk baru" / "Perbarui data produk" | Dihapus: hanya teks promosi |
| Cabang form untuk selain pemilik | Dihapus: halaman ini hanya untuk akun dengan izin kelola stok |
