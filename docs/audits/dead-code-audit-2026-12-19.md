# Dead Code & Unused Surface Audit — 2026-12-19

[Audit Index](README.md)

Commit: `50fbcbb` · Modul 25

Metode: setiap nama file aset dicari di semua `.java`/`.fxml`/`.css`, lalu referensi kelas dan method diperiksa dengan `grep`. Tidak ada alat analisis statis (jdeps/PMD) yang dijalankan.

## Temuan

| # | Severity | Item | Lokasi | Ukuran | Bukti tidak dipakai | Aksi |
|---|---|---|---|---|---|---|
| DC-1 | Low | **18 dari 19 gambar** di `images/` tidak direferensikan. Ikut terbawa ke JAR dan paket rilis. | `src/main/resources/com/rplbo/ukdw/images/` (add, home, logout, to-do-list, exit, search, `logoPinnacle(2).png` 188K, application, check-outline, circle, next-button, user, check-green, img1.jpg 72K, close, time-green/red/yellow) | ~496 KB | 0 referensi per nama file | Hapus. Satu-satunya ikon yang dipakai adalah `/icons/app_logo.png`. |
| DC-2 | Low | `editkategori.fxml` + `EditKategoriController` | `resources/.../editkategori.fxml`, `controller/EditKategoriController.java` | 1 FXML + 1 kelas | Tidak ada pemuat FXML yang merujuk `editkategori`. Edit proyek memakai `FormKategoriController` | Hapus keduanya. |
| DC-3 | Low | `styles.css` di folder Java (158 baris) | `src/main/java/com/rplbo/ukdw/todolistfix/css/styles.css` | 158 baris | Bukan resource Maven (tidak ada di classpath). Stylesheet yang dipakai adalah `resources/com/rplbo/ukdw/css/styles.css` (910 baris) | Hapus. |
| DC-4 | Low | `build.bat` | `To-DoListFix/build.bat` | – | Digantikan `packaging/build-windows.ps1`. Isinya nama lama dan path hard-coded | Hapus. |
| DC-5 | Low | Method DAO tanpa filter pengguna | `TaskDAOManager.deleteTask(int)`, `getAllTasks()`; `KategoriDAOManager.getAllKategori()`, `getKategoriById()` | 4 method | 0 pemanggil | Hapus. Ini juga menutup security L-3. |

## Dampak
Paket rilis lebih kecil sekitar 0,5 MB. Developer dan juri yang membaca kode tidak tersesat ke file yang tidak berlaku. Risikonya rendah: semua item terbukti tanpa referensi. Setelah dihapus, verifikasi dengan `mvn test` + `mvn javafx:run` dan buka setiap layar sekali.
