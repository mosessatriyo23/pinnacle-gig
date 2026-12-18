# Speed (Perceived Performance) Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 10

Core Web Vitals tidak berlaku untuk aplikasi desktop. Modul ini menilai **waktu start, responsivitas navigasi, dan waktu tunggu AI** yang dirasakan pengguna. Belum ada pengukuran langsung. Angka di bawah adalah perkiraan berdasarkan pola kode dan perlu diukur di komputer juri yang paling lambat.

| Momen | Perilaku saat ini | Bukti | Penilaian | Saran |
|---|---|---|---|---|
| Start aplikasi | JVM + JavaFX dari runtime jpackage, `initializeDatabase` (CREATE/ALTER), lalu FXML dashboard. Diperkirakan 2–4 detik tanpa splash screen | `ToDoListApplication.java:28-57` | Wajar | Opsional: tampilkan splash/logo segera di `start()`. |
| Pindah layar | FXML dimuat ulang dan data di-query sinkron | `ShellSupport.go`, `ToDoListApplication.setRoot` | Cepat di awal, tapi **melambat selama sesi berjalan** karena PERF-1 | Perbaiki PERF-1. |
| Jalankan agen | 1–10 panggilan Opus non-streaming. Trace langkah dan penghitung detik terlihat | `AgentOrchestrator.java:138-181`, `AgentController.java:149` | Baik. Pengguna melihat kemajuan per langkah | Opsional: `display: "updates"` (beta) supaya catatan kemajuan model ikut tampil di trace. |
| Bantuan AI 1 langkah | Effort `low`, `max_tokens` 2048, di thread latar | `AiService.java:83-86` | Baik | – |
| Eksekusi rencana | Di FX thread | `ReviewPlanController.java:256` | Freeze singkat | Lihat PERF-3. |
| Pertama kali dijalankan dari unduhan | SmartScreen "Windows protected your PC" | tanpa code signing | **Kesan pertama juri buruk** | Petunjuk di README (DOC-3), atau tanda tangan kode. |
