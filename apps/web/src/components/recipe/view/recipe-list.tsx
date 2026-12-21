import {
  IconArrowUpRight,
  IconBowlSpoon,
  IconCarrot,
  IconSalad,
  IconToolsKitchen2,
} from "@/components/icons";
import type { RecipeLinkResponse, RelatedRecipe } from "@/generated/model";
import type { Catalog } from "@/lib/catalog";
import { composeList, type ComposeSummary, type ComposedLine } from "@/lib/recipe-compose";
import type { RecipeDraft } from "@/lib/recipe-draft";
import { lanes, rowMode, stepNumbers } from "@/lib/recipe-graph";
import { type RecipeSummary, summarize } from "@/lib/recipe-summary";
import { formatSpan } from "@/lib/units";
import { ToggleButton } from "@/components/m3/button";
import { ButtonGroup } from "@/components/m3/button-group";
import { FilterChip } from "@/components/m3/chip";
import { List } from "@/components/m3/list";
import { Tabs, TabsContent, TabsIndicator, TabsList, TabsTrigger } from "@/components/m3/tabs";
import type { JSX } from "@solidjs/web";
import {
  createMemo,
  createSignal,
  createStore,
  For,
  Match,
  onSettled,
  Show,
  Switch,
} from "solid-js";
import { MarkdownView } from "../markdown";
import { IconLabel, RowLabel } from "../parts";
import { ItemRow } from "./item-row";
import { StepCarousel } from "./step-carousel";
import { StepView } from "./step-view";
import { cn } from "@/lib/utils";
import { paths } from "@/paths";

/** What the list needs to sum a meal: related recipes and the reader's make and meal picks. */
export type MealPicks = {
  rootId: number;
  related: RelatedRecipe[];
  links: RecipeLinkResponse[];
  make: ReadonlySet<number>;
  setMade: (ingredientId: number, made: boolean) => void;
  meal: readonly number[];
  setInMeal: (recipeId: number, included: boolean) => void;
};

function draftLines(summary: RecipeSummary): ComposeSummary {
  const line = (item: RecipeSummary["ingredients"][number]) => ({
    id: item.id,
    amounts: item.amounts,
    optional: item.optional,
    alts: item.alts.map((alt) => alt.id),
    recipeId: item.recipeId,
  });
  return { ingredients: summary.ingredients.map(line), tools: summary.tools.map(line) };
}

/** Side-by-side rows are on unless the reader turned them off on this device. */
const sideBySideKey = "cookbook:side-by-side";

function loadSideBySide(): boolean {
  try {
    return localStorage.getItem(sideBySideKey) !== "off";
  } catch {
    return true;
  }
}

/**
 * Readable width for one step (about what the page allowed before it went full width): full
 * width up to the cap. The list centers it. Side-by-side rows do not use it and span the column.
 */
const stepWidth = "w-full max-w-[50rem]";

/**
 * Everything on one page: a checklist of what to get out, then compact steps with their own
 * items. Check marks live for this visit only. `stepAction` fills the top right of each step (the route puts a link to that step in cook mode there).
 */
