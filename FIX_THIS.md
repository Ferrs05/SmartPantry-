# Penyelarasan presentasi SmartPantry

Panduan ini merujuk pada **SmartPantry Presentasi Progress.pptx** yang berisi 18 slide. Pakai kode, konfigurasi, dan aset SmartPantry lokal sebagai acuan tertinggi. Jika repo di komputermu berbeda, cek commit dan isi file sebelum memakai angka di sini. Audit awal memakai commit lokal `088d0ae`. Untuk hasil pelatihan, gunakan manifest, log, dan CSV dari eksperimen yang bersangkutan.

## Perubahan per slide

| Slide | Yang perlu diselaraskan |
|---|---|
| 5 · Cara kerja | Tambahkan syarat minimal **80% jenis bahan resep yang terpetakan**. Pembilangnya jumlah jenis yang tersedia dan penyebutnya jumlah jenis yang terpetakan pada resep. Skor yang sama mengutamakan resep berfoto. |
| 6 · Fitur | Bedakan perilaku yang sudah ada dari rencana. Izin kamera ditolak dan hasil pencarian kosong sudah memiliki pesan. Pemeriksaan khusus foto gelap atau penanganan khusus format gambar belum ditemukan pada audit kode. Verifikasi lagi sebelum mencantumkan sebagai fitur. |
| 7 · Batasan | Pertahankan daftar 18 kelas. Android 8 adalah batas minimum konfigurasi build. Nyatakan hasil uji Android 8 hanya jika ada bukti perangkat atau emulator API 26. |
| 9–11 · Riwayat model | Cocokkan versi dataset, jumlah gambar, split, durasi, epoch, dan metrik dengan artefak masing-masing versi. Pisahkan hasil eksperimen dari model yang dipasang di Android. |
| 12 · Pengelompokan v3 | Jelaskan tahap yang memakai batas 50 dan tahap yang menghasilkan kelompok terbesar 259. Periksa kode atau manifest sebelum menyimpulkan penyebab perbedaan. |
| 13 · Metrik v3 | Berdasarkan angka pada slide, **dua kelas di bawah target AP50 0,70**. Bawang putih 0,582 dan tempe 0,480. Kentang 0,708 memenuhi target AP50, sementara precision 0,637 perlu dibahas terpisah. Cocokkan angka dengan CSV v3 sebelum presentasi. |
| 14 · Tumpang tindih data | Verifikasi angka 83%, penyebut, dan metode pencocokannya. Jika benar, test v3 tumpang tindih dengan train v2 sehingga hasil uji ulang v2 pada set itu perlu dibatasi interpretasinya. Angka tersebut saja tidak membuktikan kebocoran internal v1 atau v2. Hapus placeholder atau isi dengan hasil uji pembanding yang benar-benar tersedia. |
| 15 · Kesimpulan model | Ubah klaim sebab-akibat menjadi hipotesis, misalnya **Variasi foto diduga ikut memengaruhi hasil**. Data uji dan pengaturan pelatihan berubah antarversi. Tempatkan rencana pengambilan foto sebagai pekerjaan berikutnya. |
| 16 · Aturan resep | Pertahankan **4 dari 5 lolos**, **3 dari 5 tidak**, dan **713 dari 9.272 resep**, dengan **251 resep berfoto**. Jelaskan bahwa penyaringan otomatis memakai kamus bahan dan dapat menyisihkan resep valid jika istilahnya belum dikenal. Garam, minyak, air, santan, dan bumbu dasar yang diizinkan tetap boleh ada. Semua 18 kelas terpetakan ikut dihitung tanpa pembagian utama/sekunder. |
| 17 · Tampilan aplikasi | Saat audit, aset Android masih memakai **v2**. Ganti placeholder dengan perubahan yang terlihat pada build lokal. Ambil screenshot beranda, hasil rekomendasi, filter, dan detail setelah memastikan aplikasi memuat basis data 713 resep. Jika memakai screenshot 9 Oktober 2026, pertahankan label bahwa gambar berasal dari versi sebelum penyaringan. |
| 18 · Rencana dan batasan | Cocokkan contoh resep yang tersisih dengan audit CSV. Bedakan status build berhasil, uji emulator, uji HP fisik, dan uji pengguna. Catat hanya kegiatan yang punya bukti. |

Slide 3–4 memuat statistik dan perbandingan produk. Cek klaim itu dari sumber aslinya jika dipakai dalam presentasi. Klaim tentang alasan memilih model di slide 8 juga perlu ditopang catatan eksperimen atau referensi yang sesuai.

## Berkas yang perlu dicek

- Ambang dan perhitungan skor ada di [Models.kt](domain/src/main/kotlin/id/smartpantry/domain/Models.kt). Urutan tampilan dan filter ada di [PantryApp.kt](app/src/main/java/id/smartpantry/app/presentation/PantryApp.kt).
- Jumlah resep dan foto ada di [recipe_provenance.json](app/src/main/assets/recipe_provenance.json) dan [photo-coverage.json](test-evidence/photo-coverage.json). Cek alasan resep keluar di [recipe-scan18-audit.csv](test-evidence/recipe-scan18-audit.csv).
- Model Android dibundel di `app/src/main/assets/best.tflite`. SHA256 v2 saat audit adalah `89f56ff5ed3ca6c80501612d0ef968dec2d53b62c2b3b23393be8bf130aa48c1`.
- Baca [HANDOFF.md](HANDOFF.md) untuk status build dan [SETUP.md](SETUP.md) untuk menjalankan aplikasi.

## Pemeriksaan sebelum menyerahkan revisi

Pastikan alur aplikasi dan angka resep konsisten antar-slide. Pastikan screenshot diberi konteks versi yang tepat. Tandai metrik v3 sebagai belum terverifikasi selama CSV, manifest, atau log belum tersedia. Audit awal tidak menemukan ketiga artefak v3 itu di workspace yang diperiksa.
