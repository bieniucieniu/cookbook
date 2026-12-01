import SwiftUI

/// Stub Liquid Glass button: `.glass` / `.glassProminent` on iOS 26,
/// `.bordered` / `.borderedProminent` before.
struct GlassButton: View {
    var label: String
    var systemImage: String?
    var prominent: Bool = false
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            if let systemImage {
                Label(label, systemImage: systemImage)
            } else {
                Text(label)
            }
        }
        .controlSize(.large)
        .glassButtonStyle(prominent: prominent)
    }
}

extension View {
    @ViewBuilder
    func glassButtonStyle(prominent: Bool) -> some View {
        if #available(iOS 26, *) {
            if prominent {
                self.buttonStyle(.glassProminent)
            } else {
                self.buttonStyle(.glass)
            }
        } else if prominent {
            self.buttonStyle(.borderedProminent)
        } else {
            self.buttonStyle(.bordered)
        }
    }
}
