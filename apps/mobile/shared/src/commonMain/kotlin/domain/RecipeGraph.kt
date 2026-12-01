package com.bieniucieniu.cookbook.mobile.domain

/**
 * Port of `apps/web/src/lib/recipe-graph.ts`. Keep the two in step: the web editor and the app
 * must draw, number, and validate the same recipe the same way.
 */
interface GraphNode {
    val key: String
    val ord: Int
    val branchMode: BranchMode
}

interface GraphEdge {
    val from: String
    val to: String
}

data class Edge(override val from: String, override val to: String) : GraphEdge

enum class IssueKind(val label: String) {
    Cycle("Loops back"),
    OpenSplit("Arms never meet"),
    JoinWithoutSplit("No matching split"),
}

data class GraphIssue(val nodeKey: String, val issue: IssueKind)

private class Adjacency(val next: Map<String, List<String>>, val prev: Map<String, List<String>>)

private fun adjacency(keys: List<String>, edges: List<GraphEdge>): Adjacency {
    val known = keys.toSet()
    val next = keys.associateWith { mutableListOf<String>() }
    val prev = keys.associateWith { mutableListOf<String>() }
    for (edge in edges) {
        if (edge.from !in known || edge.to !in known || edge.from == edge.to) continue
        next.getValue(edge.from) += edge.to
        prev.getValue(edge.to) += edge.from
    }
    return Adjacency(next, prev)
}

class Ranks(val rank: Map<String, Int>, val cyclic: Set<String>)

/** Longest-path depth from the roots. Nodes on a cycle get no rank and land after the rest. */
fun ranks(keys: List<String>, edges: List<GraphEdge>): Ranks {
    val adj = adjacency(keys, edges)
    val indegree = keys.associateWithTo(LinkedHashMap()) { adj.prev[it]?.size ?: 0 }
    val rank = LinkedHashMap<String, Int>()
    val queue = keys.filter { indegree[it] == 0 }.toMutableList()
    for (key in queue) rank[key] = 0
    var index = 0
    while (index < queue.size) {
        val key = queue[index++]
        for (target in adj.next[key].orEmpty()) {
            rank[target] = maxOf(rank[target] ?: 0, (rank[key] ?: 0) + 1)
            val left = (indegree[target] ?: 1) - 1
            indegree[target] = left
            if (left == 0) queue += target
        }
    }
    val cyclic = keys.filterTo(LinkedHashSet()) { (indegree[it] ?: 0) > 0 }
    val deepest = rank.values.maxOrNull() ?: -1
    for (key in cyclic) rank[key] = deepest + 1
    return Ranks(rank, cyclic)
}

/** Steps grouped by depth, each group in `ord` order. Same group = may run side by side. */
fun <T : GraphNode> lanes(nodes: List<T>, edges: List<GraphEdge>): List<List<T>> {
    val rank = ranks(nodes.map { it.key }, edges).rank
    return nodes.sortedBy { it.ord }
        .groupBy { rank[it.key] ?: 0 }
        .entries.sortedBy { it.key }
        .map { it.value }
}

/** Step numbers as the list, graph, and editor show them: lane by lane, in `ord` order. */
fun stepNumbers(nodes: List<GraphNode>, edges: List<GraphEdge>): Map<String, Int> {
    val result = LinkedHashMap<String, Int>()
    var next = 1
    for (row in lanes(nodes, edges)) for (node in row) result[node.key] = next++
    return result
}

enum class RowMode { And, Xor }

/** "Xor" (pick one) when the step a lane branches from picks one arm, else "And" (same time). */
fun rowMode(row: List<GraphNode>, nodes: List<GraphNode>, edges: List<GraphEdge>): RowMode {
    val first = row.firstOrNull()?.key
    val parent = edges.firstOrNull { it.to == first }?.from
    return if (nodes.firstOrNull { it.key == parent }?.branchMode == BranchMode.Xor) RowMode.Xor else RowMode.And
}

private fun ancestors(key: String, prev: Map<String, List<String>>): Set<String> {
    val seen = linkedSetOf(key)
    val stack = ArrayDeque(listOf(key))
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        for (parent in prev[current].orEmpty()) {
            if (seen.add(parent)) stack.addLast(parent)
        }
    }
    return seen
}

/** The deepest split that every arm entering [joinKey] comes from. */
private fun splitFor(joinKey: String, adj: Adjacency, rank: Map<String, Int>): String? {
    val parents = adj.prev[joinKey].orEmpty()
    if (parents.size < 2) return null
    val sets = parents.map { ancestors(it, adj.prev) }
    val first = sets.first()
    val rest = sets.drop(1)
    return first
        .filter { key -> rest.all { key in it } && (adj.next[key]?.size ?: 0) > 1 }
        .sortedByDescending { rank[it] ?: 0 }
        .firstOrNull()
}

