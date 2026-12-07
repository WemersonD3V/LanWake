package io.github.lanwake.ios

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Resultado de um comando SSH executado pelo lado Swift. */
class SshRunResult(
    val ok: Boolean,
    val exitCode: Int,
    val output: String,
    val error: String?,
    /** Impressão digital SHA256 da chave do servidor, para o TOFU. */
    val fingerprint: String?,
    /** A chave do servidor mudou em relação à confiada anteriormente. */
    val hostKeyChanged: Boolean,
    /** Usuário/senha ou chave recusados. */
    val authFailed: Boolean,
)

/**
 * Implementada em Swift (SshBridgeImpl.swift) com a biblioteca Citadel.
 * Senhas e a chave privada ficam no Keychain do iPhone; o Kotlin nunca vê a chave privada.
 */
interface SshBridge {
    fun savePassword(id: String, password: String)
    fun deletePassword(id: String)
    fun hasPassword(id: String): Boolean

    /** Chave pública OpenSSH (ssh-ed25519 ...) do app, ou null se ainda não existe. */
    fun publicKey(): String?

    /** Gera um novo par Ed25519, guarda no Keychain e devolve a chave pública. */
    fun generateKey(): String

    fun run(
        id: String,
        host: String,
        port: Int,
        user: String,
        useKey: Boolean,
        command: String,
        knownFingerprint: String?,
        completion: (SshRunResult) -> Unit,
    )
}

/** Pontes registradas pelo Swift antes de criar a interface. */
object IosBridges {
    var ssh: SshBridge? = null
}

suspend fun SshBridge.runCommand(cmd: IosSshCommand, command: String = cmd.command, trustNew: Boolean = false): SshRunResult {
    val known = if (trustNew) null else IosStore.state.value.knownHosts[hostLabel(cmd)]
    val r = suspendCancellableCoroutine { cont ->
        run(cmd.id, cmd.host, cmd.port, cmd.username, cmd.useKey, command, known) { cont.resume(it) }
    }
    // Confia na primeira chave vista (TOFU)
    if (!r.hostKeyChanged && r.fingerprint != null) {
        IosStore.update { it.copy(knownHosts = it.knownHosts + (hostLabel(cmd) to r.fingerprint)) }
    }
    return r
}

fun hostLabel(cmd: IosSshCommand) = "${cmd.host}:${cmd.port}"
