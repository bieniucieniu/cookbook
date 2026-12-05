import SwiftUI

/// One trailing action in a ``GlassNavigationBar``. A `prominent` item shows its label in a
/// tinted capsule (Save); the rest are SF Symbol buttons grouped in one capsule. With `menu`,
/// the button opens a native menu (it grows out of the glass on iOS 26) instead of `action`.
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

/// Liquid Glass navigation bar: a floating back capsule, the title, and trailing action
/// capsules. Uses `glassEffect` on iOS 26 and falls back to a material on older iOS.
struct GlassNavigationBar: View {
    var title: String
    var showBack: Bool
    var items: [GlassBarItem]
    var onBack: () -> Void

    @Namespace private var glassNamespace

    private var plain: [GlassBarItem] { items.filter { !$0.prominent } }
    private var prominent: [GlassBarItem] { items.filter(\.prominent) }

    var body: some View {
        GlassGroup(spacing: 12) {
            HStack(spacing: 12) {
                if showBack {
                    Button(action: onBack) {
                        Image(systemName: "chevron.backward")
                            .font(.body.weight(.semibold))
                            .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel("Back")
                    .foregroundStyle(.primary)
                    .glassCapsule(id: "back", namespace: glassNamespace)
                }

                // One spacer: actions always sit on the trailing edge.
                Spacer(minLength: 0)

                if !plain.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(plain) { item in
                            GlassBarButton(item: item) {
                                Image(systemName: item.systemImage)
                                    .frame(width: 40, height: 44)
                            }
                            .accessibilityLabel(item.label)
                        }
                    }
                    .foregroundStyle(.primary)
                    .padding(.horizontal, 4)
                    .fixedSize()
                    .glassCapsule(id: "actions", namespace: glassNamespace)
                }

                ForEach(prominent) { item in
                    GlassBarButton(item: item) {
                        Label(item.label, systemImage: item.systemImage)
                            .font(.body.weight(.semibold))
                            .lineLimit(1)
                            .fixedSize()
                            .padding(.horizontal, 4)
                    }
                    .layoutPriority(1)
                    .controlSize(.large)
                    .glassButtonStyle(prominent: true)
                    .transition(.opacity.combined(with: .scale(scale: 0.8)))
                }
            }
            .padding(.horizontal, 16)
        }
    }
}

/// A bar item's control: a plain button, or a `Menu` when the item has one. The menu is the
/// system's, so on iOS 26 it morphs out of the glass capsule it was opened from.
private struct GlassBarButton<Content: View>: View {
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
