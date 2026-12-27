# Prompt perbaikan Pinnacle Gig (2026-12-27)

**Cara pakai:** buka Claude Code di folder repo ini, lalu kirim:

> Baca `docs/audits/prompt-perbaikan-2026-12-27.md` dan kerjakan **Fase 1**.

Kerjakan satu fase per sesi, lalu ganti nomor fasenya. Untuk alat AI lain yang tidak bisa membaca repo, salin semua teks di bawah garis dan sebutkan fasenya. Bukti tiap temuan (N-xx) ada di [audit-2026-12-27.md](audit-2026-12-27.md), sedangkan F-xx ada di [findings-2026-12-19.md](findings-2026-12-19.md).

---

## Peran dan tujuan

Kamu engineer Java/JavaFX yang memperbaiki **Pinnacle Gig**, aplikasi desktop Windows untuk freelancer Indonesia. Agen Claude membaca brief klien, mengusulkan rencana, dan pengguna yang menyetujui. Perbaiki temuan audit pada fase yang diminta sampai semua syarat "Selesai bila" terpenuhi dan terbukti.

- Teknologi: Java 17, JavaFX 17 (FXML), SQLite, Maven, anthropic-java. Proxy berupa Cloudflare Worker di `proxy/`.
- Kode Java: `To-DoListFix/src/main/java/com/rplbo/ukdw/todolistfix/` (di bawah ini disingkat `J/`).
- FXML: `To-DoListFix/src/main/resources/com/rplbo/ukdw/todolistfix/`. Gaya: `To-DoListFix/src/main/resources/com/rplbo/ukdw/css/styles.css`.
- Nomor baris mengacu pada commit `6f68db9`. Jika sudah bergeser, cari lewat nama method.

## Aturan kerja

1. Buat branch baru dari `main` untuk tiap fase. Jangan push, merge, atau membuat rilis tanpa izin pengguna.
2. Sebelum mengubah kode, pastikan masalahnya masih ada. Jika sudah beres, catat dan lewati.
3. Kerjakan sesuai urutan nomor. Buat satu commit per tugas dan sebutkan ID temuannya.
4. Untuk setiap bug, tulis dulu test yang gagal, lalu perbaiki.
5. Jangan pernah menyentuh data asli di `~/PinnacleGig/`. Untuk mencoba aplikasi, pakai `-Dpinnacle.db.url=jdbc:sqlite:<file sementara>` dan `-Dpinnacle.prefs.node=<nama uji>`. Jangan memanggil Claude sungguhan di test; pakai `MessageSender` tiruan seperti di `AgentOrchestratorTest`.
6. Pertahankan perilaku ini: agen tidak mengubah data tanpa persetujuan, aksi eksternal butuh PIN, perubahan data berjalan dalam satu transaksi, dan agen tidak punya tool hapus.
7. Skema database hanya boleh ditambah (`addColumnIfMissing`, `CREATE TABLE IF NOT EXISTS`). Data pengguna lama harus tetap terbaca.
8. Jangan memasang `Scene` baru pada jendela utama; ganti root-nya saja. Alasannya tertulis di `J/ToDoListApplication.java:241-243`.
9. Semua teks untuk pengguna berbahasa Indonesia dengan sapaan "kamu". Pakai istilah "tugas" dan "proyek", bukan "task" atau "kategori". Warna harus lewat token di `.root`.
10. Jangan menambah dependensi kecuali diminta di tugas. Jangan merapikan kode di luar tugas.
11. Test CI berjalan di Ubuntu tanpa layar. Uji logika tanpa JavaFX bila bisa. Test yang butuh JavaFX harus dilewati otomatis bila toolkit tidak tersedia, dan tetap dijalankan di Windows.

## Fase 1: Bug yang merugikan pengguna

