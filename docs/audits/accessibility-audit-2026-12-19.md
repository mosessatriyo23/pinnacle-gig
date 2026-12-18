# Accessibility Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 04

## Scope dan standar
Aplikasi ini aplikasi desktop JavaFX, bukan web. Standar acuannya **WCAG 2.2 AA** yang diterapkan ke perangkat lunak non-web (pedoman WCAG2ICT). Tidak ada regulasi aksesibilitas yang wajib untuk lomba ini. Meski begitu, akses lewat keyboard dan pembaca layar menentukan apakah juri dan pengguna dengan disabilitas bisa memakai aplikasi.

Metode: analisis statis 14 file FXML dan controller. Belum ada uji dengan pembaca layar (Narrator/NVDA) atau keyboard sungguhan. Uji itu perlu dilakukan untuk konfirmasi.

## Ringkasan per layar

| FXML | `onMouseClicked` | `<Button>` | `onAction` | `accessibleText` |
|---|---|---|---|---|
| todolist.fxml (dashboard) | 15 | 3 | 1 | 0 |
| activitylog / agent / kategori / prioritas / reviewplan / semuatugas | 8 per layar (sidebar + kontrol jendela) | 1–6 | 1–6 | 0 |
| tambahtugas.fxml | 7 | 4 | 4 | 0 |
| login.fxml | 1 | 1 | 2 | 0 |
| customdialog / editkategori / edittugas / formkategori / register | 0 | 1–3 | 1–3 | 0 |
| **Total** | **71** | **35** | **36** | **0 di FXML** (4 diatur dari kode) |

## Temuan

| # | Severity | WCAG | Temuan | Bukti | Perbaikan |
|---|---|---|---|---|---|
| A-1 | **Medium** | 2.1.1 Keyboard | **Navigasi sidebar dan kontrol jendela tidak bisa dipakai lewat keyboard.** Item sidebar (Dashboard, Semua Tugas, Proyek, Prioritas, Agen, Log) dan tombol tutup/minimize adalah `HBox`/`Label` dengan `onMouseClicked`. Node ini tidak bisa menerima fokus dan tidak merespons Enter/Space. Pengguna yang hanya memakai keyboard tidak bisa berpindah layar sama sekali. | 8 `onMouseClicked` per layar utama, `todolist.fxml` 15 | Ganti dengan `Button` (atau `ToggleButton` dalam `ToggleGroup`) bergaya sidebar dan pindahkan handler ke `onAction`. Kalau tetap `HBox`: `focusTraversable="true"` + `onKeyPressed` (Enter/Space) + `accessibleRole="BUTTON"`. |
| A-2 | **Medium** | 2.1.1, 4.1.2 | **Aksi utama hanya bisa diklik mouse.** Contohnya kartu "Tanya agen AI" dan tambah tugas di dashboard. | `todolist.fxml` (15 handler mouse, hanya 1 `onAction`) | Sama seperti A-1. |
| A-3 | Low | 4.1.2 Name, Role, Value | **Ikon tanpa label teks tidak punya nama aksesibel.** Ini berlaku untuk ikon tutup, minimize, dan tombol ikon lain. Pembaca layar hanya mengumumkan "image" atau tidak mengumumkan apa pun. | 0 `accessibleText` di semua FXML | Beri `accessibleText` pada setiap kontrol ikon. |
| A-4 | Low | 2.4.7 Focus Visible | **Fokus keyboard mungkin tidak terlihat** di kontrol yang gayanya diganti (tombol datar, field). Perlu dicek di `styles.css`. | `resources/com/rplbo/ukdw/css/styles.css` (910 baris) | Tambahkan gaya `:focused` yang kontras, misalnya `-fx-border-color` 2px. |
| A-5 | Low | 1.4.4 Resize Text, 1.4.10 Reflow | **Ukuran jendela tetap 1180×700, tidak bisa diubah, dan tidak ada tombol maximize.** Di laptop 1366×768 dengan scaling Windows 125%, jendela lebih tinggi dari layar dan bagian bawah terpotong. | `ToDoListApplication.java:113,160` (`setResizable`), FXML `prefHeight="700"` | Izinkan resize dengan ukuran minimum. Pakai `ScrollPane` untuk konten. |
| A-6 | Low | 3.3.1 Error Identification | Pesan error memakai dialog modal. Ini dibacakan pembaca layar, jadi sudah baik ✅. Pesan login/register yang berbahasa Inggris dicatat di UX. | `DialogUtil` | – |

## Yang sudah baik
- Formulir (tambah/edit tugas, proyek, login) memakai `TextField`/`Button` standar yang bisa difokus, dan Enter memicu `onAction`.
- Dialog konfirmasi memakai `Alert`/dialog JavaFX standar yang bisa diakses keyboard.

## Rekomendasi
1. Ubah sidebar dan kontrol jendela menjadi `Button`/`ToggleButton` (A-1, A-2). Ini satu perubahan pola yang berulang di 8 FXML.
2. Tambahkan `accessibleText` untuk semua ikon (A-3).
3. Uji 10 menit dengan **Tab saja** dan dengan **Narrator** (Win+Ctrl+Enter).
