import Shared
import SwiftUI

/// The app: one navigation stack over the recipe list. Each destination is a shared Compose
/// screen in its own hosting controller (`ComposeScreen`); the bars, back button, swipe-back,
/// sheets and toasts are SwiftUI's.
struct RootView: View {
    @State private var router = Router()
    @State private var appearance = AppearanceModel()
    @State private var toasts = ToastModel()

    var body: some View {
        NavigationStack(path: $router.path) {
            RecipeListDestination()
                .navigationDestination(for: Route.self) { route in
                    switch route {
                    case .recipe(let id): RecipeDestination(id: id)
                    case .cook(let id, let step): CookDestination(id: id, step: step)
                    case .editor(let id): EditorDestination(id: id)
                    case .editorMaker(let id, let ingredientId): EditorMakerDestination(id: id, ingredientId: ingredientId)
                    case .editorLinks(let id): EditorLinksDestination(id: id)
                    case .recipeSettings(let id): RecipeSettingsDestination(id: id)
                    case .settings: SettingsDestination()
                    }
                }
        }
        .overlay(alignment: .bottom) { ToastView(model: toasts) }
        .tint(appearance.tint)
        .preferredColorScheme(appearance.scheme)
        .environment(router)
        // cookbook://recipes/… and the web's paths. The login callback stays with its auth session.
        .onOpenURL { url in
            if let link = DeepLinksKt.parseDeepLink(uri: url.absoluteString) { router.open(link) }
        }
        .onAppear {
            appearance.start()
            toasts.start()
        }
        .onDisappear {
            appearance.stop()
            toasts.stop()
        }
    }
}

/// The app's theme choice (Settings) and the brand tint, from Kotlin `Prefs`.
@Observable
final class AppearanceModel {
    var scheme: ColorScheme?
    var tint: Color = .accentColor
    private var subscription: Subscription?

    func start() {
        guard subscription == nil else { return }
        subscription = IosApp.shared.observeAppearance { [weak self] appearance in
            onMain { self?.apply(appearance) }
        }
    }

    func stop() {
        subscription?.cancel()
        subscription = nil
    }

    private func apply(_ appearance: Appearance) {
        scheme = switch appearance.scheme {
        case "light": .light
        case "dark": .dark
        default: nil
        }
        let light = UIColor(Color(argb: appearance.tintLight))
        let dark = UIColor(Color(argb: appearance.tintDark))
        tint = Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? dark : light })
    }
}

extension Color {
    /// Compose `Color.toArgb()` as an unsigned 32-bit value.
    init(argb: Int64) {
        let value = UInt32(truncatingIfNeeded: argb)
        self.init(
            .sRGB,
            red: Double((value >> 16) & 0xFF) / 255,
            green: Double((value >> 8) & 0xFF) / 255,
            blue: Double(value & 0xFF) / 255,
            opacity: Double((value >> 24) & 0xFF) / 255
        )
    }
}

/// Runs `body` on the main thread now if already there (Kotlin calls back on main), else soon.
func onMain(_ body: @escaping () -> Void) {
    if Thread.isMainThread {
        body()
    } else {
        DispatchQueue.main.async(execute: body)
    }
}
