package com.cardtocash.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cardtocash.core.i18n.AppLanguage
import com.cardtocash.core.i18n.LocalAppLanguage
import com.cardtocash.core.i18n.LocalStrings
import com.cardtocash.core.i18n.stringsFor

object AppColors {
    val Primary = Color(0xFF0F4C81)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFD6E6F7)
    val Secondary = Color(0xFF0B7A75)
    val SecondaryContainer = Color(0xFFD0F0EE)
    val Background = Color(0xFFF6F8FB)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceVariant = Color(0xFFEEF2F6)
    val Emerald = Color(0xFF15803D)
    val EmeraldBg = Color(0xFFDCFCE7)
    val Amber = Color(0xFFB45309)
    val AmberBg = Color(0xFFFEF3C7)
    val Red = Color(0xFFB91C1C)
    val RedBg = Color(0xFFFEE2E2)
    val Blue = Color(0xFF1D4ED8)
    val BlueBg = Color(0xFFDBEAFE)
    val MutedText = Color(0xFF5B6472)
}

private val LightColors = lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.OnPrimary,
    primaryContainer = AppColors.PrimaryContainer,
    secondary = AppColors.Secondary,
    secondaryContainer = AppColors.SecondaryContainer,
    background = AppColors.Background,
    surface = AppColors.Surface,
    surfaceVariant = AppColors.SurfaceVariant,
    error = AppColors.Red,
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun CardToCashTheme(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalStrings provides stringsFor(language)
    ) {
        MaterialTheme(
            colorScheme = LightColors,
            typography = AppTypography,
            content = content
        )
    }
}
