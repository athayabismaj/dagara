#!/usr/bin/env python3
"""Membaca dan mengirim isi salinan penyelamatan Dagara (docs/PENYELAMATAN_DATA.md).

Pakai:
    python3 -I scripts/salinan-penyelamatan.py lihat dagara-penyelamatan-….zip
    python3 -I scripts/salinan-penyelamatan.py kirim dagara-penyelamatan-….zip --server https://… --usaha kode --kasir nama

`lihat` tidak menyentuh jaringan. `kirim` mengirim data yang belum terkirim milik satu kasir, dengan isi, kunci, dan identitas
HP yang sama seperti aplikasinya, sehingga yang sudah pernah sampai tidak tercatat dua kali. Kata sandi kasir ditanyakan dan
tidak disimpan. Berkas `.db` hasil perbaikan (`sqlite3 … ".recover"`) juga bisa dibaca; beri identitas HP dengan --perangkat.
"""
import argparse
import getpass
import json
import os
import sqlite3
import sys
import tempfile
import urllib.error
import urllib.request
import zipfile
from datetime import datetime

ALAMAT = {
    ("CUSTOMER", "CREATE"): "/api/v1/customers",
    ("CASH_SESSION", "CREATE"): "/api/v1/sync/cash-sessions/open",
    ("CASH_SESSION", "UPDATE"): "/api/v1/sync/cash-sessions/close",
    ("CASH_EXPENSE", "CREATE"): "/api/v1/sync/cash-expenses",
    ("CASH_IN", "CREATE"): "/api/v1/sync/cash-ins",
    ("TRANSACTION", "CREATE"): "/api/v1/sync/checkouts",
}
NAMA = {
    "/api/v1/customers": "Pelanggan baru",
    "/api/v1/sync/cash-sessions/open": "Buka shift",
    "/api/v1/sync/cash-sessions/close": "Tutup shift",
    "/api/v1/sync/cash-expenses": "Kas keluar",
    "/api/v1/sync/cash-ins": "Kas masuk",
    "/api/v1/sync/checkouts": "Penjualan",
}
QUERY = {
    "belumTerkirim": "SELECT * FROM sync_queue WHERE status <> 'SYNCED'",
    "transaksiDiparkir": "SELECT * FROM checkout_drafts",
    "belumPasti": "SELECT * FROM pending_submissions",
    "shift": "SELECT * FROM local_cash_sessions WHERE status = 'OPEN' OR syncStatus <> 'SYNCED'",
}
# Keadaan layar, bukan kiriman; sama dengan PendingSubmissionScopes.isScreenState.
KEADAAN_LAYAR = (
    "last-sale", "shift-copy:", "shift-entries:", "shift-closed-by-other", "customer-create",
    "product-pricing:", "product-create:", "product-edit:",
)


def baca_database(jalur):
    sambungan = sqlite3.connect(jalur)
    sambungan.row_factory = sqlite3.Row
    try:
        return {nama: [dict(baris) for baris in sambungan.execute(query)] for nama, query in QUERY.items()}
    finally:
        sambungan.close()


def baca(jalur):
    """Isi salinan dan keterangannya. Berkas asli tidak pernah ditulis."""
    if not zipfile.is_zipfile(jalur):
        with tempfile.TemporaryDirectory() as folder:
            tiruan = os.path.join(folder, "dagara_local.db")
            with open(jalur, "rb") as asal, open(tiruan, "wb") as tujuan:
                tujuan.write(asal.read())
            return baca_database(tiruan), {}
    with zipfile.ZipFile(jalur) as salinan, tempfile.TemporaryDirectory() as folder:
        info = json.loads(salinan.read("info.json"))
        utama = None
        for nama in salinan.namelist():
            if nama.startswith("database/"):
                tujuan = os.path.join(folder, os.path.basename(nama))
                with open(tujuan, "wb") as berkas:
                    berkas.write(salinan.read(nama))
                if tujuan.endswith(".db"):
                    utama = tujuan
        try:
            return baca_database(utama), info
        except (sqlite3.DatabaseError, TypeError) as masalah:
            if "data.json" not in salinan.namelist():
                sys.exit(f"Database di salinan tidak terbaca ({masalah}). Perbaiki dulu; lihat docs/PENYELAMATAN_DATA.md.")
            print(f"Database tidak terbaca utuh ({masalah}); memakai data.json.", file=sys.stderr)
            isi = json.loads(salinan.read("data.json"))
            return {nama: isi.get(nama) or [] for nama in QUERY}, info


def alamat(baris):
    return ALAMAT.get((baris["entityType"], baris["operation"]))


def urutan(baris):
    """Sama dengan V1SyncEngine.SEND_ORDER."""
    tujuan = alamat(baris) or ""
    tingkat = 1 if tujuan.endswith("/open") else 3 if tujuan.endswith("/close") else 2
    return (baris["entityType"] != "CUSTOMER", baris["eventAt"], tingkat, baris["id"])


def waktu(milidetik):
    return datetime.fromtimestamp(milidetik / 1000).strftime("%d-%m-%Y %H.%M")


def ringkas(baris):
    isi = json.loads(baris["payloadJson"])
    keterangan = isi.get("receiptNumber") or isi.get("name") or isi.get("description") or ""
    nominal = (isi.get("totals") or {}).get("total", isi.get("amount", isi.get("openingCash", isi.get("closingCash"))))
    rupiah = f"Rp {nominal:,}".replace(",", ".") if isinstance(nominal, int) else ""
    return f"{NAMA.get(alamat(baris), baris['entityType'])} {keterangan} {rupiah}".strip()


