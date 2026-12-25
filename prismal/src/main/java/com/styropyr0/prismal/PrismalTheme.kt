package com.styropyr0.prismal

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/**
 * Overrides whether Prismal components treat the surrounding UI as dark theme.
 *
 * When `null` (default), falls back to [isSystemInDarkTheme]. Provide this from
 * the host app's theme so in-app light/dark overrides match Prismal controls.
 */
val LocalPrismalDarkTheme = compositionLocalOf<Boolean?> { null }

/** Returns true when Prismal components should render with dark-theme styling. */
@Composable
fun isPrismalDarkTheme(): Boolean = LocalPrismalDarkTheme.current ?: isSystemInDarkTheme()
