package com.bieniucieniu.cookbook.mobile.feature.recipes.cook

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.api.client.models.CommentResponse
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.SpanKind
import com.bieniucieniu.cookbook.mobile.domain.formatClock
import com.bieniucieniu.cookbook.mobile.feature.recipes.*
import com.bieniucieniu.cookbook.mobile.platform.KeepScreenOn
import com.bieniucieniu.cookbook.mobile.ui.common.*
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassToolbar
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.koinInject
import kotlin.time.Instant

/**
 * `/recipes/:id/:step` on the web: one page per lane, swiped or stepped with the floating
 * toolbar. The pages slide under a stable frame: the top bar, timers, and the toolbar do not
 * move. Paging is not navigation, so system back leaves cook
 * mode. Span badges start [CookTimers] that run across steps; step comments sit under each step.
 * [step] is only the page to open on (a link to one step); paging does not report back.
 */
@Composable
fun CookScreen(
    id: Long,
    step: String?,
    onBack: () -> Unit,
    onList: () -> Unit,
    viewModel: RecipeViewModel = recipeViewModel(id),
    timers: CookTimers = koinInject(),
) {
    KeepScreenOn()
    val state by viewModel.recipe.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val cooks by viewModel.cooks.collectAsStateWithLifecycle()
    val checked by viewModel.checked.collectAsStateWithLifecycle()

    Scaffold(topBar = { ScreenBar(title = state.data?.detail?.title ?: "Cook", onBack = onBack) }) { padding ->
        ResourcePage(state, padding, "Recipe not found") { view ->
            if (view.lanes.isEmpty()) {
                PageMessage(Tabler.ChefHat, "No steps yet", modifier = Modifier.padding(padding))
                return@ResourcePage
            }
            val context = StepContext(
                view, catalog, cooks ?: view.draft.cooks, checked, viewModel::toggle,
                onSpan = { node, span ->
                    val kind = if (span.kind == SpanKind.Active) "Hands on" else "Wait"
                    timers.start("${node.title.ifBlank { "Step" }} · $kind", span.seconds)
                },
            )
            CookParts(view, context, step, timers, viewModel, padding, onList)
        }
    }
}

@Composable
private fun CookParts(
    view: RecipeView,
    context: StepContext,
    step: String?,
    timers: CookTimers,
    viewModel: RecipeViewModel,
    padding: PaddingValues,
    onList: () -> Unit,
) {
    val startLane = remember(view.lanes.size) { view.laneOf(step) }
    val pager = rememberPagerState(initialPage = startLane) { view.lanes.size }
    val lane = pager.currentPage
    val scope = rememberCoroutineScope()
    val goTo = { target: Int -> scope.launch { pager.animateScrollToPage(target) }; Unit }
    val width = widthClass()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            TimerStrip(timers, Modifier.padding(horizontal = width.gutter))
            HorizontalPager(pager, Modifier.weight(1f), key = { it }) { page ->
                val nodes = view.lanes.getOrNull(page) ?: return@HorizontalPager
                // The step the cook asked for opens as the selected tab of its lane.
                val initialTab = if (page == startLane) nodes.indexOfFirst { it.key == step }.coerceAtLeast(0) else 0
                var tab by rememberSaveable(page) { mutableStateOf(initialTab) }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = width.gutter).padding(bottom = 120.dp),
                ) {
                    LaneView(
                        nodes, view, sideBySide = false,
                        selectedTab = tab.takeIf { nodes.size > 1 },
                        onTab = { tab = it },
                    ) { node, modifier -> CookStep(node, context, width, viewModel, modifier) }
                }
            }
        }
        val last = lane >= view.lanes.lastIndex
        GlassToolbar(
            label = "Part ${lane + 1} of ${view.lanes.size}",
            progress = (lane + 1f) / view.lanes.size,
            nextLabel = if (last) "Done" else "Next",
            onPrevious = if (lane > 0) ({ goTo(lane - 1) }) else null,
            onNext = { if (last) onList() else goTo(lane + 1) },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        )
    }
}

/** A large step. From expanded widths "what you need" sits beside "what to do", as on the web. */
@Composable
private fun CookStep(
    node: DraftNode,
    context: StepContext,
    width: WidthClass,
    viewModel: RecipeViewModel,
    modifier: Modifier
) {
    StepView(
        node,
        context,
        large = true,
        modifier = modifier.widthIn(max = if (width >= WidthClass.Expanded) 1000.dp else 640.dp),
        footer = {
            HorizontalDivider()
            StepComments(node.key, context.view.comments(node.key), viewModel)
        },
    )
}

/** Running timers as input chips: mm:ss and the label, X to stop. Done turns error-container. */
@Composable
private fun TimerStrip(timers: CookTimers, modifier: Modifier) {
    val list by timers.timers.collectAsStateWithLifecycle()
    val now by timers.now.collectAsStateWithLifecycle()
    AnimatedVisibility(list.isNotEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
            modifier = modifier.fillMaxWidth()
        ) {
            LazyRow(
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { timer ->
                    val done = timer.done(now)
                    InputChip(
                        selected = done,
                        onClick = {},
                        label = { Text(if (done) "Done · ${timer.label}" else "${formatClock(timer.remainingSeconds(now))} · ${timer.label}") },
                        leadingIcon = {
                            Icon(
                                if (done) Tabler.Check else Tabler.Clock,
                                contentDescription = null,
                                Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { timers.stop(timer.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Tabler.X, contentDescription = "Stop timer", Modifier.size(16.dp))
                            }
                        },
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    )
                }
            }
        }
    }
}

/** The web's `StepComments`: collapsible, author or owner can delete, signed-in users can post. */
@Composable
private fun StepComments(step: String, comments: List<CommentResponse>, viewModel: RecipeViewModel) {
    var open by rememberSaveable(step) { mutableStateOf(false) }
    var draft by rememberSaveable(step) { mutableStateOf("") }
    val userId by viewModel.userId.collectAsStateWithLifecycle()
    val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { open = !open }) {
            Icon(Tabler.MessageCircle, contentDescription = null, Modifier.size(18.dp))
            Text("Comments (${comments.size})", Modifier.padding(horizontal = 8.dp))
            Icon(
                Tabler.ChevronDown,
                contentDescription = null,
                Modifier.size(18.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                comments.forEach { comment ->
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${comment.email} · ${formatDate(comment.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(comment.body, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (comment.userId == userId || canEdit) {
                            IconButton(onClick = { viewModel.deleteComment(comment.id) }) {
                                Icon(Tabler.Trash, contentDescription = "Delete comment")
                            }
                        }
                    }
                }
                if (userId != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = { Text("Comment") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = {
                                val body = draft
                                scope.launch { if (viewModel.comment(step, body)) draft = "" }
                            },
                            enabled = draft.isNotBlank() && !busy,
                        ) { Text("Post") }
                    }
                }
            }
        }
    }
}

/** Epoch seconds as a short date and time in the device's time zone. */
private fun formatDate(epochSeconds: Long): String {
    val local = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())
    fun two(n: Int) = n.toString().padStart(2, '0')
    return "${local.year}-${two(local.month.number)}-${two(local.day)} ${two(local.hour)}:${two(local.minute)}"
}
