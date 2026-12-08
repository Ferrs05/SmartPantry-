# Handoff SmartPantry

Untuk rancangan awal dan alasan perubahan, baca [Rancangan dan status implementasi SmartPantry](RANCANGAN_SMARTPANTRY.md).

> **Catatan 1 Desember 2026:** bagian "Yang sedang dikerjakan" di bawah menggambarkan versi 713 resep dengan ambang 80%. Versi itu sudah diganti; lihat bagian "Penyelarasan dengan Laporan Tahap 1" di akhir dokumen.

## Yang sedang dikerjakan

SmartPantry adalah aplikasi Android untuk mendeteksi bahan dari foto dan mencari resep secara offline. Fokus perubahan terbaru adalah memperketat rekomendasi dan menyaring koleksi resep agar sesuai dengan 18 kelas model YOLO11n v2.

- Resep tampil jika minimal 80% jenis bahan yang terpetakan pada resep tersedia. Empat dari lima jenis lolos, tiga dari lima tidak.
- Semua kelas ikut dihitung, termasuk bawang merah, bawang putih, cabai, dan daun bawang. Tombol filter kelengkapan mensyaratkan semua bahan terpetakan tersedia.
- Garam, air, minyak, santan, dan bumbu dasar lain dalam daftar pengecualian boleh ada di resep. Bumbu di luar 18 kelas tidak masuk hitungan.
- Penyaringan menyisakan **713 dari 9.272 resep**. Sebanyak **251 resep** memiliki foto contoh hidangan. ID resep yang lolos tetap dipakai untuk pencocokan foto.
- Room memakai nama basis data lokal baru, `resep-scan18-v1.db`, agar aplikasi mengambil aset tersaring saat dibuka setelah pembaruan.

## Titik masuk kode dan data

| Bagian | Lokasi |
|---|---|
| Ambang 80% dan urutan rekomendasi | [Models.kt](domain/src/main/kotlin/id/smartpantry/domain/Models.kt) |
| Pencarian kandidat dan pembukaan SQLite | [Recipes.kt](data/src/main/kotlin/id/smartpantry/data/Recipes.kt) |
| Pilihan bahan dari deteksi atau input manual | [PantryViewModel.kt](app/src/main/java/id/smartpantry/app/presentation/PantryViewModel.kt) |
| Filter dan keterangan kecocokan di layar | [PantryApp.kt](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt) |
| Aturan penyaringan resep | [filter_scan18_recipes.py](tools/filter_scan18_recipes.py) |
| Alasan resep keluar dari koleksi | [recipe-scan18-audit.csv](test-evidence/recipe-scan18-audit.csv) |
| Sumber dan jumlah resep | [recipe_provenance.json](app/src/main/assets/recipe_provenance.json) |
| Sumber serta lisensi foto | [PHOTO_SOURCES.md](PHOTO_SOURCES.md) |

