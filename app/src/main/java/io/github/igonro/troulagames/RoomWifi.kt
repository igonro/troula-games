package io.github.igonro.troulagames

import android.Manifest
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun requestedWifiPermissions(context: Context): Array<String> {
    val permissions = wifiPermissions()
    return if (Build.VERSION.SDK_INT >= 37 && !canUseLocalNetwork(context))
        permissions + Manifest.permission.ACCESS_LOCAL_NETWORK else permissions
}

fun wifiPermissions() = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
else arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

@Suppress("DEPRECATION")
fun hasActiveVpn(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return manager.allNetworks.any { manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
}

/** Solo se enseña en pantalla. Nunca se envía al buzón ni se guarda en el perfil. */
class WifiTicket(val ssid: String, val password: String, val address: String) {
    val invitation get() = "TROULA1\n$address\n$ssid\n$password"
    private fun escape(value: String) = buildString {
        for (c in value) {
            if (c in "\\,;:\"") append('\\')
            append(c)
        }
    }
    val wifi get() = "WIFI:T:WPA;S:${escape(ssid)};P:${escape(password)};;"

    companion object {
        fun parse(text: String): WifiTicket? {
            val parts = text.split('\n', limit = 5)
            if (parts.size != 4 || parts[0] != "TROULA1") return null
            val (_, ip, name, key) = parts
            if (!privateAddress(ip) || name.isBlank() || name.toByteArray().size > 32 ||
                key.length !in 8..63 || key.any { it.code !in 32..126 }) return null
            return WifiTicket(name, key, ip)
        }
    }
}

fun privateAddress(ip: String): Boolean {
    if (!validAddress(ip) || ip.any { it !in "0123456789." }) return false
    return ip.startsWith("10.") || ip.startsWith("192.168.") ||
        ip.startsWith("172.") && ip.split('.')[1].toInt() in 16..31
}

/** La reserva pertenece a la sala, no a la pantalla de invitación. */
class RoomWifi(private val context: Context, private val scope: CoroutineScope) {
    private val handler = Handler(Looper.getMainLooper())
    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var request: ConnectivityManager.NetworkCallback? = null
    @Volatile private var connected: Network? = null

    /** Si cambia la red durante una reconexión no se debe marcar por datos móviles. */
    fun socket() = connected?.socketFactory?.createSocket() ?: throw java.io.IOException("Wifi desconectado")

    private var generation = 0
    private var starting = false
    var ticket by mutableStateOf<WifiTicket?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    // Desde Android 15 también puede aparecer la propia red del anfitrión en ConnectivityManager.
    @Suppress("DEPRECATION")
    private suspend fun addresses() = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val clients = manager?.allNetworks.orEmpty().mapNotNull { network ->
            val caps = manager?.getNetworkCapabilities(network)
            if (Build.VERSION.SDK_INT >= 35 && caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_LOCAL_NETWORK) == true &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) null
            else manager?.getLinkProperties(network)?.interfaceName
        }
        try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback && it.name !in clients }
                .flatMap { iface -> siteLocalIpv4(iface.inetAddresses.toList()).map { iface.name to it } }
                .toSet()
        } catch (_: java.net.SocketException) { emptySet() }
    }

    fun host() {
        if (busy || ticket != null) return
        if (starting) {
            error = "Espera a que Android termine de apagar la red y vuelve a intentarlo."
            return
        }
        busy = true
        error = null
        val id = ++generation
        fun failed() {
            if (id != generation) return
            close()
            error = "No se pudo mantener el wifi. Comprueba los permisos, el wifi y la ubicación del móvil."
        }
        scope.launch {
            val before = addresses()
            if (id != generation) return@launch
            val callback = object : WifiManager.LocalOnlyHotspotCallback() {
                @Suppress("DEPRECATION")
                override fun onStarted(result: WifiManager.LocalOnlyHotspotReservation) {
                    starting = false
                    if (id != generation) return result.close()
                    reservation = result
                    val name: String?
                    val key: String?
                    if (Build.VERSION.SDK_INT >= 30) {
                        val config = result.softApConfiguration
                        name = config.ssid
                        key = config.passphrase
                    } else {
                        val config = result.wifiConfiguration
                        name = config?.SSID
                        key = config?.preSharedKey
                    }
                    if (name == null || key == null) return failed()
                    scope.launch find@{
                        repeat(20) {
                            val candidates = addresses()
                            val ip = (candidates - before).singleOrNull()?.second
                            if (id != generation) return@find
                            if (ip != null) {
                                ticket = WifiTicket(name, key, ip)
                                busy = false
                                return@find
                            }
                            delay(300)
                        }
                        failed()
                    }
                }
                override fun onFailed(reason: Int) { starting = false; failed() }
                override fun onStopped() = failed()
            }
            try {
                val manager = context.getSystemService(WifiManager::class.java) ?: return@launch failed()
                starting = true
                manager.startLocalOnlyHotspot(callback, handler)
            } catch (_: SecurityException) {
                starting = false
                failed()
            } catch (_: IllegalStateException) {
                starting = false
                failed()
            } catch (_: UnsupportedOperationException) {
                starting = false
                failed()
            }
        }
    }

    fun connect(info: WifiTicket, ready: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (request !== this) return
                connected = network
                if (!busy) return
                busy = false
                ready()
            }
            override fun onLost(network: Network) {
                if (request === this && connected == network) connected = null
            }
            override fun onUnavailable() {
                if (request !== this) return
                request = null
                busy = false
                error = "No se pudo entrar en el wifi. Acércate al anfitrión, comprueba el wifi o usa «Entrar sin la app»."
            }
        }
        try {
            val spec = WifiNetworkSpecifier.Builder().setSsid(info.ssid).setWpa2Passphrase(info.password).build()
            val network = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(spec).build()
            request = callback
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return callback.onUnavailable()
            manager.requestNetwork(network, callback, handler, 60_000)
        } catch (_: RuntimeException) {
            request = callback
            callback.onUnavailable()
        }
    }

    fun close() {
        generation++
        request?.let { context.getSystemService(ConnectivityManager::class.java)?.unregisterSafely(it) }
        request = null
        connected = null
        reservation?.close()
        reservation = null
        ticket = null
        busy = false
        error = null
    }
}