### 1.1 Pesan error AI jangan jadi data (N-01, N-02)
- **Masalah:** `J/util/AiService.java:80-107` mengembalikan error sebagai `String` biasa. Akibatnya `FormKategoriController.java:88-94` mengisi Deskripsi proyek dengan pesan error, dan `TambahTugasController.java:146-152` menghapus centang prioritas saat AI gagal.
- **Ubah:** Bedakan hasil sukses dan gagal, misalnya dengan exception khusus yang ditangani di `setOnFailed`. Hanya hasil sukses yang boleh mengisi form. "Terapkan saran prioritas" nonaktif sampai ada saran yang sah. Baca keputusan prioritas dari awal jawaban (`PRIORITAS` atau `TIDAK PRIORITAS`), bukan dengan mencari kata "tidak" di seluruh kalimat.
- **Selesai bila:** Saat AI gagal, Deskripsi tetap kosong, centang tidak berubah, dan pesan singkat tampil di area AI. Jawaban "PRIORITAS - deadline tidak bisa mundur" dibaca sebagai prioritas.

### 1.2 Rincian penawaran terlihat sebelum disetujui (N-04, sebagian F-27)
- **Masalah:** Tinjau Rencana hanya menampilkan total, dan form edit hanya menulis "Diatur oleh agen (n item)" (`ReviewPlanController.java:476-480`). Isi email juga tidak terlihat di kartu. Nominal negatif diterima. Dua penawaran untuk klien yang sama dalam satu menit menulis ke file yang sama (`PinnacleTools.java:512-518`).
- **Ubah:** Tampilkan setiap item dan nominalnya di kartu penawaran, serta isi email di kartu email. Item bisa diedit, ditambah, dan dihapus, dan totalnya ikut berubah. Tolak nominal nol atau negatif di validasi tool, supaya agen juga menerima pesan koreksinya. Nama file harus unik dan file lama tidak boleh tertimpa.
- **Selesai bila:** Pengguna bisa membaca seluruh isi dokumen sebelum memasukkan PIN. Test membuktikan nominal negatif ditolak dan dua penawaran menghasilkan dua file.

### 1.3 Log agen satu transaksi dengan perubahan data (F-08, issue #7)
- **Masalah:** Di `J/agent/PlanExecutor.java:75-136`, perubahan data di-commit sebelum `agent_log` ditulis. Jika log gagal, tugas tetap tersimpan tanpa jejak dan tanpa Undo.
- **Ubah:** Tulis log aksi WRITE di dalam transaksi yang sama. Log aksi EXTERNAL dan aksi yang ditolak tetap dicatat, dan kegagalannya tidak boleh menghilangkan log WRITE.
- **Selesai bila:** Test dengan log yang sengaja gagal menunjukkan tidak ada tugas yang tersimpan, statusnya FAILED, dan pengguna mendapat pesan yang jelas.

### 1.4 Undo tidak menghapus hasil kerja pengguna (F-14, issue #8)
- **Masalah:** Undo `create_task` (`PinnacleTools.java:338-342`) menghapus tugas walaupun pengguna sudah mengeditnya.
- **Ubah:** Simpan kondisi awal tugas di data undo. Jika tugas sudah berubah, tolak undo dengan pesan yang jelas, seperti pola yang sudah ada di undo `reschedule_task` (baris 374-382). Data undo lama tanpa kondisi awal harus tetap bisa diproses.
- **Selesai bila:** Test membuktikan tugas yang diedit tidak terhapus, dan tugas yang tidak diedit tetap bisa dibatalkan.

### 1.5 Agen bisa dihentikan (N-03, F-29)
- **Masalah:** Tidak ada tombol berhenti. Setelah logout, `AgentSession.clear()` hanya mengabaikan hasilnya, sedangkan loop tetap memanggil Claude sampai 10 kali.
- **Ubah:** Tambahkan tanda batal yang diperiksa `AgentOrchestrator` sebelum setiap panggilan Claude. Hubungkan ke tombol "Hentikan" di layar Agen AI, logout, dan keluar aplikasi. Jalankan eksekusi rencana di background thread dan kunci tombolnya selama proses.
- **Selesai bila:** Test menunjukkan tidak ada panggilan baru setelah dibatalkan, dan setelah dihentikan status layar menjadi "Dihentikan", bukan "Gagal".

