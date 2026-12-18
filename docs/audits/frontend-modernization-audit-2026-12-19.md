# Frontend Modernization Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 17

"Frontend" di sini berarti lapisan UI JavaFX (FXML + CSS + controller).

## Kondisi

| Aspek | Saat ini | Catatan |
|---|---|---|
| Versi UI toolkit | JavaFX 17.0.6 | 17 masih LTS. Patch 17.0.21 tersedia. Jalur 21/25 juga tersedia |
| Deklaratif vs imperatif | FXML untuk layout ✅, styling di satu `styles.css` (910 baris) ✅ | |
| Komponen bersama | Sebagian: `ShellSupport`, `DialogUtil`. Sidebar dan topbar masih disalin per FXML | Lihat reuse R-1/R-2 |
| State UI | Controller dibuat ulang setiap navigasi. State agen di `AgentSession` statis | |
| Tema | Satu tema terang, tanpa mode gelap | |
| Layout responsif | Ukuran tetap 1180×700 | Lihat UX-2, A-5 |

## Rekomendasi (setelah lomba, bertahap)
1. **Komponen bersama:** `sidebar.fxml` + `topbar.fxml` dengan `<fx:include>`. Ini perubahan dengan dampak terbesar: menghapus duplikasi di 8 layar dan memperbaiki aksesibilitas serta kebocoran thread sekaligus.
2. **Layout fleksibel:** ganti ukuran tetap dengan `BorderPane`/`VBox` + `ScrollPane` dan `minWidth`/`minHeight`, lalu izinkan resize.
3. **Token CSS:** pindahkan warna dan jarak ke variabel CSS (`-fx-base`, *looked-up colors* di `.root`) supaya mode gelap cukup dibuat dengan stylesheet kedua.
4. **Naik ke JavaFX 21 LTS** saat ada waktu regresi. Tidak ada fitur baru yang mendesak untuk aplikasi ini.

Tidak disarankan pindah ke framework lain (Electron, web). JavaFX cocok untuk aplikasi desktop lokal ini dan tim sudah menguasainya.
