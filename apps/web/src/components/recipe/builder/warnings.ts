import type { Catalog } from "@/lib/catalog";
import type { RecipeDraft } from "@/lib/recipe-draft";
import { issueLabel, stepTitle, type GraphIssue } from "@/lib/recipe-graph";
import type { RecipeSummary } from "@/lib/recipe-summary";

/** Where a fix happens: a step, or the recipe title. */
export type Target = { kind: "step"; key: string } | { kind: "title" };

/** Each one blocks Save. */
export type Warning = { text: string; target: Target };

export function draftWarnings(
  draft: RecipeDraft,
  issues: GraphIssue[],
  summary: RecipeSummary,
  catalog: Catalog,
  numbers: Map<string, number>
): Warning[] {
  const warnings: Warning[] = [];
  const title = (key: string) => {
    const name = draft.nodes.find((node) => node.key === key)?.title.trim();
    return name ? `“${name}”` : stepTitle(draft.nodes, numbers, key);
  };
  if (!draft.title.trim()) warnings.push({ text: "Add a name", target: { kind: "title" } });
  if (draft.nodes.length === 0)
    warnings.push({ text: "Add a first step", target: { kind: "title" } });
  draft.nodes.forEach((node) => {
    if (!node.title.trim()) {
      warnings.push({
        text: `${stepTitle(draft.nodes, numbers, node.key)} has no name`,
        target: { kind: "step", key: node.key },
      });
    }
  });
  for (const issue of issues) {
    warnings.push({
      text: `${title(issue.nodeKey)}: ${issueLabel[issue.issue]}`,
      target: { kind: "step", key: issue.nodeKey },
    });
  }
  for (const line of [...summary.ingredients, ...summary.tools]) {
    const loose = line.optionalSteps[0];
    const strict = line.requiredSteps[0];
    if (!line.conflict || loose === undefined || strict === undefined) continue;
    warnings.push({
      text: `${catalog.name(line.kind, line.id)} is optional in ${title(loose)} and required in ${title(strict)}`,
      target: { kind: "step", key: loose },
    });
  }
  return warnings;
}
