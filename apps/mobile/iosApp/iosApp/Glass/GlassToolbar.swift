import SwiftUI

/// Cook mode's floating bottom bar: previous, progress ("Part N of M"), next. The progress
/// capsule and buttons share one `GlassEffectContainer`, so they read as one piece of glass.
struct GlassToolbar: View {
    var label: String
    var progress: Double
    var nextLabel: String
    var canGoBack: Bool
    var onPrevious: () -> Void
    var onNext: () -> Void

    @Namespace private var glassNamespace

    var body: some View {
        GlassGroup(spacing: 8) {
            HStack(spacing: 8) {
                Button(action: onPrevious) {
                    Image(systemName: "chevron.backward")
                        .font(.body.weight(.semibold))
                        .frame(width: 48, height: 48)
                }
                .disabled(!canGoBack)
                .foregroundStyle(.primary)
                .accessibilityLabel("Previous")
                .glassCapsule(id: "previous", namespace: glassNamespace)

                VStack(alignment: .leading, spacing: 6) {
                    Text(label)
                        .font(.footnote.weight(.medium))
                        .lineLimit(1)
                    ProgressView(value: progress)
                        .progressViewStyle(.linear)
                }
                .padding(.horizontal, 16)
                .frame(minWidth: 120, maxWidth: 200, minHeight: 48)
                .glassCapsule(id: "progress", namespace: glassNamespace)

                Button(action: onNext) {
                    HStack(spacing: 4) {
                        Text(nextLabel)
                        Image(systemName: "chevron.forward")
                    }
                    .font(.body.weight(.semibold))
                    .padding(.horizontal, 8)
                }
                .controlSize(.large)
                .glassButtonStyle(prominent: true)
            }
            .padding(.horizontal, 8)
        }
    }
}

/// Extended floating action button: a tinted, prominent glass capsule.
struct GlassFab: View {
    var label: String
    var systemImage: String
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Label(label, systemImage: systemImage)
                .font(.body.weight(.semibold))
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
        }
        .controlSize(.large)
        .glassButtonStyle(prominent: true)
    }
}
