# Stack Brief — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 01.5

Catatan khusus vendor yang dipakai modul lain. Fakta "live" diambil pada 2026-12-19.

## SQLite + `org.xerial:sqlite-jdbc`
- **FK bersifat per koneksi.** `PRAGMA foreign_keys` default-nya OFF di setiap koneksi baru. Ini terverifikasi pada 3.42.0.0: koneksi baru melaporkan `foreign_keys = 0`, dan setelah proyek dihapus, `task.kategori_id` tetap berisi id lama. Supaya FK selalu aktif, set lewat `SQLiteConfig.enforceForeignKeys(true)` atau URL `jdbc:sqlite:...?foreign_keys=on` di setiap `getConnection()`.
- Satu file database hanya boleh punya satu penulis pada satu waktu. Kalau dua proses aplikasi berjalan bersamaan, salah satunya bisa mendapat `SQLITE_BUSY`. Relevan karena menutup jendela utama tidak menghentikan proses (lihat UX §1).
- Versi terbaru di Maven Central adalah 3.55.0.0. Proyek ini masih memakai 3.42.0.0.

## JavaFX 17
- Stage `UNDECORATED` tidak punya tombol minimize/maximize bawaan. Semua kontrol jendela harus dibuat sendiri.
- `Platform.setImplicitExit(false)` + `setOnCloseRequest(hide)` berarti JVM tetap hidup setelah jendela terakhir disembunyikan.
- `Button` memicu `onAction` saat ditekan dengan keyboard (Enter/Space), tapi **tidak** memicu `onMouseClicked`. Kontrol yang hanya punya `onMouseClicked` tidak bisa dipakai lewat keyboard.
- Patch terbaru di jalur 17 adalah 17.0.21, sedangkan proyek memakai 17.0.6. Jalur yang lebih baru (21.x, 25.x) juga tersedia di Maven Central.

## Java Preferences (Windows)
- `Preferences.userRoot().node("todoApp")` disimpan di registry `HKCU\Software\JavaSoft\Prefs\todoApp`. Nilainya bisa dibaca dan diubah oleh siapa pun yang memakai akun Windows yang sama.

## jpackage
- Aplikasi dijalankan lewat classpath (`--main-jar`, `--main-class ...Launcher`), jadi batasan `module-info.java` tidak berlaku di build rilis.
- Paket belum ditandatangani (tanpa code signing), sehingga Windows SmartScreen akan memperingatkan saat `.exe` atau isi zip pertama kali dijalankan dari unduhan.

## Anthropic API (sumber: skill `claude-api`, cache 2026-11-03)
- `claude-opus-5-5`: $4 / $20 per juta token input/output; cache read $0.20. Alternatif: Sonnet 5.5 ($2 / $10), Haiku 5.5 ($0.10 / $0.50).
- Opus 5.5: thinking tidak bisa dimatikan; `effort` default `medium`; `tool_choice` `any`/`tool` ditolak (aplikasi memakai `auto`, sudah aman).
- `fallbacks: "default"` + beta `server-side-fallback-2026-07-01` adalah pola yang direkomendasikan untuk Opus 5.5, dan aplikasi sudah memakainya.
- Prompt caching **tidak otomatis**. Caching perlu `cache_control`, baik top-level (auto-caching) maupun per breakpoint. Verifikasi lewat `usage.cache_read_input_tokens`.
- Parameter body seperti `speed: "fast"` (tarif 2×) dan server tools (web search, code execution) menambah biaya. Ini relevan untuk proxy yang meneruskan body apa adanya.

## Cloudflare Workers
- Worker meneruskan respons upstream apa adanya, termasuk streaming.
- Rate limiting dan batas ukuran body tidak otomatis ada. Keduanya harus ditambahkan sendiri (misalnya dengan binding Rate Limiting). *Batas paket gratis tidak dicek ulang hari ini (may be stale).*
