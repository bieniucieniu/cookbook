import SwiftUI

private let brand = Color(argb: 0xFF8B_4F38)

#Preview("Glass toolbar and FAB") {
    ZStack(alignment: .bottom) {
        LinearGradient(colors: [.teal, .blue], startPoint: .top, endPoint: .bottom)
            .ignoresSafeArea()
        VStack(spacing: 24) {
            GlassButton(label: "Start cooking", systemImage: "frying.pan", prominent: true, action: {})
            GlassFab(label: "New recipe", systemImage: "plus", action: {})
            GlassToolbar(
                label: "Part 2 of 5", progress: 0.4, nextLabel: "Next",
                canGoBack: true, onPrevious: {}, onNext: {}
            )
        }
        .tint(brand)
        .padding(.bottom, 24)
    }
}
