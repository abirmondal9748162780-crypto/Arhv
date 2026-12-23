package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MoonDarkColorScheme = darkColorScheme(
  primary = LunarBlue,
  onPrimary = ObsidianVoid,
  primaryContainer = LunarBlueDeep,
  onPrimaryContainer = MoonPearl,
  secondary = AuroraViolet,
  onSecondary = ObsidianVoid,
  secondaryContainer = MoonlitSurfaceElevated,
  onSecondaryContainer = MoonPearl,
  tertiary = FrostCyan,
  onTertiary = ObsidianVoid,
  background = ObsidianVoid,
  onBackground = MoonPearl,
  surface = MidnightIndigo,
  onSurface = MoonPearl,
  surfaceVariant = MoonlitSurface,
  onSurfaceVariant = SilverMist,
  outline = FrostGlassBorder,
  error = CallEndRed,
  onError = MoonPearl,
)

private val MoonShapes = Shapes(
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun MoonAITheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = MoonDarkColorScheme,
    typography = MoonTypography,
    shapes = MoonShapes,
    content = content,
  )
}
