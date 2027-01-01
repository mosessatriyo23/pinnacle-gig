# Arsitektur Sistem — Pinnacle Gig

[Audit Index](audits/README.md)

Tanggal: 2026-12-19 · Commit: `50fbcbb0f685767af8bea08a7c4327aa94567bfb`

Dokumen ini memotret kondisi sistem saat ini dan ditimpa setiap kali audit dijalankan. Semua isinya disimpulkan dari kode.

## Ringkasan

Pinnacle Gig adalah aplikasi **desktop JavaFX** (Java 17, satu pengguna per sesi OS) untuk freelancer. Aplikasi ini menyimpan proyek dan tugas di **SQLite lokal** dan memakai **agen Claude** (Anthropic Java SDK) untuk menyusun rencana kerja dari brief klien. Semua perubahan data dari agen harus disetujui pengguna dulu. Untuk juri, panggilan ke Claude lewat **proxy Cloudflare Worker** sehingga API key tidak pernah ada di aplikasi.

## Stack

| Lapisan | Teknologi | Bukti |
|---|---|---|
| Bahasa / runtime | Java 17 (JPMS, `module-info.java`) | `To-DoListFix/pom.xml:65-66`, `src/main/java/module-info.java` |
| UI | JavaFX 17.0.21 (controls, fxml), 17 layar FXML, stage *undecorated* | `pom.xml:17-26`, `ToDoListApplication.java:30` |
| Data | SQLite lewat `org.xerial:sqlite-jdbc` 3.55.0.0, file `~/PinnacleGig/pinnacle.sqlite` | `util/DatabaseUtil.java:14-19` |
| Auth lokal | jBCrypt 0.4 (password + PIN 6 digit) dengan jeda setelah berulang kali salah; token "Ingat saya" di Java Preferences | `LoginController.java:84`, `util/PinService.java`, `util/SessionHelper.java` |
| AI | `com.anthropic:anthropic-java` 3.27.0, model default `claude-opus-5-5`, Messages API beta (effort, server-side fallback) | `agent/ClaudeClientFactory.java:24`, `agent/AgentOrchestrator.java:126-135` |
| Proxy juri | Cloudflare Worker (`proxy/worker.js`) dengan kode akses, allowlist model, batas `max_tokens`, batas per menit dan per hari, serta penguncian kode salah per IP (Durable Object `Usage`) | `proxy/worker.js`, `proxy/wrangler.toml` |
| Build / rilis | Maven, `jpackage` (portable zip + installer WiX), GitHub Actions | `packaging/build-windows.ps1`, `.github/workflows/release.yml` |

## Komponen

```
Pengguna ──► JavaFX controllers (controller/*)
               │  ├─ CRUD tugas & proyek ──► DAO (dao/*) ──► SQLite (~/PinnacleGig/pinnacle.sqlite)
               │  ├─ Bantuan AI 1 langkah ──► util/AiService ─┐
               │  └─ Agen AI ──► AgentSession ──► AgentOrchestrator (loop tool_use, maks 10 iterasi)
               │                                   │   ├─ READ tools  → dijalankan langsung (baca DB)
               │                                   │   └─ WRITE/EXTERNAL → PendingAction (ditahan)
               │                                   ▼
               │                  Tinjau Rencana ──► PlanExecutor (validasi ulang, 1 transaksi, PIN, agent_log, undo)
               │                                   └─ EXTERNAL → file ~/PinnacleGig/output/*.html|*.txt
               ▼
         ClaudeClientFactory ──► (a) api.anthropic.com dengan ANTHROPIC_API_KEY
                              └► (b) proxy Cloudflare (api.base_url + access_code) ──► api.anthropic.com
```

### Titik masuk
- `Launcher.main` → `ToDoListApplication.start` (`ToDoListApplication.java:28`). Di sini database disiapkan (`DatabaseUtil.initializeDatabase`). Kalau Preferences menyimpan `userId`, aplikasi langsung membuka dashboard tanpa login (`ToDoListApplication.java:49-57`).
- Navigasi antar-layar: `ToDoListApplication.setRoot` / `ShellSupport.go`. Layar dimuat ulang dari FXML setiap kali pindah.

### Lapisan data

| Tabel | Isi | Catatan |
|---|---|---|
| `users` | username, hash bcrypt | Password baru 8 karakter sampai 72 byte (`util/Accounts`) |
| `kategori` (= "Proyek" di UI) | nama, deskripsi, user_id, client_name, fee, revisi_kuota, scope_json, status, revisi_terpakai, client_email, client_whatsapp | Kolom proyek ditambah lewat `addColumnIfMissing`. `status` kosong berarti Berjalan. Kontak klien tidak pernah dibaca tool agen |
| `task` | judul, deskripsi, kategori_id, prioritas, idUser, deadline (ISO `LocalDateTime` string), progress, estimasi_jam | FK `ON DELETE SET NULL` / `CASCADE` dideklarasikan |
| `agent_log` | audit setiap aksi agen + `undo_json` | Ditulis setelah transaksi WRITE |
| `user_pin` | hash bcrypt PIN | |
| `gmail_account` | alamat, kunci OAuth, dan izin mengirim email | `CASCADE` dari `users` |
| `auth_attempt` | jumlah password dan PIN yang salah berturut-turut, waktu kuncinya berakhir | `CASCADE` dari `users` |

Migrasi skema bersifat *additive* (`CREATE TABLE IF NOT EXISTS` + `ALTER TABLE ADD COLUMN`). Tidak ada versi skema.

