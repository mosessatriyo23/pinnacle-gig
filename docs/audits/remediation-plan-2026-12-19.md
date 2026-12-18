# Remediation Plan — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 00.3 · Sumber: [findings-2026-12-19.md](findings-2026-12-19.md)

**Status: issue sudah dibuat pada 2026-12-19 (#1–#18, label `audit-2026-12-19` + `proposed`).** Nomor issue sama dengan nomor tiket (T01 = #1, dst.).

32 risiko dikelompokkan menjadi **18 tiket** berdasarkan perubahan kode yang sama.

## Daftar tiket

| # | Prioritas | Judul | Risiko | Ukuran | Issue |
|---|---|---|---|---|---|
| T01 | P0 | Terbitkan rilis pertama v1.0.0 dan uji jalur juri | F-01, F-30, F-31 | S | [#1](https://github.com/mosessatriyo23/pinnacle-gig/issues/1) |
| T02 | P0 | Perketat proxy Claude (whitelist, rate limit, batas body) + spend cap | F-04, F-20 | M | [#2](https://github.com/mosessatriyo23/pinnacle-gig/issues/2) |
| T03 | P1 | Tutup jendela = keluar aplikasi, tambah minimize, satu instance | F-02, F-09 | S | [#3](https://github.com/mosessatriyo23/pinnacle-gig/issues/3) |
| T04 | P1 | Tegakkan foreign key SQLite di setiap koneksi + test DAO + index | F-03, F-10, F-29 | M | [#4](https://github.com/mosessatriyo23/pinnacle-gig/issues/4) |
| T05 | P1 | Sidebar/topbar bersama: hentikan bocornya thread jam + akses keyboard | F-06, F-07 | M | [#5](https://github.com/mosessatriyo23/pinnacle-gig/issues/5) |
| T06 | P1 | Identitas sesi di memori + "Ingat saya" opsional + reset sesi agen saat logout | F-05, F-13 | M | [#6](https://github.com/mosessatriyo23/pinnacle-gig/issues/6) |
| T07 | P2 | Tulis audit log agen di dalam transaksi WRITE | F-08 | S | [#7](https://github.com/mosessatriyo23/pinnacle-gig/issues/7) |
| T08 | P2 | Undo `create_task` yang aman (cek perubahan) | F-14 | S | [#8](https://github.com/mosessatriyo23/pinnacle-gig/issues/8) |
| T09 | P2 | Tambahkan file LICENSE (keputusan tim) | F-11 | S | [#9](https://github.com/mosessatriyo23/pinnacle-gig/issues/9) |
| T10 | P2 | Penawaran: profil freelancer, pajak opsional, nama file unik | F-27 | M | [#10](https://github.com/mosessatriyo23/pinnacle-gig/issues/10) |
| T11 | P2 | Logging ke file + handler error global | F-22 | S | [#11](https://github.com/mosessatriyo23/pinnacle-gig/issues/11) |
| T12 | P2 | Naikkan dependensi, Dependabot, pin action ke SHA, proteksi `main` | F-19, F-21 | S | [#12](https://github.com/mosessatriyo23/pinnacle-gig/issues/12) |
| T13 | P3 | Hapus kode dan aset mati | F-17, F-24 | S | [#13](https://github.com/mosessatriyo23/pinnacle-gig/issues/13) |
| T14 | P3 | Prompt caching + pencatatan usage + `strict` tools | F-23, F-32 | M | [#14](https://github.com/mosessatriyo23/pinnacle-gig/issues/14) |
| T15 | P3 | Set eval kualitas agen (10–20 brief) | F-12 | M | [#15](https://github.com/mosessatriyo23/pinnacle-gig/issues/15) |
| T16 | P3 | Hardening lokal: kebijakan password, banner demo, PIN, `Desktop.open` | F-15, F-16, F-18 | M | [#16](https://github.com/mosessatriyo23/pinnacle-gig/issues/16) |
| T17 | P3 | Pemberitahuan privasi + ekspor/hapus akun | F-28 | M | [#17](https://github.com/mosessatriyo23/pinnacle-gig/issues/17) |
| T18 | P3 | Konsistensi teks UI dan helper dialog | F-25, F-26 | S | [#18](https://github.com/mosessatriyo23/pinnacle-gig/issues/18) |

Urutan yang disarankan sebelum penjurian: **T01 → T02 → T03 → T04 → T05**.

---

## T01 — [P0] Terbitkan rilis pertama v1.0.0 dan uji jalur juri
**Problem:** README (`README.md:51`) mengarahkan juri ke Releases, tapi repo belum punya tag atau Release. Job `release` hanya jalan untuk tag `v*` (`release.yml:6,59`). Petunjuk SmartScreen dan reset data belum ada. Kegagalan installer disembunyikan oleh `continue-on-error` (`release.yml:52`).
**Approach:** Lengkapi README (SmartScreen: "More info → Run anyway"; lokasi data `%USERPROFILE%\PinnacleGig`; cara reset; cara mendapat kode akses). Tambahkan peringatan ke `$GITHUB_STEP_SUMMARY` kalau `.exe` tidak terbentuk. Lalu `git tag v1.0.0 && git push origin v1.0.0`.
**Dependencies:** Sebaiknya setelah T03 (supaya rilis pertama tidak membawa bug jendela). Kalau waktu mepet, rilis dulu.
**Acceptance Criteria:** Release v1.0.0 berisi `PinnacleGig-1.0.0-windows-portable.zip`. README menyebut SmartScreen dan reset.
**Testing:** CI hijau di tag.
**Verification Test:** Unduh zip di Windows Sandbox/komputer bersih → ekstrak → jalankan → login `demo` → jalankan agen dengan kode akses → berhasil.
**Logbook:** –

## T02 — [P0] Perketat proxy Claude
**Problem:** `proxy/worker.js:46-77` meneruskan seluruh body dan header `anthropic-beta`. Hanya `model` dan `max_tokens` yang dibatasi. Tidak ada rate limit dan batas ukuran body. `safeEqual` (`:89-94`) membocorkan panjang kode.
**Approach:** Bangun body baru hanya dari field yang diizinkan (`model, max_tokens, system, messages, tools, output_config, fallbacks`). Header beta hanya `server-side-fallback-2026-07-01`. Tolak `speed` dan tool bertipe server. Tolak body > 200 KB (`413`). Rate limit per kode akses (binding Rate Limiting Cloudflare, mis. 20 req/menit). Bandingkan SHA-256 dari kedua nilai. Pasang spend cap bulanan di Claude Console.
**Dependencies:** –
**Acceptance Criteria:** Request dengan `speed:"fast"`, server tool, atau beta lain ditolak `400`. Request ke-21 dalam satu menit ditolak `429`. Aplikasi tetap berjalan normal.
**Testing:** `wrangler dev` + skrip curl untuk kasus 401/400/413/429/200.
**Verification Test:** Jalankan agen dari aplikasi lewat proxy yang sudah di-deploy, berhasil. Curl dengan `speed:"fast"` ditolak.
**Logbook:** Kode selesai 2026-12-19: 18 test proxy hijau dan agen asli berhasil lewat proxy lokal (upstream tiruan). Ditemukan bug 401 karena SDK memakai `Authorization: Bearer`; sudah diperbaiki. **Belum:** `wrangler deploy` dan spend cap di Claude Console (perlu pemilik akun).

## T03 — [P1] Tutup jendela = keluar, minimize, satu instance
**Problem:** `ToDoListApplication.java:29,70-73` menyembunyikan jendela saat ditutup dan JVM tetap hidup. Stage undecorated tanpa minimize dan tidak bisa di-resize (`:30,113,160`).
**Approach:** `setOnCloseRequest` → kalau `AgentSession.isRunning()` minta konfirmasi, lalu `Platform.exit()`. Hapus `setImplicitExit(false)` kecuali dibutuhkan modal. Tambahkan tombol minimize (`stage.setIconified(true)`) di topbar. Izinkan resize dengan `minWidth/minHeight`. Satu instance: `FileChannel.tryLock()` pada `~/PinnacleGig/.lock`; kalau gagal, tampilkan pesan "Aplikasi sudah berjalan".
**Dependencies:** Lebih mudah setelah T05 (topbar bersama), tapi bisa dikerjakan sendiri.
**Acceptance Criteria:** Alt+F4 menghentikan proses (cek Task Manager). Membuka aplikasi dua kali menampilkan pesan. Minimize berfungsi.
**Testing:** Manual.
**Verification Test:** Buka → Alt+F4 → tidak ada `PinnacleGig.exe`/`java.exe` tersisa.
**Logbook:** Selesai 2026-12-19. Diverifikasi: WM_CLOSE ke jendela → proses keluar (exit 0); instance kedua ditolak dengan pesan; tombol minimize → `isIconified()` true.

## T04 — [P1] Tegakkan foreign key SQLite + test DAO + index
**Problem:** `PRAGMA foreign_keys=ON` hanya dijalankan di koneksi init (`DatabaseUtil.java:65`), sedangkan `getConnection()` (`:45-47`) membuat koneksi tanpa FK. Sudah diverifikasi: proyek yang dihapus meninggalkan `task.kategori_id` yatim. Pencocokan string error FK di `KategoriController.java:368-372` adalah kode mati. Tidak ada test DAO dan tidak ada index.
**Approach:** `SQLiteConfig cfg = new SQLiteConfig(); cfg.enforceForeignKeys(true); DriverManager.getConnection(URL, cfg.toProperties())`. Migrasi satu kali: `UPDATE task SET kategori_id = NULL WHERE kategori_id IS NOT NULL AND kategori_id NOT IN (SELECT id FROM kategori)`. Tambahkan index `task(idUser, deadline)`, `kategori(user_id)`, `agent_log(user_id, run_id)`. Konfirmasi hapus menyebut jumlah tugas terdampak.
**Dependencies:** –
**Acceptance Criteria:** `PRAGMA foreign_keys` = 1 di koneksi DAO. Setelah proyek dihapus, `kategori_id` tugasnya NULL.
**Testing:** `DaoTest` baru (`@TempDir`): FK, isolasi user A/B, idempotensi migrasi.
**Verification Test:** `mvn test` hijau. Manual: hapus proyek berisi tugas → tugas tampil "tanpa proyek".
**Logbook:** Selesai 2026-12-19. `mvn test` 16/16 hijau (6 baru di `DaoTest`); test agen kini juga berjalan dengan FK aktif.

## T05 — [P1] Sidebar/topbar bersama: perbaiki kebocoran thread jam dan akses keyboard
**Problem:** 5 controller (`Kategori:233-258`, `Prioritas:~259`, `SemuaTugas:~474`, `TambahTugas:~168`, `ToDoList:~542`) membuat thread `while(true)` yang tidak pernah berhenti. Navigasi sidebar disalin di 8 controller dan berupa `HBox` dengan `onMouseClicked`, sehingga tidak bisa dipakai lewat keyboard. Tidak ada `accessibleText`.
**Approach:** `sidebar.fxml` + `topbar.fxml` (`<fx:include>`) dengan controller yang memakai `ShellSupport` (jam `Timeline` yang berhenti saat scene dilepas, navigasi `ShellSupport.go`). Item sidebar sebagai `ToggleButton` dalam `ToggleGroup` dengan `onAction`, dan `accessibleText` untuk semua ikon. Hapus `startClock()` di 5 controller.
**Dependencies:** –
**Acceptance Criteria:** Setelah 50 kali pindah layar, jumlah thread JVM stabil (cek dengan `jcmd <pid> Thread.print` atau VisualVM). Semua layar bisa dijangkau dengan Tab + Enter. Narrator membacakan nama tombol ikon.
**Testing:** Manual + hitung thread.
**Verification Test:** Uji 5 menit hanya dengan keyboard.
**Logbook:** Selesai 2026-12-19 dengan pendekatan terpusat (`ShellChrome` + `ShellSupport.startClock`), bukan `fx:include`. Diverifikasi: 72 navigasi lewat Enter, jumlah thread tetap 5. Uji Narrator belum dilakukan.

## T06 — [P1] Identitas sesi di memori + "Ingat saya" + reset sesi agen
**Problem:** Identitas dibaca dari Preferences/registry di 13 file. Aplikasi login otomatis tanpa pilihan (`ToDoListApplication.java:49-57`). `AgentSession` statis tidak terikat user, sehingga logout di tengah run membocorkan rencana ke user berikutnya.
**Approach:** Kelas `UserSession` (in-memory) diisi saat login dan dikosongkan saat logout. Ganti semua `SessionHelper.getUserId()`. Tambahkan kotak centang "Ingat saya". Kalau dicentang, simpan token acak + hash di tabel, bukan userId mentah. `AgentSession` menyimpan `ownerUserId`, membatalkan/mengabaikan hasil saat pemiliknya berbeda, dan direset saat logout.
**Dependencies:** –
**Acceptance Criteria:** Tanpa "Ingat saya", aplikasi selalu meminta login. Mengubah registry tidak mengganti akun. Logout di tengah run, lalu login akun lain, membuat Tinjau Rencana kosong.
**Testing:** Unit test `AgentSession` (pemilik berbeda → hasil diabaikan).
**Verification Test:** Skenario manual di atas.
**Logbook:** Selesai 2026-12-19. `mvn test` 24/24 hijau. Catatan: pengguna yang dulu login otomatis perlu login sekali lagi karena `userId` lama di registry sengaja tidak dipercaya.

## T07 — [P2] Audit log agen di dalam transaksi WRITE
**Problem:** `PlanExecutor.java:88-97` commit WRITE, lalu log ditulis di `:132-136`. Kalau log gagal, data undo hilang. Kalau EXTERNAL gagal, hasilnya dilaporkan gagal walaupun WRITE sudah tersimpan.
**Approach:** Tulis baris log WRITE sebelum `commit()` di transaksi yang sama. Log EXTERNAL dan aksi yang ditolak ditulis setelahnya. Kembalikan hasil bertingkat (`WRITES_OK_EXTERNAL_FAILED`) supaya UI bisa menampilkan "Perubahan tersimpan, tapi penawaran gagal dibuat".
**Dependencies:** –
**Acceptance Criteria:** Simulasi kegagalan insert log → WRITE di-rollback.
**Testing:** Test baru di `AgentOrchestratorTest` dengan koneksi yang gagal saat insert log.
**Verification Test:** `mvn test`.
**Logbook:** –

## T08 — [P2] Undo `create_task` yang aman
**Problem:** `PinnacleTools.java:338-340` langsung menghapus tugas, sedangkan undo reschedule (`:374-380`) mengecek perubahan dulu.
**Approach:** Simpan snapshot (judul, deadline, progres) di `undo_json`. Saat undo, kalau berbeda, tolak dengan pesan "Tugas sudah diubah sejak dibuat agen".
**Dependencies:** –
**Acceptance Criteria:** Undo setelah progres diubah → ditolak dan tugas tetap ada.
**Testing:** Test regresi baru.
**Verification Test:** Manual di Log Aktivitas.
**Logbook:** –

## T09 — [P2] Tambahkan LICENSE
**Problem:** Repo publik tanpa lisensi.
**Approach:** Keputusan tim: MIT, atau "All rights reserved" yang eksplisit. Tambahkan `LICENSE` dan perbarui bagian Lisensi README.
**Dependencies:** Persetujuan 4 anggota tim.
**Acceptance Criteria:** GitHub menampilkan lisensi di sidebar repo.
**Testing / Verification Test:** Cek halaman repo.
**Logbook:** –

## T10 — [P2] Penawaran siap kirim
**Problem:** Penawaran HTML tanpa nama/kontak freelancer, nomor penawaran, masa berlaku, dan pajak. `writeOutput` memakai timestamp per menit sehingga file bisa saling menimpa.
**Approach:** Halaman "Profil" (nama, email/WA, NPWP opsional) disimpan per user. Template penawaran memakai profil + nomor `Q-YYYYMMDD-NN` + kolom PPN opsional. Nama file memakai detik + sufiks unik.
**Dependencies:** –
**Acceptance Criteria:** Penawaran memuat identitas dan masa berlaku. Dua penawaran pada menit yang sama menghasilkan dua file.
**Testing:** Unit test nama file unik + escape HTML tetap aman.
**Verification Test:** Buat penawaran dari agen dan buka di browser.
**Logbook:** –

## T11 — [P2] Logging ke file + handler error global
**Problem:** 48 `printStackTrace` + 75 `System.out/err` hilang di build jpackage.
**Approach:** `java.util.logging` `FileHandler` ke `~/PinnacleGig/logs/app-%g.log` (rotasi 5×1 MB). `Thread.setDefaultUncaughtExceptionHandler` → log + dialog. Ganti `printStackTrace` secara bertahap.
**Dependencies:** –
**Acceptance Criteria:** Error yang dipicu sengaja tercatat di file log pada build portable.
**Testing / Verification Test:** Jalankan zip, picu error (misalnya DB dikunci), cek log.
**Logbook:** –

## T12 — [P2] Kesehatan dependensi dan repo
**Problem:** JavaFX 17.0.6 (terbaru 17.0.21), sqlite-jdbc 3.42.0.0 (3.55.0.0), anthropic-java 3.19.0 (3.24.0); Jackson tidak dideklarasikan; Dependabot mati; action dipin tag; `main` tidak diproteksi.
**Approach:** Naikkan ketiganya. Deklarasikan `jackson-databind`. `.github/dependabot.yml` (maven + github-actions, mingguan). Pin action ke SHA. Proteksi `main` dengan check `test`.
**Dependencies:** T04 (test DAO) sebaiknya selesai sebelum menaikkan sqlite-jdbc.
**Acceptance Criteria:** `mvn test` hijau; build portable jalan; Dependabot aktif.
**Testing / Verification Test:** CI + jalankan zip.
**Logbook:** –

## T13 — [P3] Hapus kode dan aset mati
**Problem:** 18 gambar (~496 KB), `editkategori.fxml` + `EditKategoriController`, `src/main/java/.../css/styles.css`, `build.bat`, dan 4 method DAO tanpa filter user.
**Approach:** Hapus semuanya dalam satu PR.
**Dependencies:** –
**Acceptance Criteria:** Build dan semua layar tetap berfungsi. JAR lebih kecil.
**Testing / Verification Test:** `mvn test` + buka setiap layar.
**Logbook:** –

## T14 — [P3] Prompt caching, pencatatan usage, strict tools
**Problem:** Loop agen mengirim ulang riwayat tanpa cache. Usage tidak dicatat. Tool tanpa `strict`.
**Approach:** Aktifkan auto-caching top-level (`cache_control: ephemeral`). Simpan `input/output/cache_read` tokens per run dan tampilkan perkiraan biaya di Log Aktivitas. `strict(true)` + `additionalProperties:false` untuk tool WRITE/EXTERNAL.
**Dependencies:** T02 (proxy harus mengizinkan `cache_control` di whitelist).
**Acceptance Criteria:** `cache_read_input_tokens > 0` mulai iterasi ke-2.
**Testing:** Test orchestrator memastikan parameter terpasang.
**Verification Test:** Satu run nyata dan bandingkan usage sebelum/sesudah.
**Logbook:** –

## T15 — [P3] Set eval kualitas agen
**Problem:** Tidak ada cara objektif menilai kualitas rencana agen.
**Approach:** `docs/evals/briefs/*.txt` (10–20 brief beragam) + checklist kriteria per brief. Jalankan manual sebelum setiap rilis dan catat hasilnya.
**Dependencies:** –
**Acceptance Criteria:** Ada baseline skor untuk v1.0.0.
**Testing / Verification Test:** Dokumen hasil eval.
**Logbook:** –

## T16 — [P3] Hardening keamanan lokal
**Problem:** Password tanpa minimum; akun demo dengan password publik tanpa penanda; kunci PIN di-reset saat halaman dibuka ulang dan tidak ada ganti PIN; `Desktop.open` membuka path dari DB tanpa validasi.
**Approach:** Min 8 karakter di register. Banner "Anda memakai akun demo" + ajakan membuat akun. `pin_attempts`/`locked_until` di `user_pin`. "Ganti PIN" dengan password akun. Validasi `path.normalize().startsWith(outputDir)`.
**Dependencies:** T06.
**Acceptance Criteria:** Masing-masing perilaku di atas terverifikasi.
**Testing:** Unit test `PinService` + validasi path.
**Verification Test:** Manual.
**Logbook:** –

## T17 — [P3] Privasi: pemberitahuan + ekspor/hapus akun
**Problem:** Tidak ada pemberitahuan privasi tertulis dan tidak ada ekspor/hapus data. `agent_log` disimpan selamanya.
**Approach:** Bagian "Privasi" di README dan dialog "Data apa yang dikirim?" di layar Agen. Menu "Ekspor data (JSON)" dan "Hapus akun & semua data". Opsi bersihkan log > 180 hari.
**Dependencies:** T04 (FK cascade untuk hapus akun).
**Acceptance Criteria:** Akun terhapus beserta proyek, tugas, log, dan PIN-nya.
**Testing:** `DaoTest` hapus akun.
**Verification Test:** Manual.
**Logbook:** –

## T18 — [P3] Konsistensi teks UI dan helper dialog
**Problem:** Login/register berbahasa Inggris, istilah "kategori" masih muncul di UI, dan `showAlert` disalin di 8 controller.
**Approach:** Terjemahkan semua string ke bahasa Indonesia. Ganti "kategori" dengan "proyek" di teks UI (bukan skema). Ganti `showAlert` dengan `DialogUtil`.
**Dependencies:** Sebaiknya setelah T05 (mengurangi konflik di controller).
**Acceptance Criteria:** `grep` tidak menemukan string UI berbahasa Inggris. 0 definisi `showAlert` lokal.
**Testing / Verification Test:** Buka semua layar.
**Logbook:** –

---

## Pembuatan issue
Dibuat 2026-12-19 dengan `gh issue create --label audit-2026-12-19 --label proposed`. Daftar: https://github.com/mosessatriyo23/pinnacle-gig/issues?q=label%3Aaudit-2026-12-19
