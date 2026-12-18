# Privacy & Data Protection Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 03

## Konteks hukum
Target penggunanya freelancer di Indonesia, jadi regulasi yang relevan adalah **UU No. 27/2022 tentang Pelindungan Data Pribadi (UU PDP)**. GDPR/CCPA tidak relevan kecuali ada klien di luar negeri. *Detail ketentuan UU PDP tidak diambil live hari ini. Ini berdasarkan pengetahuan bawaan dan mungkin sudah usang.*

Posisi peran:
- Freelancer = pengendali data untuk data kliennya.
- Pinnacle Gig = alat lokal.
- Anthropic, dan Cloudflare di mode proxy = pemroses/sub-pemroses saat fitur AI dipakai.

## Inventaris data pribadi

| Data | Subjek | Lokasi | Retensi | Bukti |
|---|---|---|---|---|
| Username + hash password | Pengguna | `users` | Selamanya, tanpa fitur hapus akun | `DatabaseUtil.java:67-70` |
| Nama klien, fee, scope | Klien | `kategori` | Sampai proyek dihapus | `DatabaseUtil.java:99-102` |
| Isi brief / chat WA klien | Klien | Memori. Sebagian tersimpan di `agent_log.input_json` dan `summary` | `agent_log` selamanya | `PlanExecutor.java:200-215` |
| Brief + daftar proyek/tugas | Klien, pengguna | **Dikirim ke Anthropic** (lewat Cloudflare di mode proxy) | Mengikuti kebijakan Anthropic | `AgentOrchestrator.java:251-255`, `PinnacleTools.java:113-176` |
| Penawaran / draf email | Klien | `~/PinnacleGig/output/` | Selamanya | `PinnacleTools.java:512-518` |

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| P-1 | Low | **Pengiriman ke pihak ketiga sudah diberitahukan di UI, tapi tidak ada pemberitahuan privasi tertulis.** Layar Agen sudah menyebut "Teks brief dikirim ke Claude (Anthropic) untuk dianalisis" ✅. README dan aplikasi belum menjelaskan bahwa data proyek/tugas juga ikut dikirim lewat tool READ, bahwa mode proxy melewati Cloudflare, dan bahwa bantuan AI satu langkah juga mengirim judul/deskripsi tugas. | `AgentController.java:205`, `AiService.java:23-73` | Tambahkan bagian "Privasi" di README dan tautan "Data apa yang dikirim?" di layar Agen. Sarankan pengguna menghapus nomor telepon dari brief sebelum ditempel. |
| P-2 | Low | **Tidak ada cara menghapus akun, mengekspor data, atau membersihkan log agen.** Ini menyulitkan pemenuhan hak subjek data (hapus/akses). | Tidak ada fitur di `controller/*` | Tambahkan "Hapus akun & semua data" dan "Ekspor data (JSON/CSV)". Beri batas retensi `agent_log`, misalnya 180 hari, atau tombol bersihkan log. |
| P-3 | Low | **Database dan output tidak terenkripsi.** Untuk aplikasi desktop di laptop pribadi ini wajar. Risikonya muncul kalau laptop hilang atau folder ikut tersinkron ke cloud. | `DatabaseUtil.java:14-15` | Cantumkan di README. Opsional: sarankan BitLocker. |
| P-4 | Info | **Proxy tidak mencatat body request** ✅. Worker tidak memakai `console.log`, dan header respons yang membocorkan detail akun difilter. | `proxy/worker.js:79-85` | Pertahankan. Jangan aktifkan Workers Logs untuk body. |

## Kesimpulan
Tidak ada temuan berisiko tinggi. Desainnya lokal dan ada pemberitahuan di UI. Celah utamanya ada di dokumentasi privasi dan fitur hak subjek data (hapus/ekspor). Keduanya menjadi penting kalau aplikasi dipakai di luar lomba.
