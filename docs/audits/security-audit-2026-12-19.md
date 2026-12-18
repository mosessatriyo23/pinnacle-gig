# Security Audit

[Audit Index](README.md)

Tanggal: 2026-12-19
Repository commit: `50fbcbb0f685767af8bea08a7c4327aa94567bfb`

## Scope
- **Diaudit:** seluruh kode Java (`To-DoListFix/src/main`), proxy `proxy/worker.js`, workflow CI, skrip packaging, riwayat git (2 commit), dan pengaturan keamanan repo GitHub.
- **Di luar scope:** penetration test langsung ke proxy yang sudah ter-deploy (URL dan kodenya tidak ada di repo), konfigurasi Claude Console (batas belanja), dan binary rilis (belum ada).

## Gambaran arsitektur keamanan
Ini aplikasi desktop dengan satu file SQLite per akun Windows. Password dan PIN di-hash dengan bcrypt (`LoginController.java:84`, `PinService.java:41`). Semua query memakai `PreparedStatement`. Satu-satunya SQL yang disusun dari string adalah `addColumnIfMissing` (`DatabaseUtil.java:140,146`), dan argumennya konstanta, jadi aman.

Identitas pengguna aktif **tidak** disimpan di memori. Nilainya dibaca dari Java Preferences (registry HKCU) di 17 tempat lewat `SessionHelper.getUserId()`. Saat start, aplikasi langsung login kalau nilai itu ada.

Agen AI hanya bisa **mengusulkan** perubahan. WRITE butuh persetujuan, EXTERNAL butuh persetujuan + PIN. Eksekusi divalidasi ulang dan dijalankan dalam satu transaksi (`PlanExecutor.java:73-139`). Desain human-in-the-loop ini adalah kontrol terkuat terhadap prompt injection dari brief klien.

Kredensial Claude tidak ada di kode. Mode juri memakai proxy dengan kode akses, allowlist model, dan batas `max_tokens`. Repo publik ini sudah mengaktifkan secret scanning dan push protection. Pemindaian `sk-ant-…` di working tree dan riwayat git: 0 temuan.

## Vulnerabilities

### Critical
Tidak ada.

### High
Tidak ada.

### Medium

| Issue | Location | Risk | Attack Scenario | Mitigation |
|---|---|---|---|---|
| **M-1** FK tidak ditegakkan di koneksi aplikasi | `util/DatabaseUtil.java:45-47` (tanpa PRAGMA), `:65` (hanya saat init) | Integritas data: `ON DELETE SET NULL/CASCADE` tidak pernah jalan | Pengguna menghapus proyek yang masih punya tugas. Tugasnya tetap menunjuk ke `kategori_id` yang sudah tidak ada. Pesan "masih digunakan oleh tugas" di `KategoriController.java:369-370` tidak pernah muncul. **Sudah diverifikasi** dengan driver 3.42.0.0: `foreign_keys = 0` di koneksi baru, dan `kategori_id` tetap `1` setelah proyek dihapus. | Aktifkan FK di setiap koneksi (`SQLiteConfig.enforceForeignKeys(true)`). Jalankan sekali `UPDATE task SET kategori_id = NULL WHERE kategori_id NOT IN (SELECT id FROM kategori)`. Tambahkan test DAO. |
| **M-2** Login otomatis permanen dan identitas diambil dari registry | `ToDoListApplication.java:49-57`, `util/SessionHelper.java:17-25`, 17 pemanggil `SessionHelper.getUserId()` | Password tidak melindungi apa pun begitu seseorang pernah login. Siapa pun di akun Windows yang sama bisa berpindah ke akun lokal lain. | Orang lain di komputer yang sama membuka aplikasi dan langsung masuk ke dashboard. Atau ia mengubah `HKCU\Software\JavaSoft\Prefs\todoApp\userId` ke id akun lain, lalu masuk tanpa password. | Simpan identitas di memori (`currentUserId`) dan jadikan "Ingat saya" pilihan eksplisit. Kalau aplikasi memang satu pengguna per akun Windows, nyatakan itu dan hapus multi-akun. |
| **M-3** Proxy meneruskan semua field body dan header beta | `proxy/worker.js:46-77` | Siapa pun yang memegang kode akses bisa menghabiskan saldo API. | Pemegang kode (atau orang yang mendapat bocoran kode dari catatan lomba) mengirim `speed:"fast"` (tarif 2×), server tools berbayar (web search, code execution), input sangat besar, atau ribuan request. Proxy hanya membatasi `model` dan `max_tokens`, tanpa rate limit dan tanpa batas ukuran body. | Batasi field body yang diterima (`model, max_tokens, system, messages, tools, output_config, fallbacks`) dan header beta (hanya `server-side-fallback-2026-07-01`). Tolak `speed` dan server tools. Tambahkan rate limit per kode dan batas ukuran body. Batas belanja di Console tetap wajib. |

