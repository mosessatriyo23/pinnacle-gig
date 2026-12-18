# Product-Type Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 19

## Deteksi
- **Tipe:** aplikasi desktop Windows berbasis JavaFX, dipaket `jpackage`. Tidak ada sub-referensi yang persis cocok (iOS, Android, RN, Expo, Flutter, Electron, ekstensi browser, PWA, SaaS, marketplace, CLI, API-only). Yang dipakai di sini adalah pemeriksaan umum untuk aplikasi desktop.
- **Komponen server:** satu Cloudflare Worker sebagai proxy API, diaudit di Security dan Cost.

## Pemeriksaan desktop

| Aspek | Status | Bukti | Catatan |
|---|---|---|---|
| Lokasi data di folder pengguna | ✅ | `DatabaseUtil.java:14` | Tetap bisa ditulis setelah instalasi |
| Migrasi data versi lama | ✅ | `DatabaseUtil.java:24-28` | Menyalin `UserDB.sqlite` dari folder kerja |
| Satu instance | ❌ | `ToDoListApplication.java:29,70-73` | Jendela yang ditutup cuma disembunyikan, prosesnya tetap jalan. Membuka aplikasi lagi membuat proses kedua. Lihat UX §1 |
| Kontrol jendela (minimize/resize) | ❌ | `ToDoListApplication.java:30,160` | Stage undecorated dan `setResizable(false)` |
| Code signing | ❌ | `build-windows.ps1` | Tidak ada langkah tanda tangan. SmartScreen akan memberi peringatan |
| Pembaruan otomatis | ➖ | – | Tidak ada. Untuk lomba ini wajar |
| Uninstall membersihkan data | ➖ | – | Data di `%USERPROFILE%\PinnacleGig` tetap ada setelah uninstall. Ini perilaku umum, tapi sebaiknya disebut di README |
| Log ke file untuk diagnosis | ❌ | 123 pemanggilan `System.out/err`/`printStackTrace` | Aplikasi jpackage tanpa konsol tidak menyimpan log apa pun. Kalau gagal di komputer juri, tidak ada jejak yang bisa diperiksa |
| Penanganan DPI / layar kecil | ⚠️ Tidak bisa disimpulkan | `*.fxml` `prefWidth=1180 prefHeight=700` | Belum diuji di layar 1366×768 dengan scaling 125% |

## Rekomendasi
1. Tutup aplikasi dengan benar saat jendela utama ditutup, atau tambahkan ikon tray.
2. Tulis log ke `~/PinnacleGig/logs/` (`java.util.logging` sudah cukup).
3. Cantumkan petunjuk SmartScreen ("More info → Run anyway") di README untuk juri.
