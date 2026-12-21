import Shared
import SwiftUI

/// The app's destinations above the recipe list (the stack root). Mirrors the web's routes;
/// Android has its own `@Serializable` routes (`androidMain/…/*Routes.kt`).
enum Route: Hashable {
    /// `/recipes/:id`
    case recipe(id: Int64)
    /// `/recipes/:id/:step`. `step` is only the page cook mode opens on; paging does not change it.
    case cook(id: Int64, step: String?)
    /// `/recipes/new` (nil) and `/recipes/:id/edit`. Inputs, so a pushed screen, not a sheet.
    case editor(id: Int64?)
    /// "Can be made with" for one ingredient of the editor's draft. Shares the editor's view model.
    case editorMaker(id: Int64?, ingredientId: Int64)
    /// "Goes well with" for the editor's draft. Shares the editor's view model.
    case editorLinks(id: Int64?)
    case recipeSettings(id: Int64)
    case settings

    /// The recipe whose view models this route shares (recipe and cook show the same one).
    var sharedRecipe: Int64? {
        switch self {
        case .recipe(let id), .cook(let id, _): id
        default: nil
        }
    }

    /// The editor store this route shares (`IosApp.editorOwner`): its recipe id, -1 for a new recipe.
    var sharedEditor: Int64? {
        switch self {
        case .editor(let id), .editorMaker(let id, _), .editorLinks(let id): id ?? -1
        default: nil
        }
    }
}

/// The navigation state: one stack. Screens reach it through the environment; Kotlin screens get
/// its moves as callbacks (`Destinations.swift`). Add sheets as separate state when one exists.
@Observable
final class Router {
    var path: [Route] = [] {
        didSet { releaseUnused(before: oldValue) }
    }

    func push(_ route: Route) { path.append(route) }

    /// Pushes unless `route` is already on top (a second tap on the same button).
    func pushOnce(_ route: Route) {
        if path.last != route { push(route) }
    }

    func pop() { _ = path.popLast() }

    /// The list, with recipe `id` over it (nil: just the list). Clears what was above.
    func show(recipe id: Int64?) {
        path = id.map { [.recipe(id: $0)] } ?? []
    }

    /// Back from cook mode to its recipe, or a fresh recipe screen if cook was opened alone.
    func leaveCook(_ id: Int64) {
        if let index = path.lastIndex(of: .recipe(id: id)) {
            path.removeSubrange((index + 1)...)
        } else {
            show(recipe: id)
        }
    }

    /// Builds the stack a link implies, as if tapped there: the recipe under cook mode or the editor.
    func open(_ link: any DeepLink) {
        switch link {
        case let link as DeepLinkRecipes:
            show(recipe: link.id?.int64Value)
        case let link as DeepLinkCook:
            show(recipe: link.id)
            push(.cook(id: link.id, step: link.step))
        case let link as DeepLinkEdit:
            let id = link.id?.int64Value
            show(recipe: id)
            push(.editor(id: id))
        default:
            break
        }
    }

    /// Recipe view models live in a store per recipe (`IosApp.recipeOwner`); free it once no route shows the recipe.
    private func releaseUnused(before old: [Route]) {
        let shown = Set(path.compactMap(\.sharedRecipe))
        for id in Set(old.compactMap(\.sharedRecipe)).subtracting(shown) {
            IosApp.shared.release(recipeId: id)
        }
        let editing = Set(path.compactMap(\.sharedEditor))
        for id in Set(old.compactMap(\.sharedEditor)).subtracting(editing) {
            IosApp.shared.releaseEditor(id: id)
        }
    }
}
