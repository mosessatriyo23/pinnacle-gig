# Performance & Scalability Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 09

## Asumsi skala
Satu freelancer: puluhan proyek, ratusan sampai beberapa ribu tugas, ratusan baris `agent_log` per bulan. SQLite lokal lebih dari cukup untuk ukuran ini. Tidak ada beban multi-pengguna.

## Temuan

| # | Severity | Temuan | Bukti | Dampak | Perbaikan |
|---|---|---|---|---|---|
| PERF-1 | **Medium** | **Kebocoran thread dan memori dari jam topbar.** Setiap kali layar Dashboard, Semua Tugas, Proyek, Prioritas, atau Tambah Tugas dibuka, controller baru memulai thread `while (true)` yang tidak pernah dihentikan. Thread ini memanggil `Platform.runLater` setiap detik dan **menahan referensi ke label dari scene lama**, sehingga seluruh scene graph lama tidak bisa di-GC. | `KategoriController.java:233-258` (pola sama di `Prioritas:~259`, `SemuaTugas:~474`, `TambahTugas:~168`, `ToDoList:~542`). `ShellSupport.java:38-42` sudah memakai `Timeline` yang benar | Setelah 200 kali pindah layar dalam satu sesi kerja, ada ~200 thread hidup dan 200 runnable per detik di FX thread, ditambah memori scene yang terus naik. Aplikasi makin lambat seiring waktu pemakaian. | Ganti dengan `ShellSupport` (`Timeline` + berhenti saat `sceneProperty` null). Lihat reuse R-1. |
| PERF-2 | Low | **Tidak ada index.** Query utama memfilter `task.idUser`, `kategori.user_id`, `agent_log(user_id, run_id)` tanpa index. | `DatabaseUtil.java` (0 `CREATE INDEX`) | Belum terasa di bawah ~10 ribu baris | `CREATE INDEX IF NOT EXISTS idx_task_user ON task(idUser, deadline)`; `idx_kategori_user ON kategori(user_id)`; `idx_log_user_run ON agent_log(user_id, run_id)`. |
| PERF-3 | Low | **Query DB dan eksekusi rencana berjalan di FX thread.** `initialize()` controller memuat data secara sinkron. `ReviewPlanController.handleExecute` menjalankan transaksi dan menulis file di thread UI. | `ToDoListController.java:93`, `ReviewPlanController.java:256` | UI membeku sesaat. Saat ini masih milidetik | Tidak mendesak. Pindahkan `handleExecute` ke `Task` (pola `AgentController` sudah ada). |
| PERF-4 | Info | **Satu koneksi baru per operasi DAO** (`DriverManager.getConnection`). | `DatabaseUtil.java:45-47` | Membuka SQLite itu murah. Dapat diabaikan | Tidak perlu pool. Cukup perbaiki pragma FK (security M-1). |

## Yang sudah baik
- Panggilan Claude (agen dan bantuan AI) berjalan di thread latar (`javafx.concurrent.Task`/daemon), dan ada indikator waktu berjalan (`AgentController.java:149`).
- Agen dibatasi 10 iterasi dan 16 ribu token output per langkah.
