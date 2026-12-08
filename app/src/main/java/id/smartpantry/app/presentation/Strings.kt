package id.smartpantry.app.presentation

import androidx.compose.runtime.staticCompositionLocalOf
import id.smartpantry.domain.Ingredients

/** Kode kesalahan dari ViewModel; teksnya dipilih sesuai bahasa di [UiStrings.message] (Tabel 2.3). */
enum class UiError { CAMERA_FAILED, CAPTURE_FAILED, PHOTO_FAILED, PHOTO_OPEN, PHOTO_TOO_LARGE, PHOTO_CORRUPT,
    PHOTO_UNREADABLE, FORMAT, MODEL, RECIPE_FAILED, RECIPE_NOT_FOUND }

/** Semua teks antarmuka. Bahasa Indonesia adalah bawaan (KNF-04); English bersifat opsional dari Pengaturan. */
class UiStrings(val language: AppLanguage) {
    private fun t(id: String, en: String) = if (language == AppLanguage.EN) en else id
    /** Angka dengan pemisah ribuan sesuai bahasa: 7.415 (ID) atau 7,415 (EN). */
    fun number(n: Int): String = java.text.NumberFormat.getIntegerInstance(
        if (language == AppLanguage.EN) java.util.Locale.US else java.util.Locale.forLanguageTag("id-ID")).format(n)

    // Navigasi dan judul
    val navHome get() = t("Beranda", "Home")
    val navCollection get() = t("Resep", "Recipes")
    val navSettings get() = t("Pengaturan", "Settings")
    val titleResult get() = t("Bahan kamu", "Your ingredients")
    val titleMatches get() = t("Pilihan resep", "Recipe matches")
    val titleDetail get() = t("Resep", "Recipe")
    val titleCamera get() = t("Foto bahan", "Take a photo")
    val titleCollection get() = t("Koleksi resep", "Recipe collection")
    val back get() = t("Kembali", "Back")
    val backHome get() = t("Kembali ke beranda", "Back to home")

    // Splash
    val tagline get() = t("Resep dari bahan di dapurmu", "Recipes from what's in your kitchen")

    // Beranda
    val homeTitle get() = t("Mau masak apa?", "What shall we cook?")
    val heroTitle get() = t("Ada bahan apa\nhari ini?", "What's in your\nkitchen today?")
    val scanIngredients get() = t("Foto Bahan", "Scan ingredients")
    val pickIngredients get() = t("Pilih bahan", "Pick ingredients")
    val fromGallery get() = t("Pilih dari Galeri", "From gallery")
    val startFromIngredient get() = t("Mulai dari bahan", "Start from an ingredient")
    val collectionCardTitle get() = t("Koleksi resep", "Recipe collection")
    fun collectionCardBody(count: Int) = t("Jelajahi ${number(count)} resep masakan Indonesia", "Browse ${number(count)} Indonesian recipes")
    val tryCooking get() = t("Coba masak ini", "Try cooking this")
    val homeCookingBadge get() = t("MENU RUMAH", "HOME COOKING")
    val viewRecipe get() = t("Lihat resep", "View recipe")

    // Kamera
    val takePhoto get() = t("Ambil foto", "Take photo")
    val capturing get() = t("Mengambil foto…", "Capturing…")

    // Izin kamera (Tabel 2.3 no. 2)
    val cameraDeniedTitle get() = t("Izin kamera ditolak", "Camera permission denied")
    val cameraDeniedBody get() = t("SmartPantry memerlukan izin kamera untuk memotret bahan. Kamu tetap bisa memakai foto dari galeri, atau mengizinkan kamera melalui pengaturan.",
        "SmartPantry needs camera access to photograph ingredients. You can still use a photo from your gallery, or allow the camera in settings.")
    val openSettings get() = t("Buka pengaturan", "Open settings")

