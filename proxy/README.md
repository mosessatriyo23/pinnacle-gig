# Proxy Claude untuk juri

Juri tidak perlu membuat API key sendiri. Aplikasi mengirim permintaan ke proxy ini dengan **kode akses**. API key Anthropic asli hanya disimpan sebagai secret di server.

## Deploy (Cloudflare Workers, gratis)

```powershell
cd proxy
npx wrangler login
npx wrangler secret put ANTHROPIC_API_KEY   # tempel key Anthropic
npx wrangler secret put ACCESS_CODE         # buat kode acak, mis. pg-juri-7f3k9q
npx wrangler@latest deploy
```

`wrangler deploy` mencetak URL, misalnya `https://pinnacle-gig-proxy.<akun>.workers.dev`.

Sebelum lomba, pasang **batas belanja bulanan** di Claude Console untuk workspace pemilik key. Batas belanja tetap jadi pengaman terakhir.

## Pengaman di proxy

- Kode akses wajib. Aplikasi mengirimnya sebagai `Authorization: Bearer <kode>`; `x-api-key` juga diterima.
- Body dibangun ulang hanya dari field yang dipakai aplikasi (`model`, `max_tokens`, `system`, `messages`, `tools`, `output_config.effort`, `fallbacks: "default"`, `tool_choice` auto/none, `stream`, `cache_control`). Field lain seperti `speed`, `mcp_servers`, atau tool bawaan server (web search, code execution) ditolak `400`.
- Header beta hanya `server-side-fallback-2026-07-01`.
- Model dibatasi `ALLOWED_MODELS`, `max_tokens` dipotong ke `MAX_TOKENS`, body maksimal `MAX_BODY_BYTES` (`413`).
- Rate limit 20 permintaan/menit per kode akses (`429`) lewat binding `RATE_LIMITER` di `wrangler.toml`.
- Batas harian `DAILY_LIMIT` (300) permintaan per kode akses, berganti pukul 00.00 WIB (`429`). Satu run agen memakai paling banyak 10 permintaan, jadi 300 cukup untuk sekitar 30 run. Permintaan yang ditolak tidak mengurangi jatah.
- Kode salah: 10 kali dalam 10 menit dari satu IP, lalu IP itu terkunci (`429`) sampai 10 menit tersebut habis. Selama terkunci, kode yang benar ikut ditolak supaya tebakan yang tepat tidak ketahuan. Orang lain di balik IP yang sama (misalnya Wi-Fi kampus) ikut menunggu.
- IP dan kode akses tidak dicatat dan tidak disimpan apa adanya. Yang disimpan hanya HMAC-nya, dan data IP dihapus setelah kuncinya berakhir.
- Bila hitungan tidak bisa dibaca, permintaan ditolak (`503`) dan tidak diteruskan ke Claude.

### Tempat menyimpan hitungan

Jatah harian dan kode salah dihitung di **Durable Object** `Usage` (`index.js`). Alasannya, menurut dokumentasi Cloudflare per 28 Desember 2026:

