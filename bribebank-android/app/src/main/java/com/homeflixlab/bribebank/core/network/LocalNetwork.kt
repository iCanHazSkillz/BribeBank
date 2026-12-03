package com.homeflixlab.bribebank.core.network

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android 17 "local network protection": apps targeting API 37 need the runtime permission
 * ACCESS_LOCAL_NETWORK to open connections to LAN addresses (192.168.x.x, 10.x, *.local...).
 * Without it, connections to a self-hosted server on the home network fail, even though the
 * browser (which holds the permission) works. Loopback (`localhost`, adb reverse) is exempt.
 */
interface LocalNetworkPermission {
    /** True when the OS will let the app reach LAN hosts (granted, or not enforced on this device). */
    fun isGranted(): Boolean

    companion object {
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}

@Singleton
class AndroidLocalNetworkPermission @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocalNetworkPermission {
    override fun isGranted(): Boolean =
        Build.VERSION.SDK_INT < ENFORCED_FROM_SDK ||
            ContextCompat.checkSelfPermission(context, LocalNetworkPermission.PERMISSION) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val ENFORCED_FROM_SDK = 37
    }
}

object LocalAddresses {

    /**
     * Whether [host] points at the local network. Resolves names (DNS is not restricted), so a
     * domain that resolves to a LAN IP on the home network counts as local too.
     */
    suspend fun resolvesToLocalNetwork(host: String, ioDispatcher: CoroutineDispatcher): Boolean =
        withContext(ioDispatcher) {
            val addresses = runCatching { InetAddress.getAllByName(host.trim('[', ']')).toList() }.getOrNull()
            if (addresses.isNullOrEmpty()) looksLocal(host) else addresses.any(::isLocalNetworkAddress)
        }

    /** LAN address that needs the permission; loopback is exempt. */
    fun isLocalNetworkAddress(address: InetAddress): Boolean = when {
        address.isLoopbackAddress -> false
        address.isSiteLocalAddress || address.isLinkLocalAddress -> true // 10/8, 172.16/12, 192.168/16, 169.254/16, fe80::/10
        address is Inet6Address -> (address.address[0].toInt() and 0xFE) == 0xFC // fc00::/7 unique local
        address is Inet4Address -> false
        else -> false
    }

    /** Name-based guess used only when the host cannot be resolved. */
    fun looksLocal(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost") return false
        return h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa") || h.endsWith(".internal") || '.' !in h
    }
}
