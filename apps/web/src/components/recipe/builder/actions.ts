import type {
  IngredientSwapWrite,
  NodeIngredientWrite,
  NodeToolWrite,
  SpanWrite,
  ToolSwapWrite,
} from "@/generated/model";
import { blankNode, nextStepKey, type DraftNode, type RecipeDraft } from "@/lib/recipe-draft";
import {
  attachEdges,
  detachEdges,
  incoming,
  outgoing,
  placement,
  type Relation,
} from "@/lib/recipe-graph";
import type { StoreSetter } from "solid-js";

export type DraftActions = ReturnType<typeof createDraftActions>;

/** Every draft edit in one place, so the panes stay thin and graph cleanup is not forgotten. */
export function createDraftActions(draft: RecipeDraft, setDraft: StoreSetter<RecipeDraft>) {
  const indexOf = (key: string) => draft.nodes.findIndex((node) => node.key === key);
  const renumber = (nodes: DraftNode[]) => nodes.forEach((node, ord) => (node.ord = ord));
  const plain = () => draft.edges.map((edge) => ({ from: edge.from, to: edge.to }));

  /** `edges` with the labels of edges that were already there. */
  const keepLabels = (state: RecipeDraft, edges: { from: string; to: string }[]) =>
    edges.map((edge) => ({
      ...edge,
      label: state.edges.find((old) => old.from === edge.from && old.to === edge.to)?.label ?? "",
    }));

  /** Edits one step in place. */
  const updateNode = (key: string, update: (node: DraftNode) => void) =>
    setDraft((state) => {
      const node = state.nodes.find((item) => item.key === key);
      if (node) update(node);
    });

  /** Rewires `key` to `relation` of `anchor`, keeping labels of edges that survive. */
  const wire = (key: string, relation: Relation, anchor: string | undefined) => {
    const detached = detachEdges(key, plain());
    const { edges, modes } = attachEdges(key, relation, anchor, draft.nodes, detached);
    setDraft((state) => {
      state.edges = keepLabels(state, edges);
      for (const [nodeKey, mode] of modes) {
        const node = state.nodes.find((item) => item.key === nodeKey);
        if (node) node.branchMode = mode;
      }
    });
  };

  /** List position for a step placed at `relation` to `anchor`: right after the anchor. */
  const positionFor = (anchor: string | undefined) => {
    if (anchor === undefined) return draft.nodes.length;
    const at = indexOf(anchor);
    return at < 0 ? draft.nodes.length : at + 1;
  };

  /** Edits one ingredient (or tool) of one step in place. */
  const ingredient = (key: string, id: number, update: (item: NodeIngredientWrite) => void) =>
    updateNode(key, (node) => {
      const item = node.ingredients.find((entry) => entry.ingredientId === id);
      if (item) update(item);
    });
  const tool = (key: string, id: number, update: (item: NodeToolWrite) => void) =>
    updateNode(key, (node) => {
      const item = node.tools.find((entry) => entry.toolId === id);
      if (item) update(item);
    });

  /** Whether `key` can move to `relation` of `anchor`, checked on the graph without it. */
  const canMove = (key: string, relation: Relation, anchor: string) =>
    anchor !== key &&
    placement(
      anchor,
      relation,
      draft.nodes.filter((node) => node.key !== key),
      detachEdges(key, plain())
    ).ok;

  return {
    canPlace: (anchor: string, relation: Relation) =>
      placement(anchor, relation, draft.nodes, draft.edges),

    /** Adds an empty step at `relation` to `anchor`. No anchor: after every open arm. */
    addStep(relation: Relation, anchor?: string): string | undefined {
      if (anchor !== undefined && !placement(anchor, relation, draft.nodes, draft.edges).ok) {
        return undefined;
      }
      const key = nextStepKey(draft.nodes);
      const at = positionFor(anchor);
      setDraft((state) => {
        state.nodes.splice(at, 0, blankNode(at, key));
        renumber(state.nodes);
      });
      wire(key, relation, anchor);
      return key;
    },

    canMove,

    /** Moves an existing step. No anchor: after every open arm, as the next step only. */
    place(key: string, relation: Relation, anchor: string | undefined) {
      if (anchor === undefined ? relation !== "next" : !canMove(key, relation, anchor)) return;
      setDraft((state) => {
        const from = state.nodes.findIndex((node) => node.key === key);
        const [node] = state.nodes.splice(from, 1);
        if (!node) return;
        const anchorAt =
          anchor === undefined ? -1 : state.nodes.findIndex((item) => item.key === anchor);
        state.nodes.splice(anchorAt < 0 ? state.nodes.length : anchorAt + 1, 0, node);
        renumber(state.nodes);
      });
      wire(key, relation, anchor);
    },

    /** Placement moves only plain steps: one step before, one after at most. */
    movable: (key: string) =>
      incoming(key, draft.edges).length <= 1 && outgoing(key, draft.edges).length <= 1,

    duplicateStep(key: string): string | undefined {
      const at = indexOf(key);
      const source = draft.nodes[at];
      if (!source) return undefined;
      const newKey = nextStepKey(draft.nodes);
      setDraft((state) => {
        state.nodes.splice(at + 1, 0, {
          ...(JSON.parse(JSON.stringify(source)) as DraftNode),
          key: newKey,
        });
        renumber(state.nodes);
      });
      wire(newKey, "next", key);
      return newKey;
    },

    removeStep(key: string) {
      const edges = detachEdges(key, plain());
      setDraft((state) => {
        state.nodes = state.nodes.filter((node) => node.key !== key);
        renumber(state.nodes);
        state.edges = keepLabels(state, edges);
      });
    },

    /** Sets one recipe-wide field (title, photos, cooks, visibility, …). */
    setRecipe<K extends keyof RecipeDraft>(field: K, value: RecipeDraft[K]) {
      setDraft((state) => {
        state[field] = value;
      });
    },

    setStep<K extends keyof DraftNode>(key: string, field: K, value: DraftNode[K]) {
      updateNode(key, (node) => {
        node[field] = value;
      });
    },

    addIngredient(key: string, ingredientId: number) {
      const node = draft.nodes.find((item) => item.key === key);
      if (!node || node.ingredients.some((item) => item.ingredientId === ingredientId)) return;
      // A new use follows how the rest of the recipe uses it, so optional never mixes.
      const uses = draft.nodes.flatMap((other) =>
        other.ingredients.filter((item) => item.ingredientId === ingredientId)
      );
      const optional = uses.some((item) => item.optional);
      // The same goes for the recipe that makes it: one per ingredient.
      const recipeId = uses.find((item) => item.recipeId != null)?.recipeId ?? null;
      updateNode(key, (target) => {
        target.ingredients.push({
          ingredientId,
          qty: null,
          unit: null,
          optional,
          alts: [],
          recipeId,
        });
      });
    },
    /**
     * `optional` and `recipeId` apply to every step that uses the ingredient, so they never mix.
     */
    patchIngredient(key: string, ingredientId: number, patch: Partial<NodeIngredientWrite>) {
      const { optional, recipeId, ...rest } = patch;
      setDraft((state) => {
        for (const node of state.nodes)
          for (const item of node.ingredients) {
            if (item.ingredientId !== ingredientId) continue;
            if (optional !== undefined) item.optional = optional;
            if (recipeId !== undefined) item.recipeId = recipeId;
            if (node.key === key) Object.assign(item, rest);
          }
      });
    },
    addLink(recipeId: number) {
      if (draft.links.some((link) => link.recipeId === recipeId)) return;
      setDraft((state) => {
        state.links.push({ recipeId, note: "" });
      });
    },
    setLinkNote(recipeId: number, note: string) {
      setDraft((state) => {
        const link = state.links.find((item) => item.recipeId === recipeId);
        if (link) link.note = note;
      });
    },
    removeLink(recipeId: number) {
      setDraft((state) => {
        state.links = state.links.filter((link) => link.recipeId !== recipeId);
      });
    },
    removeIngredient(key: string, ingredientId: number) {
      updateNode(key, (node) => {
        node.ingredients = node.ingredients.filter((item) => item.ingredientId !== ingredientId);
      });
    },
    addIngredientAlt(key: string, ingredientId: number, altIngredientId: number) {
      if (altIngredientId === ingredientId) return;
      ingredient(key, ingredientId, (item) => {
        const alts = item.alts ?? [];
        if (alts.some((alt) => alt.altIngredientId === altIngredientId)) return;
        item.alts = [...alts, { altIngredientId, ratio: 1, note: "" }];
      });
    },
    patchIngredientAlt(
      key: string,
      ingredientId: number,
      altIngredientId: number,
      patch: Partial<IngredientSwapWrite>
    ) {
      ingredient(key, ingredientId, (item) => {
        const alt = item.alts?.find((entry) => entry.altIngredientId === altIngredientId);
        if (alt) Object.assign(alt, patch);
      });
    },
    removeIngredientAlt(key: string, ingredientId: number, altIngredientId: number) {
      ingredient(key, ingredientId, (item) => {
        item.alts = (item.alts ?? []).filter((alt) => alt.altIngredientId !== altIngredientId);
      });
    },

    addTool(key: string, toolId: number) {
      const node = draft.nodes.find((item) => item.key === key);
      if (!node || node.tools.some((item) => item.toolId === toolId)) return;
      const optional = draft.nodes.some((other) =>
        other.tools.some((item) => item.toolId === toolId && item.optional)
      );
      updateNode(key, (target) => {
        target.tools.push({ toolId, optional, hold: "active", alts: [] });
      });
    },
    /** `optional` applies to every step that uses the tool, so it never mixes. */
    patchTool(key: string, toolId: number, patch: Partial<NodeToolWrite>) {
      const { optional, ...rest } = patch;
      setDraft((state) => {
        for (const node of state.nodes)
          for (const item of node.tools) {
            if (item.toolId !== toolId) continue;
            if (optional !== undefined) item.optional = optional;
            if (node.key === key) Object.assign(item, rest);
          }
      });
    },
    removeTool(key: string, toolId: number) {
      updateNode(key, (node) => {
        node.tools = node.tools.filter((item) => item.toolId !== toolId);
      });
    },
    addToolAlt(key: string, toolId: number, altToolId: number) {
      if (altToolId === toolId) return;
      tool(key, toolId, (item) => {
        const alts = item.alts ?? [];
        if (alts.some((alt) => alt.altToolId === altToolId)) return;
        item.alts = [...alts, { altToolId, note: "" }];
      });
    },
    patchToolAlt(key: string, toolId: number, altToolId: number, patch: Partial<ToolSwapWrite>) {
      tool(key, toolId, (item) => {
        const alt = item.alts?.find((entry) => entry.altToolId === altToolId);
        if (alt) Object.assign(alt, patch);
      });
    },
    removeToolAlt(key: string, toolId: number, altToolId: number) {
      tool(key, toolId, (item) => {
        item.alts = (item.alts ?? []).filter((alt) => alt.altToolId !== altToolId);
      });
    },

    addSpan(key: string, span: Omit<SpanWrite, "ord">) {
      updateNode(key, (node) => {
        const spans = node.spans;
        spans.push({ ...span, ord: spans.length });
      });
    },
    patchSpan(key: string, index: number, patch: Partial<SpanWrite>) {
      updateNode(key, (node) => {
        const span = node.spans[index];
        if (span) Object.assign(span, patch);
      });
    },
    removeSpan(key: string, index: number) {
      updateNode(key, (node) => {
        node.spans = node.spans.filter((_, spanIndex) => spanIndex !== index);
      });
    },
  };
}
