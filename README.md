<div align="center">

# Pinnacle Gig

**Agen AI project manager untuk freelancer Indonesia: tempel chat klien, agen menyusun proyek, tugas, jadwal, dan penawaran harga, lalu kamu yang menyetujui.**

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-17-0066CC?style=for-the-badge&logo=java&logoColor=white)
![Claude](https://img.shields.io/badge/Claude-Opus_5.5-D97757?style=for-the-badge&logo=anthropic&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57?style=for-the-badge&logo=sqlite&logoColor=white)

</div>

---

## Masalah

Freelancer kreatif dan digital di Indonesia menerima brief lewat WhatsApp: "logo + 5 feed IG, budget 2 juta, sebelum 20 Jan, revisi 2x". Dari satu chat itu mereka harus mencatat proyek, memecah pekerjaan, mengecek apakah minggu depan masih muat, menggeser pekerjaan lain, lalu membuat penawaran harga. Pekerjaan administrasi ini memakan waktu dan sering membuat jadwal bentrok.

## Solusi

Pinnacle Gig adalah aplikasi desktop dengan **agen AI (Claude)** yang mengerjakan semua langkah itu. Agen **tidak mengubah apa pun tanpa persetujuanmu**.

1. **Tempel brief.** Agen membaca chat klien dan mengekstrak klien, scope, fee, deadline, dan kuota revisi.
2. **Agen merencanakan dan memeriksa.** Agen membuat rencana langkah, lalu membaca proyek, task, dan kapasitas mingguanmu lewat tool calling.
3. **Agen mengusulkan.** Usulannya berupa proyek baru, sub-task dengan estimasi jam dan jeda sebelum deadline, pergeseran task yang bentrok, penawaran harga, dan draf email klien.
4. **Kamu meninjau.** Setiap usulan tampil sebagai *diff* (baru / digeser / eksternal) yang bisa disetujui, diedit, atau ditolak.
5. **Eksekusi aman.** Perubahan data dijalankan dalam satu transaksi. Dokumen untuk klien butuh PIN. Semua tercatat di Log Aktivitas dan bisa **dibatalkan**.

## Kriteria agentic AI

| Kriteria | Implementasi |
|---|---|
| Lebih dari text generation | Agen mengubah data nyata (proyek, task, jadwal) dan membuat dokumen (penawaran HTML, draf email). |
| Tool calling | 10 tool: `extract_brief`, `submit_plan`, `list_projects`, `list_tasks`, `check_capacity`, `create_project`, `create_task`, `reschedule_task`, `generate_quotation`, `draft_client_email`. |
| Task decomposition & otonomi | Loop agen hingga 10 iterasi: rencana → baca kondisi → pecah pekerjaan → atasi bentrok kapasitas → ringkasan. |
| Human-in-the-loop | 3 tingkat risiko: **READ** jalan otomatis, **WRITE** butuh persetujuan, **EXTERNAL** butuh persetujuan + PIN. Ada layar Tinjau Rencana, Log Aktivitas, dan Undo per aksi atau per run. |

## Fitur

- **Agen AI**: setiap langkah agen tampil langsung dalam kalimat biasa (rencana, data yang dibaca, aksi yang ditahan, ringkasan). Detail teknisnya bisa dibuka per langkah.
- **Tinjau Rencana**: diff berwarna, centang setuju/tolak, form edit yang dibuat otomatis dari skema tool, validasi ulang setiap perubahan, dan PIN 6 digit (bcrypt) untuk aksi eksternal.
- **Log Aktivitas**: riwayat per rencana dengan filter status, tombol batalkan per aksi atau per rencana, dan tombol buka file penawaran/email.
- **Manajemen tugas**: dashboard dengan kalender deadline, daftar semua tugas, kategori/proyek, dan prioritas.
- **Bantuan AI satu langkah**: saran cara mengerjakan tugas, deteksi prioritas, dan penulisan deskripsi kategori.

## Coba sekarang

### Untuk juri (tanpa install Java)

1. Unduh `PinnacleGig-<versi>-windows-portable.zip` dari halaman [Releases](https://github.com/mosessatriyo23/pinnacle-gig/releases), ekstrak, lalu jalankan `PinnacleGig.exe`.
2. Masuk dengan akun demo **`demo` / `pinnacle123`**. Akun ini berisi proyek dan tugas fiktif yang tanggalnya mengikuti hari ini.
3. Buka **Agen AI**, lalu klik **Aktifkan AI**. Isi alamat proxy dan kode akses dari catatan pengiriman lomba, klik **Tes koneksi** (memakai sedikit kuota), lalu **Simpan**.
4. Klik **Pakai contoh brief**, lalu **Jalankan agen**.

### Untuk developer

Butuh JDK 17+ dan Maven 3.8+.

```powershell
cd To-DoListFix
$env:ANTHROPIC_API_KEY = "<key kamu>"   # atau pakai proxy: PINNACLE_API_BASE_URL + PINNACLE_ACCESS_CODE
mvn clean javafx:run
```

| Perintah | Fungsi |
|---|---|
| `mvn test` | Unit test agen dengan Claude tiruan (tanpa jaringan) |
| `powershell -File packaging\build-windows.ps1` | Paket Windows portable (zip); tambah `-Installer` untuk `.exe` (butuh WiX 3) |

Pengaturan bisa lewat tombol **Pengaturan AI** di halaman Agen AI, file `~/PinnacleGig/config.properties` (ditulis juga oleh tombol itu), atau environment variable. Bila keduanya diisi, environment variable yang dipakai.

| Env | Properti | Isi |
|---|---|---|
| `ANTHROPIC_API_KEY` | – | Key Anthropic (mode langsung) |
| `PINNACLE_API_BASE_URL` | `api.base_url` | URL proxy |
| `PINNACLE_ACCESS_CODE` | `access_code` | Kode akses proxy |
| `PINNACLE_MODEL` | `model` | Model Claude (default `claude-opus-5-5`) |

Data disimpan di `~/PinnacleGig/`: database `pinnacle.sqlite`, folder `output/` berisi penawaran dan draf email, dan folder `logs/` berisi catatan kesalahan (maksimal 5 file, 1 MB per file; isi brief dan rahasia tidak dicatat). Database baru otomatis diisi akun demo. Tidak ada data pengguna di repo ini.

## Arsitektur

```
To-DoListFix/src/main/java/com/rplbo/ukdw/todolistfix/
├── agent/                  # Inti agentic AI
│   ├── AgentOrchestrator   # loop Claude + tool calling, menahan aksi WRITE/EXTERNAL
│   ├── PlanExecutor        # validasi, eksekusi transaksional, PIN, audit log, undo
│   ├── ToolRegistry, SimpleTool, RiskLevel, PendingAction, ...
│   ├── ClaudeClientFactory # kredensial dari env/config (tanpa key di kode), dukungan proxy
│   └── tools/PinnacleTools # 10 tool domain freelancer
├── controller/             # Layar JavaFX (Agen AI, Tinjau Rencana, Log Aktivitas, dashboard, ...)
├── dao/, model/            # Akses data tugas & kategori
└── util/                   # Database, data demo, PIN, AiService, dialog, sesi
proxy/                      # Cloudflare Worker: proxy Claude untuk juri (key hanya di server)
.github/workflows/          # Test + build paket Windows + GitHub Release saat tag v*
```

**Keamanan:**
- Tidak ada API key di kode.
- Alamat proxy wajib `https://` (kecuali `localhost`), dan `ANTHROPIC_API_KEY` tidak pernah dikirim ke proxy.
- Mode juri memakai proxy dengan kode akses, pembatasan model dan `max_tokens`, batas pemakaian per menit dan per hari, serta penguncian setelah berulang kali salah kode.
- Teks brief diperlakukan sebagai data, bukan perintah, sebagai pertahanan terhadap prompt injection.
- Agen tidak punya tool untuk menghapus data.
- Password baru minimal 8 karakter. Setelah 5 kali salah masuk atau 3 kali salah PIN, ada jeda yang makin lama. Hitungannya tersimpan di database, jadi membuka ulang aplikasi tidak menghapusnya.

## Privasi

**Tersimpan di komputermu.** Akun, proyek, tugas, dan log aktivitas agen ada di `%USERPROFILE%\PinnacleGig\pinnacle.sqlite`. Dokumen untuk klien ada di folder `output` di sebelahnya. Password dan PIN hanya disimpan sebagai hash bcrypt. File database dan dokumennya tidak dienkripsi, jadi pakai akun Windows yang terkunci, dan BitLocker bila perlu.

**Dikirim ke Claude (Anthropic), hanya saat kamu memakai fitur AI:**

| Fitur | Yang dikirim |
|---|---|
| Agen AI | Brief yang kamu tempel, daftar proyek (nama, klien, fee, kuota revisi, lingkup), dan tugas yang belum selesai (judul, deadline, estimasi, prioritas) |
| Saran di formulir | Judul, deskripsi, dan deadline tugas, atau nama dan deskripsi proyek, yang sedang dibuka |
| Analisis prioritas | Judul dan deadline paling banyak 8 tugas prioritas |

Dalam mode proxy, permintaannya lewat Cloudflare Worker milik pengelola proxy. Worker itu tidak mencatat isinya. Username, password, dan PIN tidak pernah dikirim. Hapus nomor telepon atau alamat klien dari brief bila tidak diperlukan.

**Kendalimu.** Klik nama akunmu di sidebar untuk membuka **Akun & privasi**. Di sana kamu bisa mengekspor data akun ke JSON atau menghapus akun. Keduanya meminta password. Penghapusan bersifat permanen dan hanya mengenai data akun itu. Dokumen di folder `output` tidak ikut dihapus.

## Asal proyek (deklarasi)

Pinnacle Gig dikembangkan dari proyek mata kuliah **Rekayasa Perangkat Lunak Berorientasi Objek (RPLBO)** di Universitas Kristen Duta Wacana.

| Periode | Isi | Pengembang |
|---|---|---|
| Mei–Jun 2025 | Aplikasi to-do list RPLBO: login/registrasi, CRUD tugas & kategori, prioritas, dashboard dengan kalender | Tim RPLBO (4 orang, di bawah) |
| Jun 2026 | Redesain beberapa layar dan fitur bantuan AI satu langkah | Moses |
| Des 2026 (untuk lomba) | Semua komponen agentic: AgentOrchestrator, 10 tool, PlanExecutor (transaksi, PIN, audit, undo), layar Agen AI, Tinjau Rencana, Log Aktivitas, redesain UI menyeluruh, migrasi AI ke Claude, proxy juri, paket installer, data demo | Moses |

Repo ini dimulai dari salinan kode per Desember 2026. Riwayat commit lengkapnya, termasuk kontribusi tim RPLBO dan versi asli to-do list, ada di repo asal [mosessatriyo23/ProjectRPLBO](https://github.com/mosessatriyo23/ProjectRPLBO) (tag `rplbo-final` untuk versi to-do list, branch `feature/ui-redesign` untuk riwayat pengerjaan lomba).

## Tim

| Nama | NIM | Peran |
|---|---|---|
| Moses Satriyo Gentur Pinandhito | 71231016 | Software Engineer & UI Designer |
| Mikhael Lev Hasiholan N | 71230991 | Developer (RPLBO) |
| Nicholas Ayodya D | 71231000 | Developer (RPLBO) |
| Arthur Benedict P | 71231029 | Developer (RPLBO) |

Informatika, Universitas Kristen Duta Wacana.

## Lisensi

Dikembangkan untuk keperluan akademik dan kompetisi.
