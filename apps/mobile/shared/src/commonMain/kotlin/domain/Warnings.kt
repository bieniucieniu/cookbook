package com.bieniucieniu.cookbook.mobile.domain

/** Port of `apps/web/src/components/recipe/builder/warnings.ts`. */
sealed interface Target {
    data class Step(val key: String) : Target
    data object Details : Target
    data object Title : Target
}

/** [blocking] warnings block Save. Others are hints. */
data class Warning(val text: String, val target: Target, val blocking: Boolean)

fun draftWarnings(draft: RecipeDraft, issues: List<GraphIssue>, summary: RecipeSummary, catalog: Catalog): List<Warning> {
    val warnings = mutableListOf<Warning>()
    fun title(key: String): String {
        val index = draft.nodes.indexOfFirst { it.key == key }
        val node = draft.nodes.getOrNull(index)
        return if (node != null && node.title.isNotBlank()) "“${node.title.trim()}”" else "step ${index + 1}"
    }
    if (draft.title.isBlank()) warnings += Warning("Add a name", Target.Title, blocking = true)
    if (draft.nodes.isEmpty()) warnings += Warning("Add a first step", Target.Title, blocking = true)
    draft.nodes.forEachIndexed { index, node ->
        if (node.title.isBlank()) warnings += Warning("Step ${index + 1} has no name", Target.Step(node.key), blocking = true)
    }
    for (issue in issues) {
        warnings += Warning("${title(issue.nodeKey)}: ${issue.issue.label}", Target.Step(issue.nodeKey), blocking = true)
    }
    for (line in summary.ingredients + summary.tools) {
        val loose = line.optionalSteps.firstOrNull()
        val strict = line.requiredSteps.firstOrNull()
        if (!line.conflict || loose == null || strict == null) continue
        warnings += Warning(
            "${catalog.name(line.kind, line.id)} is optional in ${title(loose)} and required in ${title(strict)}",
            Target.Step(loose),
            blocking = true,
        )
    }
    return warnings
}
