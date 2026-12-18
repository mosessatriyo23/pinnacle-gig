# Documentation & Onboarding Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 07

## Inventaris

| Dokumen | Ada | Kualitas |
|---|---|---|
| `README.md` (root) | ✅ | Baik: tujuan, fitur, cara coba untuk juri, konfigurasi, perintah build, tim |
| `proxy/README.md` | ✅ | Cara deploy Worker |
| LICENSE | ❌ | – |
| Arsitektur | ❌ sebelum audit ini | Sekarang ada di `docs/system-architecture.md` |
| CONTRIBUTING / ADR / CHANGELOG | ❌ | Wajar untuk tim 4 orang |
| CLAUDE.md / AGENTS.md | ❌ | Opsional |

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| DOC-1 | **High** | **Jalur utama juri tidak berfungsi.** README menyuruh juri mengunduh `PinnacleGig-<versi>-windows-portable.zip` dari Releases, tapi repo **tidak punya tag maupun Release**. Job `release` hanya berjalan untuk tag `v*`. Juri yang mengikuti README akan menemukan halaman Releases kosong. | `README.md:51`, `release.yml:6,59-`, `gh release list` kosong, `git ls-remote --tags` kosong | Buat tag `v1.0.0` dan push supaya workflow membuat Release. Lalu unduh zip-nya dan coba jalankan di komputer bersih. |
| DOC-2 | Medium | **Repo publik tanpa LICENSE.** Tanpa lisensi, secara hukum tidak ada orang yang boleh memakai atau menyalin kode ini. Bagian "Lisensi" README hanya menyebut "keperluan akademik dan kompetisi". | `README.md` bagian Lisensi | Pilih lisensi bersama tim (MIT kalau terbuka, atau "All rights reserved" yang eksplisit) dan tambahkan file `LICENSE`. |
| DOC-3 | Low | **Petunjuk juri belum lengkap:** belum ada peringatan SmartScreen, cara mendapat kode akses proxy, lokasi data (`%USERPROFILE%\PinnacleGig`), dan cara mereset. | `README.md:45-60` | Tambahkan bagian "Kalau muncul peringatan Windows" dan "Reset data". |
| DOC-4 | Low | **`build.bat` usang dan menyesatkan.** Namanya "ToDoListApp" dan memakai path JavaFX SDK hard-coded di `C:\Program Files`. Skrip yang benar adalah `packaging/build-windows.ps1`. | `To-DoListFix/build.bat` | Hapus file ini (lihat dead-code DC-4). |
| DOC-5 | Info | **Tidak ada pemberitahuan privasi.** | – | Lihat privacy P-1. |

## Kesan onboarding
Developer baru bisa menjalankan `mvn clean javafx:run` dari README dan memahami subsistem agen dari Javadoc kelasnya (`PlanExecutor`, `AgentOrchestrator`). Itu bagus. Yang kurang adalah peta layar ke controller dan istilah domain (`kategori` = Proyek). Kedua hal itu sekarang ada di architecture doc.
