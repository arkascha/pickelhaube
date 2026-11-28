package org.rustygnome.pickelhaube.data

import android.content.Context
import org.rustygnome.pickelhaube.platform.AndroidPreferences

/** The app's settings, in its SharedPreferences. */
fun SettingsRepository(context: Context): SettingsRepository = SettingsRepository(
    AndroidPreferences(context, SettingsRepository.SETTINGS_NAME),
    callLogAvailable = DeviceCallLog.available,
)
