# Architecture Integrity Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 05 · Gambaran sistem: [system-architecture.md](../system-architecture.md)

## Penilaian umum
Kodenya punya **dua generasi**:
1. **Subsistem agen** (`agent/*`, `ShellSupport`, `AgentController`, `ReviewPlanController`, `ActivityLogController`). Rapi dan berlapis. Tool dideklarasikan dengan level risiko, dieksekusi dengan validasi ulang, transaksi, log, dan undo. Ada injeksi dependensi untuk test (`AgentSession.configure`).
2. **Layar CRUD warisan** (Dashboard, Semua Tugas, Proyek, Prioritas, Tambah/Edit Tugas). Pola tugas kuliah: controller tebal (410–654 baris), navigasi, jam, dan dialog disalin di setiap controller, dan identitas diambil dari registry.

Risiko utamanya ada di **batas antara dua generasi** itu, bukan di salah satu sisi.

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| AI-1 | Medium | **Integritas referensial tidak ditegakkan.** Skema mendeklarasikan FK `ON DELETE`, tapi koneksi berjalan tanpa `foreign_keys=ON`. Model data di skema tidak sama dengan perilaku sebenarnya. | `DatabaseUtil.java:45-47,65`. Detail di security M-1 | Aktifkan FK di setiap koneksi. |
| AI-2 | Medium | **Audit trail ditulis di luar transaksi WRITE.** Komentar kelas menjanjikan "setiap aksi dicatat… termasuk data untuk undo". Kenyataannya log ditulis setelah `commit()` (langkah 3). Kalau penulisan log gagal (disk penuh, DB terkunci), perubahan tetap tersimpan tapi data undo hilang. Aksi EXTERNAL yang gagal mengubah `allOk` menjadi false, padahal WRITE sudah di-commit, sehingga UI melaporkan gagal untuk perubahan yang sebenarnya sudah tersimpan. | `PlanExecutor.java:23,88-97,114-136` | Tulis log WRITE di dalam transaksi yang sama sebelum `commit()`. Pisahkan status "WRITE ok, EXTERNAL gagal" di hasil. |
| AI-3 | Low | **Undo `create_task` tidak memeriksa perubahan setelahnya.** Undo `reschedule_task` memeriksa deadline saat ini sebelum mengembalikan nilai lama ✅. Undo `create_task` langsung menghapus tugas, termasuk progres yang sudah diisi pengguna. | `PinnacleTools.java:338-340` vs `:374-380` | Simpan snapshot saat create. Saat undo, tolak (atau minta konfirmasi) kalau tugas sudah diubah. |
| AI-4 | Low | **State sesi agen bersifat global statis dan tidak terikat pengguna.** `AgentSession` menyimpan brief, trace, dan hasil sebagai field statis tanpa `userId`. Lihat security L-1. | `AgentSession.java:20-32` | Simpan `ownerUserId` di sesi. Reset saat logout dan abaikan hasil dari thread milik pengguna lain. |
| AI-5 | Low | **Lapisan DAO bergantung pada state sesi UI.** `KategoriDAOManager.deleteKategori` membaca userId dari Preferences, bukan dari parameter. DAO jadi tidak bisa dites tanpa registry. | `KategoriDAOManager.java` (pemanggil `SessionHelper`) | Kirim `userId` sebagai parameter seperti di `PinnacleTools`. |
| AI-6 | Low | **Identitas tersebar di 13 file.** `SessionHelper.getUserId()` dipanggil dari 11 controller + DAO + `ToDoListApplication`. Tidak ada satu "current user" di memori. | `grep SessionHelper.getUserId` | Buat `UserSession` di memori yang diisi saat login dan dikosongkan saat logout. Lihat security M-2. |
| AI-7 | Info | **Penamaan tidak konsisten:** artifact `To-DoListFix`, paket `todolistfix`, Preferences `todoApp`, tabel `kategori` = "Proyek" di UI, `task.idUser` vs `kategori.user_id`. | `pom.xml:8`, `SessionHelper`, `DatabaseUtil` | Jangan ganti skema sekarang. Ganti `artifactId`/`name` di pom dan catat pemetaan istilah di architecture doc. |

## Yang kuat
- Agen hanya bisa **mengusulkan**. `PendingAction` + `RiskLevel` + `PlanExecutor.validate` ulang + transaksi + PIN membuat batas kepercayaan yang jelas antara model dan data.
- Semua query tool memfilter `user_id`, dan tool READ menerima koneksi dari `ToolContext`, bukan dari state global.
- `ShellSupport` sudah menjadi pola bersama yang benar untuk navigasi dan jam (`Timeline` yang berhenti saat scene dilepas). Tinggal diterapkan ke layar warisan (lihat reuse R-1).
