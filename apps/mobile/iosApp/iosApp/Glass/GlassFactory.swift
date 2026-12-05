import Shared
import SwiftUI
import UIKit

/// Swift side of the Kotlin `NativeGlassFactory` (apps/mobile/shared iosMain).
/// Each call returns a handle owning one `UIHostingController` over an `@Observable`
/// model; Compose calls `update` on recomposition and SwiftUI re-renders in place.
/// `tint` is the Material 3 primary color (ARGB), so glass accents match the app palette;
/// `dark` is the app's theme, which can differ from the system's.
final class GlassFactory: NSObject, NativeGlassFactory {
    func topBar(
        title: String,
        showBack: Bool,
        items: [NativeBarItem],
        tint: Int64,
        dark: Bool,
        onBack: @escaping () -> Void,
        onItem: @escaping (String) -> Void
    ) -> any GlassTopBarHandle {
        TopBarHandle(title: title, showBack: showBack, items: items, tint: tint, dark: dark, onBack: onBack, onItem: onItem)
    }

    func button(
        label: String,
        systemImage: String?,
        prominent: Bool,
        tint: Int64,
        dark: Bool,
        onClick: @escaping () -> Void
    ) -> any GlassButtonHandle {
        ButtonHandle(label: label, systemImage: systemImage, prominent: prominent, tint: tint, dark: dark, onClick: onClick)
    }

    func toolbar(
        label: String,
        progress: Double,
        nextLabel: String,
        canGoBack: Bool,
        tint: Int64,
        dark: Bool,
        onPrevious: @escaping () -> Void,
        onNext: @escaping () -> Void
    ) -> any GlassToolbarHandle {
        ToolbarHandle(
            label: label, progress: progress, nextLabel: nextLabel, canGoBack: canGoBack,
            tint: tint, dark: dark, onPrevious: onPrevious, onNext: onNext
        )
    }

    func fab(
        label: String,
        systemImage: String,
        tint: Int64,
        dark: Bool,
        onClick: @escaping () -> Void
    ) -> any GlassFabHandle {
        FabHandle(label: label, systemImage: systemImage, tint: tint, dark: dark, onClick: onClick)
    }
}

// MARK: - Theme

@Observable
private final class GlassTheme {
    var tint: Color
    var dark: Bool

    init(tint: Int64, dark: Bool) {
        self.tint = Color(argb: tint)
        self.dark = dark
    }

    func update(tint: Int64, dark: Bool) {
        self.tint = Color(argb: tint)
        self.dark = dark
    }
}

