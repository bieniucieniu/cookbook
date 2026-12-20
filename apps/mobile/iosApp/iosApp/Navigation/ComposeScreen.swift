import Shared
import SwiftUI
import UIKit

/// The chrome one Compose screen asks for: its navigation bar and, in cook mode, the bottom toolbar.
@Observable
final class ScreenModel {
    var bar: NativeBar?
    var bottomBar: NativeBottomBar?
    private(set) var handle: ScreenHandle?

    /// The screen's controller, made once however often SwiftUI rebuilds the representable.
    func controller(_ make: () -> ScreenHandle) -> UIViewController {
        if let handle { return handle.viewController }
        let handle = make()
        self.handle = handle
        handle.onBar { [weak self] bar in onMain { self?.bar = bar } }
        handle.onBottomBar { [weak self] bottom in
            onMain { withAnimation(.spring(duration: 0.35, bounce: 0.2)) { self?.bottomBar = bottom } }
        }
        return handle.viewController
    }
}

/// A shared Compose screen as a stack destination. Its content extends under the bars (the safe
/// area reaches the Compose scaffold as padding); its title and actions become the native
/// navigation bar, and cook mode's toolbar floats over its bottom edge.
struct ComposeScreen: View {
    let make: () -> ScreenHandle
    @State private var model = ScreenModel()

    var body: some View {
        ComposeHost(model: model, make: make)
            .ignoresSafeArea()
            .navigationTitle(model.bar?.title ?? "")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ScreenToolbar(items: barItems) }
            .overlay(alignment: .bottom) {
                if let bottom = model.bottomBar {
                    GlassToolbar(
                        label: bottom.label, progress: bottom.progress, nextLabel: bottom.nextLabel,
                        canGoBack: bottom.canGoBack,
                        onPrevious: { model.handle?.previous() },
                        onNext: { model.handle?.next() }
                    )
                    .padding(.bottom, 16)
                    .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
    }

    private var barItems: [GlassBarItem] {
        let tap: (String) -> Void = { [model] id in model.handle?.tap(id: id) }
        return (model.bar?.items ?? []).map { item in
            let id = item.id
            let menu = item.menu?.map { entry in
                let entryId = entry.id
                return GlassMenuEntry(
                    id: entryId, label: entry.label, systemImage: entry.systemImage,
                    selected: entry.selected?.boolValue, enabled: entry.enabled, destructive: entry.destructive,
                    action: { tap(entryId) }
                )
            }
            return GlassBarItem(
                id: id, label: item.label, systemImage: item.systemImage, prominent: item.prominent,
                menu: menu, action: { tap(id) }
            )
        }
    }
}

/// Trailing navigation bar actions: SF Symbol buttons (grouped in one glass capsule on iOS 26),
/// then a prominent labelled one (Save, New recipe).
private struct ScreenToolbar: ToolbarContent {
    let items: [GlassBarItem]

    var body: some ToolbarContent {
        ToolbarItemGroup(placement: .topBarTrailing) {
            ForEach(items.filter { !$0.prominent }) { item in
                GlassBarButton(item: item) {
                    Label(item.label, systemImage: item.systemImage)
                }
            }
        }
        ToolbarItemGroup(placement: .topBarTrailing) {
            ForEach(items.filter(\.prominent)) { item in
                GlassBarButton(item: item) {
                    Label(item.label, systemImage: item.systemImage)
                        .labelStyle(.titleOnly)
                }
                .glassButtonStyle(prominent: true)
            }
        }
    }
}

private struct ComposeHost: UIViewControllerRepresentable {
    let model: ScreenModel
    let make: () -> ScreenHandle

    func makeUIViewController(context: Context) -> UIViewController {
        model.controller(make)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
