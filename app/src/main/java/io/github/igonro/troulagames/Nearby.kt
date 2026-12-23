package io.github.igonro.troulagames

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import java.net.Inet4Address
import java.net.NetworkInterface

private const val SERVICE_TYPE = "_troulagames._tcp."

/** Interfaces que no llevan a otros móviles cercanos: datos móviles y VPN. */
private val FarInterfaces = listOf("rmnet", "ccmni", "tun", "ppp", "dummy", "pdp", "clat", "v4-")

data class NearbyRoom(val name: String, val address: String)

/** Direcciones de este móvil en las redes locales, para entrar a mano si la sala no aparece. */
fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { network -> network.isUp && !network.isLoopback && FarInterfaces.none { network.name.startsWith(it) } }
    .flatMap { it.inetAddresses.toList() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .mapNotNull { it.hostAddress }

/** Desde Android 17 hay que pedir permiso para usar la red local. */
fun canUseLocalNetwork(context: Context) = Build.VERSION.SDK_INT < 37 ||
    context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

/** Anuncia una sala en la red local. */
class RoomAnnouncement(context: Context, name: String) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val listener = object : NsdManager.RegistrationListener {
        override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        override fun onServiceRegistered(info: NsdServiceInfo) = Unit
        override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
    }

    init {
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = SERVICE_TYPE
            port = ROOM_PORT
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun stop() = nsd.safely { unregisterService(listener) }
}

/** Busca salas en la red local. Se usa desde el hilo principal. */
class RoomSearch(context: Context) {
    val rooms = mutableStateListOf<NearbyRoom>()
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val handler = Handler(Looper.getMainLooper())

    // Los Android antiguos solo admiten una consulta a la vez.
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onStartDiscoveryFailed(type: String, errorCode: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit

        override fun onServiceFound(info: NsdServiceInfo) {
            handler.post {
                pending += info
                resolveNext()
            }
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            handler.post { rooms.removeAll { it.name == info.serviceName } }
        }
    }

    init {
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    @Suppress("DEPRECATION") // La alternativa exige Android 14.
    private fun resolveNext() {
        if (resolving) return
        val info = pending.removeFirstOrNull() ?: return
        resolving = true
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = resolved(null)
                override fun onServiceResolved(info: NsdServiceInfo) = resolved(info)
            },
        )
    }

    @Suppress("DEPRECATION")
    private fun resolved(info: NsdServiceInfo?) {
        handler.post {
            val address = info?.host?.hostAddress
            if (address != null && rooms.none { it.address == address }) rooms += NearbyRoom(info.serviceName, address)
            resolving = false
            resolveNext()
        }
    }

    fun stop() = nsd.safely { stopServiceDiscovery(listener) }
}

/** Android lanza un error si el anuncio o la búsqueda no llegaron a empezar. */
private inline fun NsdManager.safely(block: NsdManager.() -> Unit) = try {
    block()
} catch (_: IllegalArgumentException) {
    // No había nada que detener.
}
