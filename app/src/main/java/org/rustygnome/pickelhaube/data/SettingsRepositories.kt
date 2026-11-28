package org.rustygnome.pickelhaube.data

import android.content.Context
import org.rustygnome.pickelhaube.platform.AndroidPreferences
import org.rustygnome.pickelhaube.tr064.BoxDiscovery
import org.rustygnome.pickelhaube.tr064.currentGateway

/** The app's settings, in its SharedPreferences. */
fun SettingsRepository(context: Context): SettingsRepository = SettingsRepository(
    AndroidPreferences(context, SettingsRepository.SETTINGS_NAME),
    callLogAvailable = DeviceCallLog.available,
)

/** The configured box reachable from the current network (see [BoxRecognition.reachableBox]). */
suspend fun BoxRecognition.reachableBox(context: Context, settings: SettingsRepository): BoxProfile? =
    reachableBox(BoxDiscovery.currentGateway(context), settings)
