import Shared
import SwiftUI

// One view per destination: the shared Compose screen (`Screens.kt`), wired to the router.

struct RecipeListDestination: View {
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router] in
            Screens.shared.recipeList(
                onOpen: { router.push(.recipe(id: $0.int64Value)) },
                onNew: { router.push(.editor(id: nil)) },
                onSettings: { router.pushOnce(.settings) }
            )
        }
    }
}

struct RecipeDestination: View {
    let id: Int64
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router, id] in
            Screens.shared.recipe(
                id: id,
                onBack: { router.pop() },
                onCook: { router.push(.cook(id: id, step: $0)) },
                onEdit: { router.push(.editor(id: id)) },
                onSettings: { router.pushOnce(.recipeSettings(id: id)) }
            )
        }
    }
}

struct CookDestination: View {
    let id: Int64
    let step: String?
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router, id, step] in
            Screens.shared.cook(
                id: id,
                step: step,
                onBack: { router.pop() },
                onList: { router.leaveCook(id) }
            )
        }
    }
}

struct EditorDestination: View {
    let id: Int64?
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router, id] in
            Screens.shared.editor(
                id: id ?? -1,
                onClose: { router.pop() },
                onSaved: { router.show(recipe: $0.int64Value) },
                onSettings: { router.pushOnce(.recipeSettings(id: $0.int64Value)) }
            )
        }
    }
}

struct RecipeSettingsDestination: View {
    let id: Int64
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router, id] in
            Screens.shared.recipeSettings(
                id: id,
                onBack: { router.pop() },
                onDeleted: { router.show(recipe: nil) }
            )
        }
    }
}

struct SettingsDestination: View {
    @Environment(Router.self) private var router

    var body: some View {
        ComposeScreen { [router] in
            Screens.shared.settings(onBack: { router.pop() })
        }
    }
}
