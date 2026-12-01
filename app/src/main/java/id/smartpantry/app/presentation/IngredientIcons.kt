package id.smartpantry.app.presentation

import androidx.annotation.DrawableRes
import id.smartpantry.app.R

/** Ikon garis 18 bahan (Tabel 2.6 no. 3), urut sesuai indeks kelas model. */
object IngredientIcons {
    @DrawableRes private val icons = intArrayOf(
        R.drawable.ic_bahan_ayam, R.drawable.ic_bahan_bawang_merah, R.drawable.ic_bahan_bawang_putih,
        R.drawable.ic_bahan_cabai, R.drawable.ic_bahan_tomat, R.drawable.ic_bahan_telur,
        R.drawable.ic_bahan_tahu, R.drawable.ic_bahan_tempe, R.drawable.ic_bahan_ikan,
        R.drawable.ic_bahan_jagung, R.drawable.ic_bahan_wortel, R.drawable.ic_bahan_bayam,
        R.drawable.ic_bahan_daun_bawang, R.drawable.ic_bahan_kacang_panjang, R.drawable.ic_bahan_kangkung,
        R.drawable.ic_bahan_kol, R.drawable.ic_bahan_terong, R.drawable.ic_bahan_kentang)

    @DrawableRes fun of(classId: Int): Int = icons[classId]
}
