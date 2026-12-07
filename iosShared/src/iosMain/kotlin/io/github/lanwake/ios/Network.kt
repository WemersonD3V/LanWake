@file:OptIn(ExperimentalForeignApi::class)

package io.github.lanwake.ios

import io.github.lanwake.data.Device
import io.github.lanwake.net.Mac
import io.github.lanwake.net.WolPacket
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocPointerTo
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.posix.AF_INET
import platform.posix.ECONNREFUSED
import platform.posix.EINPROGRESS
import platform.posix.F_GETFL
import platform.posix.F_SETFL
import platform.posix.IPPROTO_UDP
import platform.posix.O_NONBLOCK
import platform.posix.POLLOUT
import platform.posix.SOCK_DGRAM
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_BROADCAST
import platform.posix.SO_ERROR
import platform.posix.addrinfo
import platform.posix.close
import platform.posix.connect
import platform.posix.errno
import platform.posix.fcntl
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.freeaddrinfo
import platform.posix.getaddrinfo
import platform.posix.getsockopt
import platform.posix.memset
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.sendto
import platform.posix.setsockopt
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar
import platform.posix.strerror
import platform.posix.usleep

/** Rede via sockets POSIX (o iOS não tem java.net). */
object IosNet {
    /** Porta em ordem de rede (big-endian) a partir da ordem do host (little-endian no ARM). */
    private fun htons(port: Int): UShort = (((port and 0xFF) shl 8) or ((port shr 8) and 0xFF)).toUShort()

    private fun ipString(v: UInt): String =
        "${v and 255u}.${(v shr 8) and 255u}.${(v shr 16) and 255u}.${(v shr 24) and 255u}"

    private fun lastError(): String = strerror(errno)?.toKString() ?: "errno $errno"

    /** Resolve IPv4; devolve s_addr em ordem de rede. */
    fun resolve(host: String): UInt? = memScoped {
        val hints = alloc<addrinfo>()
        memset(hints.ptr, 0, sizeOf<addrinfo>().convert())
        hints.ai_family = AF_INET
        hints.ai_socktype = SOCK_DGRAM
        val res = allocPointerTo<addrinfo>()
        if (getaddrinfo(host, null, hints.ptr, res.ptr) != 0) return null
        val ai = res.value ?: return null
        val addr = ai.pointed.ai_addr?.reinterpret<sockaddr_in>()?.pointed?.sin_addr?.s_addr
        freeaddrinfo(ai)
        addr
    }

    /** Endereço de broadcast do Wi-Fi (en0), se conectado. */
    fun wifiBroadcast(): String? = memScoped {
        val list = allocPointerTo<ifaddrs>()
        if (getifaddrs(list.ptr) != 0) return null
        var result: String? = null
        var cur = list.value
        while (cur != null) {
            val ifa = cur.pointed
            val sa = ifa.ifa_addr
            if (ifa.ifa_name?.toKString() == "en0" && sa != null && sa.pointed.sa_family.toInt() == AF_INET) {
                val ip = sa.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr
                val mask = ifa.ifa_netmask?.reinterpret<sockaddr_in>()?.pointed?.sin_addr?.s_addr ?: 0xFFFFFFu
                result = ipString((ip and mask) or mask.inv())
            }
            cur = ifa.ifa_next
        }
        freeifaddrs(list.value)
        result
    }

    fun isOnWifi(): Boolean = wifiBroadcast() != null

    /** IP, prefixo e hosts (até um /24) da rede Wi-Fi (en0). */
    class WifiSubnet(val ip: String, val prefix: Int, val network: String, val hosts: List<UInt>)

    fun wifiSubnet(): WifiSubnet? = memScoped {
        val list = allocPointerTo<ifaddrs>()
        if (getifaddrs(list.ptr) != 0) return null
        var result: WifiSubnet? = null
        var cur = list.value
        while (cur != null) {
            val ifa = cur.pointed
            val sa = ifa.ifa_addr
            if (ifa.ifa_name?.toKString() == "en0" && sa != null && sa.pointed.sa_family.toInt() == AF_INET) {
                // s_addr está em ordem de rede; converte para inteiro "normal" para fazer contas
                val ipN = sa.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr
                val maskN = ifa.ifa_netmask?.reinterpret<sockaddr_in>()?.pointed?.sin_addr?.s_addr ?: 0xFFFFFFu
                val ip = swap(ipN)
                val mask = swap(maskN)
                val prefix = mask.countOneBits()
                val p = prefix.coerceIn(24, 30)
                val m = if (p == 0) 0u else (0xFFFFFFFFu shl (32 - p))
                val net = ip and m
                val count = (1u shl (32 - p)) - 2u
                val hosts = (1u..count).map { net + it }.filter { it != ip }.map { swap(it) }
                result = WifiSubnet(ipString(ipN), prefix, ipString(swap(ip and mask)), hosts)
            }
            cur = ifa.ifa_next
        }
        freeifaddrs(list.value)
        result
    }