def keranjang(baris):
    parkir = json.loads(baris["heldCartsJson"] or "{}").get("carts", [])
    aktif = json.loads(baris["activeCartJson"] or "{}")
    return parkir + ([dict(aktif, note="(sedang dibuka)")] if aktif.get("items") else [])


def lihat(isi, info):
    if info:
        print(f"HP {info['deviceId']}, aplikasi {info['appVersion']}, database versi {info['databaseVersion']}, sebab {info['reason']}")
    antrean = sorted(isi["belumTerkirim"], key=urutan)
    print(f"\nBelum terkirim: {len(antrean)}")
    for baris in antrean:
        print(f"  [{baris['status']}] kasir {baris['ownerUserId']}, {waktu(baris['eventAt'])}: {ringkas(baris)}")
    print("\nTransaksi diparkir:")
    for baris in isi["transaksiDiparkir"]:
        for pesanan in keranjang(baris):
            print(f"  kasir {baris['ownerUserId']}: {pesanan.get('note') or '(tanpa catatan)'}")
            for barang in pesanan["items"]:
                print(f"    {barang.get('quantity')} x {barang.get('productName') or barang.get('productId')}")
    print("\nBelum pasti (periksa dulu di riwayat server sebelum mencatat ulang):")
    for baris in isi["belumPasti"]:
        if baris["scope"].startswith(KEADAAN_LAYAR):
            continue
        print(f"  kasir {baris['ownerUserId']}, {waktu(baris['createdAt'])}: {baris['scope']} [{baris['status']}] kunci {baris['idempotencyKey']}")
    print("\nShift terbuka atau belum terkirim:")
    for baris in isi["shift"]:
        print(f"  kasir {baris['cashierUserId']}, dibuka {waktu(baris['openedAt'])}: {baris['status']}")


def minta(server, jalur, badan, perangkat, token=None):
    kepala = {"Content-Type": "application/json; charset=utf-8", "X-Device-Id": perangkat}
    if token:
        kepala["Authorization"] = f"Bearer {token}"
    try:
        with urllib.request.urlopen(urllib.request.Request(server + jalur, badan.encode(), kepala), timeout=30) as jawaban:
            return jawaban.status, json.loads(jawaban.read() or b"{}")
    except urllib.error.HTTPError as salah:
        try:
            return salah.code, json.loads(salah.read() or b"{}")
        except ValueError:
            return salah.code, {}


def kirim(isi, info, pilihan):
    perangkat = pilihan.perangkat or info.get("deviceId")
    if not perangkat:
        sys.exit("Identitas HP tidak ada di berkas ini. Isi --perangkat dengan nomor perangkat yang lama.")
    server = pilihan.server.rstrip("/")
    if not server.startswith("https://") and not server.startswith("http://127.0.0.1"):
        sys.exit("Alamat server harus https.")
    masuk = json.dumps({
        "tenantCode": pilihan.usaha, "username": pilihan.kasir, "deviceId": perangkat,
        "password": getpass.getpass(f"Kata sandi kasir {pilihan.kasir}: "),
    })
    kode, jawaban = minta(server, "/api/v1/auth/cashier/login", masuk, perangkat)
    if kode != 200:
        sys.exit(f"Gagal masuk: HTTP {kode} {(jawaban.get('error') or {}).get('code', '')}")
    token, pengguna = jawaban["data"]["accessToken"], jawaban["data"]["user"]["id"]
    milik = [b for b in sorted(isi["belumTerkirim"], key=urutan) if b["ownerUserId"] == pengguna and b["status"] != "IN_REVIEW" and alamat(b)]
    for baris in milik:
        print(f"  {waktu(baris['eventAt'])}: {ringkas(baris)}")
    if not milik or input(f"{len(milik)} data akan dikirim ke {server}. Ketik KIRIM untuk melanjutkan: ") != "KIRIM":
        sys.exit("Tidak ada yang dikirim.")
    gagal = 0
    for baris in milik:
        kode, jawaban = minta(server, alamat(baris), baris["payloadJson"], perangkat, token)
        berhasil = 200 <= kode < 300
        gagal += not berhasil
        keterangan = (jawaban.get("data") or {}).get("status", "") if berhasil else (jawaban.get("error") or {}).get("code", "")
        print(f"  {'OK' if berhasil else 'GAGAL'} {kode} {keterangan}: {ringkas(baris)}")
        if kode in (401, 403, 429) or kode >= 500:
            sys.exit("Berhenti. Jalankan lagi setelah masalahnya selesai; yang sudah terkirim tidak tercatat dua kali.")
    sys.exit(1 if gagal else 0)


def main():
    pembaca = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    perintah = pembaca.add_subparsers(dest="perintah", required=True)
    perintah.add_parser("lihat").add_argument("berkas")
    pengirim = perintah.add_parser("kirim")
    pengirim.add_argument("berkas")
    pengirim.add_argument("--server", required=True)
    pengirim.add_argument("--usaha", required=True, help="kode usaha")
    pengirim.add_argument("--kasir", required=True, help="nama pengguna kasir")
    pengirim.add_argument("--perangkat", help="nomor perangkat lama, bila tidak ada di berkasnya")
    pilihan = pembaca.parse_args()
    isi, info = baca(pilihan.berkas)
    lihat(isi, info) if pilihan.perintah == "lihat" else kirim(isi, info, pilihan)


if __name__ == "__main__":
    main()
