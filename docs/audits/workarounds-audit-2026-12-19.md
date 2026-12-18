# Workarounds & Root-Cause Gaps Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 24

Tidak ada penanda `TODO`/`FIXME`/`HACK` di kode (0 temuan). Daftar di bawah adalah **tambalan yang menutupi gejala**, disimpulkan dari pola kode.

| # | Severity | Gejala yang ditambal | Tambalan | Akar masalah | Lokasi | Perbaikan akar |
|---|---|---|---|---|---|---|
| W-1 | Medium | Jendela "tidak boleh tertutup" (kemungkinan supaya proses AI di latar tidak terputus, atau karena berpindah stage) | `setImplicitExit(false)` + `setOnCloseRequest(e -> { e.consume(); hide(); })` | Tidak ada siklus hidup aplikasi yang jelas. Jendela yang disembunyikan tidak bisa dibuka lagi karena tidak ada ikon tray. | `ToDoListApplication.java:29,70-73` | Tutup = `Platform.exit()` (setelah konfirmasi kalau agen sedang berjalan). Kalau memang ingin tetap di latar, tambahkan `SystemTray`. |
| W-2 | Medium | Pesan "Proyek tidak dapat dihapus karena masih digunakan oleh tugas" | Mencocokkan string `"foreign key constraint fail"` di pesan SQLException | FK tidak aktif, sehingga cabang ini tidak pernah terjadi. Kalau FK diaktifkan, `ON DELETE SET NULL` juga tidak akan memunculkan error ini. | `KategoriController.java:368-372` | Aktifkan FK. Tentukan perilaku yang diinginkan: tugas jadi tanpa proyek, atau minta konfirmasi "N tugas akan dilepas". Hapus pencocokan string. |
| W-3 | Low | Error di mana-mana "ditangani" dengan cara dicetak | 48 `printStackTrace` + 75 `System.out/err` + 35 `catch (Exception` | Tidak ada logging terpusat dan kebijakan error. Di build jpackage tanpa konsol, semua pesan ini hilang. | seluruh `controller/*`, `dao/*` | `java.util.logging` ke `~/PinnacleGig/logs/app.log` + handler `Thread.setDefaultUncaughtExceptionHandler` yang menampilkan dialog. |
| W-4 | Low | Pengecekan `if (lblX != null)` di banyak controller | Null-guard pada field `@FXML` | Controller dipakai bersama oleh beberapa FXML, atau `fx:id` pernah tidak cocok | `KategoriController.java:238-245` dll. | Satu FXML per controller. Biarkan NPE muncul saat development supaya ketidakcocokan cepat ketahuan. |
| W-5 | Low | `ownership check` di UI sebelum menghapus | `if (selectedKategori.getUserId() != this.currentUserId)` di controller | DAO `deleteKategori` mengambil userId sendiri dari Preferences | `KategoriController.java:349-352` | DAO menerima `userId` dan memasukkannya ke `WHERE`. Pengecekan di UI cukup untuk UX. |
