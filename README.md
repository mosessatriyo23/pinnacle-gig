<div align="center">

# Pinnacle Gig

**Agen AI *project manager* untuk *freelancer* Indonesia: tempel chat klien, agen menyusun proyek, tugas, jadwal, dan penawaran harga, lalu kamu yang menyetujui.**

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-17-0066CC?style=for-the-badge&logo=java&logoColor=white)
![Claude](https://img.shields.io/badge/Claude-Opus_5.5-D97757?style=for-the-badge&logo=anthropic&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57?style=for-the-badge&logo=sqlite&logoColor=white)

![Halaman Agen AI: chat klien di kiri, langkah kerja agen di kanan](docs/images/agen.png)

**Untuk juri: [pasang aplikasinya](#memulai-getting-started), masuk dengan [akun demo](#akun-demo-demo-credentials), lalu ikuti [contoh pemakaian](#contoh-pemakaian-usage-example).**

[Fitur](#fitur-utama-key-features) · [Teknologi](#teknologi-tech-stack) · [Prasyarat](#prasyarat-sistem-system-prerequisites) · [Environment variable](#environment-variable-environment-variables) · [Privasi](#privasi) · [Lisensi dan deklarasi](#lisensi-dan-atribusi-license--acknowledgments)

</div>

---

## Masalah

*Freelancer* kreatif dan digital di Indonesia menerima *brief* lewat WhatsApp: "logo + 5 feed IG, budget 2 juta, sebelum 20 Jan, revisi 2x". Dari satu chat itu mereka harus mencatat proyek, memecah pekerjaan, mengecek apakah minggu depan masih muat, menggeser pekerjaan lain, lalu membuat penawaran harga. Pekerjaan administrasi ini memakan waktu dan sering membuat jadwal bentrok.

## Solusi

Pinnacle Gig adalah aplikasi desktop dengan **agen AI (Claude)** yang mengerjakan semua langkah itu. Agen **tidak mengubah apa pun tanpa persetujuanmu**.

1. **Tempel *brief*.** Agen membaca chat klien dan mencatat klien, pekerjaan, *fee*, *deadline*, dan kuota revisi.
2. **Agen merencanakan dan memeriksa.** Agen membuat rencana langkah, lalu membaca proyek, tugas, dan kapasitas mingguanmu lewat *tool calling*.
3. **Agen mengusulkan.** Usulannya berupa proyek baru, tugas dengan estimasi jam dan jeda sebelum *deadline*, pergeseran tugas yang bentrok, penawaran harga, dan pesan untuk klien.
4. **Kamu meninjau.** Setiap usulan tampil sebagai *diff* (baru / digeser / eksternal) yang bisa disetujui, diedit, atau ditolak. Bila belum cocok, tulis masukanmu dan agen menyusun ulang rencananya.
5. **Eksekusi aman.** Perubahan data dijalankan dalam satu transaksi. Dokumen untuk klien butuh PIN. Semua tercatat di Log Aktivitas. Perubahan proyek, tugas, dan jadwal bisa **dibatalkan**.

| Tinjau Rencana | Penawaran yang siap dikirim |
|---|---|
| ![Daftar usulan agen dengan centang setuju dan tombol edit](docs/images/tinjau.png) | ![Penawaran harga bernomor dengan rincian, total, dan termin](docs/images/penawaran.png) |
| **Log Aktivitas** | **Dashboard** |
| ![Riwayat aksi agen dengan tombol batalkan](docs/images/log.png) | ![Ringkasan beban kerja, nilai proyek, dan deadline](docs/images/dashboard.png) |

Semua gambar memakai akun demo dengan klien fiktif. Jawaban agen di gambar adalah contoh yang ditulis untuk pengujian, bukan rekaman dari Claude, jadi hasil di komputermu bisa berbeda.

## Fitur Utama (Key Features)

- **Agen AI**: setiap langkah agen tampil langsung dalam kalimat biasa (rencana, data yang dibaca, aksi yang ditahan, ringkasan). Detail teknisnya bisa dibuka per langkah.
- **Tinjau Rencana**: *diff* berwarna, centang setuju/tolak, form edit yang dibuat otomatis dari skema *tool*, validasi ulang setiap perubahan, dan PIN 6 digit (bcrypt) untuk aksi eksternal.
- **Minta agen perbaiki**: tulis masukan, misalnya "jangan ada kerja hari Minggu". Agen membaca rencana yang sudah kamu tinjau, termasuk hasil edit dan centangnya, lalu memeriksa jadwal lagi dan menyiapkan rencana baru. Bila gagal atau dihentikan, rencana sebelumnya tetap ada.
- **Penawaran siap kirim**: nomor urut, masa berlaku, termin, dan rekening diisi dari profil penawaranmu. Pajak hanya muncul bila kamu sendiri yang mengisi nama dan tarifnya. Buka filenya di browser, lalu cetak ke PDF.
- **Kirim pesan ke klien**: email terkirim lewat Gmail milikmu sendiri, atau WhatsApp terbuka dengan pesan yang sudah terisi. Pesannya selalu bisa diedit dulu. Caranya ada di [panduan kirim pesan](docs/kirim-pesan.md).
- **Log Aktivitas**: riwayat per rencana dengan filter status, tombol batalkan per aksi atau per rencana, dan tombol buka file penawaran/email.
- **Manajemen tugas**: *dashboard* dengan kalender *deadline*, daftar semua tugas, dan prioritas.
- **Papan proyek**: proyek tersusun dalam kolom Berjalan, Selesai, dan Lunas. Tampilan daftar juga tersedia.
- **Halaman proyek**: klik dua kali satu proyek untuk melihat kemajuan tugasnya, mengubah statusnya (Berjalan, Selesai, lalu Lunas yang terkunci), menghitung revisi terhadap kuota, dan menulis pesan atau membuat penawaran tanpa menjalankan agen.
- **Bantuan AI satu langkah**: saran cara mengerjakan tugas, deteksi prioritas, dan penulisan deskripsi proyek.
- **Mode gelap dan terang**: ganti lewat tombol di kanan atas. Pilihanmu diingat.

### Kriteria agentic AI

| Kriteria | Implementasi |
|---|---|
| Lebih dari *text generation* | Agen mengubah data nyata (proyek, tugas, jadwal) dan membuat dokumen (penawaran HTML, draf email). Bila Gmail terhubung, email terkirim setelah kamu menyetujuinya dengan PIN. |
| *Tool calling* | 10 *tool*: `extract_brief`, `submit_plan`, `list_projects`, `list_tasks`, `check_capacity`, `create_project`, `create_task`, `reschedule_task`, `generate_quotation`, `draft_client_email`. |
| *Task decomposition* dan otonomi | Loop agen hingga 10 iterasi: rencana → baca kondisi → pecah pekerjaan → atasi bentrok kapasitas → ringkasan. |
| *Human-in-the-loop* | 3 tingkat risiko: **READ** jalan otomatis, **WRITE** butuh persetujuan, **EXTERNAL** butuh persetujuan + PIN. Ada layar Tinjau Rencana, masukan pengguna yang dipakai agen untuk memperbaiki rencananya, Log Aktivitas, dan tombol batalkan per aksi atau per rencana. |

## Teknologi (Tech Stack)

| Bagian | Teknologi | Versi |
|---|---|---|
| Bahasa | Java | 17 |
| Tampilan | JavaFX (FXML dan CSS) | 17.0.21 |
| Database | SQLite lewat `sqlite-jdbc` | 3.55.0.0 |
| Model AI | Claude Opus 5.5 (`claude-opus-5-5`) lewat Claude API | – |
| SDK AI | `anthropic-java` | 3.27.0 |
| JSON | Jackson | 2.18.13 |
| Hash password dan PIN | jBCrypt | 0.4 |
| Kirim email | Gmail API dengan OAuth, lewat HTTP client bawaan Java | – |
| Proxy AI | Cloudflare Worker dan Durable Object (JavaScript) | – |
| Test | JUnit dan `node --test` | 6.1.3 / Node.js 22 |
| Build dan paket | Maven, `jpackage`, WiX Toolset, GitHub Actions | 3.8+ / JDK 17 / 3 |

### Arsitektur

```
To-DoListFix/src/main/java/com/rplbo/ukdw/todolistfix/
├── agent/                  # Inti agentic AI
│   ├── AgentOrchestrator   # loop Claude + tool calling, menahan aksi WRITE/EXTERNAL
│   ├── PlanRevision        # masukan pengguna + rencana sebelumnya untuk disusun ulang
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
- Koneksi bawaan di paket rilis hanya berisi alamat proxy dan satu kode akses khusus. Kode itu bisa dibaca siapa pun yang mengunduh paketnya, jadi pemakaiannya dibatasi dan kodenya dicabut setelah lomba. API key Anthropic tidak ikut di dalam paket.
- Mode juri memakai proxy dengan kode akses, pembatasan model dan `max_tokens`, batas pemakaian per menit dan per hari, serta penguncian setelah berulang kali salah kode.
- Teks *brief* diperlakukan sebagai data, bukan perintah, sebagai pertahanan terhadap *prompt injection*.
- Agen tidak punya *tool* untuk menghapus data.
- Password baru minimal 8 karakter. Setelah 5 kali salah masuk atau 3 kali salah PIN, ada jeda yang makin lama. Hitungannya tersimpan di database, jadi membuka ulang aplikasi tidak menghapusnya.

## Prasyarat Sistem (System Prerequisites)

**Memakai aplikasinya**

- Windows 10 atau 11, 64-bit. Java tidak perlu dipasang karena sudah ada di dalam paket.
- Internet, hanya untuk fitur AI dan pengiriman pesan. Fitur lainnya berjalan tanpa internet.
- Untuk fitur AI: tidak perlu apa-apa bila paket rilisnya sudah membawa koneksi bawaan. Bila halaman Agen AI menampilkan "AI belum aktif", pakai alamat proxy dan kode akses dari tim, atau API key Anthropic milikmu sendiri.

**Menjalankan dari kode sumber**

- JDK 17 atau lebih baru.
- Maven 3.8 atau lebih baru.
- Node.js 22, hanya untuk menguji atau memasang proxy.
- WiX Toolset 3, hanya untuk membuat installer `.exe`.

## Environment Variable (Environment Variables)

Semuanya opsional. Tanpa pengaturan apa pun, aplikasi memakai koneksi AI bawaan dari paket rilis. Bila paketnya tidak membawa koneksi itu, atau aplikasi dijalankan dari kode sumber, hanya fitur AI yang tidak aktif.

**Aplikasi desktop**

| Env | Properti | Isi |
|---|---|---|
| `PINNACLE_API_BASE_URL` | `api.base_url` | URL proxy |
| `PINNACLE_ACCESS_CODE` | `access_code` | Kode akses proxy |
| `ANTHROPIC_API_KEY` | `api_key` | API key Anthropic (mode langsung) |
| `ANTHROPIC_BASE_URL` | – | Alamat API lain untuk mode langsung |
| `PINNACLE_MODEL` | `model` | Model Claude (default `claude-opus-5-5`) |

Cara termudah mengisinya adalah lewat **Pengaturan**, tab **AI**, atau tombol **Pengaturan AI** di halaman Agen AI. Isinya disimpan sebagai properti di `~/PinnacleGig/config.properties`. Bila *environment variable* dan properti sama-sama diisi, *environment variable* yang dipakai. Bila ada proxy dan API key, proxy yang dipakai. Koneksi bawaan hanya dipakai selama keduanya kosong.

**Proxy (server)**

| Nama | Jenis | Isi |
|---|---|---|
| `ANTHROPIC_API_KEY` | Secret | API key Anthropic yang asli |
| `ACCESS_CODE` | Secret | Kode akses, boleh beberapa dan dipisahkan koma |
| `ALLOWED_MODELS`, `MAX_TOKENS`, `MAX_BODY_BYTES`, `DAILY_LIMIT` | Variabel di `wrangler.toml` | Model yang boleh dipakai dan batas pemakaiannya |

**Saat membuat paket rilis**

| Nama | Jenis | Isi |
|---|---|---|
| `JURY_BASE_URL` | Secret GitHub Actions | Alamat proxy untuk koneksi bawaan |
| `JURY_ACCESS_CODE` | Secret GitHub Actions | Satu kode akses khusus untuk koneksi bawaan, bukan API key |

Secret tidak pernah ditulis di repo ini. Cara memasangnya ada di [panduan proxy](proxy/README.md).

## Memulai (Getting Started)

### Windows: installer

1. Unduh `PinnacleGig-<versi>.exe` dari halaman [Releases](https://github.com/mosessatriyo23/pinnacle-gig/releases).
2. Klik dua kali file itu. Bila muncul layar biru Windows, lihat [Peringatan SmartScreen](#peringatan-smartscreen).
3. Ikuti langkahnya sampai selesai. Aplikasi dipasang untuk akun Windows-mu saja, jadi tidak butuh hak administrator.
4. Buka **PinnacleGig** dari desktop atau dari Start menu.
5. Masuk dengan [akun demo](#akun-demo-demo-credentials), atau klik **Daftar sekarang**.

Untuk mencopotnya, buka **Settings > Apps > Installed apps** (Pengaturan > Aplikasi > Aplikasi terinstal), lalu pilih **PinnacleGig**. Datamu di `%USERPROFILE%\PinnacleGig` tidak ikut terhapus.

### Windows: tanpa memasang

1. Unduh `PinnacleGig-<versi>-windows-portable.zip` dari halaman [Releases](https://github.com/mosessatriyo23/pinnacle-gig/releases) yang sama.
2. Klik kanan file zip itu, pilih **Extract All** (Ekstrak Semua), lalu jalankan `PinnacleGig.exe` dari folder hasilnya. Aplikasi tidak bisa jalan langsung dari dalam zip.

### macOS dan Linux

Belum ada installer. Aplikasinya ditulis dengan Java, jadi bisa dicoba lewat langkah [dari kode sumber](#dari-kode-sumber), tetapi tampilannya belum diuji di sana.

### Peringatan SmartScreen

Saat pertama dibuka, Windows bisa menampilkan **"Windows protected your PC"** (Windows melindungi PC Anda) dengan keterangan *Unknown publisher*. Penyebabnya, aplikasi ini belum ditandatangani dengan sertifikat berbayar, jadi Windows belum mengenal pembuatnya. Peringatan itu bisa muncul untuk aplikasi baru mana pun yang belum ditandatangani, dan tidak berarti Windows menemukan virus.

Untuk melanjutkan, klik **More info** (Info selengkapnya), lalu **Run anyway** (Tetap jalankan). Lakukan ini hanya bila filenya kamu unduh dari halaman Releases di repo ini. Bila tidak ingin melewatinya, jalankan [dari kode sumber](#dari-kode-sumber).

### Dari kode sumber

```powershell
git clone https://github.com/mosessatriyo23/pinnacle-gig.git
cd pinnacle-gig/To-DoListFix
mvn clean javafx:run
```

| Perintah (di folder `To-DoListFix`) | Fungsi |
|---|---|
| `mvn test` | Test aplikasi dan agen dengan Claude dan Google tiruan |
| `node --test` (di folder `proxy`) | Test proxy |
| [Evaluasi agen](docs/evals/README.md) | 13 *brief* fiktif dengan Claude sungguhan. **Berbiaya**, jadi tidak ikut `mvn test` |
| `powershell -File packaging\build-windows.ps1` | Paket Windows tanpa instalasi (zip); tambah `-Installer` untuk `.exe` (butuh WiX 3) |

### Mengulang dari awal

Tutup aplikasi, lalu hapus folder `%USERPROFILE%\PinnacleGig`. Akun demo dibuat lagi saat aplikasi dibuka. Semua akun, pengaturan AI, dan dokumen di folder itu ikut terhapus, jadi salin dulu yang masih diperlukan.

## Contoh Pemakaian (Usage Example)

Contoh ini memakan waktu sekitar tiga menit. *Brief* yang dipakai, dengan klien fiktif:

> Halo kak! Mau bikin logo baru + 5 desain feed IG buat launching Kopi Senja ya. Budget kami 2 juta, butuh sebelum tanggal 20 Januari karena mau grand opening. Revisi 2x cukup kan kak? Nanti tolong kirim penawarannya juga ya, makasih!

**Jalankan agen**

1. Masuk dengan [akun demo](#akun-demo-demo-credentials).
2. Buka **Agen AI**. Bila tidak ada tulisan "AI belum aktif", lanjut ke langkah 3. Bila ada, klik **Aktifkan AI**, isi alamat proxy dan kode akses dari tim, klik **Tes koneksi** (memakai sedikit kuota), lalu **Simpan**. Punya API key Anthropic? Pilih **API key sendiri** di dialog yang sama.
3. Klik **Pakai contoh brief**, lalu **Jalankan agen**. Setiap langkah agen tampil di sebelah kanan: rencana, data yang dibaca, dan aksi yang ditahan.

**Tinjau, lalu setujui**

4. Klik **Tinjau rencana**. Usulannya bisa berupa proyek, tugas, pergeseran jadwal, penawaran harga, dan pesan untuk klien. Jumlah dan isinya bisa berbeda setiap kali dijalankan.
5. Hapus centang satu usulan atau ubah isinya, lalu klik **Jalankan**. Penawaran dan email meminta PIN; pada pemakaian pertama kamu membuatnya sendiri, 6 digit.

Belum cocok? Sebelum menjalankannya, klik **Minta agen perbaiki** dan tulis apa yang perlu diubah, misalnya "gabungkan tugas revisi jadi satu". Rencana barunya kamu tinjau lagi. Setiap perbaikan memakai kuota AI kira-kira sebanyak satu kali menjalankan agen.

Pesan untuk klien bisa kamu ubah lewat **Edit pesan**. Bila Gmail sudah terhubung dan email penerima diisi, pesannya langsung terkirim. Bila tidak, pesannya disimpan sebagai draf. Tombol **Buka di WhatsApp** membuka chat dengan pesan yang sudah terisi.

**Periksa hasilnya, lalu batalkan**

6. Buka **Log Aktivitas**. Klik ikon file di baris penawaran untuk membukanya di browser.
7. Klik **Batalkan semua** untuk mengembalikan proyek, tugas, dan jadwal seperti semula.

Tanpa koneksi AI, *dashboard*, tugas, proyek, dan prioritas tetap bisa dicoba.

## Akun Demo (Demo Credentials)

| Username | Password |
|---|---|
| `juri` | `juri12345` |

Akun ini dibuat otomatis di komputermu saat aplikasi pertama kali dibuka. Isinya proyek dan tugas fiktif dengan tanggal yang mengikuti hari ini. PIN belum ada; kamu membuatnya sendiri saat pertama kali menyetujui penawaran atau email.

Pernah memasang versi 0.11.0 atau sebelumnya? Datamu tetap dipakai, jadi akun demonya masih `demo` dengan password `pinnacle123`. Untuk mendapat akun yang baru, ikuti [Mengulang dari awal](#mengulang-dari-awal).

## Privasi

**Tersimpan di komputermu.** Akun, profil dan foto, proyek, tugas, profil penawaran, dan log aktivitas agen ada di `%USERPROFILE%\PinnacleGig\pinnacle.sqlite`. Dokumen untuk klien ada di folder `output` di sebelahnya. Folder `logs` berisi catatan kesalahan dan jumlah token setiap kali agen dijalankan (maksimal 5 file, 1 MB per file); isi *brief* dan rahasia tidak dicatat. Password dan PIN hanya disimpan sebagai hash bcrypt. API key atau kode akses AI yang kamu simpan ada di `config.properties` di folder yang sama. Semua file itu tidak dienkripsi, jadi pakai akun Windows yang terkunci, dan BitLocker bila perlu. Tidak ada data pengguna di repo ini.

**Dikirim ke Claude (Anthropic), hanya saat kamu memakai fitur AI:**

| Fitur | Yang dikirim |
|---|---|
| Agen AI | *Brief* yang kamu tempel, daftar proyek (nama, klien, *fee*, kuota revisi, lingkup), tugas yang belum selesai (judul, *deadline*, estimasi, prioritas), serta nama dan tarif pajak bila kamu mengisinya di profil penawaran. Bila kamu meminta perbaikan: juga rencana sebelumnya dan masukanmu |
| Saran di formulir | Judul, deskripsi, dan *deadline* tugas, atau nama proyek, yang sedang dibuka |
| Analisis prioritas | Judul dan *deadline* paling banyak 8 tugas prioritas |

Lewat koneksi bawaan atau proxy, permintaannya melalui Cloudflare Worker milik pengelola proxy. Worker itu tidak mencatat isinya. Username, password, PIN, profil dan foto, serta nama, kontak, dan rekening di profil penawaran tidak pernah dikirim. Alamat email dan nomor WhatsApp klien yang kamu isi di Tinjau Rencana atau di halaman proyek juga tidak. Hapus nomor telepon atau alamat klien dari *brief* bila tidak diperlukan.

**Yang dikirim ke Google dan WhatsApp.** Email dikirim lewat Gmail milikmu hanya setelah kamu mengisi penerimanya dan memasukkan PIN. Aplikasi hanya meminta izin mengirim, jadi inbox-mu tidak bisa dibaca. Izin itu disimpan di database lokal tanpa enkripsi, tidak ikut diekspor, dan dicabut saat kamu memilih **Putuskan Gmail**. Isi pesan untuk WhatsApp dibuka lewat tautan `wa.me` saat kamu menekan tombolnya.

**Kendalimu.** Buka **Pengaturan**, tab **Keamanan & data**. Di sana kamu bisa mengganti PIN, mengekspor data akun ke JSON, atau menghapus akun. Ekspor dan hapus akun meminta password. Penghapusan bersifat permanen dan hanya mengenai data akun itu. Dokumen di folder `output` tidak ikut dihapus.

## Lisensi dan Atribusi (License & Acknowledgments)

### Lisensi

Repo ini belum memakai lisensi sumber terbuka, jadi hak cipta kodenya tetap pada para penulisnya. Aplikasi ini dikembangkan untuk keperluan akademik dan kompetisi.

### Pustaka dan layanan pihak ketiga

| Pustaka | Versi | Lisensi |
|---|---|---|
| [JavaFX](https://openjfx.io) | 17.0.21 | GPL-2.0 dengan Classpath Exception |
| [anthropic-java](https://github.com/anthropics/anthropic-sdk-java) | 3.27.0 | Apache-2.0 |
| [sqlite-jdbc](https://github.com/xerial/sqlite-jdbc) | 3.55.0.0 | Apache-2.0 |
| [Jackson](https://github.com/FasterXML/jackson) | 2.18.13 | Apache-2.0 |
| [jBCrypt](https://central.sonatype.com/artifact/org.mindrot/jbcrypt) | 0.4 | ISC |
| [JUnit](https://junit.org) (hanya untuk test) | 6.1.3 | EPL-2.0 |

SDK Anthropic membawa beberapa pustaka lain, antara lain OkHttp, Kotlin, dan OpenTelemetry (Apache-2.0) serta SLF4J (MIT). Paket Windows juga berisi *runtime* Java 17 dari [Eclipse Temurin](https://adoptium.net) (GPL-2.0 dengan Classpath Exception).

Layanan yang dipakai: Claude API (Anthropic), Gmail API (Google), tautan `wa.me` (WhatsApp), Cloudflare Workers, dan GitHub Actions. Lencana di bagian atas dibuat dengan [Shields.io](https://shields.io).

**Aset.** Logo digambar oleh kode di [`make-icon.py`](To-DoListFix/packaging/make-icon.py). Ikon di dalam aplikasi berupa garis vektor yang ditulis langsung di file FXML dan kode, dan ditampilkan oleh [`Icon.java`](To-DoListFix/src/main/java/com/rplbo/ukdw/todolistfix/Icon.java).

### Deklarasi pemakaian AI

| Alat | Dipakai untuk |
|---|---|
| Claude Code (Anthropic) dengan model Claude Opus 5.5 (17–19 Desember 2026) dan Claude Opus 5.6 (sejak 27 Desember 2026) | Membantu menulis dan merapikan kode fitur, test, dan tampilan; mencari dan memperbaiki kesalahan; audit keamanan dan kemudahan pakai; serta menulis dokumentasi, termasuk README ini |
| Claude Opus 5.5 lewat Claude API | Menjalankan agen dan bantuan AI di dalam aplikasi. Ini bagian dari produknya |

Hampir semua commit kode di repo ini dibuat dengan bantuan Claude Code, selain pembaruan versi pustaka oleh Dependabot. Sebagian besar ditandai `Co-Authored-By: Claude`. Sepuluh commit berikut juga dibuat dengan bantuan Claude Code, tetapi tidak bertanda:

- 18–19 Desember 2026: `720de99`, `50fbcbb`, `4238029`, `7bd7441`, `6f4c290`, `f1009c2`, `6f68db9`
- 30 Desember 2026: `28b9ccd`, `e8be957`, `f1dd40d`

Arah fitur, persetujuan sebelum perubahan digabung ke `main`, dan uji coba dengan akun sungguhan dilakukan oleh tim. Isi karya tetap menjadi tanggung jawab tim.

### Asal proyek

Pinnacle Gig dikembangkan dari proyek mata kuliah **Rekayasa Perangkat Lunak Berorientasi Objek (RPLBO)** di Universitas Kristen Duta Wacana.

| Periode | Isi | Pengembang |
|---|---|---|
| Mei–Jun 2025 | Aplikasi to-do list RPLBO: login/registrasi, CRUD tugas & kategori, prioritas, *dashboard* dengan kalender | Tim RPLBO (4 orang, di bawah) |
| Jun 2026 | Redesain beberapa layar dan fitur bantuan AI satu langkah | Moses |
| Des 2026 (untuk lomba) | Semua komponen *agentic*: AgentOrchestrator, 10 *tool*, PlanExecutor (transaksi, PIN, audit, undo), layar Agen AI, Tinjau Rencana, Log Aktivitas, halaman proyek, Pengaturan, kirim pesan lewat Gmail dan WhatsApp, redesain UI menyeluruh, migrasi AI ke Claude, proxy juri, paket installer, data demo | Moses, dibantu Claude Code |

Repo ini dimulai dari salinan kode per Desember 2026. Riwayat commit lengkapnya, termasuk kontribusi tim RPLBO dan versi asli to-do list, ada di repo asal [mosessatriyo23/ProjectRPLBO](https://github.com/mosessatriyo23/ProjectRPLBO) (tag `rplbo-final` untuk versi to-do list, branch `feature/ui-redesign` untuk riwayat pengerjaan lomba).

### Tim

| Nama | NIM | Peran |
|---|---|---|
| Moses Satriyo Gentur Pinandhito | 71231016 | Software Engineer & UI Designer |
| Mikhael Lev Hasiholan N | 71230991 | Developer (RPLBO) |
| Nicholas Ayodya D | 71231000 | Developer (RPLBO) |
| Arthur Benedict P | 71231029 | Developer (RPLBO) |

Informatika, Universitas Kristen Duta Wacana.
