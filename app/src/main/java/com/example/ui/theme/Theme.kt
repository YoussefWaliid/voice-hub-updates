package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

@Immutable
data class VoiceHubExtendedColors(
  val ok: Color,
  val okSoft: Color,
  val warn: Color,
  val bad: Color,
  val badSoft: Color,
  val badText: Color,
  val chip: Color,
  val well: Color,
  val capTop: Color,
  val capBottom: Color,
  val capOnTop: Color,
  val capOnBottom: Color,
  val terminalBg: Color,
  val onSoft: Color,
)

private val LightExtendedColors =
  VoiceHubExtendedColors(
    ok = LightOk,
    okSoft = LightOkSoft,
    warn = LightWarn,
    bad = LightBad,
    badSoft = LightBadSoft,
    badText = LightBadText,
    chip = LightChip,
    well = LightWell,
    capTop = LightCapTop,
    capBottom = LightCapBottom,
    capOnTop = LightCapOnTop,
    capOnBottom = LightCapOnBottom,
    terminalBg = TerminalBgLight,
    onSoft = LightPrimarySoft,
  )

private val DarkExtendedColors =
  VoiceHubExtendedColors(
    ok = DarkOk,
    okSoft = DarkOkSoft,
    warn = DarkWarn,
    bad = DarkBad,
    badSoft = DarkBadSoft,
    badText = DarkBadText,
    chip = DarkChip,
    well = DarkWell,
    capTop = DarkCapTop,
    capBottom = DarkCapBottom,
    capOnTop = DarkCapOnTop,
    capOnBottom = DarkCapOnBottom,
    terminalBg = TerminalBgDark,
    onSoft = DarkPrimarySoft,
  )

val LocalVoiceHubColors = staticCompositionLocalOf { DarkExtendedColors }

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color.White,
    primaryContainer = DarkPrimarySoft,
    onPrimaryContainer = DarkText,
    secondary = DarkOk,
    onSecondary = Color(0xFF052E16),
    secondaryContainer = DarkChip,
    onSecondaryContainer = DarkText,
    tertiary = DarkWarn,
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = DarkChip,
    onSurfaceVariant = DarkMuted,
    outline = DarkLine,
    outlineVariant = DarkLine,
    error = DarkBad,
    onError = Color.White,
    errorContainer = DarkBadSoft,
    onErrorContainer = DarkBadText,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = LightPrimarySoft,
    onPrimaryContainer = LightText,
    secondary = LightOk,
    onSecondary = Color.White,
    secondaryContainer = LightChip,
    onSecondaryContainer = LightText,
    tertiary = LightWarn,
    background = LightBg,
    onBackground = LightText,
    surface = LightCard,
    onSurface = LightText,
    surfaceVariant = LightChip,
    onSurfaceVariant = LightMuted,
    outline = LightLine,
    outlineVariant = LightLine,
    error = LightBad,
    onError = Color.White,
    errorContainer = LightBadSoft,
    onErrorContainer = LightBadText,
  )

@Composable
fun VoiceHubTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  language: AppLanguage = AppLanguage.ENGLISH,
  content: @Composable () -> Unit,
) {
  val isDark =
    when (themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
  val extendedColors = if (isDark) DarkExtendedColors else LightExtendedColors
  val appStrings = if (language == AppLanguage.ARABIC) ArabicStrings else EnglishStrings
  val layoutDir = if (language == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr

  CompositionLocalProvider(
    LocalVoiceHubColors provides extendedColors,
    LocalAppStrings provides appStrings,
    LocalLayoutDirection provides layoutDir,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = VoiceHubTypography,
      content = content,
    )
  }
}