| Pilihan | Cocok? | Alasan |
|---|---|---|
| [Rate Limiting binding](https://developers.cloudflare.com/workers/runtime-apis/bindings/rate-limit/) | Hanya untuk batas per menit | Periodenya cuma 10 atau 60 detik, hitungannya perkiraan dan terpisah di setiap lokasi |
| [Workers KV](https://developers.cloudflare.com/kv/concepts/how-kv-works/) | Tidak | Perubahan bisa baru terlihat setelah 60 detik di lokasi lain, tidak atomik, dan paket Free hanya 1.000 penulisan per hari |
| [D1](https://developers.cloudflare.com/d1/platform/pricing/) | Bisa | Perlu membuat database dan tabel dulu, padahal yang disimpan hanya satu angka per kode |
| [Durable Object](https://developers.cloudflare.com/durable-objects/platform/pricing/) | Ya | Satu objek per kode atau IP, hitungannya tepat di semua lokasi, dan dibuat otomatis saat deploy |

**Biaya:** Rp0 di paket Workers Free. Jatahnya 100.000 permintaan Durable Object dan 100.000 baris ditulis per hari. Setiap permintaan AI memakai dua permintaan Durable Object dan satu baris, jadi satu kode akses yang memakai seluruh jatah hariannya butuh 600 permintaan. Setiap kode salah memakai satu permintaan. Bila jatah Free habis, proxy menjawab `503` sampai pukul 07.00 WIB, tanpa tagihan. Biaya token Claude tetap terpisah, dan dibatasi oleh batas belanja di Claude Console.

**Saat deploy pertama setelah perubahan ini:** pakai Wrangler terbaru (`npx wrangler@latest deploy`), karena `[exports.Usage]` di `wrangler.toml` adalah format baru. Setelah itu `wrangler rollback` ke versi tanpa Durable Object [tidak bisa dilakukan](https://developers.cloudflare.com/durable-objects/reference/durable-objects-migrations/). Untuk kembali, deploy ulang kode lamanya.

Uji tanpa jaringan dan tanpa biaya:

```powershell
cd proxy
node --test
```

## Yang diberikan ke juri

### Koneksi bawaan di paket rilis

Paket dari halaman Releases bisa membawa alamat proxy dan satu kode akses, jadi juri cukup memasang aplikasi lalu menjalankan agen. Nilainya diambil dari secret GitHub Actions saat tag `v*` dibuat. Paket dari `main` dan PR tidak membawanya.

1. Buat kode baru khusus untuk paket rilis. Jangan pakai kode yang kamu pakai sendiri.
2. Tambahkan kode itu di proxy. Perintah ini mengganti seluruh isi secret, jadi tulis semua kode yang masih berlaku, dipisahkan koma:

   ```powershell
   npx wrangler secret put ACCESS_CODE
   ```

3. Simpan alamat dan kode barunya sebagai secret repo. Kedua perintah meminta nilainya, jadi tidak tersimpan di riwayat terminal:

   ```powershell
   gh secret set JURY_BASE_URL
   ```

   ```powershell
   gh secret set JURY_ACCESS_CODE
   ```

4. Buat tag `v*`. Bila secret-nya kosong, rilis tetap terbit tanpa koneksi bawaan dan GitHub Actions menampilkan peringatan. Bila kodenya ditolak proxy, rilis tidak terbit.

Job `koneksi-juri` di GitHub Actions memeriksa kode itu di setiap PR dan tag. Pemeriksaannya tidak memanggil Claude, jadi tidak berbiaya dan tidak mengurangi jatah harian.

**Batasnya.** Kode di dalam paket bisa dibaca siapa pun yang mengunduhnya, dan semua pengguna paket berbagi satu jatah harian. Karena itu batas belanja di Claude Console wajib dipasang sebelum rilis. Pertimbangkan juga menurunkan `DAILY_LIMIT` di `wrangler.toml`.

Bila jatah bersama habis atau kodenya dicabut, aplikasi menyarankan memakai API key sendiri. Pengaturan pengguna selalu didahulukan daripada koneksi bawaan.

### Mengisi sendiri

Bila paketnya tidak membawa koneksi bawaan, berikan URL dan kode akses lewat catatan pengiriman lomba. Jangan tulis di repo publik. Cara memasukkannya: buka **Agen AI**, klik **Pengaturan AI**, isi keduanya, klik **Tes koneksi**, lalu **Simpan**.

Tanpa membuka aplikasi, isinya juga bisa ditulis langsung di `%USERPROFILE%\PinnacleGig\config.properties`:

```properties
api.base_url=https://pinnacle-gig-proxy.<akun>.workers.dev
access_code=pg-juri-7f3k9q
```

atau lewat environment variable `PINNACLE_API_BASE_URL` dan `PINNACLE_ACCESS_CODE`.

Setelah lomba, cabut aksesnya dengan `npx wrangler secret put ACCESS_CODE` (isi kode baru, tanpa kode di paket rilis) atau `npx wrangler delete`.
