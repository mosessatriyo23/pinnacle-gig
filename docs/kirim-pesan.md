# Mengirim pesan ke klien

Agen hanya menulis pesannya. Kamu yang memeriksa, mengedit, dan menentukan kapan pesan itu terkirim.

## Alurnya

1. Jalankan agen, lalu buka **Tinjau rencana**.
2. Di kartu **Email ke klien**, pilih **Edit pesan**. Ubah subjek dan isinya, lalu isi **Email penerima**, **Nomor WhatsApp penerima**, atau keduanya. Kedua kolom itu boleh kosong.
3. Periksa kartunya. Yang tampil di sana persis yang akan diterima klien.
4. Klik **Jalankan** dan masukkan PIN.

| Yang diisi | Yang terjadi setelah PIN |
|---|---|
| Email penerima, dan Gmail sudah terhubung | Email langsung terkirim dari akun Gmail-mu. Salinannya disimpan di folder `output`. |
| Email penerima kosong | Email **belum terkirim**. Pesannya disimpan sebagai draf di folder `output`, dan kartunya bertanda **DRAF**. |
| Tombol **Buka di WhatsApp** | WhatsApp terbuka dengan pesan yang sudah terisi. Kamu sendiri yang menekan kirim. |

- Email yang sudah terkirim tidak bisa ditarik, juga tidak lewat **Batalkan**.
- Bila pengiriman gagal, tekan **Coba kirim lagi**. Bila tertulis "Belum pasti terkirim", periksa dulu folder Terkirim di Gmail supaya klien tidak menerima dua kali.
- File penawaran tidak ikut terlampir.
- Agen tidak bisa mengisi alamat penerima, dan alamat itu tidak dikirim ke Claude.

## Tanpa menjalankan agen

1. Buka **Proyek**, lalu klik dua kali proyeknya.
2. Di kartu **Klien**, klik **Ubah kontak** dan simpan email atau nomor WhatsApp-nya. Cukup sekali per proyek.
3. Klik **Tulis pesan**, tulis isinya, lalu pilih **Kirim email** (memakai PIN) atau **Buka di WhatsApp**.

Bila email gagal terkirim, tulisanmu tetap ada di dialognya. **Buat penawaran** di kartu yang sama mengisi klien dan fee dari proyek, dan juga memakai PIN.

## Menghubungkan Gmail (sekali saja)

Kamu membuat kunci milikmu sendiri di Google Cloud. Langkah ini memakai mode **Personal**: kuncinya hanya berlaku untuk akun Google yang membuatnya, tanpa verifikasi aplikasi dan tanpa masa berlaku 7 hari ([penjelasan Google](https://support.google.com/cloud/answer/15544987#personal-mode-onboarding)).

1. Di aplikasi, buka **Pengaturan**, tab **Email**, lalu **Hubungkan Gmail**.
2. Klik **Buat kunci**. Masuk ke Google dengan akun Gmail yang akan mengirim email.
3. Pilih jenis aplikasi **Desktop app**, setujui ketentuannya, lalu klik **Continue**.
4. Klik **Download JSON**. Google hanya menampilkan kuncinya sekali, jadi simpan file itu di tempat aman dan jangan dibagikan.
5. Kembali ke aplikasi, klik **Aktifkan Gmail API**, pastikan proyeknya sama, lalu klik **Enable**.
6. Klik **Ambil dari file JSON** dan pilih file tadi.
7. Klik **Masuk dengan Google**, lalu beri izin mengirim email di browser.

Yang perlu diketahui:

- Untuk akun kantor atau sekolah, admin bisa membatasi izin ini.
- Bila password Google diganti, izinnya dicabut otomatis. Hubungkan lagi lewat **Ubah koneksi**.
- Gmail pribadi dibatasi sekitar 500 email per hari ([batas Google](https://support.google.com/mail/answer/22839)).
- **Putuskan Gmail** menghapus izin dari komputer ini dan mencabutnya di Google.

## Kenapa WhatsApp tidak otomatis

WhatsApp melarang aplikasi tidak resmi dan pesan otomatis, dan nomormu bisa diblokir ([aturan WhatsApp](https://faq.whatsapp.com/5957850900902049)). Karena itu aplikasi ini hanya memakai [tautan resmi klik untuk chat](https://faq.whatsapp.com/5913398998672934).
