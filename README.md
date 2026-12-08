# SmartPantry

SmartPantry adalah aplikasi Android untuk mengenali bahan masakan dari foto dan mencari resep dari bahan yang tersedia. Model YOLO11l v5, database resep lokal, dan foto hidangan asli. Deteksi serta pencarian resep berjalan di perangkat tanpa internet.

![Beranda, daftar resep, dan detail](test-evidence/compact-preview.jpg)

## Menjalankan project

Clone repository, buka folder yang berisi `settings.gradle.kts` di Android Studio, lalu gunakan Gradle JDK 21 dan SDK Platform 36. Pilih konfigurasi `app` dan jalankan pada emulator atau ponsel Android 8 ke atas.

Panduan lengkap: **[SETUP.md](SETUP.md)**.

```powershell
git clone https://github.com/Ferrs05/SmartPantry-.git
cd SmartPantry-
# Setelah JDK dan Android SDK dikonfigurasi:
.\gradlew.bat :app:assembleDebug
```

APK debug: `app/build/outputs/apk/debug/app-debug.apk`. Build pertama membutuhkan internet untuk mengunduh Gradle dan dependency. Anda tidak memerlukan API key atau akun untuk menjalankan aplikasi.

## Fitur

- Ambil foto dengan kamera atau pilih dari galeri.
- Kenali 18 kelas bahan dan tampilkan kotak deteksi pada foto.
- Tambah atau hapus bahan sebelum mencari resep.
- **Pindai lebih detail**: foto dipindai ulang per bagian (2×2, atau 3×2 untuk foto lebar) untuk mencari bahan kecil yang terlewat. Prosesnya sekitar 7 kali lebih lama dan bisa menambah bahan yang salah dikenali, jadi hasilnya perlu diperiksa.
- **Tambah dari foto lain**: bahan dari foto berikutnya (kamera atau galeri) digabung dengan bahan yang sudah dipilih.
- Cari resep, filter kategori, dan pilih resep yang bahan utamanya tersedia.
- Buka bahan lengkap dan langkah memasak dari SQLite.
- Buka dua resep pilihan langsung dari beranda.

Kamera bekerja per foto. Foto kamera berada di memori; aplikasi membaca foto galeri melalui URI. Aplikasi tidak mengunggah foto ke server dan tidak meminta izin INTERNET. Tautan kredit foto dapat membuka browser eksternal.

## Model dan data

| Komponen | Isi |
|---|---|
| Detektor | YOLO11l v5, FLOAT32, LiteRT, CPU 4 thread |
| Input | RGB, letterbox 640 × 640 (padding 114), NCHW `[1,3,640,640]`, normalisasi `/255` |
| Output | `[1,22,8400]`: kotak xywh ternormalisasi 0..1 (dikali 640 di M4) dan skor 18 kelas |
| Pascaproses | Confidence 0,25; NMS per kelas IoU 0,7; maksimal 300 deteksi. Pindai detail menggabungkan foto utuh dan potongan; kotak sekelas dianggap sama bila IoU > 0,7 atau IoS > 0,6 |
| Resep | 7.415 resep: ayam, ikan, tahu, telur, tempe (dibersihkan sesuai subbab 4.2 laporan) |
| Foto | 83 foto asli, dipetakan ke 2.051 resep; resep lain memakai ikon bahan utama; tersedia offline |

Kelas bahan: ayam, bawang merah, bawang putih, cabai, tomat, telur, tahu, tempe, ikan, jagung, wortel, bayam, daun bawang, kacang panjang, kangkung, kol, terong, dan kentang.

Model ada di `app/src/main/assets/best.tflite`; konfigurasi tensor dan kelas ada di `android_config.json`. SHA256 model v5 (YOLO11l, ekspor 5 Desember 2026): `a2339519608346b6e279b60ccf29c018e18a3f4fd90d9daabb76cc3d34895f23`. Ukuran input dan jumlah anchor dibaca dari konfigurasi. Lihat `model_version` dan `model_status` di konfigurasi.

