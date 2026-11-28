package org.rustygnome.pickelhaube.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp

/** The smaller side of the window (Android's "smallest width"): 600 dp and more on a tablet. */
@Composable
fun smallestScreenWidth(): Dp {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { minOf(size.width, size.height).toDp() }
}
