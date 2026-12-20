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
                    case .recipeSettings(let id): RecipeSettingsDestination(id: id)
                    case .settings: SettingsDestination()
                    }
                }
        }
        .sheet(item: $router.sheet) { SheetContent(sheet: $0) }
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

/// One view per `Sheet` case, with `presentationDetents` for its height.
private struct SheetContent: View {
    let sheet: Sheet

    var body: some View {
        EmptyView()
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

/// Runs `body` on the main thread now if already there (Kotlin calls back on main), else soon.
func onMain(_ body: @escaping () -> Void) {
    if Thread.isMainThread {
        body()
    } else {
        DispatchQueue.main.async(execute: body)
    }
}
