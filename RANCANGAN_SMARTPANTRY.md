# Rancangan dan status implementasi SmartPantry

Dokumen ini menjadi rujukan rancangan SmartPantry. Dasarnya adalah **Laporan Usulan SmartPantry Pertemuan 7**. Bukti implementasinya berasal dari kode, konfigurasi, dan aset proyek lokal pada commit `088d0ae`. Gunakan laporan usulan untuk menjelaskan tujuan dan keputusan awal. Saat menjelaskan fitur yang sudah berjalan, cek versi lokal dan catat setiap keputusan yang berubah.

## Tujuan proyek

Kami membuat prototipe Android untuk membantu pengguna mencari resep masakan Indonesia dari bahan yang tersedia di rumah. Pengguna mengambil atau memilih foto, memeriksa hasil deteksi, lalu menambah atau menghapus bahan sebelum mencari resep. Aplikasi menampilkan kecocokan bahan, bahan yang belum tersedia dalam daftar pilihan, dan langkah memasak. Deteksi dan pencarian berjalan di perangkat.

## Perubahan rancangan rekomendasi

| Tahap | Bahan yang dihitung | Ambang |
|---|---|---:|
| Usulan pertemuan 7 | Jenis bahan nonbumbu pada resep. Garam, gula, minyak, air, dan merica diasumsikan tersedia. | 60% |
| Versi yang dibawakan saat progress report | Bahan utama dihitung. Bawang merah, bawang putih, cabai, dan daun bawang secara tetap dimasukkan sebagai bahan sekunder. | 60% |
| Implementasi lokal saat ini | Semua jenis bahan resep yang terpetakan ke 18 kelas ikut dihitung, termasuk bawang dan cabai. Bumbu dasar yang diizinkan di luar kelas model tetap boleh ada dalam resep. | 80% |

Usulan memang membedakan bahan nonbumbu dari bumbu dasar. Pembagian per kelas pada versi progress report menerapkan pembedaan itu dengan aturan tetap. Akibatnya, bawang atau cabai selalu dikeluarkan dari skor meskipun perannya penting pada resep tertentu. Aturan tersebut sudah dilepas pada versi lokal.

Rumus lokal membagi jumlah jenis bahan resep terpetakan yang tersedia dengan jumlah seluruh jenis bahan terpetakan pada resep. Resep dengan empat dari lima jenis tersedia lolos. Tiga dari lima tidak lolos. Filter kelengkapan meminta seluruh bahan terpetakan tersedia. Takaran dan bumbu di luar kelas model tetap harus diperiksa pada detail resep. [Logika rekomendasi](domain/src/main/kotlin/id/smartpantry/domain/Models.kt) · [Filter dan detail resep](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt)

Ambang 80% dan perubahan cakupan bahan adalah revisi terhadap usulan. Keduanya sudah ada di kode lokal. Bukti yang tersedia belum menunjukkan apakah perubahan ini meningkatkan kualitas rekomendasi dibanding aturan 60%.

## Penyelarasan model dan aplikasi

| Bagian | Rancangan awal | Implementasi dan batas verifikasi |
|---|---|---|
| Model dan kelas | YOLO11n dengan target awal 12–14 kelas. Thesis 101, Vegetables, dan pengambilan foto sendiri dipertimbangkan. | APK memuat YOLO11n v2 dengan 18 kelas. Manifest v2 mencatat Ingridients v2, Bahan Makanan Rumah Tangga v10, dan Vegetables v1. Pengambilan foto sendiri tetap tercatat sebagai rencana selama belum ada bukti penggunaannya. |
| Pelatihan dan evaluasi | Pembagian 70/20/10 berdasarkan sesi, dengan setelan awal freeze 10, 300 epoch dan patience 20. | Laporkan split dan setelan aktual dari artefak eksperimen masing-masing versi. Angka rencana awal tidak boleh dipakai sebagai hasil. Status pemasangan model di Android dan hasil eksperimen v3 perlu dicatat terpisah. |
| Input dan pascaproses | Resolusi 640 × 640, padding hitam, confidence 0,5. | Resolusi 512 × 512, letterbox dengan nilai padding 114, confidence 0,25, dan NMS per kelas pada IoU 0,7. |
| Format dan perangkat | Target TFLite INT8 dengan evaluasi penurunan mAP maksimal 5%, NNAPI bila tersedia, dan CPU empat thread sebagai cadangan. | Aplikasi memakai LiteRT dengan model FLOAT32 dan CPU dua thread. Perlakukan INT8, hasil perbandingan mAP, dan NNAPI sebagai bagian usulan yang belum terbukti pada build ini. |
| Data resep | Room memuat resep dari recipes.json. | Room memuat aset SQLite. Sumber resep adalah Indonesian Food Recipes dari Kaggle. Penyaringan otomatis menyisakan 713 dari 9.272 resep. Sebanyak 251 resep memiliki foto contoh hidangan. |
| Kamera dan koreksi | Foto dari kamera disambungkan ke deteksi. Pengguna dapat mengoreksi hasil sebelum pencarian. | Kamera dan galeri tersedia. Pengguna dapat mengoreksi hasil atau memilih bahan manual. Beberapa deteksi kelas yang sama dihitung sebagai satu jenis. |

Penyaringan resep memakai kamus bahan. Istilah, singkatan, atau catatan masak yang tidak dikenali dapat membuat resep yang sebenarnya valid ikut tersisih. Gunakan audit per resep jika ingin memeriksa alasan sebuah resep keluar. [Konfigurasi model](app/src/main/assets/android_config.json) · [Asal data resep](app/src/main/assets/recipe_provenance.json) · [Audit penyaringan](test-evidence/recipe-scan18-audit.csv)

