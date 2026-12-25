#!/usr/bin/env python3
"""Pastikan alat pengembang tidak ikut terpasang di APK rilis.

Pakai:
    python3 -I scripts/periksa-apk-rilis.py app/build/outputs/apk/release/app-release.apk

Skrip hanya membaca isi APK (tidak butuh keystore, sandi, atau local.properties). Setiap teks yang
dipakai kode ada di dalam berkas DEX, jadi alat yang hanya disembunyikan tombolnya tetap ketahuan.
Keluar dengan kode 1 bila ada yang terlarang atau APK-nya tidak bisa diperiksa.
"""
import re
import sys
import zipfile

# Teks -> alasannya. Hanya teks yang tidak mungkin dipakai fitur pengguna.
TERLARANG = {
    b"Server Dev": "tombol/dialog server pengembang",
    b"Server dev": "tombol/dialog server pengembang",
    b"server dev": "tombol/dialog server pengembang",
    b"dagara_dev_server_config": "penyimpanan alamat server pengembang",
    b"DevServerConfig": "kelas server pengembang",
    b"dev_base_url": "alamat server pengembang",
    b"Data mentah (pengembang)": "isi kiriman mentah",
    b"ID pengguna disalin": "ID pengguna di Profil",
    b"okhttp3/logging": "pencatat isi permintaan jaringan",
}
# Bukti bahwa berkas yang dibaca memang APK Dagara dan isinya terbaca.
WAJIB = [b"api/v1/"]
# Milik pustaka: alamat bawaan Sentry Spotlight (mati di rilis) dan alamat semu Retrofit.
MILIK_PUSTAKA = {b"http://10.0.2.2:8969/stream", b"http://localhost:8969/stream", b"http://localhost/"}
EMULATOR = re.compile(rb"10\.0\.2\.2(?!:8969/stream)")
ALAMAT_LOKAL = re.compile(rb"https?://(?:localhost|127\.|10\.\d|192\.168\.|172\.(?:1[6-9]|2\d|3[01])\.)[\w.:/-]*")


def periksa(jalur):
    masalah = []
    with zipfile.ZipFile(jalur) as apk:
        dex = [n for n in apk.namelist() if re.fullmatch(r"classes\d*\.dex", n)]
        if not dex:
            return [f"tidak ada berkas DEX di {jalur}"], 0
        ditemukan = set()
        for nama in dex:
            isi = apk.read(nama)
            ditemukan.update(t for t in WAJIB if t in isi)
            for teks, alasan in TERLARANG.items():
                if teks in isi:
                    masalah.append(f"{nama}: \"{teks.decode()}\" ({alasan})")
            if EMULATOR.search(isi):
                masalah.append(f"{nama}: \"10.0.2.2\" (alamat emulator)")
            for cocok in sorted(set(ALAMAT_LOKAL.findall(isi)) - MILIK_PUSTAKA):
                masalah.append(f"{nama}: alamat lokal {cocok.decode(errors='replace')}")
        for teks in WAJIB:
            if teks not in ditemukan:
                masalah.append(f"teks pembanding \"{teks.decode()}\" tidak ada; pemeriksaan tidak bisa dipercaya")
    return masalah, len(dex)


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    try:
        masalah, jumlah = periksa(sys.argv[1])
    except (OSError, zipfile.BadZipFile) as salah:
        print(f"GAGAL: {salah}")
        return 1
    if masalah:
        print(f"GAGAL: {len(masalah)} temuan di {sys.argv[1]}")
        print("\n".join(f"  - {m}" for m in masalah))
        return 1
    print(f"LULUS: {jumlah} berkas DEX diperiksa, tidak ada alat pengembang di {sys.argv[1]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
