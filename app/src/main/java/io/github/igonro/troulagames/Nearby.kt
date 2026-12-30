package io.github.igonro.troulagames

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val SERVICE_TYPE = "_troulagames._tcp."
private const val HOTSPOT_POLL_MS = 5_000L
private const val NETWORK_SETTLE_MS = 250L

/** Interfaces que no llevan a otros móviles cercanos: datos móviles y VPN. */
private val FarInterfaces = listOf("rmnet", "ccmni", "tun", "ppp", "dummy", "pdp", "clat", "v4-")

data class NearbyRoom(val name: String, val address: String)

internal data class NetworkSnapshot(val local: Boolean, val far: Boolean, val interfaceName: String?, val addresses: List<String>)

internal fun siteLocalIpv4(addresses: Iterable<InetAddress>): List<String> =
    addresses.filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.mapNotNull { it.hostAddress }

private fun interfaceAddresses(excludedInterfaces: Set<String>): List<String> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { network ->
        network.isUp && !network.isLoopback &&
            network.name !in excludedInterfaces &&
            FarInterfaces.none { network.name.startsWith(it) }
    }
    .flatMap { siteLocalIpv4(it.inetAddresses.toList()) }

/** Combina redes locales gestionadas con el respaldo de interfaces (zona wifi), descartando datos móviles y VPN. */
internal fun resolveLocalAddresses(
    networks: Collection<NetworkSnapshot>,
    fallback: (excludedInterfaces: Set<String>) -> List<String> = ::interfaceAddresses,
): Pair<List<String>, Boolean> {
    val preferred = mutableListOf<String>()
    val excluded = mutableSetOf<String>()
    for (network in networks) {
        if (network.far) network.interfaceName?.let(excluded::add)
        else if (network.local) preferred += network.addresses
    }
    return (preferred + fallback(excluded)).distinct() to preferred.isNotEmpty()
}

/** Direcciones de este móvil en las redes locales, para entrar a mano si la sala no aparece. */
fun localAddresses(): List<String> = interfaceAddresses(emptySet())

/**
 * Observa las direcciones locales de este móvil. Con wifi o Ethernet activo solo reacciona a avisos de [ConnectivityManager];
 * sin ellos, revisa periódicamente las interfaces por si se activa una zona wifi desde los ajustes.
 */
fun observeLocalAddresses(context: Context, refreshMs: Long = HOTSPOT_POLL_MS): Flow<List<String>> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val tracked = HashMap<Network, Pair<NetworkCapabilities?, LinkProperties?>>()
    val updates = Channel<Unit>(Channel.CONFLATED)

    fun snapshot(): Pair<List<String>, Boolean> {
        val snapshots = synchronized(tracked) {
            tracked.values.mapNotNull { (caps, props) ->
                if (caps == null || props == null) return@mapNotNull null
                val far = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                val local = !far && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                NetworkSnapshot(local, far, props.interfaceName, if (local) siteLocalIpv4(props.linkAddresses.map { it.address }) else emptyList())
            }
        }
        return resolveLocalAddresses(snapshots)
    }

    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            synchronized(tracked) { tracked[network] = networkCapabilities to tracked[network]?.second }
            updates.trySend(Unit)
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            synchronized(tracked) { tracked[network] = tracked[network]?.first to linkProperties }
            updates.trySend(Unit)
        }

        override fun onLost(network: Network) {
            synchronized(tracked) { tracked.remove(network) }
            updates.trySend(Unit)
        }
    }

    val registered = manager != null && runCatching {
        manager.registerNetworkCallback(NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), callback)
    }.isSuccess

    val emitter = launch(Dispatchers.IO) {
        while (true) {
            val (addresses, hasManaged) = snapshot()
            send(addresses)
            if (hasManaged) updates.receive() else withTimeoutOrNull(refreshMs) { updates.receive() }
        }
    }

    awaitClose {
        emitter.cancel()
        updates.close()
        if (registered) manager.unregisterSafely(callback)
    }
}.distinctUntilChanged()

internal fun ConnectivityManager.unregisterSafely(callback: ConnectivityManager.NetworkCallback) {
    try {
        unregisterNetworkCallback(callback)
    } catch (_: IllegalArgumentException) {
        // Ya se había soltado.
    }
}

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
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var stopped = false

    // Antes de Android 14 solo se admite una consulta de resolución a la vez.
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var activeNetwork: Network? = currentLocalNetwork()
    private var listener: NsdManager.DiscoveryListener? = null
    internal var generation = 0
        private set
    private val restartPending = Runnable { if (!stopped) startDiscovery() }

    private fun currentLocalNetwork(): Network? {
        val manager = connectivity ?: return null
        val active = manager.activeNetwork ?: return null
        val caps = manager.getNetworkCapabilities(active) ?: return null
        val local = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return active.takeIf { local && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
    }

    internal val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handler.post {
                if (stopped || activeNetwork == network) return@post
                activeNetwork = network
                clearDiscovery()
                handler.postDelayed(restartPending, NETWORK_SETTLE_MS)
            }
        }

        override fun onLost(network: Network) {
            handler.post {
                if (stopped || activeNetwork != network) return@post
                activeNetwork = null
                clearDiscovery()
            }
        }
    }
    private val watchingNetwork: Boolean

    init {
        startDiscovery()
        watchingNetwork = connectivity != null && runCatching {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            connectivity.registerNetworkCallback(request, networkCallback)
        }.isSuccess
    }

    private fun startDiscovery() {
        val gen = ++generation
        val current = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(type: String, errorCode: Int) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                handler.post {
                    if (stopped || gen != generation) return@post
                    pending += info
                    resolveNext()
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                handler.post {
                    if (stopped || gen != generation) return@post
                    rooms.removeAll { it.name == info.serviceName }
                }
            }
        }
        listener = current
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, current)
    }

    private fun clearDiscovery() {
        generation++
        handler.removeCallbacks(restartPending)
        listener?.let { current -> nsd.safely { stopServiceDiscovery(current) } }
        listener = null
        rooms.clear()
        pending.clear()
        resolving = false
    }

    @Suppress("DEPRECATION") // La alternativa exige Android 14.
    private fun resolveNext() {
        if (stopped || resolving) return
        val info = pending.removeFirstOrNull() ?: return
        resolving = true
        val gen = generation
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = resolved(gen, null)
                override fun onServiceResolved(info: NsdServiceInfo) = resolved(gen, info)
            },
        )
    }

    @Suppress("DEPRECATION")
    internal fun resolved(origin: Int, info: NsdServiceInfo?) {
        handler.post {
            if (stopped || origin != generation) return@post
            val address = info?.host?.hostAddress
            if (address != null && rooms.none { it.address == address }) rooms += NearbyRoom(info.serviceName, address)
            resolving = false
            resolveNext()
        }
    }

    fun stop() {
        if (stopped) return
        stopped = true
        handler.removeCallbacksAndMessages(null)
        if (watchingNetwork) connectivity?.unregisterSafely(networkCallback)
        clearDiscovery()
    }
}

/** Android lanza un error si el anuncio o la búsqueda no llegaron a empezar. */
private inline fun NsdManager.safely(block: NsdManager.() -> Unit) = try {
    block()
} catch (_: IllegalArgumentException) {
    // No había nada que detener.
}
