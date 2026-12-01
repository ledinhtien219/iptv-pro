package com.turboiptv.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TurboDarkColorScheme = darkColorScheme(
  primary = TurboCyan,
  onPrimary = TurboOnCyan,
  secondary = TurboCyanBright,
  onSecondary = TurboOnCyan,
  background = TurboBgDeep,
  onBackground = TurboTextPrimary,
  surface = TurboSurfaceCard,
  onSurface = TurboTextPrimary,
  surfaceVariant = TurboSurfaceElevated,
  onSurfaceVariant = TurboTextSecondary,
  outline = TurboBorderSubtle,
  error = TurboLiveRed,
  onError = TurboTextPrimary,
)

@Composable
fun TurboIPTVTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = TurboDarkColorScheme,
    typography = TurboTypography,
    content = content,
  )
}
