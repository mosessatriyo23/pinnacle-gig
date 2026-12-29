<div align="center">

# Pinnacle Gig

**Agen AI project manager untuk freelancer Indonesia: tempel chat klien, agen menyusun proyek, tugas, jadwal, dan penawaran harga, lalu kamu yang menyetujui.**

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-17-0066CC?style=for-the-badge&logo=java&logoColor=white)
![Claude](https://img.shields.io/badge/Claude-Opus_5.5-D97757?style=for-the-badge&logo=anthropic&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57?style=for-the-badge&logo=sqlite&logoColor=white)

![Halaman Agen AI: chat klien di kiri, langkah kerja agen di kanan](docs/images/agen.png)

**[Coba dalam 3 menit](#coba-dalam-3-menit)** · [Kriteria agentic AI](#kriteria-agentic-ai) · [Privasi](#privasi)

</div>

---

## Masalah

Freelancer kreatif dan digital di Indonesia menerima brief lewat WhatsApp: "logo + 5 feed IG, budget 2 juta, sebelum 20 Jan, revisi 2x". Dari satu chat itu mereka harus mencatat proyek, memecah pekerjaan, mengecek apakah minggu depan masih muat, menggeser pekerjaan lain, lalu membuat penawaran harga. Pekerjaan administrasi ini memakan waktu dan sering membuat jadwal bentrok.

## Solusi

Pinnacle Gig adalah aplikasi desktop dengan **agen AI (Claude)** yang mengerjakan semua langkah itu. Agen **tidak mengubah apa pun tanpa persetujuanmu**.

1. **Tempel brief.** Agen membaca chat klien dan mencatat klien, pekerjaan, fee, deadline, dan kuota revisi.
2. **Agen merencanakan dan memeriksa.** Agen membuat rencana langkah, lalu membaca proyek, tugas, dan kapasitas mingguanmu lewat tool calling.
3. **Agen mengusulkan.** Usulannya berupa proyek baru, tugas dengan estimasi jam dan jeda sebelum deadline, pergeseran tugas yang bentrok, penawaran harga, dan pesan untuk klien.
4. **Kamu meninjau.** Setiap usulan tampil sebagai *diff* (baru / digeser / eksternal) yang bisa disetujui, diedit, atau ditolak.
5. **Eksekusi aman.** Perubahan data dijalankan dalam satu transaksi. Dokumen untuk klien butuh PIN. Semua tercatat di Log Aktivitas dan bisa **dibatalkan**.

| Tinjau Rencana | Penawaran yang siap dikirim |
|---|---|
| ![Daftar usulan agen dengan centang setuju dan tombol edit](docs/images/tinjau.png) | ![Penawaran harga bernomor dengan rincian, total, dan termin](docs/images/penawaran.png) |
| **Log Aktivitas** | **Dashboard** |
| ![Riwayat aksi agen dengan tombol batalkan](docs/images/log.png) | ![Ringkasan beban kerja, nilai proyek, dan deadline](docs/images/dashboard.png) |

Semua gambar memakai akun demo dengan klien fiktif. Jawaban agen di gambar adalah contoh yang ditulis untuk pengujian, bukan rekaman dari Claude, jadi hasil di komputermu bisa berbeda.

## Kriteria agentic AI

| Kriteria | Implementasi |
|---|---|
| Lebih dari text generation | Agen mengubah data nyata (proyek, tugas, jadwal) dan membuat dokumen (penawaran HTML, draf email). Bila Gmail terhubung, email terkirim setelah kamu menyetujuinya dengan PIN. |
| Tool calling | 10 tool: `extract_brief`, `submit_plan`, `list_projects`, `list_tasks`, `check_capacity`, `create_project`, `create_task`, `reschedule_task`, `generate_quotation`, `draft_client_email`. |
| Task decomposition & otonomi | Loop agen hingga 10 iterasi: rencana → baca kondisi → pecah pekerjaan → atasi bentrok kapasitas → ringkasan. |
| Human-in-the-loop | 3 tingkat risiko: **READ** jalan otomatis, **WRITE** butuh persetujuan, **EXTERNAL** butuh persetujuan + PIN. Ada layar Tinjau Rencana, Log Aktivitas, dan tombol batalkan per aksi atau per rencana. |

## Fitur

- **Agen AI**: setiap langkah agen tampil langsung dalam kalimat biasa (rencana, data yang dibaca, aksi yang ditahan, ringkasan). Detail teknisnya bisa dibuka per langkah.
- **Tinjau Rencana**: diff berwarna, centang setuju/tolak, form edit yang dibuat otomatis dari skema tool, validasi ulang setiap perubahan, dan PIN 6 digit (bcrypt) untuk aksi eksternal.
- **Penawaran siap kirim**: nomor urut, masa berlaku, termin, dan rekening diisi dari profil penawaranmu. Pajak hanya muncul bila kamu sendiri yang mengisi nama dan tarifnya. Buka filenya di browser, lalu cetak ke PDF.
- **Log Aktivitas**: riwayat per rencana dengan filter status, tombol batalkan per aksi atau per rencana, dan tombol buka file penawaran/email.
- **Manajemen tugas**: dashboard dengan kalender deadline, daftar semua tugas, proyek, dan prioritas.
- **Halaman proyek**: klik satu proyek untuk melihat kemajuan tugasnya, mengubah statusnya (Berjalan, Selesai, Lunas), menghitung revisi terhadap kuota, dan menulis pesan atau membuat penawaran tanpa menjalankan agen.
- **Bantuan AI satu langkah**: saran cara mengerjakan tugas, deteksi prioritas, dan penulisan deskripsi proyek.

## Coba dalam 3 menit

Untuk juri. Tidak perlu memasang Java; cukup Windows 10 atau 11.

**Menit 1: buka aplikasinya**

1. Unduh `PinnacleGig-<versi>-windows-portable.zip` dari halaman [Releases](https://github.com/mosessatriyo23/pinnacle-gig/releases).
2. Klik kanan file zip itu, pilih **Extract All** (Ekstrak Semua), lalu jalankan `PinnacleGig.exe` dari folder hasilnya. Aplikasi tidak bisa jalan langsung dari dalam zip.
3. Bila muncul layar biru Windows, lihat [Peringatan SmartScreen](#peringatan-smartscreen).
4. Masuk dengan akun demo **`demo` / `pinnacle123`**. Akun ini berisi proyek dan tugas fiktif yang tanggalnya mengikuti hari ini.

**Menit 2: jalankan agen**

5. Buka **Agen AI**, lalu klik **Aktifkan AI**. Isi alamat proxy dan kode akses dari catatan pengiriman lomba, klik **Tes koneksi** (memakai sedikit kuota), lalu **Simpan**. Punya API key Anthropic? Pilih **API key sendiri** di dialog yang sama.
6. Klik **Pakai contoh brief**, lalu **Jalankan agen**. Setiap langkah agen tampil di sebelah kanan.

**Menit 3: setujui, lalu batalkan**

7. Klik **Tinjau rencana**. Hapus centang satu usulan atau ubah isinya, lalu klik **Jalankan**. Penawaran dan email meminta PIN; pada pemakaian pertama kamu membuatnya sendiri, 6 digit. Pesan bisa kamu edit lewat **Edit pesan**. Bila Gmail sudah terhubung dan email penerima diisi, pesannya langsung terkirim; bila tidak, pesannya disimpan sebagai draf. Tombol **Buka di WhatsApp** membuka chat dengan pesan yang sudah terisi. Caranya ada di [panduan kirim pesan](docs/kirim-pesan.md).
8. Buka **Log Aktivitas**. Klik ikon file di baris penawaran untuk membukanya di browser, lalu **Batalkan semua** untuk mengembalikan proyek, tugas, dan jadwal seperti semula.

Tanpa kode akses, dashboard, tugas, proyek, dan prioritas tetap bisa dicoba. Hanya fitur AI yang tidak aktif.

### Peringatan SmartScreen

Saat pertama dibuka, Windows bisa menampilkan **"Windows protected your PC"** (Windows melindungi PC Anda) dengan keterangan *Unknown publisher*. Penyebabnya, aplikasi ini belum ditandatangani dengan sertifikat berbayar, jadi Windows belum mengenal pembuatnya. Peringatan itu bisa muncul untuk aplikasi baru mana pun yang belum ditandatangani, dan tidak berarti Windows menemukan virus.

Untuk melanjutkan, klik **More info** (Info selengkapnya), lalu **Run anyway** (Tetap jalankan). Lakukan ini hanya bila filenya kamu unduh dari halaman Releases di repo ini. Bila tidak ingin melewatinya, jalankan dari kode sumber lewat [langkah developer](#untuk-developer).

### Mengulang dari awal

Tutup aplikasi, lalu hapus folder `%USERPROFILE%\PinnacleGig`. Akun demo dibuat lagi saat aplikasi dibuka. Semua akun, pengaturan AI, dan dokumen di folder itu ikut terhapus, jadi salin dulu yang masih diperlukan.

## Untuk developer

Butuh JDK 17+ dan Maven 3.8+.

```powershell
cd To-DoListFix
$env:ANTHROPIC_API_KEY = Read-Host "API key"   # opsional, bisa juga diisi di Pengaturan AI
mvn clean javafx:run
```

| Perintah | Fungsi |
|---|---|
| `mvn test` | Test aplikasi dan agen dengan Claude dan Google tiruan (tanpa internet) |
| `node --test` (di folder `proxy`) | Test proxy |
| [Evaluasi agen](docs/evals/README.md) | 13 brief fiktif dengan Claude sungguhan. **Berbiaya**, jadi tidak ikut `mvn test` |
| `powershell -File packaging\build-windows.ps1` | Paket Windows portable (zip); tambah `-Installer` untuk `.exe` (butuh WiX 3) |

Koneksi AI diatur di **Pengaturan**, tab **AI**, atau lewat tombol **Pengaturan AI** di halaman Agen AI. Isinya disimpan di `~/PinnacleGig/config.properties`. Environment variable juga bisa dipakai. Bila keduanya diisi, environment variable yang dipakai. Bila ada proxy dan API key, proxy yang dipakai.

| Env | Properti | Isi |
|---|---|---|
| `ANTHROPIC_API_KEY` | `api_key` | API key Anthropic (mode langsung) |
| `PINNACLE_API_BASE_URL` | `api.base_url` | URL proxy |
| `PINNACLE_ACCESS_CODE` | `access_code` | Kode akses proxy |
| `PINNACLE_MODEL` | `model` | Model Claude (default `claude-opus-5-5`) |

Data disimpan di `~/PinnacleGig/`: database `pinnacle.sqlite`, folder `output/` berisi penawaran dan draf email, dan folder `logs/` berisi catatan kesalahan dan jumlah token setiap run agen (maksimal 5 file, 1 MB per file; isi brief dan rahasia tidak dicatat). Database baru otomatis diisi akun demo. Tidak ada data pengguna di repo ini.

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
├── dao/, model/            # Akses data tugas & proyek
└── util/                   # Database, data demo, PIN, AiService, dialog, sesi
proxy/                      # Cloudflare Worker: proxy Claude untuk juri (key hanya di server)
.github/workflows/          # Test + build paket Windows + GitHub Release saat tag v*
```

**Keamanan:**
- Tidak ada API key di kode.
- Alamat proxy wajib `https://` (kecuali `localhost`), dan API key Anthropic tidak pernah dikirim ke proxy.
- Mode juri memakai proxy dengan kode akses, pembatasan model dan `max_tokens`, batas pemakaian per menit dan per hari, serta penguncian setelah berulang kali salah kode.
- Teks brief diperlakukan sebagai data, bukan perintah, sebagai pertahanan terhadap prompt injection.
- Agen tidak punya tool untuk menghapus data.
- Password baru minimal 8 karakter. Setelah 5 kali salah masuk atau 3 kali salah PIN, ada jeda yang makin lama. Hitungannya tersimpan di database, jadi membuka ulang aplikasi tidak menghapusnya.

## Privasi

**Tersimpan di komputermu.** Akun, profil dan foto, proyek, tugas, profil penawaran, dan log aktivitas agen ada di `%USERPROFILE%\PinnacleGig\pinnacle.sqlite`. Dokumen untuk klien ada di folder `output` di sebelahnya. Password dan PIN hanya disimpan sebagai hash bcrypt. API key atau kode akses AI yang kamu simpan ada di `config.properties` di folder yang sama. Semua file itu tidak dienkripsi, jadi pakai akun Windows yang terkunci, dan BitLocker bila perlu.

**Dikirim ke Claude (Anthropic), hanya saat kamu memakai fitur AI:**

| Fitur | Yang dikirim |
|---|---|
| Agen AI | Brief yang kamu tempel, daftar proyek (nama, klien, fee, kuota revisi, lingkup), tugas yang belum selesai (judul, deadline, estimasi, prioritas), serta nama dan tarif pajak bila kamu mengisinya di profil penawaran |
| Saran di formulir | Judul, deskripsi, dan deadline tugas, atau nama proyek, yang sedang dibuka |
| Analisis prioritas | Judul dan deadline paling banyak 8 tugas prioritas |

Dalam mode proxy, permintaannya lewat Cloudflare Worker milik pengelola proxy. Worker itu tidak mencatat isinya. Username, password, PIN, profil dan foto, serta nama, kontak, dan rekening di profil penawaran tidak pernah dikirim. Alamat email dan nomor WhatsApp klien yang kamu isi di Tinjau Rencana atau di halaman proyek juga tidak. Hapus nomor telepon atau alamat klien dari brief bila tidak diperlukan.

**Yang dikirim ke Google dan WhatsApp.** Email dikirim lewat Gmail milikmu hanya setelah kamu mengisi penerimanya dan memasukkan PIN. Aplikasi hanya meminta izin mengirim, jadi inbox-mu tidak bisa dibaca. Izin itu disimpan di database lokal tanpa enkripsi, tidak ikut diekspor, dan dicabut saat kamu memilih **Putuskan Gmail**. Isi pesan untuk WhatsApp dibuka lewat tautan `wa.me` saat kamu menekan tombolnya.

**Kendalimu.** Buka **Pengaturan**, tab **Keamanan & data**. Di sana kamu bisa mengganti PIN, mengekspor data akun ke JSON, atau menghapus akun. Ekspor dan hapus akun meminta password. Penghapusan bersifat permanen dan hanya mengenai data akun itu. Dokumen di folder `output` tidak ikut dihapus.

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
