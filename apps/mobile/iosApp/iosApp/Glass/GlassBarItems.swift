import SwiftUI

/// One trailing navigation bar action (`ScreenToolbar`). A `prominent` item shows its label in a
/// tinted capsule (Save); the rest are SF Symbol buttons. With `menu`, the button opens a native
/// menu (it grows out of the glass on iOS 26) instead of `action`.
struct GlassBarItem: Identifiable {
    let id: String
    let label: String
    let systemImage: String
    let prominent: Bool
    var menu: [GlassMenuEntry]? = nil
    let action: () -> Void
}

/// One entry of a ``GlassBarItem`` menu. A non-nil `selected` draws a checkmark toggle; a
/// disabled entry is an info row (the account email).
struct GlassMenuEntry: Identifiable {
    let id: String
    let label: String
    var systemImage: String? = nil
    var selected: Bool? = nil
    var enabled: Bool = true
    var destructive: Bool = false
    let action: () -> Void
}

/// A bar item's control: a plain button, or a `Menu` when the item has one. The menu is the
/// system's, so on iOS 26 it morphs out of the glass capsule it was opened from.
struct GlassBarButton<Content: View>: View {
    let item: GlassBarItem
    @ViewBuilder var label: Content

    var body: some View {
        if let menu = item.menu {
            Menu {
                ForEach(menu) { entry in
                    GlassMenuRow(entry: entry)
                }
            } label: {
                label
            }
            .menuOrder(.fixed)
        } else {
            Button(action: item.action) { label }
        }
    }
}

private struct GlassMenuRow: View {
    let entry: GlassMenuEntry

    var body: some View {
        if let selected = entry.selected {
            Toggle(isOn: Binding(get: { selected }, set: { _ in entry.action() })) {
                rowLabel
            }
            .disabled(!entry.enabled)
        } else {
            Button(role: entry.destructive ? .destructive : nil, action: entry.action) {
                rowLabel
            }
            .disabled(!entry.enabled)
        }
    }

    @ViewBuilder private var rowLabel: some View {
        if let systemImage = entry.systemImage {
            Label(entry.label, systemImage: systemImage)
        } else {
            Text(entry.label)
        }
    }
}

/// `GlassEffectContainer` on iOS 26, so adjacent glass shapes blend and morph; plain content before.
struct GlassGroup<Content: View>: View {
    var spacing: CGFloat
    @ViewBuilder var content: Content

    var body: some View {
        if #available(iOS 26, *) {
            GlassEffectContainer(spacing: spacing) { content }
        } else {
            content
        }
    }
}

extension View {
    /// Interactive Liquid Glass capsule on iOS 26; `.ultraThinMaterial` capsule before.
    @ViewBuilder
    func glassCapsule(id: String, namespace: Namespace.ID, tinted: Color? = nil) -> some View {
        if #available(iOS 26, *) {
            self
                .glassEffect(.regular.tint(tinted).interactive(), in: .capsule)
                .glassEffectID(id, in: namespace)
        } else {
            self.background(.ultraThinMaterial, in: .capsule)
        }
    }
}
