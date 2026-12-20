import Shared
import SwiftUI
import UIKit

/// Swift side of the Kotlin `NativeGlassFactory` (apps/mobile/shared iosMain).
/// Each call returns a handle owning one `UIHostingController` over an `@Observable`
/// model; Compose calls `update` on recomposition and SwiftUI re-renders in place.
/// `tint` is the Material 3 primary color (ARGB), so glass accents match the app palette;
/// `dark` is the app's theme, which can differ from the system's.
final class GlassFactory: NSObject, NativeGlassFactory {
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