**Catatan penting:** `PRAGMA foreign_keys = ON` hanya dijalankan di koneksi inisialisasi (`DatabaseUtil.java:65`). Koneksi lain dari `getConnection()` berjalan **tanpa** penegakan FK. Ini sudah diverifikasi dengan uji pada driver yang sama (lihat security-audit §M-1).

### Model agen
- 10 tool (`agent/tools/PinnacleTools.java`):
  - READ: `submit_plan`, `extract_brief`, `list_projects`, `list_tasks`, `check_capacity`
  - WRITE: `create_project`, `create_task`, `reschedule_task`
  - EXTERNAL: `generate_quotation`, `draft_client_email`
- Agen tidak punya tool untuk menghapus data, dan tidak bisa mengirim pesan sendiri. `draft_client_email` baru terkirim bila pengguna mengisi `to_email` di Tinjau Rencana lalu memasukkan PIN. Isian itu (`AgentTool.userProperties`) tidak ada di definisi tool untuk Claude, dan usulan agen yang mengisinya ditolak.
- Email dan WhatsApp yang diketik pengguna di pesan itu ikut mengisi kontak proyeknya (`ClientContact`). Aplikasi yang melakukannya, bukan agen. Hanya kolom kosong yang diisi, hanya bila proyeknya pasti, di transaksi yang sama, dan bisa dibatalkan dari log.
- Batas isian: fee dan kuota revisi negatif, deadline atau masa berlaku yang sudah lewat, pergeseran tugas yang sudah selesai, dan proyek kembar (huruf besar dan spasi diabaikan) ditolak. Aturannya ada di `summary` tiap tool, jadi berlaku untuk usulan agen dan untuk hasil edit di Tinjau Rencana.
- Perbaikan rencana: `AgentOrchestrator.revise` memulai run baru dengan brief yang sama, rencana sebelumnya (`PlanRevision`), dan semua masukan pengguna. Usulan lama diganti hanya bila run itu selesai dan menghasilkan usulan; selain itu `AgentSession` memakai lagi rencana sebelumnya. Isian `userProperties` tidak dikirim, dan dipasang lagi di komputer pengguna hanya untuk penerima dengan nama yang sama.
- Pertahanan prompt injection: brief dibungkus `<input_pengguna>` dan system prompt menyatakan isinya data. Tag aplikasi di dalam teks klien dirusak (`PromptData.wrap`), jadi teks itu tidak bisa menyamar sebagai `<masukan_pengguna>`. Pertahanan utamanya adalah persetujuan manusia sebelum aksi apa pun dijalankan.

### Deployment
- **Aplikasi:** dipaket `jpackage` dengan runtime Java bawaan (`build-windows.ps1`), berjalan di classpath lewat `Launcher`. Datanya ada di `%USERPROFILE%\PinnacleGig\`.
- **Proxy:** `wrangler deploy` ke Cloudflare Workers. Secret yang dipakai `ANTHROPIC_API_KEY` dan `ACCESS_CODE`.
- **CI:** setiap push ke `main` menjalankan test (Ubuntu) dan membuat paket Windows. Tag `v*` membuat GitHub Release. Bila secret `JURY_BASE_URL` dan `JURY_ACCESS_CODE` diisi, paket dari tag membawa koneksi AI bawaan.

### Konfigurasi

| Env | Properti (`~/PinnacleGig/config.properties`) |
|---|---|
| `ANTHROPIC_API_KEY` | `api_key` |
| `PINNACLE_API_BASE_URL` | `api.base_url` |
| `PINNACLE_ACCESS_CODE` | `access_code` |
| `PINNACLE_MODEL` | `model` |

Dialog **Pengaturan AI** (`AiSettingsController`) menulis `api.base_url` dan `access_code` ke file yang sama tanpa mengubah kunci lain, lalu `AiService` dan `AgentSession` membuat klien baru tanpa perlu membuka ulang aplikasi. Environment variable selalu didahulukan.

Bila proxy dan API key sama-sama belum diatur, `ClaudeClientFactory` memakai koneksi bawaan dari `koneksi-bawaan.properties` di folder aplikasi. Lokasinya diberikan paket rilis lewat `-Dpinnacle.builtin`. Isinya alamat proxy dan kode akses khusus juri, tidak pernah API key, dan tidak disalin ke pengaturan pengguna.

### Residensi data

| Data | Lokasi | Keluar perangkat? |
|---|---|---|
| Akun, profil dan foto, proyek, tugas, log agen | SQLite lokal, tidak terenkripsi | Tidak |
| Teks brief klien + data proyek/tugas yang dibaca tool | Dikirim ke Anthropic (langsung, atau lewat Cloudflare) | Ya, saat agen atau bantuan AI dipakai |
| Penawaran / draf email | `~/PinnacleGig/output/` | Tidak (pengguna yang mengirim) |
| Email yang disetujui dengan PIN | Dikirim ke Gmail milik pengguna (`Gmail.java`, izin `gmail.send` saja) | Ya, ke Google lalu ke penerimanya |
| Pesan untuk WhatsApp | Dibuka di browser lewat tautan `wa.me` | Ya, saat pengguna menekan **Buka di WhatsApp** |
| Kunci OAuth dan izin Gmail | Tabel `gmail_account`, tidak terenkripsi, tidak ikut diekspor | Hanya ke Google |

## Yang tidak jelas dari kode
- Apakah proxy sudah di-deploy dan apakah batas belanja di Claude Console sudah dipasang. Ini tidak bisa diperiksa dari repo.
- Ukuran data pengguna nyata. Analisis performa mengasumsikan skala satu freelancer (ratusan task).