data class Modes(val branchMode: BranchMode, val joinMode: BranchMode)

/**
 * Modes follow degree (docs/recipes.md): out-degree > 1 is a split, in-degree > 1 is a join.
 * The cook only picks `and` / `xor` on a split. Its join takes the same mode.
 */
fun deriveModes(nodes: List<GraphNode>, edges: List<GraphEdge>): Map<String, Modes> {
    val keys = nodes.map { it.key }
    val adj = adjacency(keys, edges)
    val rank = ranks(keys, edges).rank
    val chosen = nodes.associate { it.key to it.branchMode }
    val modes = LinkedHashMap<String, Modes>()
    for (key in keys) {
        val out = adj.next[key]?.size ?: 0
        val branch = if (out > 1) (if (chosen[key] == BranchMode.Xor) BranchMode.Xor else BranchMode.And) else BranchMode.None
        modes[key] = Modes(branch, BranchMode.None)
    }
    for (key in keys) {
        if ((adj.prev[key]?.size ?: 0) < 2) continue
        val split = splitFor(key, adj, rank)
        val mode = split?.let { modes[it]?.branchMode } ?: BranchMode.And
        modes[key] = modes.getValue(key).copy(joinMode = if (mode == BranchMode.None) BranchMode.And else mode)
    }
    return modes
}

fun validateGraph(nodes: List<GraphNode>, edges: List<GraphEdge>): List<GraphIssue> {
    val keys = nodes.map { it.key }
    val adj = adjacency(keys, edges)
    val ranked = ranks(keys, edges)
    val issues = ranked.cyclic.map { GraphIssue(it, IssueKind.Cycle) }.toMutableList()
    if (ranked.cyclic.isNotEmpty()) return issues
    val closed = HashSet<String>()
    for (key in keys) {
        if ((adj.prev[key]?.size ?: 0) < 2) continue
        val split = splitFor(key, adj, ranked.rank)
        if (split != null) closed += split else issues += GraphIssue(key, IssueKind.JoinWithoutSplit)
    }
    for (key in keys) {
        if ((adj.next[key]?.size ?: 0) > 1 && key !in closed) issues += GraphIssue(key, IssueKind.OpenSplit)
    }
    return issues
}

fun leaves(keys: List<String>, edges: List<GraphEdge>): List<String> {
    val adj = adjacency(keys, edges)
    return keys.filter { (adj.next[it]?.size ?: 0) == 0 }
}

/** Edges for a new step: from every current leaf, so open arms join here. */
fun autoWire(keys: List<String>, edges: List<GraphEdge>, newKey: String): List<Edge> =
    leaves(keys.filter { it != newKey }, edges).map { Edge(it, newKey) }

fun outgoing(key: String, edges: List<GraphEdge>): List<String> = edges.filter { it.from == key }.map { it.to }

fun incoming(key: String, edges: List<GraphEdge>): List<String> = edges.filter { it.to == key }.map { it.from }

/** Steps inside an `xor` arm: only some walks run them. */
fun xorArmSteps(nodes: List<GraphNode>, edges: List<GraphEdge>): Set<String> {
    val keys = nodes.map { it.key }
    val adj = adjacency(keys, edges)
    val ranked = ranks(keys, edges)
    val result = LinkedHashSet<String>()
    if (ranked.cyclic.isNotEmpty()) return result
    val modes = deriveModes(nodes, edges)
    for (join in keys) {
        if ((adj.prev[join]?.size ?: 0) < 2) continue
        val split = splitFor(join, adj, ranked.rank) ?: continue
        if (modes[split]?.branchMode != BranchMode.Xor) continue
        val below = ancestors(split, adj.next)
        for (key in ancestors(join, adj.prev)) {
            if (key != split && key != join && key in below) result += key
        }
    }
    return result
}

/** Where a step sits, relative to another step. */
enum class Relation(val label: String) {
    Next("Next after"),
    Alt("Or instead of"),
    Parallel("Alongside"),
}

private fun Relation.mode(): BranchMode = if (this == Relation.Alt) BranchMode.Xor else BranchMode.And

/** The step a split's arms meet at, if they already meet. */
private fun joinOf(split: String, keys: List<String>, edges: List<GraphEdge>): String? {
    val adj = adjacency(keys, edges)
    val rank = ranks(keys, edges).rank
    return keys.firstOrNull { (adj.prev[it]?.size ?: 0) > 1 && splitFor(it, adj, rank) == split }
}

