import SwiftUI
import UIKit
import shared

@main
struct LanWakeApp: App {
    init() {
        // Registra a ponte SSH (Swift) antes de a interface Kotlin ser criada
        IosBridges.shared.ssh = SshBridgeImpl()
    }

    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea(.all)
        }
    }
}

/// Hospeda a interface Compose Multiplatform escrita em Kotlin (módulo iosShared).
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        AppKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
