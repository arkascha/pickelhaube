package org.rustygnome.pickelhaube.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import org.rustygnome.pickelhaube.platform.LocalAppPlatform
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import org.rustygnome.pickelhaube.resources.Res
import org.rustygnome.pickelhaube.resources.*
import org.rustygnome.pickelhaube.data.NetworkKind

/** The note in the dialer's title while none of the boxes is reachable, by the kind of network. */
@Composable
internal fun noBoxNotice(kind: NetworkKind?): String = stringResource(
    when (kind) {
        NetworkKind.NONE -> Res.string.notice_no_network
        NetworkKind.MOBILE -> Res.string.notice_mobile_data
        NetworkKind.LOCAL -> Res.string.notice_other_network
        NetworkKind.VPN -> Res.string.notice_vpn_no_box
        null -> Res.string.notice_no_known_box
    },
)

/**
 * Tapped on that note: why no box answers – the phone is not in the home network of any of them –,
 * and what helps: Wi-Fi at home, or a VPN into it from elsewhere. Leads to Android's VPN settings (or,
 * without any network, to the internet settings), or looks for the boxes again ([onSearchAgain]).
 */
@Composable
internal fun NotAtHomeDialog(kind: NetworkKind?, onSearchAgain: () -> Unit, onDismiss: () -> Unit) {
    val platform = LocalAppPlatform.current
    val noNetwork = kind == NetworkKind.NONE
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { DialogMascot(MascotPose.SEARCHING) },
        title = { DialogTitle(stringResource(if (noNetwork) Res.string.not_at_home_title_offline else Res.string.not_at_home_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.not_at_home_how))
                Text(
                    stringResource(
                        when (kind) {
                            NetworkKind.NONE -> Res.string.not_at_home_offline
                            NetworkKind.MOBILE -> Res.string.not_at_home_mobile
                            NetworkKind.VPN -> Res.string.not_at_home_vpn
                            NetworkKind.LOCAL, null -> Res.string.not_at_home_other_network
                        },
                    ),
                )
                // In a network where none of the boxes answers – maybe at home, with another cause.
                if (kind == NetworkKind.LOCAL || kind == NetworkKind.VPN || kind == null) {
                    WebHelpLink(stringResource(Res.string.web_help_connection), WebPages.FAQ_NO_CONNECTION)
                }
                OutlinedButton(onClick = {
                    platform.openNetworkSettings(vpn = !noNetwork)
                    onDismiss()
                }) {
                    Text(stringResource(if (noNetwork) Res.string.not_at_home_network_settings else Res.string.not_at_home_vpn_settings))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onSearchAgain() }) { Text(stringResource(Res.string.not_at_home_search_again)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) }
        },
    )
}