### Low

| Issue | Location | Risk | Attack Scenario | Mitigation |
|---|---|---|---|---|
| **L-1** Logout saat agen berjalan membocorkan rencana ke pengguna berikutnya | `AgentController.java:113-133`, `AgentSession.java:74-86` | Brief dan rencana milik akun A terlihat oleh akun B | A menjalankan agen lalu logout. Thread latar tetap memanggil `finishRun()` dan menambah event trace. B login, membuka Tinjau Rencana, melihat brief A, lalu bisa menjalankan rencana itu dengan `userId` B. | Batalkan run saat logout dan abaikan hasil yang `userId`-nya berbeda. |
| **L-2** Tanpa kebijakan password; akun demo dengan password publik ikut dibuat | `RegisterController.java:46-75`, `util/DemoData.java:19-20`, `README.md:52` | Password satu karakter diterima. Akun `demo/pinnacle123` ada di setiap instalasi baru. | Pengguna nyata terus memakai akun demo untuk data klien, padahal password-nya tercantum di README publik. | Minimal 8 karakter. Tampilkan banner "akun demo" dan ajakan membuat akun sendiri. |
| **L-3** Method DAO tanpa batasan pengguna (saat ini tidak dipakai) | `TaskDAOManager.java:92-102` (`deleteTask(int)` "tanpa validasi user"), `:146-159`, `KategoriDAOManager.java:66-103` | Berbahaya kalau suatu saat dipakai lagi | Developer memakai `deleteTask(id)` di fitur baru. Tugas milik pengguna lain bisa terhapus. | Hapus method tersebut (lihat dead-code audit). |
| **L-4** Kunci PIN di-reset setiap kali halaman dibuka ulang | `ReviewPlanController.java` (`pinAttempts` per instance) | Brute force PIN 6 digit secara manual | Orang di depan komputer membuka ulang Tinjau Rencana setiap 3 kali salah. | Simpan jumlah percobaan dan waktu kunci di DB. Ini gerbang keselamatan, bukan batas keamanan, karena pemilik file DB bisa melewatinya. Cukup prioritas rendah. |
| **L-5** File output dibuka dari path yang tersimpan di DB tanpa cek folder | `ActivityLogController.java:284-312` | `Desktop.open` pada path apa pun yang tercatat di `agent_log.result` | Hanya bisa dieksploitasi oleh orang yang sudah bisa menulis ke DB lokal. | Pastikan path berada di dalam `PinnacleTools.defaultOutputDir()`. |
| **L-6** Action CI dipin ke tag, bukan SHA | `.github/workflows/release.yml:20-21,37-38,54,66` | Rantai pasok CI | Tag action yang di-retag bisa menjalankan kode lain saat job `release` yang punya `contents: write`. | Pin ke SHA commit. Permissions sudah minimal, jadi ini bagus. |
| **L-7** `safeEqual` langsung kembali saat panjang berbeda | `proxy/worker.js:89-94` | Membocorkan panjang kode akses lewat timing | Secara praktis dapat diabaikan untuk kode acak. | Bandingkan hash SHA-256 dari kedua nilai. |

## P0 / P1 Attack Paths

| Priority (score) | Finding | Severity | Why immediately actionable |
|---|---|---|---|
| P1 | M-3 Proxy pass-through | Medium | Kode akses dibagikan ke banyak juri. Satu kebocoran langsung berdampak ke tagihan. |

Temuan lain berstatus P2/P3 karena butuh akses lokal ke akun Windows pengguna.

## Attack Surface Analysis

| Permukaan | Paparan | Kontrol yang ada |
|---|---|---|
| Proxy Cloudflare (internet) | Publik, perlu kode akses | Kode akses, allowlist model, cap `max_tokens`, header respons difilter |
| Brief klien → Claude (prompt injection) | Teks tidak tepercaya masuk ke agen | Tag `<input_pengguna>`, persetujuan manusia untuk semua WRITE/EXTERNAL, validasi ulang, tidak ada tool hapus, PIN untuk EXTERNAL |
| Output HTML penawaran | Teks dari model masuk ke HTML | `esc()` untuk semua field (`PinnacleTools.java:539-541`) ✅ |
| SQLite lokal | Siapa pun dengan akses akun Windows | bcrypt untuk password/PIN. Data lain tidak terenkripsi (wajar untuk aplikasi desktop) |
| Repo publik | Kode dan riwayat | Secret scanning + push protection aktif. Tidak ada secret ditemukan |

## Rekomendasi (urut prioritas)
1. M-3: perketat proxy sebelum kode akses dibagikan ke juri.
2. M-1: aktifkan FK per koneksi, bersihkan data yatim, tambahkan test.
3. M-2: putuskan model sesinya (satu pengguna atau multi-akun) lalu sesuaikan.
