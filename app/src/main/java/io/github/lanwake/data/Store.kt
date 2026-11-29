package io.github.lanwake.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Armazenamento local simples: todo o estado fica num JSON gravado de forma atômica.
 * Segredos (senhas, chaves privadas) já chegam aqui cifrados pelo [io.github.lanwake.security.SecretBox].
 */
object Store {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private lateinit var file: AtomicFile
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> get() = _state
    val current: AppState get() = _state.value

    fun init(context: Context) {
        synchronized(lock) {
            if (::file.isInitialized) return
            file = AtomicFile(File(context.filesDir, "state.json"))
            _state.value = runCatching {
                json.decodeFromString(AppState.serializer(), String(file.readFully(), Charsets.UTF_8))
            }.getOrDefault(AppState())
        }
    }

    fun update(transform: (AppState) -> AppState): AppState = synchronized(lock) {
        val next = transform(_state.value)
        if (next != _state.value) {
            _state.value = next
            val out = file.startWrite()
            try {
                out.write(json.encodeToString(AppState.serializer(), next).toByteArray(Charsets.UTF_8))
                file.finishWrite(out)
            } catch (e: Exception) {
                file.failWrite(out)
                throw e
            }
        }
        next
    }

    fun device(id: String?) = current.devices.firstOrNull { it.id == id }
    fun sshCommand(id: String?) = current.sshCommands.firstOrNull { it.id == id }
    fun sshKey(id: String?) = current.sshKeys.firstOrNull { it.id == id }
}

/** Status online/offline em memória (não é persistido). */
object DeviceStatus {
    private val _status = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val status: StateFlow<Map<String, Boolean>> get() = _status
    fun set(id: String, online: Boolean) {
        _status.value = _status.value + (id to online)
    }
}
