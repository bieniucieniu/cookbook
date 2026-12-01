import SwiftUI

#Preview("Glass navigation bar") {
    ZStack(alignment: .top) {
        LinearGradient(colors: [.orange, .pink, .purple], startPoint: .topLeading, endPoint: .bottomTrailing)
            .ignoresSafeArea()
        GlassNavigationBar(
            title: "Recipes",
            showBack: true,
            items: [
                GlassBarItem(id: "search", label: "Search", systemImage: "magnifyingglass", action: {}),
                GlassBarItem(id: "add", label: "Add", systemImage: "plus", action: {}),
            ],
            onBack: {}
        )
    }
}

#Preview("Glass buttons") {
    ZStack {
        LinearGradient(colors: [.teal, .blue], startPoint: .top, endPoint: .bottom)
            .ignoresSafeArea()
        VStack(spacing: 16) {
            GlassButton(label: "Cook", systemImage: "flame", prominent: true, action: {})
            GlassButton(label: "Save", systemImage: "bookmark", action: {})
            GlassButton(label: "Plain", action: {})
        }
    }
}
