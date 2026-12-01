package id.smartpantry.app.presentation

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AppLanguage { ID, EN }

data class AppSettings(val theme: ThemeMode = ThemeMode.SYSTEM, val language: AppLanguage = AppLanguage.ID)

/**
 * Pengaturan tampilan disimpan di SharedPreferences agar tetap ada setelah aplikasi ditutup.
 * Hanya tema dan bahasa yang disimpan; foto dan bahan pilihan tidak pernah ditulis ke penyimpanan.
 */
class SettingsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("smartpantry_settings", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(AppSettings(
        theme = runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
        language = runCatching { AppLanguage.valueOf(prefs.getString(KEY_LANGUAGE, null) ?: "") }.getOrDefault(AppLanguage.ID)))
    val settings: StateFlow<AppSettings> = mutable.asStateFlow()

    init { applySystemNightMode(mutable.value.theme) }

    /** Android 12+: layar pembuka sistem ikut memakai tema yang dipilih di aplikasi. */
    private fun applySystemNightMode(theme: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = when (theme) { ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO; ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO; ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES }
        runCatching { context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode) }
    }

    fun setTheme(theme: ThemeMode) { prefs.edit { putString(KEY_THEME, theme.name) }; mutable.value = mutable.value.copy(theme = theme); applySystemNightMode(theme) }
    fun setLanguage(language: AppLanguage) { prefs.edit { putString(KEY_LANGUAGE, language.name) }; mutable.value = mutable.value.copy(language = language) }

    private companion object { const val KEY_THEME = "theme"; const val KEY_LANGUAGE = "language" }
}
