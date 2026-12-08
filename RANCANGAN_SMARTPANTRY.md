# Rancangan dan status implementasi SmartPantry

Dokumen ini menjadi rujukan rancangan SmartPantry. Dasarnya adalah **Laporan Usulan SmartPantry Pertemuan 7**. Bukti implementasinya berasal dari kode, konfigurasi, dan aset proyek lokal. Kolom implementasi diperbarui 8 Desember 2026 untuk versi 0.5.0 dengan model YOLO11l v5. Versi awal dokumen ini merujuk commit `088d0ae`. Gunakan laporan usulan untuk menjelaskan tujuan dan keputusan awal. Saat menjelaskan fitur yang sudah berjalan, cek versi lokal dan catat setiap keputusan yang berubah.

## Tujuan proyek

Kami membuat prototipe Android untuk membantu pengguna mencari resep masakan Indonesia dari bahan yang tersedia di rumah. Pengguna mengambil atau memilih foto, memeriksa hasil deteksi, lalu menambah atau menghapus bahan sebelum mencari resep. Aplikasi menampilkan kecocokan bahan, bahan yang belum tersedia dalam daftar pilihan, dan langkah memasak. Deteksi dan pencarian berjalan di perangkat.

## Perubahan rancangan rekomendasi

| Tahap | Bahan yang dihitung | Ambang |
|---|---|---:|
| Usulan pertemuan 7 | Jenis bahan nonbumbu pada resep. Garam, gula, minyak, air, dan merica diasumsikan tersedia. | 60% |
| Versi yang dibawakan saat progress report | Bahan utama dihitung. Bawang merah, bawang putih, cabai, dan daun bawang secara tetap dimasukkan sebagai bahan sekunder. | 60% |
| Versi 713 resep (sebelum 1 Desember 2026) | Semua jenis bahan resep yang terpetakan ke 18 kelas ikut dihitung, termasuk bawang dan cabai. Bumbu dasar yang diizinkan di luar kelas model tetap boleh ada dalam resep. | 80% |
| Implementasi lokal saat ini (M6 Laporan Tahap 1) | Semua jenis bahan resep yang terpetakan ke 18 kelas ikut dihitung. Resep tampil jika minimal satu bahan cocok. | Tanpa ambang |

Usulan memang membedakan bahan nonbumbu dari bumbu dasar. Pembagian per kelas pada versi progress report menerapkan pembedaan itu dengan aturan tetap. Akibatnya, bawang atau cabai selalu dikeluarkan dari skor meskipun perannya penting pada resep tertentu. Aturan tersebut sudah dilepas pada versi lokal.

Skor membagi jumlah jenis bahan resep terpetakan yang tersedia dengan jumlah seluruh jenis bahan terpetakan pada resep. Urutannya: skor menurun, lalu jumlah cocok menurun, lalu love menurun. Ambang 80% sudah dihapus pada 1 Desember 2026 agar sesuai M6. Filter kelengkapan hanya menampilkan resep yang seluruh bahan terpetakannya tersedia. Takaran dan bumbu di luar kelas model tetap harus diperiksa pada detail resep. [Logika rekomendasi](domain/src/main/kotlin/id/smartpantry/domain/Models.kt) · [Filter dan detail resep](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt)

Perubahan cakupan bahan adalah revisi terhadap usulan. Bukti yang tersedia belum menunjukkan apakah perubahan ini meningkatkan kualitas rekomendasi dibanding aturan 60%.

## Penyelarasan model dan aplikasi

