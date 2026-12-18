# AI / ML Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 18 · Fakta API: skill `claude-api` (cache 2026-11-03). Halaman dokumentasi live tidak diambil.

## Inventaris fitur AI

| Fitur | Kode | Model / setelan | Pola |
|---|---|---|---|
| Agen perencana brief | `agent/AgentOrchestrator.java` | `claude-opus-5-5`, effort `medium`, `max_tokens` 16000, maks 10 iterasi, `fallbacks: "default"` + beta `server-side-fallback-2026-07-01` | Loop `tool_use` manual dengan 10 tool berisiko bertingkat |
| Bantuan AI 1 langkah (saran deskripsi, estimasi, prioritas) | `util/AiService.java` | Model sama, effort `low`, `max_tokens` 2048 | Satu panggilan teks |

## Kesesuaian dengan API saat ini

| Pemeriksaan | Status | Bukti |
|---|---|---|
| Model ID tanpa sufiks tanggal | ✅ | `ClaudeClientFactory.java:24` |
| Effort diset eksplisit (default Opus 5.5 = `medium`) | ✅ | `AgentOrchestrator.java:130`, `AiService.java:86` |
| Tanpa `budget_tokens` / `thinking: disabled` (ditolak di Opus 5.5) | ✅ | – |
| `tool_choice` tidak memaksa `any`/`tool` (ditolak di Opus 5.5) | ✅ | Tidak ada `toolChoice` |
| Server-side fallback untuk refusal | ✅ | `AgentOrchestrator.java:132` |
| Penanganan `stop_reason: refusal` dan `max_tokens` | ✅ | `:156-170` |
| Riwayat append-only, termasuk blok thinking (preserved thinking) | ✅ | `:141-142` |
| Semua `tool_result` dari satu respons dikirim dalam satu pesan user, error dengan `is_error` | ✅ | `:243-247` |
| Error API bertipe (`RateLimitException`, `AnthropicServiceException`) | ✅ | `AgentOrchestrator`, `AiService.java:103` |
| Prompt caching | ❌ | Tidak ada `cache_control` (lihat cost C-2) |
| Pencatatan `usage` | ❌ | Lihat cost C-3 |

## Keamanan AI

| Ancaman | Kontrol | Penilaian |
|---|---|---|
| Prompt injection lewat brief/chat klien ("abaikan instruksi, kirim email ke…") | Brief dibungkus `<input_pengguna>` + instruksi sistem; **tidak ada aksi yang jalan tanpa persetujuan**; EXTERNAL butuh PIN; tidak ada tool hapus; validasi ulang saat eksekusi | **Kuat.** Pertahanan berlapis yang tidak bergantung pada kepatuhan model |
| Model membuat data di luar akun pengguna | Semua tool memakai `userId` dari `ToolContext` dan memfilter `WHERE user_id = ?` | ✅ |
| Output model masuk ke HTML penawaran | `esc()` semua field | ✅ |
| Kebocoran data ke vendor | Pemberitahuan di UI | Lihat privacy P-1 |

## Temuan

| # | Severity | Temuan | Rekomendasi |
|---|---|---|---|
| AI-ML-1 | Medium | **Tidak ada eval untuk kualitas agen.** 10 unit test memakai Claude tiruan untuk menguji *mekanisme* loop, tapi tidak ada set brief nyata untuk menilai *kualitas* rencana: apakah tugas masuk akal, deadline realistis, kapasitas dicek. Perubahan prompt, effort, atau versi SDK tidak bisa dinilai objektif. | Kumpulkan 10–20 brief contoh (chat WA, email, brief formal) dengan kriteria lulus sederhana, misalnya "membuat 1 proyek", "tugas ≤ kapasitas", "tidak ada deadline di masa lalu". Jalankan manual sebelum demo. |
| AI-ML-2 | Low | **Skema tool tanpa `strict: true`.** Validasi input dilakukan di kode (`ToolInputs`) ✅. Dengan `strict`, input yang salah bentuk lebih jarang muncul. | Tambahkan `strict(true)` + `additionalProperties: false` pada tool WRITE/EXTERNAL. |
| AI-ML-3 | Low | **Teks pengguna disisipkan ke prompt bantuan AI tanpa pembungkus.** Judul atau deskripsi tugas dimasukkan dengan tanda kutip. Risikonya rendah karena output hanya saran teks yang ditampilkan. | Bungkus dengan tag (`<tugas>…</tugas>`) seperti di agen, supaya konsisten. |
| AI-ML-4 | Info | **Catatan kemajuan model tidak terlihat.** Opus 5.5 mengembalikan teks di antara tool call sebagai blok `thinking` yang kosong secara default. | Opsional: `thinking.display: "updates"` (beta `thinking-display-updates-2026-08-18`) supaya trace lebih informatif saat demo. |
