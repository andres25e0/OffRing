package com.example.offring.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.offring.domain.Appearance

/** Pares claro / oscuro definidos en RV-03. Ningún color dinámico los sustituye. */
@Immutable
data class OffRingColors(
    val background: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val action: Color,
    val onAction: Color,
    val selection: Color,
    val pause: Color,
    val pauseContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val border: Color,
    val neutralContainer: Color,
    val isDark: Boolean,
)

val LightPalette = OffRingColors(
    background = Color(0xFFF5F8FA),
    card = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF17334F),
    textSecondary = Color(0xFF465F70),
    action = Color(0xFF006E68),
    onAction = Color(0xFFFFFFFF),
    selection = Color(0xFFDCF5EF),
    pause = Color(0xFF784500),
    pauseContainer = Color(0xFFFFEBC7),
    error = Color(0xFFA62F32),
    errorContainer = Color(0xFFFBE9E9),
    border = Color(0xFFD7E2E8),
    neutralContainer = Color(0xFFE6EDF1),
    isDark = false,
)

val DarkPalette = OffRingColors(
    background = Color(0xFF101B24),
    card = Color(0xFF1C2B37),
    textPrimary = Color(0xFFF1F7FA),
    textSecondary = Color(0xFFB8CBD6),
    action = Color(0xFF71E4CF),
    onAction = Color(0xFF073B35),
    selection = Color(0xFF173E3A),
    pause = Color(0xFFFFD48B),
    pauseContainer = Color(0xFF45330F),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF4A2427),
    border = Color(0xFF34495A),
    neutralContainer = Color(0xFF263845),
    isDark = true,
)

private fun OffRingColors.toScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = action, onPrimary = onAction,
        primaryContainer = selection, onPrimaryContainer = textPrimary,
        secondary = textSecondary, onSecondary = card,
        secondaryContainer = selection, onSecondaryContainer = textPrimary,
        tertiary = pause, onTertiary = card,
        tertiaryContainer = pauseContainer, onTertiaryContainer = textPrimary,
        background = background, onBackground = textPrimary,
        surface = background, onSurface = textPrimary,
        surfaceVariant = neutralContainer, onSurfaceVariant = textSecondary,
        surfaceContainerLowest = card, surfaceContainerLow = card, surfaceContainer = card,
        surfaceContainerHigh = card, surfaceContainerHighest = neutralContainer,
        surfaceBright = card, surfaceDim = background,
        inverseSurface = textPrimary, inverseOnSurface = background, inversePrimary = if (isDark) LightPalette.action else DarkPalette.action,
        error = error, onError = card, errorContainer = errorContainer, onErrorContainer = textPrimary,
        outline = textSecondary, outlineVariant = border, scrim = Color.Black,
    )
}

/** RV-07: 26/34 títulos, 22/30 estado, 16/24 cuerpo y botones, 14/20 apoyo. Tipografía del sistema. */
private val breaking = TextStyle(lineBreak = LineBreak.Paragraph, hyphens = Hyphens.Auto)

val OffRingTypography = Typography(
    headlineMedium = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    titleLarge = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp),
    headlineSmall = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    titleMedium = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodySmall = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    labelMedium = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = breaking.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
)

/** RV-06 y RV-08. */
object Dimens {
    val margin = 20.dp
    val base = 8.dp
    val section = 24.dp
    val corner = 16.dp
    val maxContent = 600.dp
    val touch = 48.dp
    val primaryButton = 56.dp
    val statusBadge = 96.dp
}

val LocalOffRingColors = staticCompositionLocalOf { LightPalette }

/** true si el sistema desactivó animaciones (escala de duración 0). */
val LocalReducedMotion = staticCompositionLocalOf { false }

object OffRingTheme {
    val colors: OffRingColors @Composable get() = LocalOffRingColors.current
}

/** Transiciones de 150 a 250 ms (RV-10); ninguna si el sistema pide movimiento reducido. */
fun <T> motionSpec(reducedMotion: Boolean, durationMillis: Int = 200): FiniteAnimationSpec<T> =
    if (reducedMotion) snap() else tween(durationMillis.coerceIn(150, 250))

fun systemAnimationsDisabled(context: Context): Boolean =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
        .getOrDefault(false)

@Composable
fun isDarkTheme(appearance: Appearance?): Boolean = when (appearance) {
    Appearance.DARK -> true
    Appearance.LIGHT -> false
    Appearance.SYSTEM, null -> isSystemInDarkTheme()
}

@Composable
fun OffRingTheme(
    appearance: Appearance?,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(appearance)
    val palette = if (dark) DarkPalette else LightPalette
    val view = LocalView.current
    val context = LocalContext.current
    if (!view.isInEditMode) {
        SideEffect {
            context.findActivity()?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    val scheme = remember(palette) { palette.toScheme() }
    CompositionLocalProvider(LocalOffRingColors provides palette, LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OffRingTypography,
            shapes = Shapes(
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(Dimens.corner),
                large = RoundedCornerShape(Dimens.corner),
                extraLarge = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
