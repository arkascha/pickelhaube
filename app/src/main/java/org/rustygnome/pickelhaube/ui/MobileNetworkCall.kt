package org.rustygnome.pickelhaube.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rustygnome.pickelhaube.MainActivity
import org.rustygnome.pickelhaube.R
import org.rustygnome.pickelhaube.data.MobileNetwork
import org.rustygnome.pickelhaube.tr064.DialingCodes

/** The country and area code of the box in use, for numbers handed to the mobile network ([MobileNetwork]). */
internal val LocalDialingCodes = staticCompositionLocalOf<DialingCodes?> { null }

/** None of the boxes is reachable: call buttons call via the mobile network instead, where they can. */
internal val LocalNoBoxReachable = compositionLocalOf { false }

/**
 * "Call via mobile network": a number handed to the phone's own dialer, which shows it ready to call –
 * pressing call there is still the user's. For when no box is reachable (away from home), or the box'
 * lines are down. Needs no permission.
 */
internal class MobileNetworkCall(private val context: Context, private val codes: DialingCodes?, val label: String) {

    /** The number as the mobile network is to dial it; null when it has no use there (see [MobileNetwork.number]). */
    fun number(raw: String): String? = MobileNetwork.number(raw, codes)

    /** A long-pressed number's menu entry; null for a number of the box itself. */
    fun action(raw: String): NumberAction? = number(raw)?.let { NumberAction(label) { start(context, it) } }

    /** Hands [raw] to the phone's dialer; nothing for a number of the box itself. */
    fun call(raw: String) {
        number(raw)?.let { start(context, it) }
    }

    companion object {
        /** Whether the device can call through a mobile network at all – not a tablet with Wi-Fi only. */
        fun available(context: Context): Boolean = context.packageManager.hasSystemFeature(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PackageManager.FEATURE_TELEPHONY_CALLING
            else PackageManager.FEATURE_TELEPHONY,
        )

        /**
         * Opens the default phone app with [number]. Named explicitly: Pickelhaube takes tel: links itself,
         * so a plain link could come straight back here. Without a default one, a choice without Pickelhaube.
         */
        private fun start(context: Context, number: String) {
            val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
            val dialer = runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
                ?.takeIf { it != context.packageName }
            val intent = if (dialer != null) {
                dial.setPackage(dialer)
            } else {
                Intent.createChooser(dial, null)
                    .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
            }
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.call_via_mobile_network_none, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** "Call via mobile network" on this device, by the rules of the box in use; null where the device cannot call. */
@Composable
internal fun rememberMobileNetworkCall(): MobileNetworkCall? {
    val context = LocalContext.current
    val codes = LocalDialingCodes.current
    val label = stringResource(R.string.call_via_mobile_network)
    return remember(context, codes, label) {
        if (MobileNetworkCall.available(context)) MobileNetworkCall(context, codes, label) else null
    }
}

/**
 * The handset of a call button; [viaMobile]: with the signal bars in its free upper corner, for a call
 * via the mobile network instead of the box – as Android marks Wi-Fi calling.
 */
@Composable
internal fun CallIcon(contentDescription: String?, viaMobile: Boolean, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Box(modifier) {
        Icon(Icons.Default.Call, contentDescription, tint = tint, modifier = Modifier.fillMaxSize())
        if (viaMobile) {
            Icon(
                MobileNetworkIcon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxSize(0.5f)
                    .offset(x = 2.dp, y = (-2).dp),
            )
        }
    }
}

/** Material "signal_cellular_alt" glyph (Apache 2.0): a call through the mobile network. */
internal val MobileNetworkIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SignalCellularAlt",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes("M17,4h3v16h-3V4zM5,14h3v6H5v-6zM11,9h3v11h-3V9z"),
        fill = SolidColor(Color.Black),
    ).build()
}
