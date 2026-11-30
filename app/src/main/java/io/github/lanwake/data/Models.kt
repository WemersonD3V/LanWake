package io.github.lanwake.data

import kotlinx.serialization.Serializable

// Device, DeviceList e newId() vêm do módulo compartilhado :core (Android + iOS).

@Serializable
enum class KeyType { RSA, ECDSA }

@Serializable
data class SshKey(
    val id: String = newId(),
    val name: String,
    val type: KeyType,
    val publicKey: String,
    /** Chave privada (PEM/OpenSSH) cifrada com o Android Keystore. */
    val encPrivateKey: String,
    /** Frase secreta cifrada (opcional). */
    val encPassphrase: String? = null,
)

@Serializable
data class SshCommand(
    val id: String = newId(),
    val title: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    /** null = autenticação por senha. */
    val keyId: String? = null,
    val encPassword: String? = null,
    val command: String,
)

@Serializable
enum class Recurrence { ONCE, EVERY_MINUTES, HOURLY, DAILY, WEEKLY, MONTHLY }

@Serializable
data class Schedule(
    val id: String = newId(),
    val deviceIds: List<String>,
    val recurrence: Recurrence,
    val hour: Int = 8,
    val minute: Int = 0,
    val everyMinutes: Int = 30,
    /** ISO: 1 = segunda ... 7 = domingo. */
    val weekdays: Set<Int> = setOf(1, 2, 3, 4, 5),
    val dayOfMonth: Int = 1,
    /** Data para ONCE (LocalDate.toEpochDay). */
    val dateEpochDay: Long? = null,
    val zoneId: String = java.util.TimeZone.getDefault().id,
    val notify: Boolean = true,
    val enabled: Boolean = true,
    val lastRun: Long? = null,
    val nextRun: Long? = null,
)

@Serializable
data class Monitor(
    val id: String = newId(),
    val deviceId: String,
    val intervalMinutes: Int = 15,
    val threshold: Int = 2,
    val notifyDown: Boolean = true,
    val wakeDown: Boolean = false,
    val enabled: Boolean = true,
    val online: Boolean? = null,
    val since: Long? = null,
    val failures: Int = 0,
    val alerted: Boolean = false,
)

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** Usa as cores do papel de parede (Material You, Android 12+) no lugar da paleta do app. */
    val dynamicColor: Boolean = false,
    /** Dispositivo ligado pelo bloco das Configurações rápidas (null = o primeiro da lista). */
    val tileDeviceId: String? = null,
    val confirmWake: Boolean = false,
    val pingDelaySec: Int = 15,
    val notifications: Boolean = true,
    // Bloqueio do app
    val lockEnabled: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val biometric: Boolean = false,
    val relockSeconds: Int = 0,
    val failedAttempts: Int = 0,
    val lockoutUntil: Long = 0,
    /** Token que autoriza as ações do plug-in de automação. */
    val pluginSecret: String = newId(),
)

@Serializable
data class AppState(
    val devices: List<Device> = emptyList(),
    val sshKeys: List<SshKey> = emptyList(),
    val sshCommands: List<SshCommand> = emptyList(),
    val schedules: List<Schedule> = emptyList(),
    val monitors: List<Monitor> = emptyList(),
    val settings: Settings = Settings(),
    /** "host:porta" -> impressão digital SHA256 da chave do host. */
    val knownHosts: Map<String, String> = emptyMap(),
    /** id do widget -> id do dispositivo. */
    val wolWidgets: Map<Int, String> = emptyMap(),
    /** id do widget -> id do comando SSH. */
    val sshWidgets: Map<Int, String> = emptyMap(),
    /** id do widget grande (ligar/desligar) -> id do dispositivo. */
    val deviceWidgets: Map<Int, String> = emptyMap(),
)
