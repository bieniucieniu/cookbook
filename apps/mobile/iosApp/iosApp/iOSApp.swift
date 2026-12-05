import Shared
import SwiftUI

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                // cookbook://recipes/… links (the web's routes); the login callback stays with its auth session.
                .onOpenURL { url in DeepLinks.shared.open(uri: url.absoluteString) }
        }
    }
}
