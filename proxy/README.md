# Proxy Claude untuk juri

Juri tidak perlu membuat API key sendiri. Aplikasi mengirim permintaan ke proxy ini dengan **kode akses**. API key Anthropic asli hanya disimpan sebagai secret di server.

## Deploy (Cloudflare Workers, gratis)

```powershell
cd proxy
npx wrangler login
npx wrangler secret put ANTHROPIC_API_KEY   # tempel key Anthropic
npx wrangler secret put ACCESS_CODE         # buat kode acak, mis. pg-juri-7f3k9q
npx wrangler deploy
```

`wrangler deploy` mencetak URL, misalnya `https://pinnacle-gig-proxy.<akun>.workers.dev`.

Sebelum lomba, pasang **batas belanja bulanan** di Claude Console untuk workspace pemilik key. Batas belanja tetap jadi pengaman terakhir.

## Pengaman di proxy

- Kode akses wajib. Aplikasi mengirimnya sebagai `Authorization: Bearer <kode>`; `x-api-key` juga diterima.
- Body dibangun ulang hanya dari field yang dipakai aplikasi (`model`, `max_tokens`, `system`, `messages`, `tools`, `output_config.effort`, `fallbacks: "default"`, `tool_choice` auto/none, `stream`, `cache_control`). Field lain seperti `speed`, `mcp_servers`, atau tool bawaan server (web search, code execution) ditolak `400`.
- Header beta hanya `server-side-fallback-2026-07-01`.
- Model dibatasi `ALLOWED_MODELS`, `max_tokens` dipotong ke `MAX_TOKENS`, body maksimal `MAX_BODY_BYTES` (`413`).
- Rate limit 20 permintaan/menit per kode akses (`429`) lewat binding `RATE_LIMITER` di `wrangler.toml`.

Uji tanpa jaringan dan tanpa biaya:

```powershell
cd proxy
node --test
```

## Yang diberikan ke juri

Berikan URL dan kode akses lewat catatan pengiriman lomba. Jangan tulis di repo publik. Cara memasukkannya: buka **Agen AI**, klik **Pengaturan AI**, isi keduanya, klik **Tes koneksi**, lalu **Simpan**.

Tanpa membuka aplikasi, isinya juga bisa ditulis langsung di `%USERPROFILE%\PinnacleGig\config.properties`:

```properties
api.base_url=https://pinnacle-gig-proxy.<akun>.workers.dev
access_code=pg-juri-7f3k9q
```

atau lewat environment variable `PINNACLE_API_BASE_URL` dan `PINNACLE_ACCESS_CODE`.

Setelah lomba, cabut aksesnya dengan `npx wrangler secret put ACCESS_CODE` (isi kode baru) atau `npx wrangler delete`.
