import SwiftUI

private let brand = Color(argb: 0xFF8B_4F38)

#Preview("Glass navigation bar") {
    ZStack(alignment: .top) {
        LinearGradient(colors: [.orange, .pink, .purple], startPoint: .topLeading, endPoint: .bottomTrailing)
            .ignoresSafeArea()
        GlassNavigationBar(
            title: "Recipes",
            showBack: true,
            items: [
                GlassBarItem(id: "text", label: "Text size", systemImage: "textformat.size", prominent: false, action: {}),
                GlassBarItem(
                    id: "theme", label: "Theme", systemImage: "sun.max", prominent: false,
                    menu: [
                        GlassMenuEntry(id: "light", label: "Light", systemImage: "sun.max", selected: true, action: {}),
                        GlassMenuEntry(id: "dark", label: "Dark", systemImage: "moon", selected: false, action: {}),
                    ],
                    action: {}
                ),
                GlassBarItem(id: "save", label: "Save", systemImage: "square.and.arrow.down", prominent: true, action: {}),
            ],
            onBack: {}
        )
        .tint(brand)
    }
}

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
