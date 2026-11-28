import SwiftUI
import UIKit
import Shared

/// The Compose UI from the shared Kotlin module, as one UIKit view controller.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        // Compose draws edge to edge and handles the insets (status bar, keyboard) itself.
        ComposeView()
            .ignoresSafeArea()
    }
}
