# Reuse & Consolidation Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 23

## Temuan

| # | Severity | Duplikasi | Lokasi | Konsolidasi |
|---|---|---|---|---|
| R-1 | **Medium** | **Jam di topbar diimplementasikan dua kali, dan versi lamanya bocor.** `ShellSupport` sudah punya jam `Timeline` yang berhenti saat scene dilepas ✅. Lima controller warisan masih membuat thread `while (true)` + `Thread.sleep(1000)` sendiri yang tidak pernah dihentikan. Dampaknya dibahas di performance PERF-1. | `ShellSupport.java:38-42` vs `KategoriController.java:233-258`, `PrioritasController.java:~259`, `SemuaTugasController.java:~474`, `TambahTugasController.java:~168`, `ToDoListController.java:~542` | Hapus `startClock()` di lima controller dan panggil helper `ShellSupport`. |
| R-2 | Medium | **Navigasi sidebar disalin di 8 controller** (6–11 handler per controller: Dashboard, Semua Tugas, Proyek, Prioritas, Agen, Log, Logout, Tutup). | `grep` handler navigasi per controller | Satu `sidebar.fxml` di-include (`<fx:include>`) dengan satu `SidebarController` yang memakai `ShellSupport.go`. Sekaligus menyelesaikan aksesibilitas A-1 di satu tempat. |
| R-3 | Low | **`showAlert` didefinisikan ulang di 8 controller**, padahal `DialogUtil` sudah ada dan dipakai 46 kali. | `EditTugas, FormKategori, Kategori, Login, Prioritas, Register, SemuaTugas, ToDoList` | Ganti dengan `DialogUtil.showError/showWarning/showInfo`. |
| R-4 | Low | **Formulir tugas ada dua (Tambah vs Edit)** dengan validasi judul, deadline, dan estimasi yang serupa. Parsing estimasi sudah dipusatkan di `Task.parseEstimasiJam` ✅, tapi aturan lain masih disalin. | `TambahTugasController.java:218-275`, `EditTugasController.java:192-242` | Satu `TaskFormValidator`, atau satu FXML untuk mode tambah/edit seperti yang sudah dilakukan `FormKategoriController`. |
| R-5 | Low | **Dua formulir proyek:** `FormKategoriController` (tambah+edit) dan `EditKategoriController` (tidak dipakai). | – | Hapus yang tidak dipakai (dead-code DC-2). |

## Urutan
R-1 dan R-2 dikerjakan bersama: satu PR "sidebar + jam bersama". Itu sekaligus memperbaiki kebocoran thread (PERF-1) dan aksesibilitas keyboard (A-1).
