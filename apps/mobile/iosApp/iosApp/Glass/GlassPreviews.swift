import SwiftUI

private let brand = Color(argb: 0xFF8B_4F38)

#Preview("Glass toolbar") {
    ZStack(alignment: .bottom) {
        LinearGradient(colors: [.teal, .blue], startPoint: .top, endPoint: .bottom)
            .ignoresSafeArea()
        VStack(spacing: 24) {
            GlassToolbar(
                label: "Part 2 of 5", progress: 0.4, nextLabel: "Next",
                canGoBack: true, onPrevious: {}, onNext: {}
            )
        }
        .tint(brand)
        .padding(.bottom, 24)
    }
}
