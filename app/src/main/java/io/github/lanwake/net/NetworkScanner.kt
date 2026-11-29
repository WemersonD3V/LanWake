package io.github.lanwake.net

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.InetAddress

data class ScanHit(val ip: String, val hostname: String?, val mac: String?)

object NetworkScanner {
    /** Varre a sub-rede local e emite cada host que respondeu. */
    fun scan(context: Context): Flow<ScanHit> = channelFlow {
        val subnet = NetInfo.localSubnet(context) ?: return@channelFlow
        val gate = Semaphore(64)
        coroutineScope {
            for (ip in subnet.hosts()) {
                launch {
                    gate.withPermit {
                        val address = InetAddress.getByName(ip)
                        if (Reachability.quickProbe(address)) {
                            val name = withTimeoutOrNull(1500) {
                                address.canonicalHostName.takeIf { it != ip }
                            }
                            send(ScanHit(ip, name, arpTable()[ip]))
                        }
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Tabela ARP do kernel. A partir do Android 10 a leitura costuma ser bloqueada para apps;
     * nesse caso o MAC precisa ser digitado manualmente.
     */
    fun arpTable(): Map<String, String> = runCatching {
        File("/proc/net/arp").readLines().drop(1).mapNotNull { line ->
            val cols = line.split(Regex("\\s+"))
            if (cols.size >= 4 && cols[3] != "00:00:00:00:00:00") cols[0] to cols[3].uppercase() else null
        }.toMap()
    }.getOrDefault(emptyMap())

    fun broadcastFor(context: Context): String? = NetInfo.localSubnet(context)?.broadcast
}
