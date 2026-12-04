import SwiftUI
import SharedAppLib

struct AppView: View {

    let entryPoint: AppEntryPoint

    var body: some View {
        ComposeViewController(entryPoint: entryPoint)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .ignoresSafeArea()
    }
}

struct ComposeViewController: UIViewControllerRepresentable {

    let entryPoint: AppEntryPoint

    func makeUIViewController(context: Context) -> UIViewController {
        App_appleKt.appController(entryPoint: entryPoint)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
    }
}