Kami mengambil resep dari [canggih / Indonesian Food Recipes](https://www.kaggle.com/datasets/canggih/indonesian-food-recipes). Lima kategori sumber memiliki 9.793 baris. Kami membuang 490 duplikat dan 31 resep tanpa bahan yang didukung. Teks bahan dan langkah asli tetap tersedia. `recipe_provenance.json` mencatat sumber, hitungan, dan hash CSV.

Foto berasal dari Wikimedia Commons. Foto merupakan contoh hidangan yang sesuai, bukan foto asli masing-masing penulis resep. Beberapa variasi resep memakai foto hidangan yang sama. **5.364 resep belum punya foto dan ditampilkan dengan ikon bahan utama.** Pemetaan tidak memakai foto kategori sebagai pengganti. Sumber, fotografer, lisensi, dan perubahan ada di [PHOTO_SOURCES.md](PHOTO_SOURCES.md).

Foto memakai WebP, ukuran maksimal 960 piksel, decoding di thread IO, dan cache bitmap 8 MB. Batas cache tersebut bukan batas seluruh RAM aplikasi.

## Rekomendasi resep

Rekomendasi mengikuti pseudocode M6 Laporan Tahap 1. Kandidat adalah semua resep yang memuat minimal satu bahan pilihan. Skor dihitung sebagai jumlah bahan cocok dibagi jumlah bahan resep yang termasuk 18 kelas. Urutannya: skor menurun, lalu jumlah cocok menurun, lalu love menurun. **Tidak ada ambang minimum.** Kartu resep menulis "x dari y bahan tersedia". Filter opsional **Semua bahan terpetakan tersedia** hanya menampilkan resep dengan skor 100%.

Database dibangun oleh `tools/build_report_recipes.py` sesuai subbab 4.2 laporan. Dari 9.272 resep hasil pemetaan, 1.857 judul ganda dibuang, dan untuk setiap judul disimpan versi dengan love tertinggi. Hasilnya 7.415 resep. Audit ada di `test-evidence/recipe-report-audit.csv`. Filter 713 resep versi sebelumnya (`tools/filter_scan18_recipes.py`) tidak dipakai lagi karena tidak ada di laporan. Database lokal memakai nama `resep-laporan-v1.db` agar instalasi lama membaca aset baru. Kandidat dimuat lewat query ringkas tanpa teks bahan dan langkah; pada emulator, 7.249 kandidat dihitung dalam 362 ms.

## Struktur

```text
app/       Compose, ViewModel, CameraX, tema, dan aset offline
data/      Room, repository resep, LiteRT, prapemrosesan foto
domain/    Kontrak, model data, ranking, letterbox, decode dan NMS
tools/     Persiapan data/foto, audit aset, packaging, dan data latih sintetis (tools/training)
gradle/    Gradle wrapper
test-evidence/  Preview UI dan bukti validasi yang dipilih
```

Stack: Kotlin 2.1.20, Jetpack Compose, CameraX, Room 2.7.2, LiteRT 1.4.2, AGP 8.9.2, Gradle 8.11.1. Minimum SDK 26; compile/target SDK 36. Versi aplikasi: `0.5.0`.

## Status validasi

Validasi terakhir (8 Desember 2026, emulator API 37, model v5): 30 unit test domain dan 17 tes instrumentasi lulus, termasuk kamera, inferensi model, pindai detail, gabung foto, database, dan alur UI. Lint 0 error. Riwayat dan angka per versi ada di [HANDOFF.md](HANDOFF.md). Validasi UI versi 0.3 yang lebih lama ada di [COMPACT_UI_VALIDATION.md](COMPACT_UI_VALIDATION.md).

Tes emulator tidak membuktikan akurasi foto ponsel, performa perangkat fisik, atau kompatibilitas Android 8. Cakupan foto dan pemetaan alias bahan masih perlu dilengkapi. Repository ini tidak melatih model. `tools/training` hanya menyiapkan data latih sintetis untuk pelatihan di luar repository.

## Sumber dan lisensi aset

- Resep: URL sumber ada di SQLite dan `recipe_provenance.json`.
- Foto: atribusi serta lisensi per foto ada di `photo_sources.json`, [PHOTO_SOURCES.md](PHOTO_SOURCES.md), dan layar kredit foto.
- Font: berkas SIL Open Font License ada di `app/src/main/assets/licenses/`.
- Model v5 (terpasang): folder Drive model v5, `best.tflite` 5 Desember 2026. SHA256 ada di bagian Model dan data.
- Model v2 (versi lama): [artefak sumber di Drive](https://drive.google.com/file/d/1G0u9uWx2v7inTU5KLHR2UlQSEHJedX-l/view).

Repository ini belum menetapkan lisensi umum untuk source project. Aset pihak ketiga mengikuti lisensi sumber masing-masing.