| Bagian | Rancangan awal | Implementasi dan batas verifikasi |
|---|---|---|
| Model dan kelas | YOLO11n dengan target awal 12–14 kelas. Thesis 101, Vegetables, dan pengambilan foto sendiri dipertimbangkan. | APK memuat YOLO11l v5 dengan 18 kelas (ekspor 5 Desember 2026). Rincian dataset v5 belum tercatat di repository ini. Manifest v2 mencatat Ingridients v2, Bahan Makanan Rumah Tangga v10, dan Vegetables v1. Pengambilan foto sendiri tetap tercatat sebagai rencana selama belum ada bukti penggunaannya. Dataset hampir selalu berisi satu bahan per foto, sehingga foto dengan banyak bahan kecil sering hanya terdeteksi sebagian. |
| Pelatihan dan evaluasi | Pembagian 70/20/10 berdasarkan sesi, dengan setelan awal freeze 10, 300 epoch dan patience 20. | Laporkan split dan setelan aktual dari artefak eksperimen masing-masing versi. Angka rencana awal tidak boleh dipakai sebagai hasil. Status pemasangan model di Android dan hasil eksperimen v3 perlu dicatat terpisah. |
| Input dan pascaproses | Resolusi 640 × 640, padding hitam, confidence 0,5. | Resolusi 640 × 640 (NCHW), letterbox dengan nilai padding 114, confidence 0,25, dan NMS per kelas pada IoU 0,7. Pindai detail opsional memindai ulang foto per bagian yang bertumpuk 20% lalu menggabungkan hasilnya. |
| Format dan perangkat | Target TFLite INT8 dengan evaluasi penurunan mAP maksimal 5%, NNAPI bila tersedia, dan CPU empat thread sebagai cadangan. | Aplikasi memakai LiteRT dengan model FLOAT32 dan CPU empat thread. INT8 v2 diuji dan tidak dipakai karena turun sekitar 25%. NNAPI belum dipakai. |
| Data resep | Room memuat resep dari recipes.json. | Room memuat aset SQLite. Sumber resep adalah Indonesian Food Recipes dari Kaggle. Sesuai subbab 4.2 laporan, 1.857 judul ganda dibuang, sehingga tersisa 7.415 resep. Sebanyak 2.051 resep memiliki foto contoh hidangan. |
| Kamera dan koreksi | Foto dari kamera disambungkan ke deteksi. Pengguna dapat mengoreksi hasil sebelum pencarian. | Kamera dan galeri tersedia. Pengguna dapat mengoreksi hasil, memilih bahan manual, atau menggabungkan bahan dari beberapa foto. Beberapa deteksi kelas yang sama dihitung sebagai satu jenis. |

Penyaringan resep memakai kamus bahan. Istilah, singkatan, atau catatan masak yang tidak dikenali dapat membuat resep yang sebenarnya valid ikut tersisih. Gunakan audit per resep jika ingin memeriksa alasan sebuah resep keluar. [Konfigurasi model](app/src/main/assets/android_config.json) · [Asal data resep](app/src/main/assets/recipe_provenance.json) · [Audit penyaringan](test-evidence/recipe-scan18-audit.csv)

## Status dan penggunaan dokumen

Versi 0.5.0 dengan model v5 lulus unit test dan tes instrumentasi di emulator API 37 (8 Desember 2026). Uji pada ponsel fisik, akurasi deteksi pada foto nyata, pengukuran kualitas rekomendasi, serta penerimaan pengguna memerlukan bukti tersendiri.

Saat menyusun laporan atau slide, cek bagian yang berubah di dokumen ini dan rujuk kode atau aset terkait. Jika tim mengubah keputusan rancangan, catat alasan, status persetujuan, dan bukti sebelum menyebutnya sebagai hasil. Usulan pertemuan 7 menjadi catatan rancangan awal. Dokumen ini mencatat perkembangannya, termasuk perubahan yang sudah masuk kode. [Status implementasi](HANDOFF.md) · [Catatan penyelarasan slide](FIX_THIS.md)

## Perkembangan antarmuka dan alur pengguna

Usulan awal menetapkan preview kamera, pengambilan foto, koreksi bahan, dan rekomendasi di Compose. Implementasi menambah jalur galeri, pemilihan manual tanpa foto, pencarian, filter, dan detail resep.

| Layar | Implementasi lokal |
|---|---|
| Beranda | **Foto Bahan**, **Pilih dari Galeri**, dan **Pilih bahan** menjadi tiga jalur masuk. **Mulai dari bahan** berupa carousel 18 bahan yang membuka koleksi resep. Kartu Koleksi resep dan dua kartu **Coba masak ini** membuka mode jelajah. |
| Kamera dan galeri | CameraX menampilkan preview dan mengambil satu foto. Aplikasi meminta izin kamera saat dibuka dan membaca orientasi foto dari kamera atau EXIF galeri. |
| Hasil deteksi | Aplikasi menggambar kotak, nama bahan, dan confidence pada foto. Indikator **Mengenali bahan…** tampil selama inferensi. Pengguna dapat menghapus pilihan atau membuka **Tambah**. Saat deteksi kosong, tersedia **Foto ulang** dan **Tambah manual**. **Pindai lebih detail** memindai ulang foto per bagian, dan **Tambah dari foto lain** menggabungkan bahan dari foto berikutnya. |
| Daftar resep | Pengguna mencari judul, memilih kategori, atau memakai **Filter resep**. Opsi **Semua bahan terpetakan tersedia** menaikkan ambang menjadi 100%. Kartu menunjukkan jumlah jenis bahan yang cocok. Aplikasi memberi pesan jika hasil kosong. |
| Detail resep | Pengguna melihat status bahan terpetakan, daftar lengkap beserta takaran, cara memasak, sumber resep, dan kredit foto jika ada. |