### 1.6 Kegagalan tidak boleh senyap (N-05, F-22, issue #11)
- **Masalah:** Jika database tidak bisa dibuka, aplikasi mati tanpa pesan (`ToDoListApplication.java:67`). Error lain hanya dicetak ke konsol yang tidak terlihat di versi terpasang.
- **Ubah:** Tampilkan dialog berisi penyebab singkat, lokasi database, dan langkah berikutnya, lalu keluar dengan rapi. Pasang penangan error global. Tulis log ke `~/PinnacleGig/logs/` dengan rotasi memakai `java.util.logging`. Jangan mencatat brief klien, password, PIN, kode akses, atau API key. Ganti `print` dan `printStackTrace` yang berguna dengan logger, dan hapus yang hanya untuk debug.
- **Selesai bila:** Aplikasi yang diarahkan ke path database tidak sah menampilkan dialog, bukan langsung hilang, dan file log berisi penyebabnya.

### 1.7 Menyelesaikan tugas tanpa rasa takut (N-14, N-09)
- **Masalah:** Konfirmasi Selesai menyebut tugas akan dihapus, padahal hanya diarsipkan (`SemuaTugasController.java:159-162`). Arsip tidak bisa dibuka. Placeholder "Memuat tugas..." tidak pernah berganti (baris 252).
- **Ubah:** Hapus kata "menghapusnya". Setelah tugas ditandai selesai, beri cara cepat untuk mengurungkannya. Jadikan "Tugas Aktif" dan "Arsip Selesai" dua tampilan yang bisa dipilih, dengan tombol "Kembalikan" di arsip. Bedakan pesan untuk belum ada tugas, filter tanpa hasil, dan arsip kosong.
- **Selesai bila:** Tugas selesai bisa dilihat dan dikembalikan menjadi aktif, dan setiap keadaan kosong punya pesan yang benar.

## Fase 2: UI dan kemudahan pakai

### 2.1 Dashboard muat di layar kecil (N-08, membuka lagi F-09)
- **Masalah:** Dashboard butuh minimal 1138×661. Layar 1366×768 dengan skala 125% hanya memberi sekitar 1093×576, sehingga tombol minimize dan "Tutup aplikasi" terpotong. Penyebab utamanya lebar tetap di `todolist.fxml:212, 248, 304` dan tinggi sidebar.
- **Ubah:** Buat isi utama bisa digulir atau tersusun ulang saat sempit, sementara topbar dan sidebar selalu utuh. Terapkan juga pada layar lain yang butuh tinggi minimal 578.
- **Selesai bila:** Pada 1093×576 dan 1536×816 semua tombol setiap layar terlihat atau terjangkau dengan menggulir, tanpa menggulir ke samping.

### 2.2 Keyboard dan pembaca layar (N-17, N-18)
- **Ubah:** Pindahkan `onMouseClicked` menjadi `onAction` untuk tombol di `todolist.fxml:144, 228, 322`. Ganti tautan "Daftar sekarang" dan "Masuk" dari `Label` menjadi `Hyperlink`. Hubungkan setiap label dengan kolomnya lewat `labelFor`, dan beri `accessibleText` pada kolom pencarian.
- **Selesai bila:** Semua fungsi bisa dijalankan dengan Tab, Enter, dan Spasi. Test memeriksa tidak ada tombol yang hanya punya handler mouse dan tidak ada kolom isian tanpa nama.

### 2.3 Satu gaya dialog (N-12, F-25)
- **Ubah:** Ganti semua `new Alert(` di 9 controller dengan `DialogUtil`. Tombol memakai kata kerja, misalnya "Hapus proyek" dan "Batal", bukan "Ya" atau "Yes". Aksi hapus memakai warna bahaya dan bukan tombol default. Jangan tampilkan pesan SQL ke pengguna; tulis ke log. Satukan validasi form tambah dan edit tugas.
- **Selesai bila:** Pencarian `new Alert(` di `J/` kosong, dan setiap dialog punya pemilik jendela sehingga tidak tertutup jendela utama.

