# Engineering Practice Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 14

## Kesehatan repo

| Aspek | Status | Bukti |
|---|---|---|
| Riwayat commit | ⚠️ Hanya 2 commit | `git log`. Riwayat kerja tim sebelumnya tidak terbawa, sehingga kontribusi 4 anggota tidak terlihat |
| Branch / PR | ⚠️ Langsung ke `main`, tanpa PR | Tidak ada PR di repo |
| Proteksi branch | ❌ | Pengaturan repo |
| CI di setiap push/PR | ✅ | `release.yml:3-8` |
| Secret scanning + push protection | ✅ | Pengaturan repo |
| Dependabot | ❌ | Pengaturan repo |
| Issue tracker | Kosong | `gh issue list` |
| Konvensi kode / formatter | ❌ Tidak ada (checkstyle/spotless) | `pom.xml` |
| Rilis bertag / CHANGELOG | ❌ | Tidak ada tag |

## Temuan

| # | Severity | Temuan | Rekomendasi |
|---|---|---|---|
| EP-1 | Low | **Riwayat 2 commit menyembunyikan kerja tim.** Untuk lomba, juri bisa menilai kontribusi dari riwayat. Untuk tim, `git blame` tidak berguna. | Mulai sekarang pakai commit kecil per fitur. Untuk lomba, sebut kontribusi tiap anggota di README (sudah ada bagian tim). |
| EP-2 | Low | **Tanpa PR dan review.** Perubahan langsung masuk `main`. | Branch per perubahan + PR, minimal 1 reviewer dari tim, dan proteksi `main` dengan CI wajib. |
| EP-3 | Low | **Tanpa formatter.** Gaya campur (indentasi, nama Indonesia/Inggris). | `spotless-maven-plugin` dengan google-java-format, dicek di CI. |
| EP-4 | Info | **Issue tracker belum dipakai.** | Gunakan untuk tiket remediasi audit ini (lihat [remediation plan](remediation-plan-2026-12-19.md)). |
