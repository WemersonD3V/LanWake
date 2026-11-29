package io.github.lanwake.security

import android.os.SystemClock
import android.util.Base64
import io.github.lanwake.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Bloqueio do app por PIN de 6 dígitos (PBKDF2) com biometria opcional. */
object AppLock {
    const val PIN_LENGTH = 6
    private const val FREE_ATTEMPTS = 5

    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> get() = _locked
    private var backgroundAt: Long? = null

    /** Quando o app abre outro app (seletor de arquivos etc.) não rebloqueia. */
    @Volatile var externalFlow = false

    fun isEnabled() = Store.current.settings.lockEnabled && Store.current.settings.pinHash != null

    fun onAppStart() {
        if (!isEnabled()) { _locked.value = false; return }
        val bg = backgroundAt
        if (externalFlow) { externalFlow = false; return }
        if (bg == null) { _locked.value = true; return }
        val elapsed = (SystemClock.elapsedRealtime() - bg) / 1000
        if (elapsed >= Store.current.settings.relockSeconds) _locked.value = true
    }

    fun onAppStop() { backgroundAt = SystemClock.elapsedRealtime() }

    fun unlock() {
        Store.update { it.copy(settings = it.settings.copy(failedAttempts = 0, lockoutUntil = 0)) }
        _locked.value = false
    }

    private fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun enable(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val h = hash(pin, salt)
        Store.update {
            it.copy(settings = it.settings.copy(
                lockEnabled = true, pinHash = h,
                pinSalt = Base64.encodeToString(salt, Base64.NO_WRAP),
                failedAttempts = 0, lockoutUntil = 0,
            ))
        }
        _locked.value = false
    }

    fun disable() {
        Store.update {
            it.copy(settings = it.settings.copy(
                lockEnabled = false, pinHash = null, pinSalt = null, biometric = false,
                failedAttempts = 0, lockoutUntil = 0,
            ))
        }
        _locked.value = false
    }

    fun check(pin: String): Boolean {
        val s = Store.current.settings
        val salt = Base64.decode(s.pinSalt ?: return false, Base64.NO_WRAP)
        return MessageDigest.isEqual(hash(pin, salt).toByteArray(), (s.pinHash ?: return false).toByteArray())
    }

    sealed interface Result {
        data object Ok : Result
        data class Wrong(val remainingBeforePause: Int) : Result
        data class LockedOut(val untilMillis: Long) : Result
    }

    fun lockoutRemaining(): Long =
        (Store.current.settings.lockoutUntil - System.currentTimeMillis()).coerceAtLeast(0)

    /** Verifica o PIN aplicando pausas crescentes após várias tentativas erradas. */
    fun verify(pin: String): Result {
        val now = System.currentTimeMillis()
        val s = Store.current.settings
        if (s.lockoutUntil > now) return Result.LockedOut(s.lockoutUntil)
        if (check(pin)) { unlock(); return Result.Ok }
        val failures = s.failedAttempts + 1
        val until = if (failures >= FREE_ATTEMPTS) now + 30_000L * (1 shl (failures - FREE_ATTEMPTS).coerceAtMost(6)) else 0L
        Store.update { it.copy(settings = it.settings.copy(failedAttempts = failures, lockoutUntil = until)) }
        return if (until > 0) Result.LockedOut(until) else Result.Wrong(FREE_ATTEMPTS - failures)
    }
}
