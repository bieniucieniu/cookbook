import { Recipes } from "@/generated/recipes/recipes";
import { type Accessor, createMemo } from "solid-js";

export type RecipeOption = { id: number; title: string };

/**
 * Recipes the reader can open, by title, for the sub-recipe and link pickers. `selfId` (the
 * recipe being edited) is left out: a recipe cannot use or link itself. Reading it suspends to the
 * nearest `<Loading>`.
 */
export function useRecipeOptions(selfId: Accessor<number | undefined>): Accessor<RecipeOption[]> {
  const all = createMemo(async () =>
    (await Recipes.listRecipes())
      .map((recipe) => ({ id: recipe.id, title: recipe.title }))
      .sort((left, right) => left.title.localeCompare(right.title))
  );
  return createMemo(() => all().filter((recipe) => recipe.id !== selfId()));
}
