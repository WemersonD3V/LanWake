package io.github.lanwake.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.lanwake.data.Device
import io.github.lanwake.data.DeviceList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

object Mac {
    /** Aceita 00:11:22:33:44:55, 00-11-..., 0011.2233.4455 ou 001122334455. */
    fun parse(text: String): ByteArray? {
        val hex = text.trim().replace(Regex("[:\\-. ]"), "")
        if (!hex.matches(Regex("[0-9A-Fa-f]{12}"))) return null
        return ByteArray(6) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun format(text: String): String? =
        parse(text)?.joinToString(":") { "%02X".format(it) }
}

object Wol {
    fun magicPacket(mac: ByteArray, secureOn: ByteArray? = null): ByteArray {
        val size = 6 + 16 * 6 + (secureOn?.size ?: 0)
        val p = ByteArray(size)
        for (i in 0 until 6) p[i] = 0xFF.toByte()
        for (i in 0 until 16) System.arraycopy(mac, 0, p, 6 + i * 6, 6)
        secureOn?.let { System.arraycopy(it, 0, p, 6 + 16 * 6, it.size) }
        return p
    }

    /** Envia o pacote mágico. Lança exceção com a causa se falhar. */
    suspend fun send(context: Context, device: Device) = withContext(Dispatchers.IO) {
        val mac = Mac.parse(device.mac) ?: error("MAC inválido")
        val secure = device.secureOn.takeIf { it.isNotBlank() }?.let { Mac.parse(it) ?: error("SecureOn inválido") }
        val packet = magicPacket(mac, secure)
        val (host, port) = when (device.list) {
            DeviceList.LAN -> device.broadcast.ifBlank { "255.255.255.255" } to device.wolPort
            DeviceList.WAN -> device.routerHost to device.routerPort
        }
        require(host.isNotBlank()) { "Endereço de destino vazio" }
        val address = InetAddress.getByName(host)
        DatagramSocket().use { socket ->
            socket.broadcast = true
            if (device.viaVpn) NetInfo.vpnNetwork(context)?.bindSocket(socket)
            repeat(device.burst.coerceIn(1, 20)) { i ->
                socket.send(DatagramPacket(packet, packet.size, address, port))
                if (i < device.burst - 1) delay(80)
            }
        }
    }
}

object Reachability {
    private val commonPorts = listOf(445, 22, 80, 443, 3389, 139, 8080, 5900)

    /** true se a porta respondeu, inclusive com "conexão recusada" (o host está ligado). */
    private fun tcpAnswers(address: InetAddress, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(address, port), timeoutMs) }
        true
    } catch (e: ConnectException) {
        e.message?.contains("ECONNREFUSED") == true
    } catch (e: SocketTimeoutException) {
        false
    } catch (e: Exception) {
        false
    }

    suspend fun isOnline(host: String, port: Int? = null, timeoutMs: Int = 1500): Boolean =
        withContext(Dispatchers.IO) {
            if (host.isBlank()) return@withContext false
            val address = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return@withContext false
            if (port != null) return@withContext tcpAnswers(address, port, timeoutMs)
            if (runCatching { address.isReachable(timeoutMs) }.getOrDefault(false)) return@withContext true
            commonPorts.any { tcpAnswers(address, it, 350) }
        }

    suspend fun quickProbe(address: InetAddress): Boolean = withContext(Dispatchers.IO) {
        runCatching { address.isReachable(500) }.getOrDefault(false) ||
            listOf(445, 80, 22, 443, 62078).any { tcpAnswers(address, it, 200) }
    }

    suspend fun check(device: Device): Boolean = isOnline(device.host, device.pingPort)
}

object NetInfo {
    private fun cm(context: Context) = context.getSystemService(ConnectivityManager::class.java)

    fun isOnLan(context: Context): Boolean {
        val c = cm(context)
        return c.allNetworks.any { n ->
            val caps = c.getNetworkCapabilities(n) ?: return@any false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
    }

    fun vpnNetwork(context: Context): Network? {
        val c = cm(context)
        return c.allNetworks.firstOrNull { c.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }

    fun isVpnActive(context: Context) = vpnNetwork(context) != null

    data class Subnet(val address: Inet4Address, val prefix: Int) {
        private val ip get() = address.address.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
        private val mask get() = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val broadcast: String get() = toIp((ip and mask) or (mask.inv() and 0xFFFFFFFFL))

        /** Hosts da rede; redes maiores que /24 são limitadas ao /24 do próprio aparelho. */
        fun hosts(): List<String> {
            val p = prefix.coerceAtLeast(24)
            val m = (0xFFFFFFFFL shl (32 - p)) and 0xFFFFFFFFL
            val net = ip and m
            val count = (1L shl (32 - p)) - 2
            return (1..count).map { toIp(net + it) }.filter { it != address.hostAddress }
        }

        private fun toIp(v: Long) = "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"
    }

    /** Sub-rede IPv4 do Wi-Fi/Ethernet atual. */
    fun localSubnet(context: Context): Subnet? {
        val c = cm(context)
        val nets = c.allNetworks.filter { n ->
            val caps = c.getNetworkCapabilities(n)
            caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        for (n in nets) {
            val lp = c.getLinkProperties(n) ?: continue
            val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: continue
            return Subnet(la.address as Inet4Address, la.prefixLength)
        }
        return null
    }
}
