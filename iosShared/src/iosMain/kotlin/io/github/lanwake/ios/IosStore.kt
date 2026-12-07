package io.github.lanwake.ios

import io.github.lanwake.data.Device
import io.github.lanwake.data.newId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

@Serializable
enum class IosTheme { SYSTEM, LIGHT, DARK }

@Serializable
data class IosSshCommand(
    val id: String = newId(),
    val title: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    /** true = chave Ed25519 do app; false = senha (guardada no Keychain). */
    val useKey: Boolean = false,
    val command: String,
)

@Serializable
data class IosState(
    val devices: List<Device> = emptyList(),
    val theme: IosTheme = IosTheme.SYSTEM,
    val confirmWake: Boolean = false,
    val pingDelaySec: Int = 15,
    val sshCommands: List<IosSshCommand> = emptyList(),
    /** "host:porta" -> impressão digital SHA256 confiada. */
    val knownHosts: Map<String, String> = emptyMap(),
)

/** Estado salvo em NSUserDefaults como JSON. */
object IosStore {
    private const val KEY = "lanwake_state"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val defaults = NSUserDefaults.standardUserDefaults
    private val _state = MutableStateFlow(load())
    val state: StateFlow<IosState> get() = _state

    private fun load(): IosState =
        defaults.stringForKey(KEY)?.let { runCatching { json.decodeFromString(IosState.serializer(), it) }.getOrNull() }
            ?: IosState()

    fun update(transform: (IosState) -> IosState) {
        val next = transform(_state.value)
        _state.value = next
        defaults.setObject(json.encodeToString(IosState.serializer(), next), KEY)
    }
}

/** Status online/offline em memória. */
object IosStatus {
    private val _status = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val status: StateFlow<Map<String, Boolean>> get() = _status
    fun set(id: String, online: Boolean) { _status.value = _status.value + (id to online) }
}

/** Português se o idioma preferido do iPhone for pt; senão, inglês. */
val isPortuguese: Boolean =
    (NSLocale.preferredLanguages.firstOrNull() as? String)?.startsWith("pt") == true

fun tr(pt: String, en: String) = if (isPortuguese) pt else en