    // Hasil deteksi
    val photoWithDetections get() = t("Foto bahan dan hasil deteksi", "Ingredient photo with detections")
    val recognizing get() = t("Mengenali bahan…", "Recognizing ingredients…")
    val selectedIngredients get() = t("Bahan pilihan", "Selected ingredients")
    fun itemCount(n: Int) = t("$n bahan", if (n == 1) "1 item" else "$n items")
    val detectionDone get() = t("Deteksi selesai", "Detection complete")
    val notRecognized get() = t("Bahan tidak dikenali", "No ingredients recognized")
    val notRecognizedHint get() = t("Foto ulang dengan cahaya yang cukup, atau tambahkan bahan secara manual.",
        "Retake the photo in good light, or add ingredients manually.")
    val retake get() = t("Foto ulang", "Retake")
    val addManually get() = t("Tambah manual", "Add manually")
    val pickFromKitchen get() = t("Pilih bahan yang ada di dapurmu.", "Pick the ingredients in your kitchen.")
    val tapToRemove get() = t("Ketuk ✕ untuk menghapus bahan yang salah.", "Tap ✕ to remove a wrong ingredient.")
    fun remove(name: String) = t("Hapus $name", "Remove $name")
    val add get() = t("Tambah", "Add")
    val scanDetail get() = t("Pindai lebih detail", "Scan in detail")
    val scanDetailHint get() = t("Ada bahan kecil yang terlewat? Pindai lebih detail memeriksa foto per bagian. Prosesnya lebih lama, dan periksa lagi hasilnya karena bisa ada bahan yang salah dikenali.",
        "Missed a small ingredient? Scan in detail checks the photo piece by piece. It takes longer, so double-check the results for wrongly recognized ingredients.")
    val scanningDetail get() = t("Memindai foto per bagian…", "Scanning the photo piece by piece…")
    val addFromPhoto get() = t("Tambah dari foto lain", "Add from another photo")
    val camera get() = t("Kamera", "Camera")
    val gallery get() = t("Galeri", "Gallery")
    val findRecipes get() = t("Cari resep", "Find recipes")
    fun selectedOf18(n: Int) = t("$n dari 18 bahan dipilih", "$n of 18 selected")
    val selected get() = t("Dipilih", "Selected")
    val done get() = t("Selesai", "Done")

    // Pilihan resep (mode cari dari bahan)
    val findMatching get() = t("Temukan menu yang cocok", "Find a matching dish")
    val sortedByCompleteness get() = t("Diurutkan dari resep dengan bahan paling lengkap.", "Sorted by the most complete ingredient match.")
    val searchRecipes get() = t("Cari resep", "Search recipes")
    val filterRecipes get() = t("Filter resep", "Filter recipes")
    val all get() = t("Semua", "All")
    fun recipeCount(n: Int) = t("${number(n)} resep", if (n == 1) "1 recipe" else "${number(n)} recipes")
    val noRecipe get() = t("Belum ada resep yang cocok. Coba tambah bahan atau ubah filter.", "No matching recipes yet. Try adding ingredients or changing filters.")
    val addIngredients get() = t("Tambah bahan", "Add ingredients")
    val allMappedAvailable get() = t("Semua bahan terpetakan tersedia", "All mapped ingredients available")
    val all18Counted get() = t("Seluruh 18 kelas bahan ikut dihitung.", "All 18 ingredient classes are counted.")
    val showRecipes get() = t("Tampilkan resep", "Show recipes")
    val clearFilters get() = t("Hapus filter", "Clear filters")
    fun availableOf(have: Int, total: Int) = t("$have dari $total bahan tersedia", "$have of $total ingredients available")

    // Detail resep
    val mappedIngredients get() = t("Bahan terpetakan", "Mapped ingredients")
    val available get() = t("Tersedia", "Available")
    val notAvailable get() = t("Belum tersedia", "Not available")
    val fullIngredients get() = t("Bahan lengkap", "Full ingredients")
    val ingredients get() = t("Bahan", "Ingredients")
    val legend get() = t("✓ tersedia   ✕ belum dimiliki   ○ cek sendiri", "✓ available   ✕ missing   ○ check yourself")
    val checkYourself get() = t("cek sendiri", "check yourself")
    val missing get() = t("belum dimiliki", "missing")
    val checkSeasoning get() = t("Periksa juga bumbu dan takarannya sebelum memasak.", "Also check seasonings and amounts before cooking.")
    val howToCook get() = t("Cara memasak", "How to cook")
    val recipeSource get() = t("Sumber resep", "Recipe source")
    val pickRecipeFirst get() = t("Pilih resep dari daftar untuk melihat detailnya.", "Pick a recipe from the list to see its details.")
    val samplePhoto get() = t("Foto contoh hidangan; penyajian resep dapat berbeda.", "Sample dish photo; the actual dish may look different.")
    fun mainIngredient(name: String) = t("Bahan utama: $name", "Main ingredient: $name")
    fun likes(n: Int) = t("${number(n)} suka", if (n == 1) "1 like" else "${number(n)} likes")

    // Koleksi resep (mode jelajah)
    val searchTitles get() = t("Cari judul resep", "Search recipe titles")
    val sortPopular get() = t("Terpopuler", "Most popular")
    val sortAz get() = t("A–Z", "A–Z")
    val loadingRecipes get() = t("Memuat resep…", "Loading recipes…")
    val noSearchResult get() = t("Tidak ada resep yang cocok dengan pencarian ini.", "No recipes match this search.")
    val browseHint get() = t("Jelajahi resep tanpa perlu memotret bahan.", "Browse recipes without scanning ingredients.")

