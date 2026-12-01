package com.sanx.seqalarm.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sanx.seqalarm.model.AppThemeStyle
import com.sanx.seqalarm.model.AppearanceMode

data class SeqAlarmExtras(
    val waitingAccent: Color,
    val onWaitingAccent: Color,
    val waitingContainer: Color,
    val onWaitingContainer: Color,
    val successAccent: Color,
    val cardBorder: Color,
    val mutedTrack: Color
)

val LocalSeqAlarmExtras = staticCompositionLocalOf {
    SeqAlarmExtras(
        waitingAccent = Color(0xFFD97706),
        onWaitingAccent = Color.White,
        waitingContainer = Color(0xFFFEF3C7),
        onWaitingContainer = Color(0xFF78350F),
        successAccent = Color(0xFF059669),
        cardBorder = Color(0xFFE5E7EB),
        mutedTrack = Color(0xFFE5E7EB)
    )
}

private val IndigoLight = lightColorScheme(
    primary = Color(0xFF3B5BDB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDF2FF),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF4C6EF5),
    onSecondary = Color.White,
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFF1F3F9),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFD1D5DB),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val IndigoDark = darkColorScheme(
    primary = Color(0xFF748FFC),
    onPrimary = Color(0xFF0B1538),
    primaryContainer = Color(0xFF1E2952),
    onPrimaryContainer = Color(0xFFDBE4FF),
    secondary = Color(0xFF91A7FF),
    onSecondary = Color(0xFF0B1538),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF101218),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF1A1D26),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF2D313E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val AmberLight = lightColorScheme(
    primary = Color(0xFFD97706),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF78350F),
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFF3EFEA),
    onSurfaceVariant = Color(0xFF57534E),
    outline = Color(0xFFD6D3D1),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val AmberDark = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF231300),
    primaryContainer = Color(0xFF3A2406),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF231300),
    background = Color(0xFF11100E),
    onBackground = Color(0xFFF5F5F4),
    surface = Color(0xFF1A1815),
    onSurface = Color(0xFFF5F5F4),
    surfaceVariant = Color(0xFF26231F),
    onSurfaceVariant = Color(0xFFA8A29E),
    outline = Color(0xFF38332E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF047857),
    onSecondary = Color.White,
    background = Color(0xFFF5F8F6),
    onBackground = Color(0xFF111815),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111815),
    surfaceVariant = Color(0xFFE9F0EC),
    onSurfaceVariant = Color(0xFF475550),
    outline = Color(0xFFCBD5D0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val EmeraldDark = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF002116),
    primaryContainer = Color(0xFF0B3527),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF002116),
    background = Color(0xFF0E1311),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF151C19),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1F2A25),
    onSurfaceVariant = Color(0xFF9CAEA6),
    outline = Color(0xFF2E3D36),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val SeqTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 54.sp,
        lineHeight = 60.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    )
)

@Composable
fun SeqAlarmTheme(
    themeStyle: AppThemeStyle,
    appearanceMode: AppearanceMode,
    content: @Composable () -> Unit
) {
    val isDark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }

    val colorScheme: ColorScheme = when (themeStyle) {
        AppThemeStyle.INDIGO -> if (isDark) IndigoDark else IndigoLight
        AppThemeStyle.AMBER -> if (isDark) AmberDark else AmberLight
        AppThemeStyle.EMERALD -> if (isDark) EmeraldDark else EmeraldLight
    }

    val extras = if (isDark) {
        SeqAlarmExtras(
            waitingAccent = Color(0xFFF59E0B),
            onWaitingAccent = Color(0xFF231300),
            waitingContainer = Color(0xFF332207),
            onWaitingContainer = Color(0xFFFDE68A),
            successAccent = Color(0xFF34D399),
            cardBorder = colorScheme.outline.copy(alpha = 0.55f),
            mutedTrack = colorScheme.surfaceVariant
        )
    } else {
        SeqAlarmExtras(
            waitingAccent = Color(0xFFD97706),
            onWaitingAccent = Color.White,
            waitingContainer = Color(0xFFFEF3C7),
            onWaitingContainer = Color(0xFF78350F),
            successAccent = Color(0xFF059669),
            cardBorder = colorScheme.outline.copy(alpha = 0.65f),
            mutedTrack = colorScheme.surfaceVariant
        )
    }

    CompositionLocalProvider(LocalSeqAlarmExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SeqTypography,
            content = content
        )
    }
}

fun themePreviewPrimary(style: AppThemeStyle): Color = when (style) {
    AppThemeStyle.INDIGO -> Color(0xFF3B5BDB)
    AppThemeStyle.AMBER -> Color(0xFFD97706)
    AppThemeStyle.EMERALD -> Color(0xFF059669)
}
