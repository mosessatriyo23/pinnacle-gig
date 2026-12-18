# Cost Analysis & Right-Sizing — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 13

## Komponen biaya

| Komponen | Model biaya | Kontrol saat ini |
|---|---|---|
| Claude API (`claude-opus-5-5`) | $4 / $20 per juta token input/output; cache read $0.20/MTok *(skill `claude-api`, cache 2026-11-03)* | Effort `medium` (agen) dan `low` (bantuan AI); `max_tokens` 16000/2048; maksimal 10 iterasi |
| Cloudflare Worker | Paket gratis / per request *(batas paket tidak dicek live)* | – |
| GitHub Actions | Gratis untuk repo publik | – |

## Perkiraan biaya per run agen (estimasi dari kode, belum diukur)
- Prefix yang dikirim ulang setiap iterasi: system prompt ~2.000 karakter + deskripsi dan skema 10 tool ~4.400+ karakter, kira-kira **2–3 ribu token**.
- Riwayat bertambah setiap iterasi dengan hasil tool (daftar proyek/tugas dalam JSON) dan blok thinking.
- Run tipikal 4–6 iterasi: kira-kira **30–60 ribu token input kumulatif** dan **5–10 ribu token output** (termasuk thinking pada effort medium).
- **Sekitar $0,20–0,45 per run.** 100 run percobaan juri ≈ $20–45.

Angka ini perkiraan. Aplikasi **tidak mencatat `usage`** dari respons (tidak ada `inputTokens`/`outputTokens` di kode), jadi biaya nyata tidak terlihat dari dalam aplikasi.

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi | Perkiraan hemat |
|---|---|---|---|---|---|
| C-1 | Medium | **Tidak ada batas biaya di sisi proxy.** Siapa pun yang memegang kode akses bisa mengirim permintaan tanpa batas. Field mahal (`speed:"fast"` 2×, server tools) ikut diteruskan. | `proxy/worker.js:46-77` | Lihat security M-3: whitelist field, rate limit per menit, batas body. **Pasang batas belanja bulanan di Claude Console.** | Membatasi kerugian terburuk |
| C-2 | Low | **Prompt caching tidak dipakai.** Dalam loop sampai 10 iterasi, seluruh riwayat dikirim ulang dengan harga penuh. Caching tidak otomatis dan butuh `cache_control`. | `AgentOrchestrator.java:126-135` (tidak ada `cacheControl`) | Aktifkan auto-caching top-level (`cache_control: {type: "ephemeral"}`) supaya riwayat yang sama dibaca dari cache di iterasi berikutnya. Verifikasi lewat `usage.cache_read_input_tokens > 0`. Prefix sistem+tools mungkin di bawah batas minimum cache, tapi riwayat yang tumbuh akan melewatinya. | Diperkirakan 30–60% biaya input per run (perlu diukur) |
| C-3 | Low | **Tidak ada pencatatan `usage`.** | – | Simpan `input_tokens`, `output_tokens`, `cache_read_input_tokens` per run di `agent_log` atau log file, lalu tampilkan di Log Aktivitas ("run ini ≈ $0,23"). | Visibilitas |
| C-4 | Info | **Pemilihan model.** Opus 5.5 di effort medium pantas untuk perencanaan multi-langkah dengan tool. Bantuan AI satu langkah (saran deskripsi, prioritas) sudah memakai effort `low`. Pilihan model yang lebih murah untuk bantuan AI adalah keputusan tim dan harus diukur dulu. | `AiService.java:83-86` | Jangan diubah sebelum ada eval kecil (10–20 contoh). | – |

## Rekomendasi urut
1. Batas belanja di Console + perketat proxy (C-1). Wajib sebelum kode akses dibagikan.
2. Catat `usage` (C-3), lalu aktifkan caching (C-2) dan bandingkan.
