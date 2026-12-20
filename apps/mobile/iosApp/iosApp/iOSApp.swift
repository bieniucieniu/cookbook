import Shared
import SwiftUI

@main
struct iOSApp: App {
    init() {
        // The Kotlin app graph.
        IosApp.shared.start()
    }

    var body: some Scene {
        WindowGroup {
            AppRoot()
        }
    }
}

/// Rebuilds everything after a debug API-origin switch (Settings), which restarts the Kotlin graph.
private struct AppRoot: View {
    @State private var generation = IosApp.shared.generation

    var body: some View {
        RootView()
            .id(generation)
            .onAppear {
                IosApp.shared.onRestart { onMain { generation = IosApp.shared.generation } }
            }
    }
}
