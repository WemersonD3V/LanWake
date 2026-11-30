package io.github.lanwake.ssh

import android.util.Base64
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.KeyPair
import com.jcraft.jsch.UserInfo
import io.github.lanwake.data.KeyType
import io.github.lanwake.data.SshCommand
import io.github.lanwake.data.Store
import io.github.lanwake.security.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest

sealed interface SshResult {
    data class Success(val exitCode: Int, val output: String) : SshResult
    data class HostKeyChanged(val hostLabel: String, val expected: String, val received: String) : SshResult
    data class Failure(val kind: Kind, val detail: String?) : SshResult
    enum class Kind { AUTH, UNREACHABLE, TIMEOUT, KEY_MISSING, KEY_UNREADABLE, VAULT, ALREADY_RUNNING, UNKNOWN }
}

/** Limita a saída guardada para não estourar memória com comandos verbosos. */
private class BoundedOutput(private val limit: Int = 16 * 1024) : OutputStream() {
    private val buf = ByteArrayOutputStream()
    override fun write(b: Int) { if (buf.size() < limit) buf.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) {
        val room = limit - buf.size()
        if (room > 0) buf.write(b, off, minOf(room, len))
    }
    override fun toString() = buf.toString(Charsets.UTF_8.name())
}

object Ssh {
    private val running = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun fingerprint(key: ByteArray): String =
        "SHA256:" + Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(key), Base64.NO_WRAP or Base64.NO_PADDING)

    fun hostLabel(host: String, port: Int) = "$host:$port"

    /** Confia na primeira chave vista (TOFU) e bloqueia, antes da autenticação, se ela mudar. */
    private class TofuRepository(
        private val expected: String?,
        private val trustNew: Boolean,
    ) : HostKeyRepository {
        var seen: String? = null
        var changed = false
        override fun check(host: String?, key: ByteArray): Int {
            val fp = fingerprint(key)
            seen = fp
            return when {
                expected == null || trustNew || expected == fp -> HostKeyRepository.OK
                else -> { changed = true; HostKeyRepository.CHANGED }
            }
        }
        override fun add(hostkey: HostKey?, ui: UserInfo?) {}
        override fun remove(host: String?, type: String?) {}
        override fun remove(host: String?, type: String?, key: ByteArray?) {}
        override fun getKnownHostsRepositoryID() = "lanwake"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    suspend fun run(cmd: SshCommand, trustNewHostKey: Boolean = false, testOnly: Boolean = false): SshResult =
        withContext(Dispatchers.IO) {
            if (!running.add(cmd.id)) return@withContext SshResult.Failure(SshResult.Kind.ALREADY_RUNNING, null)
            try { execute(cmd, trustNewHostKey, testOnly) } finally { running.remove(cmd.id) }
        }

    private suspend fun execute(cmd: SshCommand, trustNew: Boolean, testOnly: Boolean): SshResult {
        val jsch = JSch()
        val password: String?
        try {
            if (cmd.keyId != null) {
                val key = Store.sshKey(cmd.keyId) ?: return SshResult.Failure(SshResult.Kind.KEY_MISSING, null)
                val priv = SecretBox.decrypt(key.encPrivateKey).toByteArray()
                val pass = key.encPassphrase?.let { SecretBox.decrypt(it).toByteArray() }
                try {
                    jsch.addIdentity(key.name, priv, null, pass)
                } catch (e: JSchException) {
                    return SshResult.Failure(SshResult.Kind.KEY_UNREADABLE, e.message)
                }
                password = null
            } else {
                password = cmd.encPassword?.let { SecretBox.decrypt(it) }
            }
        } catch (e: Exception) {
            return SshResult.Failure(SshResult.Kind.VAULT, e.message)
        }

        val label = hostLabel(cmd.host, cmd.port)
        val repo = TofuRepository(Store.current.knownHosts[label], trustNew)
        val session = jsch.getSession(cmd.username, cmd.host, cmd.port)
        session.hostKeyRepository = repo
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("PreferredAuthentications", if (password != null) "password,keyboard-interactive" else "publickey")
        if (password != null) {
            session.setPassword(password)
            session.userInfo = PasswordUserInfo(password)
        }
        try {
            session.connect(12_000)
        } catch (e: JSchException) {
            if (repo.changed) return SshResult.HostKeyChanged(label, Store.current.knownHosts[label] ?: "", repo.seen ?: "")
            return SshResult.Failure(classify(e), e.message)
        }
        repo.seen?.let { fp -> Store.update { it.copy(knownHosts = it.knownHosts + (label to fp)) } }

        try {
            if (testOnly) return SshResult.Success(0, "")
            val channel = session.openChannel("exec") as ChannelExec
            val out = BoundedOutput()
            channel.setCommand(cmd.command)
            channel.outputStream = out
            channel.setErrStream(out)
            channel.connect(10_000)
            val deadline = System.currentTimeMillis() + 120_000
            while (!channel.isClosed && System.currentTimeMillis() < deadline) delay(100)
            if (!channel.isClosed) {
                channel.disconnect()
                return SshResult.Failure(SshResult.Kind.TIMEOUT, null)
            }
            val code = channel.exitStatus
            channel.disconnect()
            // O Windows responde com CRLF; normaliza para \n
            return SshResult.Success(code, out.toString().replace("\r\n", "\n").replace('\r', '\n').trim())
        } catch (e: Exception) {
            return SshResult.Failure(classify(e), e.message)
        } finally {
            session.disconnect()
        }
    }

    private class PasswordUserInfo(private val pw: String) : UserInfo, com.jcraft.jsch.UIKeyboardInteractive {
        override fun getPassphrase(): String? = null
        override fun getPassword() = pw
        override fun promptPassword(message: String?) = true
        override fun promptPassphrase(message: String?) = false
        override fun promptYesNo(message: String?) = false
        override fun showMessage(message: String?) {}
        override fun promptKeyboardInteractive(
            destination: String?, name: String?, instruction: String?,
            prompt: Array<out String>?, echo: BooleanArray?,
        ): Array<String> = Array(prompt?.size ?: 0) { pw }
    }

    private fun classify(e: Throwable): SshResult.Kind {
        val cause = generateSequence(e) { it.cause }.toList()
        val msg = e.message.orEmpty()
        return when {
            msg.contains("Auth fail", true) || msg.contains("Auth cancel", true) ||
                msg.contains("Too many authentication failures", true) -> SshResult.Kind.AUTH
            cause.any { it is SocketTimeoutException } || msg.contains("timeout", true) -> SshResult.Kind.TIMEOUT
            cause.any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException } ->
                SshResult.Kind.UNREACHABLE
            else -> SshResult.Kind.UNKNOWN
        }
    }
}

