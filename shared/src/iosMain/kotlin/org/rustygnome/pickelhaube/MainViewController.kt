package org.rustygnome.pickelhaube

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.coroutines.delay
import org.rustygnome.pickelhaube.data.SettingsRepository
import org.rustygnome.pickelhaube.platform.IosPlatform
import org.rustygnome.pickelhaube.platform.IosPreferences
import org.rustygnome.pickelhaube.ui.DialerViewModel
import org.rustygnome.pickelhaube.ui.PickelhaubeApp
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIViewController

/** The app's one screen on iOS: the shared UI, called from the Swift app (iosApp/). */
@Suppress("FunctionName", "unused") // called from Swift
fun MainViewController(): UIViewController {
    val platform = IosPlatform()
    val viewModel = DialerViewModel(platform, SettingsRepository(IosPreferences(SettingsRepository.SETTINGS_NAME)))
    // As Android's onStart and onStop: back in the foreground the network may have changed meanwhile;
    // left, "back" no longer leads to the picker left before.
    val center = NSNotificationCenter.defaultCenter
    center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) { _ ->
        viewModel.onForeground()
    }
    center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { _ ->
        viewModel.onLeftApp()
    }
    return ComposeUIViewController {
        Box(Modifier.fillMaxSize()) {
            PickelhaubeApp(viewModel, platform)
            ToastOverlay(platform)
        }
    }
}

/** iOS has no toasts: the note of [IosPlatform.showToast], near the bottom, for a few seconds. */
@Composable
private fun ToastOverlay(platform: IosPlatform) {
    val note = platform.toast.value
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) {
        val (text, long) = note ?: return@LaunchedEffect
        shown = text
        delay(if (long) 3_500 else 2_000)
        shown = null
        platform.toast.value = null
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 48.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible = shown != null, enter = fadeIn(), exit = fadeOut()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 4.dp,
                modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 480.dp),
            ) {
                Text(shown.orEmpty(), modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }
}