## Status dan penggunaan dokumen

Build debug dengan basis data tersaring sudah berhasil. Catatan handoff belum menunjukkan pemasangan dan pemeriksaan versi tersaring di emulator. Uji pada ponsel fisik, pengukuran kualitas rekomendasi, serta penerimaan pengguna memerlukan bukti tersendiri.

Saat menyusun laporan atau slide, cek bagian yang berubah di dokumen ini dan rujuk kode atau aset terkait. Jika tim mengubah keputusan rancangan, catat alasan, status persetujuan, dan bukti sebelum menyebutnya sebagai hasil. Usulan pertemuan 7 menjadi catatan rancangan awal. Dokumen ini mencatat perkembangannya, termasuk perubahan yang sudah masuk kode. [Status implementasi](HANDOFF.md) · [Catatan penyelarasan slide](FIX_THIS.md)

## Perkembangan antarmuka dan alur pengguna

Usulan awal menetapkan preview kamera, pengambilan foto, koreksi bahan, dan rekomendasi di Compose. Implementasi menambah jalur galeri, pemilihan manual tanpa foto, pencarian, filter, dan detail resep.

| Layar | Implementasi lokal |
|---|---|
| Beranda | **Scan bahan**, **Buka galeri**, dan **Pilih bahan** menjadi tiga jalur masuk. **Mulai dari bahan** memuat pintasan ayam, ikan, telur, tahu, dan tempe. Dua kartu **Coba masak ini** membuka detail resep. |
| Kamera dan galeri | CameraX menampilkan preview dan mengambil satu foto. Aplikasi meminta izin kamera saat dibuka dan membaca orientasi foto dari kamera atau EXIF galeri. |
| Hasil deteksi | Aplikasi menggambar kotak, nama bahan, dan confidence pada foto. Indikator **Mengenali bahan…** tampil selama inferensi. Pengguna dapat menghapus pilihan atau membuka **Tambahkan bahan**. Input manual tetap tersedia saat deteksi kosong. |
| Daftar resep | Pengguna mencari judul, memilih kategori, atau memakai **Filter resep**. Opsi **Semua bahan terpetakan tersedia** menaikkan ambang menjadi 100%. Kartu menunjukkan jumlah jenis bahan yang cocok. Aplikasi memberi pesan jika hasil kosong. |
| Detail resep | Pengguna melihat status bahan terpetakan, daftar lengkap beserta takaran, cara memasak, sumber resep, dan kredit foto jika ada. |

Tampilan berkembang dari layar dasar ke versi foto asli, lalu ke susunan yang lebih ringkas. Beranda sekarang memakai foto hidangan utama, tombol scan oranye, font Manrope, pintasan bahan dalam satu baris, dan dua resep pilihan. Foto pada kartu resep mengikuti pemetaan per resep. Resep tanpa foto tetap dapat dibuka. Tangkapan layar v0.3 dalam bukti lama berasal dari sebelum penyaringan ke 713 resep. [Layar Compose](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt) · [Tema](app/src/main/java/id/smartpantry/app/presentation/Theme.kt) · [Validasi UI v0.3](COMPACT_UI_VALIDATION.md)

## Arsitektur Android dan penggunaan perangkat

- Modul **app** menangani Compose, navigasi, CameraX, pemilih foto, dan ViewModel. ViewModel menyimpan pilihan bahan dan meneruskan permintaan deteksi serta rekomendasi.
- Modul **data** membaca SQLite melalui Room dan menjalankan inferensi LiteRT. Modul **domain** menangani kelas bahan, koordinat deteksi, dan pencocokan resep.
- Deteksi berjalan per foto dan menghitung jenis bahan yang berbeda. Berat atau jumlah potongan tidak diperkirakan. Model, SQLite, dan foto dibundel agar alur utama bekerja offline. Aplikasi meminta izin kamera. Tautan kredit bisa membuka browser.
- Aplikasi membundel 65 foto asli dalam format WebP. Foto dimuat saat diperlukan dengan ukuran baca berbeda untuk kartu dan detail. Cache bitmap dibatasi 8 MB. Batas tersebut berlaku untuk cache foto.
- Konfigurasi menetapkan minimum Android 8/API 26 dan compile/target SDK 36. Setup pengembangan memakai Gradle JDK 21. Build yang tercatat adalah APK debug. Kompatibilitas Android 8 dan kesiapan rilis publik masih perlu dibuktikan.

[Konfigurasi build](app/build.gradle.kts) · [Manifest](app/src/main/AndroidManifest.xml) · [Pemuatan foto](app/src/main/java/id/smartpantry/app/presentation/RecipePhotos.kt) · [Panduan setup](SETUP.md)

## Bukti pengujian dan pekerjaan yang tersisa

Enam tes instrumentasi offline lulus pada build UI v0.3 sebelum penyaringan database. Tes mencakup kamera, inferensi, database, alur UI, dan cache foto. Untuk versi dengan 713 resep, bukti yang tersedia mencatat build debug berhasil. Alur kamera, galeri, input manual, ambang 80%, filter, dan detail resep perlu diperiksa kembali pada build tersebut sebelum hasil uji lama dipakai dalam laporan versi terbaru.

Saat memperbarui laporan, catat versi aplikasi, versi model, jumlah resep, dan lingkungan uji. Gunakan screenshot dari build yang sama dengan versi yang sedang didemokan. Laporkan pengujian ponsel fisik, kualitas rekomendasi, dan uji pengguna setelah bukti masing-masing tersedia.
