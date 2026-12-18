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

Sebelum lomba, pasang **batas belanja bulanan** di Claude Console untuk workspace pemilik key. Proxy sudah membatasi model dan `max_tokens`, tetapi batas belanja tetap jadi pengaman terakhir.

## Yang diberikan ke juri

Berikan URL dan kode akses lewat catatan pengiriman lomba. Jangan tulis di repo publik. Ada dua cara memasukkannya.

**1. Isi file** `%USERPROFILE%\PinnacleGig\config.properties`:

```properties
api.base_url=https://pinnacle-gig-proxy.<akun>.workers.dev
access_code=pg-juri-7f3k9q
```

**2. Atau set environment variable** `PINNACLE_API_BASE_URL` dan `PINNACLE_ACCESS_CODE`.

Setelah lomba, cabut aksesnya dengan `npx wrangler secret put ACCESS_CODE` (isi kode baru) atau `npx wrangler delete`.