Resep berasal dari [Indonesian Food Recipes di Kaggle](https://www.kaggle.com/datasets/canggih/indonesian-food-recipes). Model, SQLite, dan foto tersedia di aset aplikasi. Penyaringan memakai daftar kata dan menyingkirkan istilah yang tidak dikenali, termasuk kemungkinan singkatan atau catatan masak pada resep yang sebenarnya valid. Baca kolom `unrecognized_tokens` sebelum memutuskan apakah satu resep perlu dipulihkan.

## Cara melanjutkan

1. Ikuti [SETUP.md](SETUP.md). Buka root proyek di Android Studio dengan Gradle JDK 21 dan SDK Platform 36.
2. Jalankan konfigurasi `app` pada emulator. Coba **Pilih bahan** untuk memeriksa rekomendasi tanpa kamera.
3. Periksa batas 80% dengan bahan yang diketahui, lalu ulangi melalui kamera atau galeri. Periksa resep dengan empat dari lima bahan terpetakan dan bandingkan dengan tiga dari lima.
4. Sebelum menjalankan ulang skrip filter, siapkan masukan berupa database penuh beserta indeks foto dan catatan asal data. Versi database sebelum penyaringan tersedia pada commit `db6adb4`. Skrip memakai salinan di `photo-revision-backup/recipe-before-scan18/` sebagai masukan setelah salinan itu ada. Jangan jadikan database 713 resep sebagai data awal bila ingin mengaudit ulang 9.272 resep.

Build debug untuk versi tersaring sudah berhasil. Pemasangan terakhir ke emulator belum berhasil karena perangkat tidak terhubung. Pengujian otomatis versi ini belum dijalankan.

## Penyelarasan dengan Laporan Tahap 1 (1 Desember 2026)

Implementasi disesuaikan dengan rancangan Laporan Tahap 1 revisi 3. Laporan itu sendiri tidak diubah.

- **Pesan gagal (Tabel 2.3, KF-08).** "Bahan tidak dikenali" kini disertai tombol **Foto ulang** dan **Tambah manual**. Izin kamera yang ditolak memunculkan dialog dengan tombol **Pilih dari Galeri** dan **Buka pengaturan**. Format selain JPEG/PNG memunculkan "Format foto belum didukung, gunakan JPEG atau PNG". Model yang gagal dimuat memunculkan saran pasang ulang aplikasi. Resep yang tidak cocok memunculkan tombol **Tambah bahan**. Pesan tidak lagi menyertakan teks error sistem berbahasa Inggris. Teks pesan ada di `Messages` (PantryViewModel.kt).
- **KF-05/KF-06.** Kartu resep menulis "x dari y bahan tersedia". Urutan mengikuti M6 (skor, cocok, love) tanpa prioritas resep berfoto. Di detail resep, bahan tersedia ditandai ✓ hijau, bahan yang belum dimiliki ✕ merah, dan bumbu di luar 18 kelas ○ "cek sendiri". Status baris bahan dihitung dari kamus sinonim (`Ingredients.idsInLine`).
- **Media.** Ada 18 ikon garis `ic_bahan_<nama>.xml` (24×24 dp), dipakai pada chip bahan, lembar **Tambah** berisi 18 ikon, dan resep tanpa foto. Warna aksi utama dan kotak deteksi memakai biru #4A6FA5.
- **Foto resep.** Ada 18 foto Commons baru, total 83 foto. Resep tanpa foto menampilkan ikon bahan utama.
- **Model (M3/M4).** Model diekspor ulang ke NHWC [1,512,512,3] dengan keluaran kotak ternormalisasi 0..1. Decoder kini mengalikan ×512 sesuai M4; sebelumnya kotak deteksi salah posisi. Interpreter memakai 4 thread CPU dan model dimuat saat aplikasi dibuka. Model masih **v2**, ditandai di `android_config.json` (`model_version`, `model_status`). Perbandingan int8 ada di `Hasil Proyek/model_v2_nhwc_int8_2026-12-01/`; int8 tidak dipakai karena turun sekitar 25%.
- **B-1/B-3 (diputuskan 1 Desember 2026).** Ambang 80% dihapus, sehingga rekomendasi kembali ke M6 laporan (minimal satu bahan cocok, diurutkan dari skor tertinggi). Database dibangun ulang sesuai subbab 4.2: 7.415 resep setelah 1.857 judul ganda dibuang. Resep berfoto sekarang 2.051. Aturan foto diberi penjaga judul (nasi, mie, bubur, teriyaki, dan sejenisnya) agar foto tidak salah pasang.
- **Tata letak hasil deteksi.** Tinggi foto dibatasi 340 dp agar pesan "Bahan tidak dikenali" dan tombolnya langsung terlihat. Tombol **Tambah** yang dobel disembunyikan dalam kondisi itu.
- **Tema gelap.** Latar dan outline netral; warna status hijau, merah, dan abu menyesuaikan tema.

Bukti: 21 unit test domain lulus, 11 tes instrumentasi lulus di emulator API 37, dan lint 0 error (13 warning lama). Pengecekan manual di emulator: Foto ulang (kamera dan galeri), Tambah manual, Buka pengaturan, daftar 6.175 resep, dan tema gelap.

## Versi 0.5.0: mode jelajah, pengaturan, dan layar pembuka (1 Desember 2026)

- **Dua mode yang terpisah.** *Cari dari bahan* (foto, galeri, atau pilih bahan) menyimpan bahan pilihan di `PantryState` dan menampilkan ketersediaan bahan. *Jelajah* (tab Resep, ubin "Mulai dari bahan", "Coba masak ini") memakai `BrowseState` tanpa tanda tersedia/belum dimiliki. Sebelumnya ubin kategori di beranda memilih bahan secara diam-diam, sehingga tampak seolah pengguna punya ayam.
- **Data bahan pilihan** hanya ada di memori ViewModel. Foto baru selalu mengganti daftar sebelumnya, dan semuanya hilang saat proses aplikasi berakhir. Yang disimpan ke penyimpanan hanya tema dan bahasa (SharedPreferences `smartpantry_settings`).
- **Navigasi bawah:** Beranda, Resep (koleksi 7.415 resep dengan pencarian, kategori, filter bahan, dan urutan terpopuler atau A–Z), dan Pengaturan (tema Ikuti sistem/Terang/Gelap, bahasa Indonesia/English, info aplikasi, kredit foto).
- **Beranda:** tombol tanpa panah, carousel 18 bahan (foto bahan mentah Commons, `tools/prepare_ingredient_photos.py`) yang bergeser otomatis setiap ±3 detik, kartu Koleksi resep, dan 2 resep acak berfoto pada "Coba masak ini". Kredit foto dipindah ke Pengaturan.
- **Layar pembuka:** logo SmartPantry 160 dp di tengah, selaras dengan splash sistem Android 12+ yang juga mengikuti tema aplikasi (`UiModeManager.setApplicationNightMode`).
- **Bahasa:** semua teks UI ada di `Strings.kt`. Isi resep tetap berbahasa Indonesia.
- Bukti: 21 unit test, 13 tes instrumentasi (termasuk "scan ayam lalu telur hanya menyisakan telur" dan "menjelajah tidak mengubah bahan pilihan"), lint 0 error. APK release 0.5.0 berukuran 59,1 MB.

## Deteksi banyak bahan: pindai detail dan gabung foto (8 Desember 2026)

Foto yang berisi banyak bahan kecil (misalnya foto flat-lay) hanya menghasilkan satu atau dua chip. Penyebab utamanya ada di data latih: hampir setiap foto berisi satu bahan dari dekat. Prapemrosesan aplikasi sudah sama dengan Ultralytics. Perubahan di aplikasi ini hanya mengurangi gejalanya. Perbaikan sebenarnya adalah melatih ulang model dengan foto berisi banyak bahan.

- **Pindai lebih detail** (layar hasil). Foto dipindai utuh, lalu dipotong 2×2 bagian yang bertumpuk 20% (foto lebar 3×2, foto tinggi 2×3). Kotak dari semua pindaian digabung di `mergePasses`. Kotak sekelas dianggap sama bila IoU > 0,7, atau bila kotak dari pindaian lain sebagian besar berada di dalamnya (IoS > 0,6). Proses ini butuh 5–7 kali inferensi, jadi hanya jalan saat tombol ditekan. Kode ada di [Tiling.kt](domain/src/main/kotlin/id/smartpantry/domain/Tiling.kt) dan `LiteRtIngredientDetector.scan`. Bahan baru ditambahkan ke pilihan, dan bahan yang sudah dipilih tetap ada.
- **Tambah dari foto lain** (layar hasil, pilihan Kamera atau Galeri). Bahan dari foto berikutnya digabung dengan pilihan yang ada (`processPhoto(append=true)`), sehingga dapur bisa difoto per bagian. Foto biasa dan **Foto ulang** tetap mengganti daftar bahan.
- **Data sintetis untuk latih ulang.** [synthesize_multi_ingredient.py](tools/training/synthesize_multi_ingredient.py) menempelkan 4–12 potongan bahan dari dataset ke foto latar meja atau dapur kosong, lalu membuat label YOLO. Hasilnya hanya untuk split train. Ukur model dengan foto nyata berisi banyak bahan.
- **Hasil uji pada foto nyata (emulator, model v5).** Foto yang dipakai adalah satu foto flat-lay 728 × 370 berisi sekitar 30 barang.
  - Pindai biasa: sekitar 1,3 detik. Telur dan tomat terdeteksi benar, dan jahe salah terbaca bawang putih.
  - Pindai detail: sekitar 9 detik (7 kali inferensi). Menambah 5 jenis bahan, tetapi semuanya salah: cabai hijau terbaca daun bawang, jahe terbaca wortel, jamur terbaca kentang atau telur, selada terbaca kol, dan botol minyak terbaca cabai.
  - Ayam dadu, bawang putih, cabai merah, dan jagung pipil tidak terdeteksi oleh keduanya.

  Pada foto ini, pindai detail tidak menemukan bahan benar yang baru. Fiturnya bekerja sesuai rancangan, tetapi model v5 memang belum mengenal tampilan bahan seperti itu. Teks petunjuk di layar karena itu meminta pengguna memeriksa ulang hasilnya. Pindai detail belum diuji pada foto yang bahannya mirip data latih tetapi berukuran kecil.
- **Pengaturan.** Nama model dibaca dari `android_config.json` (`architecture` + `model_version`), jadi sekarang tampil "YOLO11l v5" dan tidak tertinggal lagi saat model diganti. Nilai bawaan `Letterbox` dan `YoloDecoder` disesuaikan menjadi 640.
- Bukti: 30 unit test domain lulus (9 baru). 17 tes instrumentasi lulus di emulator API 37, termasuk tes baru untuk pindai detail dengan model asli, gabung foto lewat kamera emulator, dan penggabungan bahan di ViewModel. Lint 0 error, tanpa warning baru. Script sintetis diuji pada dataset tiruan: 37 label valid dan kotaknya pas. Catatan: tes UI gagal dengan pesan "No compose hierarchies found" jika layar emulator masih terkunci, jadi jalankan dulu `adb shell wm dismiss-keyguard`.