private extension View {
    func themed(_ theme: GlassTheme) -> some View {
        self.tint(theme.tint)
            .environment(\.colorScheme, theme.dark ? .dark : .light)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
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

// MARK: - Top bar

@Observable
private final class TopBarModel {
    var title: String
    var showBack: Bool
    var items: [GlassBarItem]

    init(title: String, showBack: Bool, items: [GlassBarItem]) {
        self.title = title
        self.showBack = showBack
        self.items = items
    }
}

private struct TopBarHost: View {
    let model: TopBarModel
    let theme: GlassTheme
    let onBack: () -> Void

    var body: some View {
        GlassNavigationBar(title: model.title, showBack: model.showBack, items: model.items, onBack: onBack)
            .themed(theme)
    }
}

private final class TopBarHandle: NSObject, GlassTopBarHandle {
    private let model: TopBarModel
    private let theme: GlassTheme
    private let onItem: (String) -> Void
    let viewController: UIViewController

    init(
        title: String, showBack: Bool, items: [NativeBarItem], tint: Int64, dark: Bool,
        onBack: @escaping () -> Void, onItem: @escaping (String) -> Void
    ) {
        self.onItem = onItem
        theme = GlassTheme(tint: tint, dark: dark)
        model = TopBarModel(title: title, showBack: showBack, items: [])
        viewController = UIHostingController.transparent(TopBarHost(model: model, theme: theme, onBack: onBack))
        super.init()
        model.items = barItems(items)
    }

    func update(title: String, showBack: Bool, items: [NativeBarItem], tint: Int64, dark: Bool) {
        let newItems = barItems(items)
        // One bar serves every screen (it sits outside the navigation stack), so a change of
        // title, back button, or actions is a screen change: morph the glass into the new layout.
        // Plain re-renders with the same layout (menu checkmarks, labels) stay instant.
        let layoutChanged = title != model.title || showBack != model.showBack
            || newItems.map(\.id) != model.items.map(\.id)
        let apply = {
            self.model.title = title
            self.model.showBack = showBack
            self.model.items = newItems
        }
        if layoutChanged {
            withAnimation(.smooth(duration: 0.35), apply)
        } else {
            apply()
        }
        theme.update(tint: tint, dark: dark)
    }

    private func barItems(_ items: [NativeBarItem]) -> [GlassBarItem] {
        items.map { item in
            let id = item.id
            let menu = item.menu?.map { entry in
                let entryId = entry.id
                return GlassMenuEntry(
                    id: entryId, label: entry.label, systemImage: entry.systemImage,
                    selected: entry.selected?.boolValue, enabled: entry.enabled, destructive: entry.destructive,
                    action: { [onItem] in onItem(entryId) }
                )
            }
            return GlassBarItem(
                id: id, label: item.label, systemImage: item.systemImage, prominent: item.prominent,
                menu: menu, action: { [onItem] in onItem(id) }
            )
        }
    }
}

// MARK: - Button

@Observable
private final class ButtonModel {
    var label: String
    var systemImage: String?
    var prominent: Bool

    init(label: String, systemImage: String?, prominent: Bool) {
        self.label = label
        self.systemImage = systemImage
        self.prominent = prominent
    }
}

private struct ButtonHost: View {
    let model: ButtonModel
    let theme: GlassTheme
    let onClick: () -> Void

    var body: some View {
        GlassButton(label: model.label, systemImage: model.systemImage, prominent: model.prominent, action: onClick)
            .themed(theme)
    }
}

private final class ButtonHandle: NSObject, GlassButtonHandle {
    private let model: ButtonModel
    private let theme: GlassTheme
    let viewController: UIViewController

    init(label: String, systemImage: String?, prominent: Bool, tint: Int64, dark: Bool, onClick: @escaping () -> Void) {
        model = ButtonModel(label: label, systemImage: systemImage, prominent: prominent)
        theme = GlassTheme(tint: tint, dark: dark)
        viewController = UIHostingController.transparent(ButtonHost(model: model, theme: theme, onClick: onClick))
        super.init()
    }

    func update(label: String, systemImage: String?, prominent: Bool, tint: Int64, dark: Bool) {
        model.label = label
        model.systemImage = systemImage
        model.prominent = prominent
        theme.update(tint: tint, dark: dark)
    }
}

// MARK: - Toolbar

@Observable
private final class ToolbarModel {
    var label: String
    var progress: Double
    var nextLabel: String
    var canGoBack: Bool

    init(label: String, progress: Double, nextLabel: String, canGoBack: Bool) {
        self.label = label
        self.progress = progress
        self.nextLabel = nextLabel
        self.canGoBack = canGoBack
    }
}

private struct ToolbarHost: View {
    let model: ToolbarModel
    let theme: GlassTheme
    let onPrevious: () -> Void
    let onNext: () -> Void

    /// Rises into place on first appearance. Compose animations do not reach this native view.
    @State private var shown = false

    var body: some View {
        GlassToolbar(
            label: model.label, progress: model.progress, nextLabel: model.nextLabel,
            canGoBack: model.canGoBack, onPrevious: onPrevious, onNext: onNext
        )
        .themed(theme)
        .opacity(shown ? 1 : 0)
        .scaleEffect(shown ? 1 : 0.9)
        .offset(y: shown ? 0 : 24)
        .onAppear {
            withAnimation(.spring(duration: 0.35, bounce: 0.2)) { shown = true }
        }
    }
}

private final class ToolbarHandle: NSObject, GlassToolbarHandle {
    private let model: ToolbarModel
    private let theme: GlassTheme
    let viewController: UIViewController

    init(
        label: String, progress: Double, nextLabel: String, canGoBack: Bool, tint: Int64, dark: Bool,
        onPrevious: @escaping () -> Void, onNext: @escaping () -> Void
    ) {
        model = ToolbarModel(label: label, progress: progress, nextLabel: nextLabel, canGoBack: canGoBack)
        theme = GlassTheme(tint: tint, dark: dark)
        viewController = UIHostingController.transparent(
            ToolbarHost(model: model, theme: theme, onPrevious: onPrevious, onNext: onNext)
        )
        super.init()
    }

    func update(label: String, progress: Double, nextLabel: String, canGoBack: Bool, tint: Int64, dark: Bool) {
        model.label = label
        model.progress = progress
        model.nextLabel = nextLabel
        model.canGoBack = canGoBack
        theme.update(tint: tint, dark: dark)
    }
}

// MARK: - FAB

@Observable
private final class FabModel {
    var label: String
    var systemImage: String

    init(label: String, systemImage: String) {
        self.label = label
        self.systemImage = systemImage
    }
}

private struct FabHost: View {
    let model: FabModel
    let theme: GlassTheme
    let onClick: () -> Void

    var body: some View {
        GlassFab(label: model.label, systemImage: model.systemImage, action: onClick)
            .themed(theme)
    }
}

private final class FabHandle: NSObject, GlassFabHandle {
    private let model: FabModel
    private let theme: GlassTheme
    let viewController: UIViewController

    init(label: String, systemImage: String, tint: Int64, dark: Bool, onClick: @escaping () -> Void) {
        model = FabModel(label: label, systemImage: systemImage)
        theme = GlassTheme(tint: tint, dark: dark)
        viewController = UIHostingController.transparent(FabHost(model: model, theme: theme, onClick: onClick))
        super.init()
    }

    func update(label: String, systemImage: String, tint: Int64, dark: Bool) {
        model.label = label
        model.systemImage = systemImage
        theme.update(tint: tint, dark: dark)
    }
}

// MARK: - Hosting

private extension UIHostingController {
    /// Clear background so the glass samples the Compose content behind it.
    static func transparent(_ root: Content) -> UIHostingController<Content> {
        let controller = UIHostingController(rootView: root)
        controller.view.backgroundColor = .clear
        controller.sizingOptions = []
        return controller
    }
}
