# Testing & Quality Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 06

## Kondisi saat ini

| Lapisan | File test | Jumlah test | Catatan |
|---|---|---|---|
| Agen (orchestrator + executor + tools) | `AgentOrchestratorTest.java` | 10 | Memakai Claude tiruan, tanpa jaringan ✅. Mencakup loop, persetujuan, PIN, transaksi, undo |
| DAO (task, kategori, user) | – | 0 | |
| `PinService`, `DatabaseUtil` (migrasi) | – | 0 | |
| Controller / UI | – | 0 | Wajar untuk JavaFX tanpa TestFX |
| Proxy `worker.js` | – | 0 | |

CI menjalankan `mvn test` di Ubuntu pada setiap push ke `main`. Dua run terakhir hijau ✅.

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| T-1 | Medium | **Tidak ada test untuk lapisan data.** Bug FK (security M-1) lolos karena tidak ada test yang menghapus proyek yang masih punya tugas. | `src/test` hanya berisi 1 file | Tambahkan `DaoTest` dengan SQLite file sementara (`@TempDir`): hapus proyek → `kategori_id` tugas jadi NULL; tugas user A tidak terlihat oleh user B; migrasi `addColumnIfMissing` idempoten. |
| T-2 | Low | **Celah test agen yang terkait temuan audit:** (a) undo `create_task` setelah tugas diedit; (b) kegagalan penulisan log setelah commit; (c) logout di tengah run. | `AgentOrchestratorTest` | Tambahkan 3 test regresi sebelum memperbaiki AI-2, AI-3, dan L-1. |
| T-3 | Low | **`PinService` tanpa test:** format 6 digit, hash bcrypt, verifikasi salah/benar. | `util/PinService.java` | 3 unit test kecil. |
| T-4 | Low | **Proxy tanpa test:** kode salah → 401, model di luar allowlist → 400, `max_tokens` dipotong. | `proxy/worker.js` | Uji dengan `wrangler dev` + skrip curl, atau Vitest + `@cloudflare/vitest-pool-workers`. |
| T-5 | Info | **Paket Windows tidak diuji jalan di CI.** Job `package-windows` hanya membangun zip. | `release.yml:29-58` | Tambahkan smoke test: jalankan exe dengan flag `--smoke` yang membuka DB lalu keluar. |

## Prioritas
T-1 dulu, karena menutup bug nyata. T-2 sebagai test regresi untuk perbaikan arsitektur.
