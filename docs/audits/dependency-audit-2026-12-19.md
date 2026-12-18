# Dependencies & Supply Chain Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 08

## Sumber data live
- **Maven Central** (`repo1.maven.org/.../maven-metadata.xml`): berhasil, 2026-12-19.
- **OSV.dev** (query per paket+versi): berhasil, 2026-12-19.
- `search.maven.org` time-out, jadi diganti dengan metadata repo1.

## Inventaris

| Dependency | Dipakai | Terbaru | Selisih | CVE (OSV) | Lisensi |
|---|---|---|---|---|---|
| `org.openjfx:javafx-controls` / `-fxml` | 17.0.6 | 17.0.21 (jalur 17); 25.0.5.1 (terbaru) | 15 patch | Tidak ada | GPL-2.0 + Classpath Exception |
| `org.xerial:sqlite-jdbc` | 3.42.0.0 | 3.55.0.0 | 13 minor (~3 tahun engine SQLite) | Tidak ada | Apache-2.0 |
| `com.anthropic:anthropic-java` | 3.19.0 | 3.24.0 | 5 minor | Tidak ada | MIT |
| `org.mindrot:jbcrypt` | 0.4 | 0.4 (tidak dirawat sejak 2015) | – | Tidak ada | ISC-style |
| `org.junit.jupiter` | 5.10.2 | – | test-only | – | EPL-2.0 |
| `org.openjfx:javafx-maven-plugin` | 0.0.8 | 0.0.8 | – | – | – |
| transitif: `jackson-databind`, `okhttp`, `kotlin-stdlib` 1.9.0 | lewat anthropic-java | jackson 2.23.1, okhttp 5.5.1 | ikut SDK | Tidak ada untuk versi yang ter-resolve | Apache-2.0 |

## Temuan

| # | Severity | Temuan | Bukti | Rekomendasi |
|---|---|---|---|---|
| D-1 | Low | **JavaFX tertinggal 15 patch di jalur 17.** Patch JavaFX berisi perbaikan keamanan WebKit/media dan bug rendering. Aplikasi tidak memakai WebView, jadi paparannya kecil. | `pom.xml:20,25` | Naikkan ke 17.0.21 (drop-in). Pertimbangkan jalur 21 LTS setelah lomba. |
| D-2 | Low | **sqlite-jdbc 3.42.0.0 sudah ~3 tahun.** Belum ada CVE untuk versi ini. Versi baru membawa engine SQLite dengan perbaikan bug. | `pom.xml` | Naikkan ke 3.55.0.0 lalu jalankan test (setelah test DAO ditambahkan). |
| D-3 | Low | **anthropic-java 3.19.0 → 3.24.0.** Kode memakai API beta (`fallbacksDefault`, `BetaOutputConfig.Effort`), dan nama beta bisa berubah antar versi. | `AgentOrchestrator.java:126-135` | Naikkan versinya dan jalankan `AgentOrchestratorTest` (10 test). |
| D-4 | Low | **Jackson diimpor langsung tapi tidak dideklarasikan.** `PlanExecutor` dan `PinnacleTools` mengimpor `com.fasterxml.jackson.*`, dan `module-info.java` tidak mendeklarasikan `requires`. Saat ini aman karena build rilis berjalan di classpath. Kalau SDK mengganti library JSON, build akan rusak. | `module-info.java`, `PlanExecutor.java` (import) | Deklarasikan `jackson-databind` secara eksplisit di `pom.xml`, versinya mengikuti SDK. |
| D-5 | Low | **Dependabot security updates mati.** Tidak ada `.github/dependabot.yml`. | Pengaturan repo (`gh api`) | Aktifkan Dependabot untuk `maven` dan `github-actions` (mingguan). |
| D-6 | Info | **jBCrypt tidak dirawat.** Algoritmanya sendiri masih aman. | – | Opsional: `at.favre.lib:bcrypt` atau Spring Security Crypto. Prioritas rendah. |
| D-7 | Low | **Action CI dipin ke tag**, belum ke SHA. | `.github/workflows/release.yml:20-66` | Lihat security L-6. |

## Lisensi
Tidak ada lisensi copyleft kuat yang bermasalah. JavaFX memakai GPL+CPE yang aman untuk distribusi. **Repo ini sendiri tidak punya file LICENSE** (lihat documentation D-1).

## Rekomendasi (satu PR)
Naikkan JavaFX ke 17.0.21, sqlite-jdbc ke 3.55.0.0, anthropic-java ke 3.24.0. Deklarasikan jackson. Tambahkan `dependabot.yml`. Verifikasi dengan `mvn test` dan build portable.