### 2.4 Masuk dan daftar akun (N-16)
- **Ubah:** Terjemahkan semua pesan di `LoginController` dan `RegisterController`. Pangkas spasi di username. Setelah daftar berhasil, langsung kembali ke login dengan username terisi dan pesan sukses berwarna hijau. Jalankan bcrypt di background thread dan nonaktifkan tombol selama proses.
- **Selesai bila:** "demo " ditolak karena sama dengan "demo", dan akun lama tetap bisa masuk.

### 2.5 Aktifkan AI dari dalam aplikasi (N-15)
- **Masalah:** Pengguna harus membuat `%USERPROFILE%\PinnacleGig\config.properties` sendiri. Pesan gagalnya berisi istilah teknis dan titik ganda.
- **Ubah:** Buat dialog "Pengaturan AI" berisi alamat proxy, kode akses (tersamar), dan tombol "Tes koneksi". Simpan ke file yang sama tanpa membuang kunci lain, dan pakai pengaturan baru tanpa membuka ulang aplikasi (klien di `AiService` dan `AgentSession` saat ini disimpan di memori). Jika AI belum aktif, layar Agen AI menampilkan satu kalimat dan tombol ke dialog ini. Tes koneksi tidak boleh memakai banyak token; beri tahu pengguna bila tes memakai kuota. Perbarui README langkah 3.
- **Selesai bila:** Pengguna baru bisa mengaktifkan AI tanpa membuat file, dan kode akses tidak pernah tampil di pesan maupun log.

### 2.6 Dashboard yang bisa ditindaklanjuti (N-06, N-07, N-10, N-20)
- **Ubah:**
  - Tambahkan `ORDER BY` eksplisit di `TaskDAOManager.getAllTasksByUserId`: deadline terdekat dulu, tanpa deadline paling akhir.
  - Tampilkan deadline singkat di setiap baris, misalnya "Besok" atau "3 Jan". Klik baris membuka edit tugas, klik tanggal menampilkan tugas hari itu, dan ada tautan "Lihat semua".
  - Ganti "Tugas aktif terbaru" menjadi "Deadline terdekat".
  - Kembalikan opacity ke 1 saat data sudah ada (`ToDoListController.java:152, 400`).
  - Simpan deadline tanpa jam sebagai 23:59 dan jangan tampilkan jam 00:00 pada data lama.
  - Untuk akun tanpa data, tampilkan dua langkah awal: "Tempel brief klien" dan "Tambah proyek".
- **Selesai bila:** Urutan terbukti lewat test, dan akun baru melihat langkah pertama yang jelas.

### 2.7 Tabel tugas yang informatif (N-13)
- **Ubah:** Tambahkan kolom Proyek dan penanda "Terlambat" atau "Hari ini". Ganti judul kolom "Status" menjadi "Prioritas". Beri tooltip pada teks yang terpotong. Kurangi lebar Deskripsi agar judul mendapat ruang lebih.
- **Selesai bila:** Pada lebar 1093 judul contoh terbaca lebih utuh dari sebelumnya dan tugas terlambat langsung terlihat tanpa hanya mengandalkan warna.

### 2.8 Bahasa agen yang mudah dipahami (N-19, N-21, F-26)
- **Ubah:** Buat satu helper tanggal berbahasa Indonesia dan pakai di semua layar, termasuk kalender, `DatePicker`, tabel, dan ringkasan rencana. Ganti JSON di jejak agen dengan kalimat ringkas, dan taruh detail teknis di bagian yang bisa dibuka. Ganti "tool call" dan "iterasi" menjadi "langkah", "BUTUH APPROVE" menjadi "PERLU PERSETUJUAN", serta "Undo" menjadi "Batalkan". Hapus "(id n)" dari teks untuk pengguna dan alasan yang tertulis dua kali.
- **Hati-hati:** Format tanggal di input tool dan hasil yang dikirim ke Claude tetap `YYYY-MM-DD`. Hasil penawaran dibaca lagi oleh `ActivityLogController.outputFile`, jadi ubah keduanya bersamaan atau simpan path secara terpisah.
- **Selesai bila:** Tidak ada nama bulan berbahasa Inggris, JSON, atau nama tool di tampilan utama.