export function RecipeList(props: {
  draft: RecipeDraft;
  cooks: number;
  catalog: Catalog;
  meal: MealPicks;
  stepAction?: (node: RecipeDraft["nodes"][number]) => JSX.Element;
}) {
  const [checked, setChecked] = createStore<Record<string, boolean>>({});
  const check = (key: string) => (value: boolean) =>
    setChecked((state) => {
      state[key] = value;
    });
  // The server cannot read localStorage, so render the default and apply the stored choice after
  // hydration.
  const [sideBySide, setSideBySide] = createSignal(true);
  onSettled(() => {
    setSideBySide(loadSideBySide());
  });
  const toggleSideBySide = (on: boolean) => {
    setSideBySide(on);
    try {
      localStorage.setItem(sideBySideKey, on ? "on" : "off");
    } catch {
      return;
    }
  };
  const rows = createMemo(() => lanes(props.draft.nodes, props.draft.edges));
  const summary = createMemo(() => summarize(props.draft));
  const composed = createMemo(() =>
    composeList({
      rootId: props.meal.rootId,
      main: draftLines(summary()),
      related: props.meal.related,
      make: props.meal.make,
      meal: props.meal.meal,
      scale: props.draft.cooks > 0 ? props.cooks / props.draft.cooks : 1,
      cooks: props.cooks,
    })
  );
  const relatedById = createMemo(() => new Map(props.meal.related.map((item) => [item.id, item])));
  const titleOf = (id: number) =>
    id === props.meal.rootId ? props.draft.title : (relatedById().get(id)?.title ?? "");
  /** "for Paste, Naan" once a line comes from more than the recipe on the page. */
  const forNote = (line: ComposedLine) =>
    line.from.length === 1 && line.from[0] === props.meal.rootId
      ? ""
      : `for ${line.from.map(titleOf).join(", ")}`;
  const linked = createMemo(() =>
    props.meal.links.flatMap((link) => {
      const recipe = relatedById().get(link.recipeId);
      return recipe ? [{ recipe, note: link.note }] : [];
    })
  );
  const numbers = createMemo(() => stepNumbers(props.draft.nodes, props.draft.edges));
  const modeOf = (row: { key: string }[]) => rowMode(row, props.draft.nodes, props.draft.edges);

  /** The side-by-side switch only matters for rows done at the same time. */
  const hasRows = () => rows().some((row) => row.length > 1 && modeOf(row) === "and");
  const step = (node: RecipeDraft["nodes"][number]) => (
    <StepView
      node={node}
      number={numbers().get(node.key)}
      catalog={props.catalog}
      draftCooks={props.draft.cooks}
      cooks={props.cooks}
      action={props.stepAction?.(node)}
      class="w-full"
    />
  );

  return (
    <div class="grid gap-8 expanded:grid-cols-[minmax(0,20rem)_minmax(0,1fr)] expanded:items-start">
      {/* The checklist scrolls with the page, next to the steps. No scroll area of its own. */}
      <aside aria-label="What you need">
        <div class="flex flex-col gap-6">
          <Show when={composed().subProducts.length > 0}>
            <section class="flex flex-col gap-3" aria-label="Make or buy">
              <h2 class="typescale-title-medium text-on-surface">
                <IconLabel icon={IconBowlSpoon} label="Make or buy" />
              </h2>
              <ul class="flex flex-col gap-3">
                <For each={composed().subProducts}>
                  {(item) => (
                    <li class="flex flex-col gap-1.5">
                      <div class="flex flex-wrap items-center justify-between gap-2">
                        <a
                          href={paths.recipes(String(item.recipe.id))}
                          class="inline-flex min-w-0 items-center gap-1 typescale-body-large text-on-surface underline-offset-4 hover:underline"
                        >
                          {props.catalog.name("ingredient", item.ingredientId)}
                          <IconArrowUpRight size={16} aria-hidden="true" />
                        </a>
                        <ButtonGroup
                          variant="connected"
                          size="xs"
                          aria-label={`Make or buy ${props.catalog.name("ingredient", item.ingredientId)}`}
                        >
                          <ToggleButton
                            variant="tonal"
                            pressed={!item.made}
                            onPressedChange={() => props.meal.setMade(item.ingredientId, false)}
                          >
                            Buy
                          </ToggleButton>
                          <ToggleButton
                            variant="tonal"
                            pressed={item.made}
                            onPressedChange={() => props.meal.setMade(item.ingredientId, true)}
                          >
                            Make
                          </ToggleButton>
                        </ButtonGroup>
                      </div>
                      <Show when={item.made}>
                        <p class="typescale-body-small text-on-surface-variant">
                          {item.guess
                            ? `Counts one batch of ${item.recipe.title}: its yield does not match the amount used.`
                            : `Adds ${item.recipe.title} (${formatSpan(
                                item.recipe.elapsedMinSeconds,
                                item.recipe.elapsedMaxSeconds
                              )}).`}
                        </p>
                      </Show>
                    </li>
                  )}
                </For>
              </ul>
            </section>
          </Show>
          <section class="flex flex-col gap-3">
            <h2 class="typescale-title-medium text-on-surface">
              <IconLabel icon={IconCarrot} label="Ingredients" />
            </h2>
            <Show
              when={composed().ingredients.length > 0}
              fallback={<p class="typescale-body-medium text-on-surface-variant">None listed.</p>}
            >
              <List aria-label="Ingredients" class="py-0">
                <For each={composed().ingredients}>
                  {(line) => (
                    <For each={line.amounts}>
                      {(amount) => {
                        const id = `${line.id}:${amount.unit ?? ""}`;
                        return (
                          <ItemRow
                            name={props.catalog.name("ingredient", line.id)}
                            qty={amount.qty}
                            unit={amount.unit}
                            optional={line.optional}
                            alts={line.alts.map((alt) => props.catalog.name("ingredient", alt))}
                            note={[forNote(line), line.guess ? "about" : ""]
                              .filter(Boolean)
                              .join(" · ")}
                            checked={checked[id] ?? false}
                            onChange={check(id)}
                          />
                        );
                      }}
                    </For>
                  )}
                </For>
              </List>
            </Show>
          </section>
          <Show when={composed().tools.length > 0}>
            <section class="flex flex-col gap-3">
              <h2 class="typescale-title-medium text-on-surface">
                <IconLabel icon={IconToolsKitchen2} label="Tools" />
              </h2>
              <List aria-label="Tools" class="py-0">
                <For each={composed().tools}>
                  {(line) => (
                    <ItemRow
                      name={props.catalog.name("tool", line.id)}
                      optional={line.optional}
                      alts={line.alts.map((alt) => props.catalog.name("tool", alt))}
                      note={forNote(line)}
                      checked={checked[`tool:${line.id}`] ?? false}
                      onChange={check(`tool:${line.id}`)}
                    />
                  )}
                </For>
              </List>
            </section>
          </Show>
          <Show when={linked().length > 0}>
            <section class="flex flex-col gap-3" aria-label="Goes well with">
              <h2 class="typescale-title-medium text-on-surface">
                <IconLabel icon={IconSalad} label="Goes well with" />
              </h2>
              <ul class="flex flex-col gap-3">
                <For each={linked()}>
                  {(item) => (
                    <li class="flex flex-wrap items-center justify-between gap-2">
                      <div class="flex min-w-0 flex-col">
                        <a
                          href={paths.recipes(String(item.recipe.id))}
                          class="inline-flex items-center gap-1 typescale-body-large text-on-surface underline-offset-4 hover:underline"
                        >
                          {item.recipe.title}
                          <IconArrowUpRight size={16} aria-hidden="true" />
                        </a>
                        <Show when={item.note}>
                          <span class="typescale-body-small text-on-surface-variant">
                            {item.note}
                          </span>
                        </Show>
                      </div>
                      <FilterChip
                        pressed={props.meal.meal.includes(item.recipe.id)}
                        onPressedChange={(pressed) => props.meal.setInMeal(item.recipe.id, pressed)}
                      >
                        Add to meal
                      </FilterChip>
                    </li>
                  )}
                </For>
              </ul>
            </section>
          </Show>
          <Show when={props.draft.notes.trim()}>
            <section class="flex flex-col gap-2">
              <h2 class="typescale-title-medium text-on-surface">Tips</h2>
              <MarkdownView value={props.draft.notes} />
            </section>
          </Show>
        </div>
      </aside>

      {/* The column and the list are full width; each single step caps itself and centers. */}
      <div class="flex w-full min-w-0 flex-col items-center gap-4">
        <Show when={hasRows()}>
          <div class={`flex justify-end ${stepWidth}`}>
            <FilterChip pressed={sideBySide()} onPressedChange={toggleSideBySide}>
              Side by side
            </FilterChip>
          </div>
        </Show>
        {/* No cards: steps and rows are split by dividers. */}
        <ol class="flex w-full flex-col items-center divide-y divide-outline-variant">
          <For each={rows()} keyed={false}>
            {(row) => (
              <li
                class={cn(
                  "py-6 first:pt-0 last:pb-0",
                  row().length > 1 ? "flex w-full flex-col gap-2" : stepWidth
                )}
              >
                <Switch>
                  <Match when={row().length === 1}>{step(row()[0]!)}</Match>
                  {/* Pick one: the options are tabs, one step at a time. */}
                  <Match when={modeOf(row()) === "xor"}>
                    <div class={`flex flex-col gap-2 self-center ${stepWidth}`}>
                      <RowLabel mode="xor" />
                      <Tabs variant="secondary" defaultValue={row()[0]?.key}>
                        <TabsList aria-label="Steps to pick from">
                          <For each={row()}>
                            {(node) => <TabsTrigger value={node.key}>{node.title}</TabsTrigger>}
                          </For>
                          <TabsIndicator />
                        </TabsList>
                        <For each={row()}>
                          {(node) => (
                            <TabsContent value={node.key} class="pt-4">
                              {step(node)}
                            </TabsContent>
                          )}
                        </For>
                      </Tabs>
                    </div>
                  </Match>
                  {/* At the same time: side by side, or stacked. */}
                  <Match when={sideBySide()}>
                    <StepCarousel
                      each={row()}
                      label={<RowLabel mode="and" />}
                      name="Steps to do at the same time"
                    >
                      {(node) => step(node)}
                    </StepCarousel>
                  </Match>
                  <Match when>
                    <div class={`flex flex-col gap-2 self-center ${stepWidth}`}>
                      <RowLabel mode="and" />
                      <div class="flex flex-col divide-y divide-outline-variant">
                        <For each={row()}>
                          {(node) => <div class="py-4 first:pt-2 last:pb-0">{step(node)}</div>}
                        </For>
                      </div>
                    </div>
                  </Match>
                </Switch>
              </li>
            )}
          </For>
        </ol>
      </div>
    </div>
  );
}
