package org.rustygnome.pickelhaube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import org.jetbrains.compose.resources.stringResource
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.ui.WebPages

@Composable
fun PickelhaubeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    // The colours of the wallpaper where the system offers them (Android 12 and later); else the app's
    // own, from its icon (Palette.kt).
    val colors = dynamicColorScheme(dark) ?: if (dark) PickelhaubeDark else PickelhaubeLight
    // Links to Pickelhaube's web pages open them in the language of the app's texts, where there is one
    // (WebPages.localized) – every openUri through LocalUriHandler, whichever screen it is on.
    val language = stringResource(Res.string.web_language)
    val platform = LocalUriHandler.current
    val uriHandler = remember(platform, language) {
        object : UriHandler {
            override fun openUri(uri: String) = platform.openUri(WebPages.localized(uri, language))
        }
    }
    CompositionLocalProvider(LocalUriHandler provides uriHandler) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/** The system's colour scheme (from the wallpaper), where it has one; null elsewhere. */
@Composable
internal expect fun dynamicColorScheme(dark: Boolean): ColorScheme?
