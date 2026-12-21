import type { RecipeDetail } from "@/generated/model";
import type { Catalog } from "@/lib/catalog";
import type { RecipeDraft } from "@/lib/recipe-draft";
import { type Accessor, createContext, useContext } from "solid-js";

/** What the recipe layout loads once for the list and the cook steps under it. */
export type RecipeView = {
  recipeId: Accessor<string>;
  detail: Accessor<RecipeDetail>;
  draft: Accessor<RecipeDraft>;
  /** Cooks to scale amounts to. Kept when moving between the list and the steps. */
  cooks: Accessor<number>;
  catalog: Catalog;
  userId: Accessor<number | undefined>;
  /** Ingredients to make with their recipe instead of buying. For this visit only; none = buy all. */
  make: Accessor<ReadonlySet<number>>;
  setMade: (ingredientId: number, made: boolean) => void;
  /** Linked recipes added to the meal, in link order. For this visit only. */
  meal: Accessor<readonly number[]>;
  setInMeal: (recipeId: number, included: boolean) => void;
};

/** Provided by the recipe layout route. Without it, `useContext` throws ContextNotFoundError. */
export const RecipeViewContext = createContext<RecipeView>();

export function useRecipeView(): RecipeView {
  return useContext(RecipeViewContext);
}
