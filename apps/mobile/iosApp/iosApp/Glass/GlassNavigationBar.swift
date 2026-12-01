import SwiftUI

/// One trailing action in a ``GlassNavigationBar``.
struct GlassBarItem: Identifiable {
    let id: String
    let label: String
    let systemImage: String
    let action: () -> Void
}

/// Stub Liquid Glass navigation bar: a floating back capsule, the title, and trailing
/// action capsules. Uses `glassEffect` on iOS 26 and falls back to a material on older iOS.
struct GlassNavigationBar: View {
    var title: String
    var showBack: Bool
    var items: [GlassBarItem]
    var onBack: () -> Void

    @Namespace private var glassNamespace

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
                    .glassCapsule(id: "back", namespace: glassNamespace)
                }

                Text(title)
                    .font(.headline)
                    .lineLimit(1)
                    .padding(.horizontal, 16)
                    .frame(height: 44)
                    .glassCapsule(id: "title", namespace: glassNamespace)

                Spacer(minLength: 0)

                if !items.isEmpty {
                    HStack(spacing: 4) {
                        ForEach(items) { item in
                            Button(action: item.action) {
                                Image(systemName: item.systemImage)
                                    .frame(width: 40, height: 44)
                            }
                            .accessibilityLabel(item.label)
                        }
                    }
                    .padding(.horizontal, 4)
                    .glassCapsule(id: "actions", namespace: glassNamespace)
                }
            }
            .padding(.horizontal, 16)
            .tint(.primary)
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
    func glassCapsule(id: String, namespace: Namespace.ID) -> some View {
        if #available(iOS 26, *) {
            self
                .glassEffect(.regular.interactive(), in: .capsule)
                .glassEffectID(id, in: namespace)
        } else {
            self.background(.ultraThinMaterial, in: .capsule)
        }
    }
}
