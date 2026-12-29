# Audit Index — Pinnacle Gig

Audit terakhir: **2026-12-19** · Commit `50fbcbb0f685767af8bea08a7c4327aa94567bfb` · Branch audit: `audit/2026-12-19`

## Mulai dari sini
- **[Audit setelah Fase 4, 2026-12-29](audit-2026-12-29.md)**: agen dengan API key sendiri dan pemeriksaan ulang. 11 temuan baru (N-25 sampai N-35), N-25 sampai N-34 sudah diperbaiki
- **[Audit lanjutan 2026-12-27](audit-2026-12-27.md)**: UI, sistem, keamanan, dan kemudahan pakai. 24 temuan baru dan status temuan lama
- **[Prompt perbaikan 2026-12-27](prompt-perbaikan-2026-12-27.md)**: instruksi siap pakai untuk memperbaikinya, dibagi 4 fase
- **[Findings & Risk Register](findings-2026-12-19.md)**: 32 risiko (0 Critical, 2 High, 10 Medium, 20 Low)
- **[Remediation Plan](remediation-plan-2026-12-19.md)**: 18 tiket, sudah dibuat sebagai GitHub Issues #1–#18
- **[System Architecture](../system-architecture.md)**: gambaran sistem saat ini

## Laporan per modul

| Kelompok | Modul | Laporan | Temuan utama |
|---|---|---|---|
| Foundation | 01 Architecture | [system-architecture.md](../system-architecture.md) | – |
| | 01.5 Stack Brief | [stack-brief](stack-brief-2026-12-19.md) | FK SQLite per koneksi; caching Claude tidak otomatis |
| Compliance | 02 Security | [security-audit](security-audit-2026-12-19.md) | 0 High; 3 Medium (FK, auto-login, proxy) |
| | 03 Privacy | [privacy-audit](privacy-audit-2026-12-19.md) | UU PDP: belum ada pemberitahuan tertulis dan ekspor/hapus |
| | 04 Accessibility | [accessibility-audit](accessibility-audit-2026-12-19.md) | Sidebar tidak bisa dipakai lewat keyboard |
| Quality | 05 Architecture Integrity | [architecture-integrity-audit](architecture-integrity-audit-2026-12-19.md) | Audit log di luar transaksi |
| | 06 Testing | [testing-audit](testing-audit-2026-12-19.md) | 10 test, semuanya di agen; DAO 0 |
| | 07 Documentation | [documentation-audit](documentation-audit-2026-12-19.md) | **Release belum ada (High)**; tanpa LICENSE |
| | 08 Dependencies | [dependency-audit](dependency-audit-2026-12-19.md) | 0 CVE; JavaFX tertinggal 15 patch |
| | 23 Reuse | [reuse-audit](reuse-audit-2026-12-19.md) | Jam & sidebar disalin di 5–8 layar |
| | 24 Workarounds | [workarounds-audit](workarounds-audit-2026-12-19.md) | Jendela "hide" sebagai pengganti siklus hidup |
| | 25 Dead Code | [dead-code-audit](dead-code-audit-2026-12-19.md) | 18 gambar (~496 KB) + FXML/CSS/build.bat mati |
| Performance | 09 Performance | [performance-audit](performance-audit-2026-12-19.md) | Thread jam bocor |
| | 10 Speed | [speed-audit](speed-audit-2026-12-19.md) | SmartScreen; aplikasi melambat seiring sesi |
| Operations | 12 DevOps | [devops-audit](devops-audit-2026-12-19.md) | Belum pernah rilis |
| | 13 Cost | [cost-audit](cost-audit-2026-12-19.md) | ±$0,20–0,45/run (estimasi); proxy tanpa batas |
| | 14 Engineering Practice | [engineering-practice-audit](engineering-practice-audit-2026-12-19.md) | 2 commit, tanpa PR/proteksi |
| Product | 15 UX | [ux-audit](ux-audit-2026-12-19.md) | **Tutup jendela tidak menutup aplikasi (High)** |
| | 16 Product Gap | [product-gap-audit](product-gap-audit-2026-12-19.md) | Penawaran belum siap kirim |
| | 17 Frontend Modernization | [frontend-modernization-audit](frontend-modernization-audit-2026-12-19.md) | Komponen bersama via `fx:include` |
| Domain | 18 AI/ML | [ai-ml-audit](ai-ml-audit-2026-12-19.md) | Sesuai API terbaru; belum ada eval/caching |
| | 19 Product Type | [product-type-audit](product-type-audit-2026-12-19.md) | Desktop: satu instance, log, code signing |

## Modul yang dilewati

| Modul | Alasan |
|---|---|
| 11 Serverless DB & Cold-Start | Tidak ada DB serverless. Worker proxy tidak punya DB |
| 20 i18n | Aplikasi satu bahasa (Indonesia). Masalah bahasa campur dibahas di UX-4 |
| 21 SEO | Tidak ada situs web publik |
| 22 Sector Compliance / 00.4 Compliance Readiness | Tidak ada sektor teregulasi (kesehatan, pembayaran, pendidikan) atau kerangka (SOC 2, ISO) yang berlaku. UU PDP dibahas di Privacy |
| 26 Runtime Structural Verification | Tidak ada UI yang dirender browser |

## Catatan metode
- **Discovery live:** Maven Central ✅, OSV.dev ✅, GitHub API (`gh`) ✅. Harga dan fitur Claude diambil dari skill `claude-api` (cache 2026-11-03), bukan dari halaman live.
- **Verifikasi langsung:** perilaku FK diuji dengan driver sqlite-jdbc 3.42.0.0 yang sama. Pemindaian secret pada working tree dan riwayat git: 0 temuan.
- **Rekonsiliasi:** tidak ada ADR, issue tracker kosong, dan ini audit pertama, jadi tidak ada temuan lama yang dibandingkan.
- **Tidak dilakukan:** uji dengan pembaca layar, pengukuran waktu start, uji proxy yang sudah di-deploy, dan pengukuran token nyata.