sealed interface PlacementCheck {
    data object Ok : PlacementCheck
    data class No(val reason: String) : PlacementCheck
}

/**
 * Whether a new step can go [relation] to [anchor]. `Next` always fits. `Alt` and `Parallel` add
 * an arm next to the anchor, so they need one step before it whose split (if any) has the same
 * mode, and must not land inside another region's join.
 */
fun placement(anchor: String, relation: Relation, nodes: List<GraphNode>, edges: List<GraphEdge>): PlacementCheck {
    if (relation == Relation.Next) return PlacementCheck.Ok
    val keys = nodes.map { it.key }
    val before = incoming(anchor, edges)
    if (before.isEmpty()) return PlacementCheck.No("Add a step before it first")
    if (before.size > 1) return PlacementCheck.No("Arms meet at this step. Pick a step in one arm")
    if (outgoing(anchor, edges).size > 1) return PlacementCheck.No("This step splits. Pick a step in one of its arms")
    val parent = before.first()
    val mode = relation.mode()
    if (outgoing(parent, edges).size > 1) {
        val current = deriveModes(nodes, edges)[parent]?.branchMode
        if (current != mode) {
            return PlacementCheck.No(
                if (current == BranchMode.Xor) {
                    "It is already a choice. Use Or, or add a step before it"
                } else {
                    "It already runs alongside another step. Use Alongside, or add a step before it"
                },
            )
        }
        return PlacementCheck.Ok
    }
    val after = outgoing(anchor, edges).firstOrNull()
    if (after != null && incoming(after, edges).size > 1 && joinOf(parent, keys, edges) == null) {
        return PlacementCheck.No("The next step joins other arms. Add a step after this one first")
    }
    return PlacementCheck.Ok
}

/** Edges without [key]. A chain closes over the gap; an arm just goes away. */
fun detachEdges(key: String, edges: List<GraphEdge>): List<Edge> {
    val before = incoming(key, edges)
    val after = outgoing(key, edges)
    val rest = edges.filter { it.from != key && it.to != key }.map { Edge(it.from, it.to) }.toMutableList()
    for (from in before) {
        if (outgoing(from, rest).isNotEmpty()) continue
        for (to in after) {
            if (rest.none { it.from == from && it.to == to }) rest += Edge(from, to)
        }
    }
    return rest
}

class Attached(val edges: List<Edge>, val modes: Map<String, BranchMode>)

/**
 * Edges that put a detached [key] at [relation] to [anchor], plus split modes to set. With no
 * anchor the step goes after every open arm, so a linear recipe never needs the graph.
 */
fun attachEdges(
    key: String,
    relation: Relation,
    anchor: String?,
    nodes: List<GraphNode>,
    edges: List<GraphEdge>,
): Attached {
    val keys = nodes.map { it.key }
    val modes = LinkedHashMap<String, BranchMode>()
    var result = edges.filter { it.from != key && it.to != key }.map { Edge(it.from, it.to) }.toMutableList()
    fun add(from: String, to: String) {
        if (from != to && result.none { it.from == from && it.to == to }) result += Edge(from, to)
    }
    if (anchor == null) {
        for (wire in autoWire(keys, result, key)) add(wire.from, wire.to)
        return Attached(result, modes)
    }
    if (relation == Relation.Next) {
        val after = outgoing(anchor, result)
        result = result.filter { it.from != anchor }.toMutableList()
        add(anchor, key)
        for (to in after) add(key, to)
        // The new step takes over the split.
        if (after.size > 1) modes[key] = nodes.firstOrNull { it.key == anchor }?.branchMode ?: BranchMode.And
        return Attached(result, modes)
    }
    val parent = incoming(anchor, result).firstOrNull() ?: return Attached(result, modes)
    val join = if (outgoing(parent, result).size > 1) joinOf(parent, keys, result) else outgoing(anchor, result).firstOrNull()
    add(parent, key)
    if (join != null) add(key, join)
    modes[parent] = relation.mode()
    return Attached(result, modes)
}

data class Placement(val relation: Relation, val anchor: String?)

/** How [key] sits now, for the placement picker. */
fun currentPlacement(key: String, nodes: List<GraphNode>, edges: List<GraphEdge>): Placement {
    val parent = incoming(key, edges)
    val first = parent.firstOrNull()
    if (parent.size == 1 && first != null) {
        val sibling = outgoing(first, edges).firstOrNull { it != key }
        if (sibling != null) {
            val mode = deriveModes(nodes, edges)[first]?.branchMode
            return Placement(if (mode == BranchMode.Xor) Relation.Alt else Relation.Parallel, sibling)
        }
    }
    return Placement(Relation.Next, first)
}
