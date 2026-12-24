# Form Barang masuk lama → Barang masuk baru

Ditulis sebelum `OwnerBarangMasuk*` dan `ui/incominggoods/` dihapus (T2, `feat/redesign-transaksi-t2`), supaya tidak ada
field atau aksi yang hilang tanpa disadari. Layar baru: `ui/transaksi/barangmasuk/`.

## Field

| Form lama | Tempat baru | Yang berubah |
|---|---|---|
| Produk | Kartu barang → judul barang | Tidak lagi terisi otomatis; pencarian ke server, jadi produk ke-51 dan seterusnya bisa dipilih |
| Info produk: SKU, kategori, stok, HPP | Baris di bawah nama barang | HPP kosong ditulis "belum diisi", bukan Rp 0 |
| Satuan beli (dasar / kedua) | Kartu barang → Satuan beli | Label harga, total, stok, dan HPP ikut satuan yang dipilih |
| Jumlah masuk | Kartu barang → Jumlah masuk | Menerima koma (mis. 2,5) |
| Harga satuan | Kartu barang → Harga per {satuan} | Menyebut satuannya; tidak terisi otomatis dari HPP |
| Perkiraan stok dan HPP | Kartu barang → "Setelah disimpan" | Memakai faktor satuan dan aturan HPP server |
| Daftar item pembelian | Satu kartu per barang | Barang yang sudah ditambahkan tetap bisa diubah; dulu harus dihapus dulu |
| Outlet tujuan | Kartu Nota → Outlet | Tampil hanya bila outlet lebih dari satu |
| Supplier | Kartu Nota → Supplier | Tidak lagi terisi otomatis; pencarian ke server |
| Nomor nota | Kartu Nota → Nomor nota supplier | Dari kertas supplier; nomor pembelian dibuat server |
| – | Kartu Nota → Tanggal diterima | Baru; bawaan hari ini menurut zona waktu toko, tidak boleh di masa depan |
| Metode: Tunai / Transfer / QRIS / Hutang | Kartu Pembayaran | "Hutang" menjadi "Tempo" sesuai ISTILAH |
| Jumlah dibayar | Kartu Pembayaran → Jumlah dibayar / Uang muka (DP) | Tempo: DP boleh kosong |
| – | Kartu Pembayaran → DP dibayar lewat | Baru; server mewajibkan metode bila ada DP |
| Sisa utang ke supplier | Kartu Pembayaran → Sisa jadi hutang | Sama |
| Jatuh tempo | Kartu Pembayaran → Jatuh tempo | Dihitung dari tanggal diterima; jatuh tempo di hari yang sama sekarang terkirim |
| Catatan | Kartu Pembayaran → Catatan | Batas 1.000 karakter, sama dengan server |

## Aksi

| Aksi lama | Tempat baru |
|---|---|
| Cari produk / supplier | Lembar pilihan dengan pencarian ke server dan "Muat lagi" |
| – | Pindai barcode di kolom cari produk; kode yang cocok langsung dipilih |
| – | "Produk baru" di lembar produk → Tambah produk, lalu kembali dengan produk itu terpilih |
| Tambah supplier baru | "Tambah baru" di sebelah label Supplier; kembali dengan supplier itu terpilih |
| Tambah item pembelian | "Tambah barang" di bawah kartu barang |
| Hapus item | "Hapus" di kartu barang |
| Buat nomor | Dihapus: nomor nota berasal dari kertas supplier, dan server sudah membuat `PO-…` |
| Bayar penuh | "Bayar penuh" di sebelah Jumlah dibayar |
| Pilih jatuh tempo | Sama |
| Simpan barang masuk | Bilah bawah, tombol yang sama |
| Simpan lagi saat gagal | Tombol Simpan (pasti belum tersimpan) atau "Periksa lagi" (belum pasti) |
| Kembali dengan dialog "Buang data barang masuk?" | Dialog "Buang isian barang masuk?"; menu samping tablet melewati pemeriksaan yang sama |
| Pesan "Barang masuk tersimpan (PO-…)" | Toast yang sama di layar asal |
| Kembali ke Detail produk tanpa memperbarui isinya | Layar asal memuat ulang saat dibuka lagi |
