package org.rustygnome.pickelhaube.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** iOS has no colours of the wallpaper for apps: the app's own. */
@Composable
internal actual fun dynamicColorScheme(dark: Boolean): ColorScheme? = null