    private fun swap(v: UInt): UInt =
        ((v and 0xFFu) shl 24) or ((v and 0xFF00u) shl 8) or ((v shr 8) and 0xFF00u) or ((v shr 24) and 0xFFu)

    fun addrToString(addr: UInt): String = ipString(addr)

    /** true se o host respondeu em alguma porta comum (varredura). */
    fun probe(addr: UInt): Boolean = scanPorts.any { tcpAnswers(addr, it, 250) }

    private val scanPorts = listOf(445, 22, 80, 3389, 62078, 139, 443, 8080)

    /** Envia [count] datagramas UDP. Retorna a mensagem de erro, ou null se deu certo. */
    private fun sendUdp(host: String, port: Int, data: ByteArray, count: Int): String? {
        val addr = resolve(host) ?: return "host não encontrado: $host"
        val fd = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        if (fd < 0) return lastError()
        try {
            memScoped {
                val on = alloc<IntVar>()
                on.value = 1
                setsockopt(fd, SOL_SOCKET, SO_BROADCAST, on.ptr, sizeOf<IntVar>().convert())
                val sa = alloc<sockaddr_in>()
                memset(sa.ptr, 0, sizeOf<sockaddr_in>().convert())
                sa.sin_len = sizeOf<sockaddr_in>().convert()
                sa.sin_family = AF_INET.convert()
                sa.sin_port = htons(port)
                sa.sin_addr.s_addr = addr
                data.usePinned { pinned ->
                    repeat(count) { i ->
                        val r = sendto(fd, pinned.addressOf(0), data.size.convert(), 0, sa.ptr.reinterpret(), sizeOf<sockaddr_in>().convert())
                        if (r < 0) return lastError()
                        if (i < count - 1) usleep(80_000u)
                    }
                }
            }
        } finally {
            close(fd)
        }
        return null
    }

    suspend fun wake(device: Device): String? = withContext(Dispatchers.Default) {
        val mac = Mac.parse(device.mac) ?: return@withContext "MAC inválido"
        val secure = device.secureOn.takeIf { it.isNotBlank() }?.let { Mac.parse(it) ?: return@withContext "SecureOn inválido" }
        val (host, port) = device.target()
        if (host.isBlank()) return@withContext "destino vazio"
        sendUdp(host, port, WolPacket.magicPacket(mac, secure), device.burst.coerceIn(1, 20))
    }

    /** TCP com timeout; "conexão recusada" também significa que o host está ligado. */
    private fun tcpAnswers(addr: UInt, port: Int, timeoutMs: Int): Boolean {
        val fd = socket(AF_INET, SOCK_STREAM, 0)
        if (fd < 0) return false
        try {
            memScoped {
                fcntl(fd, F_SETFL, fcntl(fd, F_GETFL, 0) or O_NONBLOCK)
                val sa = alloc<sockaddr_in>()
                memset(sa.ptr, 0, sizeOf<sockaddr_in>().convert())
                sa.sin_len = sizeOf<sockaddr_in>().convert()
                sa.sin_family = AF_INET.convert()
                sa.sin_port = htons(port)
                sa.sin_addr.s_addr = addr
                if (connect(fd, sa.ptr.reinterpret(), sizeOf<sockaddr_in>().convert()) == 0) return true
                val e = errno
                if (e == ECONNREFUSED) return true
                if (e != EINPROGRESS) return false
                val pfd = alloc<pollfd>()
                pfd.fd = fd
                pfd.events = POLLOUT.convert()
                if (poll(pfd.ptr, 1u, timeoutMs) <= 0) return false
                val err = alloc<IntVar>()
                val len = alloc<socklen_tVar>()
                len.value = sizeOf<IntVar>().convert()
                getsockopt(fd, SOL_SOCKET, SO_ERROR, err.ptr, len.ptr)
                return err.value == 0 || err.value == ECONNREFUSED
            }
        } finally {
            close(fd)
        }
    }

    private val commonPorts = listOf(445, 22, 80, 443, 3389, 139, 8080, 5900, 62078)

    suspend fun isOnline(device: Device): Boolean = withContext(Dispatchers.Default) {
        if (device.host.isBlank()) return@withContext false
        val addr = resolve(device.host) ?: return@withContext false
        val port = device.pingPort
        if (port != null) tcpAnswers(addr, port, 1500)
        else commonPorts.any { tcpAnswers(addr, it, 400) }
    }
}
