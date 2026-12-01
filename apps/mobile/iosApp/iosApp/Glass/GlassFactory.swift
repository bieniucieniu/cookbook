import Shared
import SwiftUI
import UIKit

/// Swift side of the Kotlin `NativeGlassFactory` (apps/mobile/shared iosMain).
/// Each call returns a handle owning one `UIHostingController` over an `@Observable`
/// model; Compose calls `update` on recomposition and SwiftUI re-renders in place.
final class GlassFactory: NSObject, NativeGlassFactory {
    func topBar(
        title: String,
        showBack: Bool,
        actions: [GlassAction],
        onBack: @escaping () -> Void
    ) -> any GlassTopBarHandle {
        TopBarHandle(title: title, showBack: showBack, actions: actions, onBack: onBack)
    }

    func button(
        label: String,
        systemImage: String?,
        prominent: Bool,
        onClick: @escaping () -> Void
    ) -> any GlassButtonHandle {
        ButtonHandle(label: label, systemImage: systemImage, prominent: prominent, onClick: onClick)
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
    let onBack: () -> Void

    var body: some View {
        GlassNavigationBar(title: model.title, showBack: model.showBack, items: model.items, onBack: onBack)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private final class TopBarHandle: NSObject, GlassTopBarHandle {
    private let model: TopBarModel
    let viewController: UIViewController

    init(title: String, showBack: Bool, actions: [GlassAction], onBack: @escaping () -> Void) {
        model = TopBarModel(title: title, showBack: showBack, items: actions.map(\.barItem))
        viewController = UIHostingController.transparent(TopBarHost(model: model, onBack: onBack))
        super.init()
    }

    func update(title: String, showBack: Bool, actions: [GlassAction]) {
        model.title = title
        model.showBack = showBack
        model.items = actions.map(\.barItem)
    }
}

private extension GlassAction {
    var barItem: GlassBarItem {
        GlassBarItem(id: id, label: label, systemImage: systemImage, action: { self.onClick() })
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
    let onClick: () -> Void

    var body: some View {
        GlassButton(label: model.label, systemImage: model.systemImage, prominent: model.prominent, action: onClick)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private final class ButtonHandle: NSObject, GlassButtonHandle {
    private let model: ButtonModel
    let viewController: UIViewController

    init(label: String, systemImage: String?, prominent: Bool, onClick: @escaping () -> Void) {
        model = ButtonModel(label: label, systemImage: systemImage, prominent: prominent)
        viewController = UIHostingController.transparent(ButtonHost(model: model, onClick: onClick))
        super.init()
    }

    func update(label: String, systemImage: String?, prominent: Bool) {
        model.label = label
        model.systemImage = systemImage
        model.prominent = prominent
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