Tampilan berkembang dari layar dasar ke versi foto asli, lalu ke susunan yang lebih ringkas. Beranda sekarang memakai foto hidangan utama, tombol scan oranye, font Manrope, pintasan bahan dalam satu baris, dan dua resep pilihan. Foto pada kartu resep mengikuti pemetaan per resep. Resep tanpa foto tetap dapat dibuka. Tangkapan layar v0.3 dalam bukti lama berasal dari sebelum penyaringan ke 713 resep. [Layar Compose](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt) · [Tema](app/src/main/java/id/smartpantry/app/presentation/Theme.kt) · [Validasi UI v0.3](COMPACT_UI_VALIDATION.md)

## Arsitektur Android dan penggunaan perangkat

- Modul **app** menangani Compose, navigasi, CameraX, pemilih foto, dan ViewModel. ViewModel menyimpan pilihan bahan dan meneruskan permintaan deteksi serta rekomendasi.
- Modul **data** membaca SQLite melalui Room dan menjalankan inferensi LiteRT. Modul **domain** menangani kelas bahan, koordinat deteksi, dan pencocokan resep.
- Deteksi berjalan per foto dan menghitung jenis bahan yang berbeda. Berat atau jumlah potongan tidak diperkirakan. Model, SQLite, dan foto dibundel agar alur utama bekerja offline. Aplikasi meminta izin kamera. Tautan kredit bisa membuka browser.
- Aplikasi membundel 83 foto hidangan asli dalam format WebP. Foto dimuat saat diperlukan dengan ukuran baca berbeda untuk kartu dan detail. Cache bitmap dibatasi 8 MB. Batas tersebut berlaku untuk cache foto.
- Konfigurasi menetapkan minimum Android 8/API 26 dan compile/target SDK 36. Setup pengembangan memakai Gradle JDK 21. Build yang tercatat adalah APK debug. Kompatibilitas Android 8 dan kesiapan rilis publik masih perlu dibuktikan.

[Konfigurasi build](app/build.gradle.kts) · [Manifest](app/src/main/AndroidManifest.xml) · [Pemuatan foto](app/src/main/java/id/smartpantry/app/presentation/RecipePhotos.kt) · [Panduan setup](SETUP.md)

## Bukti pengujian dan pekerjaan yang tersisa

Pada 8 Desember 2026, versi 0.5.0 dengan model v5 lulus 30 unit test dan 17 tes instrumentasi di emulator API 37. Tes mencakup kamera, inferensi model asli, pindai detail, gabung foto, database 7.415 resep, alur UI, dan pesan gagal. Galeri belum diuji otomatis karena memakai pemilih foto sistem.

Uji pindai detail pada satu foto flat-lay (728 × 370) di emulator menunjukkan keterbatasan model. Pindai biasa butuh sekitar 1,3 detik, pindai detail sekitar 9 detik. Pindai biasa menemukan telur dan tomat dengan benar, tetapi juga salah membaca jahe sebagai bawang putih (0,40). Pindai detail menambah 5 jenis bahan lagi, dan semuanya salah: cabai hijau terbaca daun bawang, jahe terbaca wortel, jamur terbaca kentang (satu jamur juga terbaca telur), selada terbaca kol, dan botol minyak terbaca cabai. Ayam potong dadu, bawang putih, cabai merah, dan jagung pipil tetap tidak terdeteksi. Jadi fitur ini tidak bisa menggantikan latih ulang model dengan foto berisi banyak bahan.

Saat memperbarui laporan, catat versi aplikasi, versi model, jumlah resep, dan lingkungan uji. Gunakan screenshot dari build yang sama dengan versi yang sedang didemokan. Laporkan pengujian ponsel fisik, kualitas rekomendasi, dan uji pengguna setelah bukti masing-masing tersedia.
