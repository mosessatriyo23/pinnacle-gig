# Product Gap Analysis — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 16

## Posisi produk
Pengelola proyek dan tugas untuk freelancer Indonesia, dengan agen AI yang mengubah brief klien (chat WA/email) menjadi proyek, tugas, jadwal, penawaran, dan draf email. Semua aksi harus disetujui pengguna dulu. **Pembedanya** adalah alur "brief → rencana yang bisa ditinjau → eksekusi aman + undo". Kebanyakan to-do app dengan AI tidak punya ini.

## Kelengkapan inti

| Kemampuan | Status |
|---|---|
| Proyek (klien, fee, kuota revisi, scope) | ✅ |
| Tugas (deadline, prioritas, progres, estimasi jam) | ✅ |
| Kapasitas mingguan | ✅ (tool `check_capacity`, 12 minggu) |
| Agen brief → rencana → eksekusi + undo + log | ✅ |
| Penawaran HTML + draf email | ✅ |

## Celah (urut nilai untuk pengguna dan lomba)

| # | Prioritas | Celah | Kenapa penting | Ukuran |
|---|---|---|---|---|
| G-1 | **P0** | **Distribusi:** Release belum ada (OPS-1) | Tanpa ini juri tidak bisa mencoba | Kecil |
| G-2 | P1 | **Profil freelancer di penawaran** (nama, kontak, nomor penawaran, masa berlaku, pajak opsional) | Penawaran saat ini belum bisa langsung dikirim ke klien (UX-8) | Kecil–sedang |
| G-3 | P1 | **Siklus hidup jendela yang benar** (tutup = keluar, minimize) | Kesan pertama juri (UX-1, UX-2) | Kecil |
| G-4 | P2 | **Ekspor / hapus data dan akun** | Kepercayaan dan UU PDP (privacy P-2) | Sedang |
| G-5 | P2 | **Pengingat deadline** (notifikasi Windows saat aplikasi terbuka) | Nilai harian untuk freelancer | Sedang |
| G-6 | P3 | **Pelacakan pembayaran / invoice** setelah penawaran disetujui | Alur kerja freelancer berlanjut ke tagihan | Besar |
| G-7 | P3 | **Ganti PIN / lupa PIN** | Pemulihan (UX-7) | Kecil |

## Rekomendasi
Sebelum penjurian, cukup G-1, G-2, dan G-3. Ketiganya kecil dan langsung terlihat juri. G-4 dan seterusnya masuk roadmap setelah lomba.