object SshKeys {
    data class Generated(val privateKey: String, val publicKey: String)

    fun generate(type: KeyType, bits: Int, comment: String): Generated {
        val kp = KeyPair.genKeyPair(JSch(), if (type == KeyType.RSA) KeyPair.RSA else KeyPair.ECDSA, bits)
        val priv = ByteArrayOutputStream().also { kp.writePrivateKey(it) }.toString(Charsets.UTF_8.name())
        val pub = ByteArrayOutputStream().also { kp.writePublicKey(it, comment) }.toString(Charsets.UTF_8.name()).trim()
        kp.dispose()
        return Generated(priv, pub)
    }

    sealed interface ImportResult {
        data class Ok(val type: KeyType, val publicKey: String) : ImportResult
        data object NeedsPassphrase : ImportResult
        data object WrongPassphrase : ImportResult
        data class Invalid(val reason: String?) : ImportResult
    }

    fun inspect(privateKey: String, passphrase: String?, comment: String): ImportResult = try {
        val kp = KeyPair.load(JSch(), privateKey.trim().toByteArray(), null)
        when {
            kp.isEncrypted && passphrase.isNullOrEmpty() -> ImportResult.NeedsPassphrase
            kp.isEncrypted && !kp.decrypt(passphrase) -> ImportResult.WrongPassphrase
            else -> {
                val type = if (kp.keyType == KeyPair.RSA) KeyType.RSA else KeyType.ECDSA
                val pub = ByteArrayOutputStream().also { kp.writePublicKey(it, comment) }
                    .toString(Charsets.UTF_8.name()).trim()
                ImportResult.Ok(type, pub)
            }
        }
    } catch (e: Exception) {
        ImportResult.Invalid(e.message)
    }
}
