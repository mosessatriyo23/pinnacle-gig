# DevOps / Deployment Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 12

## Pipeline (`.github/workflows/release.yml`)

| Job | Runner | Pemicu | Isi |
|---|---|---|---|
| `test` (`:14`) | ubuntu-latest | push `main`, tag `v*`, PR | `mvn test` |
| `package-windows` (`:29`) | windows-latest | setelah test | `build-windows.ps1` → zip portable (+ installer, `continue-on-error`) → upload artifact |
| `release` (`:59`) | ubuntu | **hanya tag `v*`** | Unduh artifact → GitHub Release (`contents: write` di level job ✅) |

Status: 2 run terakhir di `main` hijau. Belum ada tag dan belum ada Release.

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| OPS-1 | **High** | **Belum pernah ada rilis.** Jalur distribusi yang dijanjikan README untuk juri belum pernah dijalankan dari awal sampai akhir. | `gh release list` kosong; tag kosong | `git tag v1.0.0 && git push origin v1.0.0`. Unduh zip dari Release lalu uji di Windows bersih (atau Windows Sandbox). |
| OPS-2 | Low | **Kegagalan installer disembunyikan** (`continue-on-error: true`). Release bisa terbit tanpa `.exe` tanpa ada yang menyadari. | `release.yml:52` | Biarkan, tapi tambahkan langkah yang menulis peringatan ke `$GITHUB_STEP_SUMMARY` kalau installer tidak ada. Atau sebut di README bahwa zip adalah jalur utama. |
| OPS-3 | Low | **Proxy di-deploy manual** (`wrangler deploy`). Tidak ada versi atau jejak deploy. | `proxy/README.md` | Cukup untuk lomba. Catat tanggal deploy dan versi di README proxy. |
| OPS-4 | Low | **Tidak ada log aplikasi di build rilis** (lihat workarounds W-3). Masalah di komputer juri tidak bisa didiagnosis. | – | Log file ke `~/PinnacleGig/logs`. |
| OPS-5 | Low | Branch `main` tidak diproteksi. Push langsung tanpa CI wajib. | Pengaturan repo | Proteksi `main` dengan status check `test`, terutama menjelang penjurian. |
| OPS-6 | Info | Action dipin ke tag. | `:20-66` | Lihat security L-6. |

## Yang sudah baik
- Build bisa direproduksi lewat Maven wrapper (`mvnw`) dan JDK runtime yang dibundel jpackage. Juri tidak perlu memasang Java.
- Permissions workflow minimal (`contents: read` global, `write` hanya di job release).
