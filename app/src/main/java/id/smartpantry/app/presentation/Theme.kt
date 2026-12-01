package id.smartpantry.app.presentation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import id.smartpantry.app.R
import androidx.compose.ui.unit.sp

/** Warna subbab 4.4: biru untuk aksi utama dan kotak deteksi, hijau untuk bahan tersedia, abu untuk "cek sendiri". */
/** Tema aktif (bisa dipaksa terang/gelap dari Pengaturan, tidak selalu mengikuti sistem). */
val LocalDarkTheme = staticCompositionLocalOf { false }

object SpColors {
    val Blue=Color(0xFF4A6FA5)
    // Warna status mengikuti tema agar kontras teks tetap cukup di mode gelap.
    val Available @Composable get()=if(LocalDarkTheme.current) Color(0xFF8FD694) else Color(0xFF2E7D32)
    val AvailableContainer @Composable get()=if(LocalDarkTheme.current) Color(0xFF1F3A25) else Color(0xFFE3F1E4)
    val Missing @Composable get()=if(LocalDarkTheme.current) Color(0xFFF2A1A1) else Color(0xFFC62828)
    val MissingContainer @Composable get()=if(LocalDarkTheme.current) Color(0xFF4A2224) else Color(0xFFFBE4E4)
    val Unchecked @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable fun SmartPantryTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val editorial=FontFamily(Font(R.font.lora_regular,FontWeight.Normal),Font(R.font.lora_bold,FontWeight.Bold))
    val body=FontFamily(Font(R.font.manrope_regular,FontWeight.Normal),Font(R.font.manrope_semibold,FontWeight.SemiBold),Font(R.font.manrope_bold,FontWeight.Bold))
    val scheme = if (dark) darkColorScheme(
        primary=Color(0xFFAFC6EA), onPrimary=Color(0xFF15305A),
        primaryContainer=Color(0xFF2F4A73), onPrimaryContainer=Color(0xFFDCE6F6),
        secondary=Color(0xFFF0B49A), secondaryContainer=Color(0xFF2F4A73),onSecondaryContainer=Color(0xFFDCE6F6), background=Color(0xFF15181D), surface=Color(0xFF1B1F25),
        surfaceContainer=Color(0xFF22272E), surfaceContainerLow=Color(0xFF1C2026), surfaceContainerHigh=Color(0xFF2C323B), surfaceVariant=Color(0xFF2C323B),
        onSurface=Color(0xFFECEEF2), onSurfaceVariant=Color(0xFFBCC3CE),outline=Color(0xFF5E6878),
        onBackground=Color(0xFFECEEF2), error=Color(0xFFF2A1A1))
    else lightColorScheme(primary=SpColors.Blue, onPrimary=Color.White,
        primaryContainer=Color(0xFFE2E9F4), onPrimaryContainer=Color(0xFF1C3257),
        secondary=Color(0xFFB74221),secondaryContainer=Color(0xFFE2E9F4),onSecondaryContainer=Color(0xFF1C3257), background=Color(0xFFFAF7EF), surface=Color(0xFFFFFFFF),
        surfaceContainer=Color(0xFFF0EDE3), surfaceContainerLow=Color(0xFFF5F1E7), surfaceContainerHigh=Color(0xFFECEEE3), surfaceVariant=Color(0xFFECEEE3),
        onSurface=Color(0xFF1F2430), onSurfaceVariant=Color(0xFF5B6270), outline=Color(0xFFC6CBD4))
    MaterialTheme(colorScheme=scheme, typography=Typography(
        headlineLarge=TextStyle(fontFamily=body,fontWeight=FontWeight.Bold,fontSize=30.sp,lineHeight=36.sp),
        headlineMedium=TextStyle(fontFamily=body,fontWeight=FontWeight.Bold,fontSize=26.sp,lineHeight=32.sp),
        titleLarge=TextStyle(fontFamily=body,fontWeight=FontWeight.Bold,fontSize=20.sp,lineHeight=26.sp),
        titleMedium=TextStyle(fontFamily=body,fontWeight=FontWeight.SemiBold,fontSize=16.sp,lineHeight=23.sp),
        bodyLarge=TextStyle(fontFamily=body,fontSize=16.sp,lineHeight=25.sp),
        bodyMedium=TextStyle(fontFamily=body,fontSize=14.sp,lineHeight=21.sp),
        bodySmall=TextStyle(fontFamily=body,fontSize=12.sp,lineHeight=18.sp),
        labelLarge=TextStyle(fontFamily=body,fontWeight=FontWeight.Bold,fontSize=14.sp,lineHeight=20.sp),
        labelMedium=TextStyle(fontFamily=body,fontWeight=FontWeight.SemiBold,fontSize=12.sp,lineHeight=17.sp),
        labelSmall=TextStyle(fontFamily=body,fontWeight=FontWeight.SemiBold,fontSize=11.sp,lineHeight=16.sp)
    ),content={ CompositionLocalProvider(LocalDarkTheme provides dark) { content() } })
}