### 2.9 Kontras (N-11)
- **Ubah:** Buat token untuk placeholder dan garis fokus. Nilai awal yang memenuhi syarat di atas putih: placeholder `#94A3B8` → `#64748B`, tombol hijau `#059669` → `#047857` (hover lebih gelap), dan garis fokus `#A5B4FC` → `#1E1B4B` dengan celah putih 2 px dari tepi tombol. Jangan memakai `#4F46E5` untuk garis fokus, karena tidak terlihat di tombol utama yang warnanya sama. Garis putih di sidebar sudah baik. Hapus opacity 0,5 pada teks kosong.
- **Selesai bila:** Teks biasa minimal 4,5:1 dan garis fokus minimal 3:1 terhadap latar sebenarnya, dibuktikan dengan perhitungan.

## Fase 3: Keamanan dan privasi

### 3.1 Koneksi AI yang aman (N-22)
- **Ubah:** Di `J/agent/ClaudeClientFactory.java:29-42`, tolak alamat selain `https://`, kecuali `localhost` dan `127.0.0.1`. Jika alamat proxy diisi tanpa kode akses, tampilkan pesan yang jelas dan jangan kirim `ANTHROPIC_API_KEY` dari environment ke alamat itu.
- **Selesai bila:** Kedua aturan punya test, dan mode langsung dengan `ANTHROPIC_API_KEY` tetap berfungsi.

### 3.2 Password dan PIN (F-15, F-16, F-10, issue #16)
- **Ubah:** Password baru minimal 8 karakter dan maksimal 72 byte (batas bcrypt). Setelah 5 kali gagal login, beri jeda yang makin lama. Simpan jumlah PIN salah dan waktu buka kunci di database, supaya tidak kembali ke nol saat halaman atau aplikasi dibuka ulang. Tambahkan "Ganti PIN" dan "Lupa PIN" yang meminta password akun. Tambahkan test untuk `UserDAO`.
- **Selesai bila:** Akun lama dengan password pendek, termasuk akun demo, tetap bisa masuk. Kunci PIN bertahan setelah aplikasi dibuka ulang.

### 3.3 Batasi akses file dan data (F-17, F-18)
- **Ubah:** `ActivityLogController` hanya boleh membuka file `.html` atau `.txt` yang path aslinya (`toRealPath`) berada di folder output aplikasi. Hapus method DAO yang tidak memeriksa pemilik data, yaitu `deleteTask(int)` dan `getAllTasks()`, serta method lain yang terbukti tidak dipakai.
- **Selesai bila:** Test menolak path di luar folder, `..`, dan ekstensi lain.

### 3.4 Proxy (N-23, N-24, sisa F-04)
- **Ubah:** Batasi percobaan kode yang salah per alamat IP sebelum mengembalikan 401 dan jangan catat IP mentah. Tambahkan batas permintaan harian per kode akses dengan penyimpanan Cloudflare yang sesuai. Baca dokumentasi Cloudflare terbaru, jelaskan pilihan dan biayanya di `proxy/README.md`. Jangan melakukan deploy.
- **Selesai bila:** `node --test` mencakup percobaan salah berulang, batas harian tercapai, dan pergantian hari.

### 3.5 CI dan dependensi (F-19, F-21, F-31, issue #12)
- **Ubah:** Kunci semua GitHub Actions ke commit SHA dengan komentar versinya. Tambahkan Dependabot untuk Maven dan Actions. Deklarasikan Jackson di `pom.xml` karena dipakai langsung. Naikkan versi patch JavaFX 17, sqlite-jdbc, dan JUnit setelah memeriksa versi terbaru. Hapus `continue-on-error` pada langkah installer, atau buat kegagalannya terlihat jelas.
- **Selesai bila:** `mvn test` lulus dan workflow sah.

