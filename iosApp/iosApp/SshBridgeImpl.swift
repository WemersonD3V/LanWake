import Foundation
import CryptoKit
import Security
import Citadel
import NIOCore
import NIOSSH
import shared

/// Implementa a ponte SSH usada pela interface Kotlin (IosBridge.kt).
/// SSH com Citadel (SwiftNIO SSH); senhas e chave Ed25519 no Keychain.
final class SshBridgeImpl: NSObject, SshBridge {
    private let keyAccount = "app.ed25519"

    // MARK: Senhas

    func savePassword(id: String, password: String) { Keychain.set(password, account: "pw." + id) }
    func deletePassword(id: String) { Keychain.delete(account: "pw." + id) }
    func hasPassword(id: String) -> Bool { Keychain.get(account: "pw." + id) != nil }

    // MARK: Chave do app

    private func loadKey() -> Curve25519.Signing.PrivateKey? {
        guard let b64 = Keychain.get(account: keyAccount), let raw = Data(base64Encoded: b64) else { return nil }
        return try? Curve25519.Signing.PrivateKey(rawRepresentation: raw)
    }

    func publicKey() -> String? {
        guard let key = loadKey() else { return nil }
        return SshBridgeImpl.openSSH(key.publicKey)
    }

    func generateKey() -> String {
        let key = Curve25519.Signing.PrivateKey()
        Keychain.set(key.rawRepresentation.base64EncodedString(), account: keyAccount)
        return SshBridgeImpl.openSSH(key.publicKey)
    }

    /// "ssh-ed25519 AAAA... LanWake-iOS"
    static func openSSH(_ pub: Curve25519.Signing.PublicKey) -> String {
        var blob = Data()
        func put(_ d: Data) {
            var len = UInt32(d.count).bigEndian
            blob.append(Data(bytes: &len, count: 4))
            blob.append(d)
        }
        put(Data("ssh-ed25519".utf8))
        put(pub.rawRepresentation)
        return "ssh-ed25519 " + blob.base64EncodedString() + " LanWake-iOS"
    }

    // MARK: Execução

    func run(
        id: String, host: String, port: Int32, user: String, useKey: Bool, command: String,
        knownFingerprint: String?, completion: @escaping (SshRunResult) -> Void
    ) {
        let validator = TofuValidator(expected: knownFingerprint)
        Task {
            let result: SshRunResult
            do {
                let auth: SSHAuthenticationMethod
                if useKey {
                    guard let key = loadKey() else {
                        completion(Self.failure("O app ainda não tem chave SSH", fingerprint: nil, auth: true))
                        return
                    }
                    auth = .ed25519(username: user, privateKey: key)
                } else {
                    guard let pw = Keychain.get(account: "pw." + id) else {
                        completion(Self.failure("Senha não encontrada", fingerprint: nil, auth: true))
                        return
                    }
                    auth = .passwordBased(username: user, password: pw)
                }
                let output = try await withTimeout(seconds: 25) {
                    let client = try await SSHClient.connect(
                        host: host,
                        port: Int(port),
                        authenticationMethod: auth,
                        hostKeyValidator: .custom(validator),
                        reconnect: .never
                    )
                    defer { Task { try? await client.close() } }
                    do {
                        let buffer = try await client.executeCommand(command)
                        return (String(buffer: buffer), 0)
                    } catch {
                        // Citadel lança erro quando o código de saída é diferente de 0
                        if let code = Self.exitCode(of: error) { return ("", code) }
                        throw error
                    }
                }
                let text = output.0.replacingOccurrences(of: "\r\n", with: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
                result = SshRunResult(
                    ok: true, exitCode: Int32(output.1), output: text, error: nil,
                    fingerprint: validator.seen, hostKeyChanged: false, authFailed: false
                )
            } catch {
                let message = String(describing: error)
                let lower = message.lowercased()
                let auth = lower.contains("auth") || lower.contains("permission")
                if validator.mismatch {
                    result = SshRunResult(
                        ok: false, exitCode: -1, output: "", error: "host key changed",
                        fingerprint: validator.seen, hostKeyChanged: true, authFailed: false
                    )
                } else {
                    result = Self.failure(Self.friendly(message), fingerprint: validator.seen, auth: auth)
                }
            }
            completion(result)
        }
    }

    private static func failure(_ message: String, fingerprint: String?, auth: Bool) -> SshRunResult {
        SshRunResult(
            ok: false, exitCode: -1, output: "", error: message,
            fingerprint: fingerprint, hostKeyChanged: false, authFailed: auth
        )
    }

    private static func friendly(_ message: String) -> String {
        let l = message.lowercased()
        if l.contains("timeout") || l.contains("timed out") { return "tempo esgotado" }
        if l.contains("refused") { return "conexão recusada (o servidor SSH está ligado?)" }
        if l.contains("unreachable") || l.contains("no route") { return "dispositivo inalcançável" }
        return message
    }

    /// Lê "exitCode" do erro do Citadel sem depender do nome exato do tipo.
    private static func exitCode(of error: Error) -> Int? {
        for child in Mirror(reflecting: error).children where child.label == "exitCode" {
            if let v = child.value as? Int { return v }
            if let v = child.value as? Int32 { return Int(v) }
        }
        return nil
    }
}

/// Confia na primeira chave vista (TOFU); recusa se mudar.
final class TofuValidator: NIOSSHClientServerAuthenticationDelegate {
    let expected: String?
    private(set) var seen: String?
    private(set) var mismatch = false

    init(expected: String?) { self.expected = expected }

    func validateHostKey(hostKey: NIOSSHPublicKey, validationCompletePromise: EventLoopPromise<Void>) {
        let fp = TofuValidator.fingerprint(hostKey)
        seen = fp
        if let expected = expected, expected != fp {
            mismatch = true
            validationCompletePromise.fail(HostKeyMismatch())
        } else {
            validationCompletePromise.succeed(())
        }
    }

    /// "SHA256:<base64 sem padding>" do blob da chave, igual ao Android/OpenSSH.
    static func fingerprint(_ key: NIOSSHPublicKey) -> String? {
        let openssh = String(openSSHPublicKey: key)
        let parts = openssh.split(separator: " ")
        guard parts.count >= 2, let blob = Data(base64Encoded: String(parts[1])) else { return nil }
        let digest = SHA256.hash(data: blob)
        return "SHA256:" + Data(digest).base64EncodedString().replacingOccurrences(of: "=", with: "")
    }
}

struct HostKeyMismatch: Error {}
struct TimeoutError: Error, CustomStringConvertible { var description: String { "timeout" } }

func withTimeout<T>(seconds: Double, _ operation: @escaping () async throws -> T) async throws -> T {
    try await withThrowingTaskGroup(of: T.self) { group in
        group.addTask { try await operation() }
        group.addTask {
            try await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            throw TimeoutError()
        }
        let result = try await group.next()!
        group.cancelAll()
        return result
    }
}

/// Keychain simples (senha genérica) para o LanWake.
enum Keychain {
    private static let service = "io.github.lanwake"

    static func set(_ value: String, account: String) {
        delete(account: account)
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
            kSecValueData as String: Data(value.utf8),
        ]
        SecItemAdd(query as CFDictionary, nil)
    }

    static func get(account: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess, let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func delete(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
    }
}
