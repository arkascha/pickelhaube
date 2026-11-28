package org.rustygnome.pickelhaube.tr064

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address

/** IPv4 gateway of the current network – normally the FritzBox itself. */
suspend fun BoxDiscovery.currentGateway(context: Context): String? = withContext(Dispatchers.IO) {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@withContext null
    val network = cm.activeNetwork ?: return@withContext null
    val routes = cm.getLinkProperties(network)?.routes.orEmpty()
    routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
        ?.gateway?.hostAddress
}