    // Pengaturan
    val appearance get() = t("Tampilan", "Appearance")
    val followSystem get() = t("Ikuti sistem", "Follow system")
    val light get() = t("Terang", "Light")
    val dark get() = t("Gelap", "Dark")
    val languageLabel get() = t("Bahasa", "Language")
    val recipeLanguageNote get() = t("Isi resep tetap berbahasa Indonesia sesuai sumber data.", "Recipe content stays in Indonesian, as in the source data.")
    val about get() = t("Tentang aplikasi", "About")
    val version get() = t("Versi", "Version")
    val detectionModel get() = t("Model deteksi", "Detection model")
    /** [model] dibaca dari android_config.json (architecture + model_version), agar tidak tertinggal saat model diganti. */
    fun detectionModelValue(model: String) = t("$model · 18 bahan · offline", "$model · 18 ingredients · offline")
    val recipeData get() = t("Data resep", "Recipe data")
    fun recipeDataValue(n: Int) = t("${number(n)} resep · Indonesian Food Recipes (Kaggle)", "${number(n)} recipes · Indonesian Food Recipes (Kaggle)")
    val privacy get() = t("Privasi", "Privacy")
    val privacyValue get() = t("Foto dan bahan pilihan hanya ada di memori selama aplikasi terbuka, tidak disimpan dan tidak dikirim ke internet.",
        "Photos and selected ingredients live in memory only while the app is open. They are never saved or sent online.")
    val photoCredits get() = t("Kredit foto", "Photo credits")
    val photoCreditsValue get() = t("Foto hidangan dan bahan dari Wikimedia Commons", "Dish and ingredient photos from Wikimedia Commons")
    fun photoOf(name: String) = t("Foto: $name", "Photo: $name")
    val photoSource get() = t("Sumber foto", "Photo source")
    val license get() = t("Lisensi", "License")

    fun ingredient(classId: Int) = if (language == AppLanguage.EN) EN_INGREDIENTS[classId] else Ingredients.names[classId]
    fun category(raw: String) = when (raw.lowercase()) {
        "ayam" -> t("Ayam", "Chicken"); "ikan" -> t("Ikan", "Fish"); "telur" -> t("Telur", "Egg")
        "tahu" -> t("Tahu", "Tofu"); "tempe" -> t("Tempe", "Tempeh"); else -> raw.replaceFirstChar { it.uppercase() }
    }

    fun message(error: UiError) = when (error) {
        UiError.CAMERA_FAILED -> t("Kamera tidak bisa dibuka. Pilih foto dari galeri.", "The camera could not be opened. Choose a photo from your gallery.")
        UiError.CAPTURE_FAILED -> t("Pengambilan foto gagal. Coba lagi.", "Taking the photo failed. Please try again.")
        UiError.PHOTO_FAILED -> t("Foto belum bisa diproses. Coba foto lain.", "The photo could not be processed. Try another photo.")
        UiError.PHOTO_OPEN -> t("Foto tidak dapat dibuka.", "The photo could not be opened.")
        UiError.PHOTO_TOO_LARGE -> t("Ukuran foto maksimal 20 MB.", "Photos can be at most 20 MB.")
        UiError.PHOTO_CORRUPT -> t("File foto rusak. Coba foto lain.", "The photo file is damaged. Try another photo.")
        UiError.PHOTO_UNREADABLE -> t("Foto tidak dapat dibaca. Coba foto lain.", "The photo could not be read. Try another photo.")
        UiError.FORMAT -> t("Format foto belum didukung, gunakan JPEG atau PNG", "This photo format is not supported, use JPEG or PNG")
        UiError.MODEL -> t("Model pengenal bahan tidak dapat dimuat. Pasang ulang aplikasi SmartPantry, atau pilih bahan secara manual.",
            "The ingredient model could not be loaded. Reinstall SmartPantry, or pick ingredients manually.")
        UiError.RECIPE_FAILED -> t("Resep belum bisa dibuka. Coba lagi.", "The recipe could not be opened. Please try again.")
        UiError.RECIPE_NOT_FOUND -> t("Resep tidak ditemukan.", "Recipe not found.")
    }

    companion object {
        val EN_INGREDIENTS = listOf("Chicken", "Shallot", "Garlic", "Chili", "Tomato", "Egg", "Tofu", "Tempeh", "Fish",
            "Corn", "Carrot", "Spinach", "Scallion", "Long bean", "Water spinach", "Cabbage", "Eggplant", "Potato")
    }
}

val LocalStrings = staticCompositionLocalOf { UiStrings(AppLanguage.ID) }
