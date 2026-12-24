# Cetak label dan Label massal lama → lembar dan halaman baru

Ditulis sebelum berkas lama dihapus di P4 (`feat/redesign-produk-p4`), supaya tidak ada field atau aksi yang hilang tanpa
disadari. Lama: `OwnerCetakLabelModal`, `OwnerBatchPriceTagModal`, `OwnerLabelSharedComponents`, `OwnerProdukShared`,
`BatchPriceTagQueue`, `LabelMassalProgressDialog`, `LabelProductLoader`, `PriceTagPrintHelper`, `PriceTagLabelFormatter`.
Baru: `ui/produk/label/` (layar), `data/printer/label/` (gambar, PDF, antrean), `domain/pricing/LabelPrice.kt`.

## Cetak label (dari Detail produk)

| Lama | Tempat baru | Yang berubah |
|---|---|---|
| Isi label: harga + barcode, atau barcode + SKU | Sama, paling atas | Offline hanya barcode + SKU |
| Pratinjau | Sama | Digambar oleh kode yang sama dengan hasil cetaknya |
| Jumlah label | Sama, angkanya bisa diketik | Batas 50 menjadi 999; dulu lebih dari 50 dipotong diam-diam |
| PDF A4 | Sama | Dibuat di luar thread utama; halaman bisa diminta ulang |
| Cetak thermal | Sama | Dikirim per label, ada kemajuan, Hentikan, dan lanjutkan |
| Pesan berhasil dan gagal | Panel kemajuan di tempat tombol cetak | Ada jalan keluar: pilih printer, izinkan Bluetooth, coba lagi |

## Label massal (dari Daftar produk)

| Lama | Tempat baru | Yang berubah |
|---|---|---|
| Dialog "Menyiapkan label" | Keadaan memuat di halaman | - |
| Cari nama, SKU, kategori | Langkah 1 | - |
| Tab Semua dan Dipilih | Langkah 1 dan daftar di langkah 2 | - |
| Pilih semua, Batal pilih | "Pilih semua", "Kosongkan"; saat mencari hanya hasil pencarian | - |
| Isi label, pratinjau | Langkah 2 | - |
| Ketuk pratinjau untuk ganti produk | Ketuk baris produk | - |
| Foto produk di baris | Tidak ada | Mengikuti desain |
| 1 label per produk | 1-99, bisa berbeda per produk | - |
| PDF A4, Cetak thermal | Bilah bawah langkah 2 | PDF paling banyak 3.600 label (200 halaman) |

## Isi label

| Lama | Baru |
|---|---|
| Nama toko | Nama usaha · cabang |
| Nama produk (thermal: huruf besar semua) | Seperti tertulis di produk, paling banyak 2 baris |
| Harga jual sebelum diskon | Harga yang dibayar di kasir untuk satu satuan dasar; harga lama dicoret bila diskon; "Termasuk PPN n%" bila usaha memakai pajak |
| Satuan | "/ sak" di belakang harga; label tanpa harga menulisnya di kanan bawah |
| Barcode: 12 angka dicetak sebagai EAN-13, huruf yang tidak didukung dibuang diam-diam | Selalu terbaca persis SKU; yang tidak bisa dibaca ditanyakan sebelum mencetak |
| Tanggal cetak (thermal) | Hanya di cara teks |
| Kertas selalu dipotong | Mengikuti "potong otomatis" di Pengaturan |
