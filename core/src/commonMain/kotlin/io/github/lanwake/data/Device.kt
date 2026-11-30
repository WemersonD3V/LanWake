package io.github.lanwake.data

import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

@Serializable
enum class DeviceList { LAN, WAN }

/** Ícone que representa o tipo do dispositivo. */
@Serializable
enum class DeviceIcon { PC, LAPTOP, SERVER, NAS, TV, CONSOLE, RASPBERRY, OTHER }

@Serializable
data class Device(
    val id: String = newId(),
    val name: String,
    val mac: String,
    /** Destino do pacote mágico na LAN (broadcast ou IP do dispositivo). */
    val broadcast: String = "255.255.255.255",
    val wolPort: Int = 9,
    /** Senha SecureOn opcional, no formato de MAC (6 bytes). */
    val secureOn: String = "",
    /** IP ou hostname usado para verificar o status. */
    val host: String = "",
    /** Porta TCP opcional para o teste de status. */
    val pingPort: Int? = null,
    /** Para a lista WAN: endereço público / DDNS do roteador. */
    val routerHost: String = "",
    val routerPort: Int = 9,
    val list: DeviceList = DeviceList.LAN,
    /** Envia o pacote pelo túnel VPN ativo (Android). */
    val viaVpn: Boolean = false,
    /** Quantos pacotes mandar em cada comando. */
    val burst: Int = 3,
    /** Índice na paleta de cores do app; -1 escolhe uma cor automática a partir do id. */
    val color: Int = -1,
    val icon: DeviceIcon = DeviceIcon.PC,
    /** Comando SSH usado pelo botão "Desligar" (card, widget). */
    val shutdownCommandId: String? = null,
) {
    /** Destino (host, porta) conforme a lista do dispositivo. */
    fun target(): Pair<String, Int> = when (list) {
        DeviceList.LAN -> broadcast.ifBlank { "255.255.255.255" } to wolPort
        DeviceList.WAN -> routerHost to routerPort
    }
}
