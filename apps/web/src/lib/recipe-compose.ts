import type { RelatedRecipe } from "@/generated/model";

/** One ingredient or tool line, whichever summary it came from (the live draft or the API). */
export type ComposeLine = {
  id: number;
  amounts: { qty: number | null; unit: string | null }[];
  optional: boolean;
  alts: number[];
  /** A recipe that makes it. Only ingredients have one. */
  recipeId: number | null;
};

export type ComposeSummary = { ingredients: ComposeLine[]; tools: ComposeLine[] };

/** A summed line of the whole meal. `from` lists every recipe that needs it, in the order found. */
export type ComposedLine = {
  id: number;
  amounts: { qty: number | null; unit: string | null }[];
  optional: boolean;
  alts: number[];
  from: number[];
  /** Some amount is a guess: a made sub-recipe whose yield does not match the unit used. */
  guess: boolean;
};

/** An ingredient a readable recipe can make. The cook picks make or buy. */
export type SubProduct = {
  ingredientId: number;
  recipe: RelatedRecipe;
  made: boolean;
  /** Made, but the yield could not be matched to the amount used, so one batch is counted. */
  guess: boolean;
};

export type ComposedList = {
  ingredients: ComposedLine[];
  tools: ComposedLine[];
  subProducts: SubProduct[];
};

/** A related recipe's summary in the shape `composeList` reads. */
export function relatedSummary(recipe: RelatedRecipe): ComposeSummary {
  return {
    ingredients: recipe.summary.ingredients.map((line) => ({
      id: line.ingredientId,
      amounts: line.amounts.map((amount) => ({
        qty: amount.qty ?? null,
        unit: amount.unit ?? null,
      })),
      optional: line.optional,
      alts: line.alts.map((alt) => alt.altIngredientId),
      recipeId: line.recipeId ?? null,
    })),
    tools: recipe.summary.tools.map((line) => ({
      id: line.toolId,
      amounts: [],
      optional: line.optional,
      alts: line.alts.map((alt) => alt.altToolId),
      recipeId: null,
    })),
  };
}

function sameUnit(left: string | null | undefined, right: string | null | undefined): boolean {
  return (left?.trim().toLowerCase() || null) === (right?.trim().toLowerCase() || null);
}

/**
 * Batches of `recipe` needed for one use: the amount used (times `factor`) over the yield, when
 * there is exactly one amount in the yield's unit. Otherwise one batch per batch of the parent.
 */
export function batches(
  amounts: ComposeLine["amounts"],
  factor: number,
  recipe: Pick<RelatedRecipe, "yieldQty" | "yieldUnit">
): { factor: number; guess: boolean } {
  const measured = amounts.filter((amount) => amount.qty != null);
  const only = measured.length === 1 ? measured[0] : undefined;
  if (recipe.yieldQty && only?.qty != null && sameUnit(only.unit, recipe.yieldUnit)) {
    return { factor: (only.qty * factor) / recipe.yieldQty, guess: false };
  }
  return { factor, guess: true };
}

/**
 * The shopping list of a meal, summed in the client (docs/recipes.md, Sub-recipes and links):
 *
 * 1. The main recipe's lines times `scale` (cooks / the recipe's cooks).
 * 2. An ingredient in `make` whose recipe is in `related` is replaced by that recipe's lines,
 *    scaled to the amount used (`batches`). Its own sub-products follow the same choices.
 * 3. Each recipe in `meal` adds its lines times `cooks` / its own cooks.
 * 4. Lines add up per ingredient and unit. Tools are a union.
 */
export function composeList(input: {
  rootId: number;
  main: ComposeSummary;
  related: RelatedRecipe[];
  /** Ingredient ids to make instead of buy. */
  make: ReadonlySet<number>;
  /** Linked recipe ids to add to the meal, in order. */
  meal: readonly number[];
  scale: number;
  cooks: number;
}): ComposedList {
  const byId = new Map(input.related.map((recipe) => [recipe.id, recipe]));
  const ingredients = new Map<number, ComposedLine>();
  const tools = new Map<number, ComposedLine>();
  const subProducts = new Map<number, SubProduct>();

  const add = (
    target: Map<number, ComposedLine>,
    line: ComposeLine,
    factor: number,
    guess: boolean,
    from: number
  ) => {
    const known = target.get(line.id);
    const entry: ComposedLine = known ?? {
      id: line.id,
      amounts: [],
      optional: true,
      alts: [],
      from: [],
      guess: false,
    };
    for (const amount of line.amounts) {
      const qty = amount.qty == null ? null : amount.qty * factor;
      const same = entry.amounts.find((existing) => sameUnit(existing.unit, amount.unit));
      if (!same) entry.amounts.push({ qty, unit: amount.unit });
      else if (qty != null) same.qty = (same.qty ?? 0) + qty;
    }
    entry.optional = entry.optional && line.optional;
    for (const alt of line.alts) if (!entry.alts.includes(alt)) entry.alts.push(alt);
    if (!entry.from.includes(from)) entry.from.push(from);
    entry.guess = entry.guess || guess;
    target.set(line.id, entry);
  };

  const expand = (
    recipeId: number,
    summary: ComposeSummary,
    factor: number,
    guess: boolean,
    path: ReadonlySet<number>
  ) => {
    for (const line of summary.ingredients) {
      const recipe = line.recipeId == null ? undefined : byId.get(line.recipeId);
      // A loop cannot be saved, but a stale cache could still show one: buy it then.
      if (!recipe || path.has(recipe.id)) {
        add(ingredients, line, factor, guess, recipeId);
        continue;
      }
      const made = input.make.has(line.id);
      const known = subProducts.get(line.id);
      if (!made) {
        if (!known) subProducts.set(line.id, { ingredientId: line.id, recipe, made, guess: false });
        add(ingredients, line, factor, guess, recipeId);
        continue;
      }
      const needed = batches(line.amounts, factor, recipe);
      subProducts.set(line.id, {
        ingredientId: line.id,
        recipe,
        made,
        guess: (known?.guess ?? false) || needed.guess,
      });
      expand(
        recipe.id,
        relatedSummary(recipe),
        needed.factor,
        guess || needed.guess,
        new Set([...path, recipe.id])
      );
    }
    for (const line of summary.tools) add(tools, line, 1, false, recipeId);
  };

  expand(input.rootId, input.main, input.scale, false, new Set([input.rootId]));
  for (const id of input.meal) {
    const recipe = byId.get(id);
    if (!recipe || id === input.rootId) continue;
    const scale = recipe.cooks > 0 ? input.cooks / recipe.cooks : 1;
    expand(id, relatedSummary(recipe), scale, false, new Set([input.rootId, id]));
  }
  return {
    ingredients: [...ingredients.values()],
    tools: [...tools.values()],
    subProducts: [...subProducts.values()],
  };
}
