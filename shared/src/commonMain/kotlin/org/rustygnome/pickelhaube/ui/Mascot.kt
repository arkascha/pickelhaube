package org.rustygnome.pickelhaube.ui

import org.jetbrains.compose.resources.DrawableResource
import org.rustygnome.pickelhaube.platform.LocalAppPlatform
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*

/**
 * The poses of the mascot, the app icon's helmet as a little character (drawn by
 * art/mascot/generate.py): the welcome tour's, the dialer title's, and those of a call in the dialer.
 */
enum class MascotPose {
    WAVING, CLIPBOARD, SEARCHING, TYPING, PUZZLED, CHEERING,

    /** The box rings the user's phone. */
    RINGING,

    /** The other side is being called. */
    LISTENING,

    /** Connected. */
    TALKING,

    /** At rest, in the dialer's title. */
    IDLE,

    /** Nodding, in the dialer's title, as the dialer is pulled down: eyes down. */
    NODDING,
}

val MascotPose.drawable: DrawableResource
    get() = when (this) {
        MascotPose.WAVING -> Res.drawable.mascot_waving
        MascotPose.CLIPBOARD -> Res.drawable.mascot_clipboard
        MascotPose.SEARCHING -> Res.drawable.mascot_searching
        MascotPose.TYPING -> Res.drawable.mascot_typing
        MascotPose.PUZZLED -> Res.drawable.mascot_puzzled
        MascotPose.CHEERING -> Res.drawable.mascot_cheering
        MascotPose.RINGING -> Res.drawable.mascot_ringing
        MascotPose.LISTENING -> Res.drawable.mascot_listening
        MascotPose.TALKING -> Res.drawable.mascot_talking
        MascotPose.IDLE -> Res.drawable.mascot_idle
        MascotPose.NODDING -> Res.drawable.mascot_nodding
    }

/** The pose with its eyes closed, for a blink; null: the pose does not blink (its eyes are closed or squinted already). */
val MascotPose.blinkDrawable: DrawableResource?
    get() = when (this) {
        MascotPose.WAVING -> Res.drawable.mascot_waving_blink
        MascotPose.CLIPBOARD -> Res.drawable.mascot_clipboard_blink
        MascotPose.SEARCHING -> Res.drawable.mascot_searching_blink
        MascotPose.TYPING -> Res.drawable.mascot_typing_blink
        MascotPose.RINGING -> Res.drawable.mascot_ringing_blink
        MascotPose.LISTENING -> Res.drawable.mascot_listening_blink
        MascotPose.IDLE -> Res.drawable.mascot_idle_blink
        MascotPose.PUZZLED, MascotPose.CHEERING, MascotPose.TALKING, MascotPose.NODDING -> null
    }

/** Whether the system plays animations (Android's animator duration scale is not off). */
@Composable
fun rememberAnimationsOn(): Boolean {
    val platform = LocalAppPlatform.current
    return remember { platform.animationsEnabled }
}

/** Whether the mascot in [pose] has its eyes closed just now: a blink every few seconds, while [animate]. */
@Composable
fun rememberBlinking(pose: MascotPose, animate: Boolean): Boolean {
    var blinking by remember { mutableStateOf(false) }
    LaunchedEffect(pose, animate) {
        blinking = false
        if (!animate || pose.blinkDrawable == null) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(2000, 4500))
            blinking = true
            delay(160)
            blinking = false
        }
    }
    return blinking
}

/** How big the mascot is above a dialog's title. */
internal val DIALOG_MASCOT_SIZE = 80.dp

/**
 * The mascot in [pose] as a dialog's icon, above its title – in place of a plain Material symbol,
 * blinking like everywhere else. Decorative: the title says what it is about.
 */
@Composable
internal fun DialogMascot(pose: MascotPose) {
    val blinking = rememberBlinking(pose, rememberAnimationsOn())
    Image(
        painterResource(if (blinking) pose.blinkDrawable ?: pose.drawable else pose.drawable),
        contentDescription = null,
        modifier = Modifier.size(DIALOG_MASCOT_SIZE),
    )
}

/**
 * A dialog's title under the [DialogMascot]: centred like the mascot above it – also when it wraps
 * onto a second line, which Material's dialog would leave aligned to the start.
 */
@Composable
internal fun DialogTitle(text: String) {
    Text(text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}
