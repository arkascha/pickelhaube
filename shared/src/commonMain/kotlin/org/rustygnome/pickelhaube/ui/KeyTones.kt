package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import org.rustygnome.pickelhaube.platform.LocalAppPlatform

/**
 * The keypad's tones, as a phone's dial pad plays them: the key's DTMF tone, briefly, on this phone
 * only – the box dials the number on its own, nothing of this goes into the call.
 */
interface KeyTonePlayer {
    fun play(key: Char)

    /** Lets go of what playing needed. */
    fun release()
}

/** The keypad's tones while [enabled] (switched on in the settings); null otherwise. */
@Composable
fun rememberKeyTones(enabled: Boolean): KeyTonePlayer? {
    val platform = LocalAppPlatform.current
    val tones = remember(enabled) { if (enabled) platform.newKeyTonePlayer() else null }
    DisposableEffect(tones) { onDispose { tones?.release() } }
    return tones
}