### 3.6 Kendali data pribadi (F-28, issue #17)
- **Ubah:** Tambahkan halaman singkat yang menjelaskan data apa yang disimpan lokal dan apa yang dikirim ke Claude. Tambahkan ekspor data milik akun ke JSON dan hapus akun, dengan konfirmasi password dan penjelasan bahwa penghapusan bersifat permanen.
- **Selesai bila:** Test membuktikan ekspor dan hapus hanya menyentuh data akun tersebut.

## Fase 4: Kualitas dan kesiapan rilis

- **4.1 Penawaran siap kirim (F-27, issue #10):** profil freelancer (nama, kontak, rekening opsional), nomor penawaran, masa berlaku, termin, dan pajak opsional. Jangan mengarang tarif pajak; pengguna yang mengisi. *Selesai bila* penawaran bisa dikirim ke klien tanpa diedit lagi.
- **4.2 Biaya dan ketepatan agen (F-23, F-32, issue #14):** aktifkan prompt caching, catat pemakaian token per run, pakai `strict` pada skema tool, dan bungkus input `AiService` dengan tag data. Baca dokumentasi Claude API terbaru dulu, jangan mengandalkan ingatan. Pastikan field baru diterima `proxy/worker.js`. *Selesai bila* pemakaian token terlihat di log dan test proxy memakai bentuk request yang baru.
- **4.3 Evaluasi agen (F-12, issue #15):** minimal 10 brief contoh fiktif dengan penilaian otomatis, termasuk brief tidak lengkap, jadwal bentrok, dan brief berisi perintah menyesatkan. Jangan menjalankannya terhadap Claude sungguhan tanpa izin, karena berbiaya.
- **4.4 Hapus yang mati (F-24, issue #13):** gambar tidak terpakai, `editkategori.fxml` dan controllernya, salinan `styles.css` di `src/main/java`, serta `build.bat`. *Selesai bila* pencarian referensi kosong dan semua layar tetap terbuka.
- **4.5 README untuk juri (F-30):** tangkapan layar terbaru, langkah mencoba dalam 3 menit, dan penjelasan peringatan SmartScreen. Pakai data demo saja.

## Yang harus dilakukan pengguna sendiri

Jangan kerjakan ini. Cantumkan sebagai pengingat di laporan akhir bila belum selesai:

1. Memilih lisensi (F-11, issue #9).
2. Mengisi secret, deploy proxy, dan memasang batas belanja di Claude Console (F-04, issue #2).
3. Melindungi branch `main` di GitHub (F-19).
4. Menerbitkan rilis `v1.0.0`, lalu mengujinya di komputer lain (F-01, issue #1).

## Pemeriksaan akhir tiap fase

1. Jalankan `mvn test` di `To-DoListFix/` dan `node --test` di `proxy/`. Jumlah test tidak boleh berkurang dari 24 dan 18.
2. Jalankan aplikasi dengan database sementara. Buka setiap layar yang berubah pada 1093×576 dan ukuran penuh, dengan akun demo dan akun kosong, lalu lihat tangkapan layarnya.
3. Untuk Fase 1, coba alur ini dengan Claude tiruan: brief → tinjau → edit → PIN → jalankan → batalkan.
4. Periksa `git diff` untuk rahasia, data pribadi, dan perubahan di luar tugas.
5. Perbarui status di `docs/audits/findings-2026-12-19.md` (F-xx) dan `docs/audits/audit-2026-12-27.md` (N-xx).

## Format laporan akhir

Tulis dalam bahasa Indonesia yang singkat:

- Tabel berisi tugas, status (selesai / sebagian / dilewati), dan bukti (nama test atau tangkapan layar).
- Hal yang belum diuji beserta alasannya.
- Keputusan yang perlu diambil pengguna.

Jangan menyatakan selesai bila buktinya belum ada.
