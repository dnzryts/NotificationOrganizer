package com.notificationorganizer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notificationorganizer.domain.Category

// Brand: deep indigo with a warm amber accent.
private val Light = lightColorScheme(
    primary = Color(0xFF4338CA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E0FF),
    onPrimaryContainer = Color(0xFF15117A),
    secondary = Color(0xFFB7791F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE8C2),
    onSecondaryContainer = Color(0xFF3D2600),
    tertiary = Color(0xFF00897B),
    tertiaryContainer = Color(0xFFC8F2EC),
    onTertiaryContainer = Color(0xFF00201C),
    error = Color(0xFFD93A3B),
    errorContainer = Color(0xFFFFE1DE),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F7FB),
    surface = Color(0xFFF7F7FB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF0F0F7),
    surfaceContainerHigh = Color(0xFFEAEAF3),
    surfaceContainerHighest = Color(0xFFE3E3EE),
    surfaceVariant = Color(0xFFE6E6F0),
    onSurface = Color(0xFF191919),
    onSurfaceVariant = Color(0xFF5F5F6B),
    outlineVariant = Color(0xFFDADAE4),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFBDBBFF),
    onPrimary = Color(0xFF1E1786),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = Color(0xFFE0E0FF),
    secondary = Color(0xFFF5C26B),
    secondaryContainer = Color(0xFF5A3E00),
    onSecondaryContainer = Color(0xFFFFE8C2),
    tertiary = Color(0xFF6FD9C9),
    tertiaryContainer = Color(0xFF004F47),
    onTertiaryContainer = Color(0xFFC8F2EC),
    error = Color(0xFFFF8A80),
    errorContainer = Color(0xFF7A1E1E),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121217),
    surface = Color(0xFF121217),
    surfaceContainerLowest = Color(0xFF0D0D11),
    surfaceContainerLow = Color(0xFF1B1B22),
    surfaceContainer = Color(0xFF202028),
    surfaceContainerHigh = Color(0xFF292932),
    surfaceContainerHighest = Color(0xFF33333D),
    surfaceVariant = Color(0xFF2E2E38),
    onSurface = Color(0xFFEFEFEF),
    onSurfaceVariant = Color(0xFF9C9CA8),
    outlineVariant = Color(0xFF3A3A45),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val base = Typography()
private val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun NotificationOrganizerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/** Category colour, stepped for the current light/dark surface. */
val Category.color: Color
    @Composable
    get() = Color(if (isSystemInDarkTheme()) darkColorHex else colorHex)
