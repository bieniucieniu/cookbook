package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.api.client.models.CommentResponse
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.LocalSnackbar
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.SpanKind
import com.bieniucieniu.cookbook.mobile.domain.formatClock
import com.bieniucieniu.cookbook.mobile.platform.KeepScreenOn
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
import com.bieniucieniu.cookbook.mobile.ui.common.PageMessage
import com.bieniucieniu.cookbook.mobile.ui.common.WidthClass
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassTopBar
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassToolbar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/**
 * `/recipes/:id/:step` on the web: one page per lane, swiped or stepped with the floating
 * toolbar. Span badges start timers that run across steps; step comments sit under each step.
 */
@Composable
fun CookScreen(
    id: Int,
    step: String?,
    timers: CookTimersViewModel,
    onStep: (String) -> Unit,
    onBack: () -> Unit,
    onList: () -> Unit,
    viewModel: RecipeViewModel = koinViewModel(key = "recipe-$id") { parametersOf(id) },
) {
    KeepScreenOn()
    val state by viewModel.recipe.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val cooks by viewModel.cooks.collectAsStateWithLifecycle()
    val checked by viewModel.checked.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    LaunchedEffect(timers) {
        timers.finished.collect { snackbar.showSnackbar("Timer done: ${it.label}", withDismissAction = true) }
    }
    val view = state.data
    Scaffold(topBar = { GlassTopBar(title = view?.detail?.title ?: "Cook", onBack = onBack) }) { padding ->
        when {
            view == null && state.error != null -> PageMessage(
                Tabler.AlertTriangle, "Recipe not found", detail = state.error?.userMessage(), error = true,
                modifier = Modifier.padding(padding),
            )
            view == null -> PageLoading(Modifier.padding(padding))
            view.lanes.isEmpty() -> PageMessage(Tabler.ChefHat, "No steps yet", modifier = Modifier.padding(padding))
            else -> {
                val context = StepContext(
                    view, catalog, cooks ?: view.draft.cooks, checked, viewModel::toggle,
                    onSpan = { node, span ->
                        val kind = if (span.kind == SpanKind.Active) "Hands on" else "Wait"
                        timers.start("${node.title.ifBlank { "Step" }} · $kind", span.seconds)
                    },
                )
                CookPager(view, context, step, timers, viewModel, padding, onStep, onList)
            }
        }
    }
}

@Composable
private fun CookPager(
    view: RecipeView,
    context: StepContext,
    step: String?,
    timers: CookTimersViewModel,
    viewModel: RecipeViewModel,
    padding: PaddingValues,
    onStep: (String) -> Unit,
    onList: () -> Unit,
) {
    val lane = view.laneOf(step)
    val pager = rememberPagerState(initialPage = lane) { view.lanes.size }
    val scope = rememberCoroutineScope()
    // Swiping changes the route's step; a new step (toolbar, tabs) scrolls the pager.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.distinctUntilChanged().drop(1).collect { page ->
            val current = view.lanes[page]
            if (current.none { it.key == step }) onStep(current.first().key)
        }
    }
    LaunchedEffect(lane) { if (pager.currentPage != lane) pager.animateScrollToPage(lane) }
    val width = widthClass()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            TimerStrip(timers, Modifier.padding(horizontal = width.gutter))
            ViewToggle(cooking = true, onList = onList, onCook = {}, modifier = Modifier.padding(horizontal = width.gutter, vertical = 8.dp))
            HorizontalPager(pager, modifier = Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
                val nodes = view.lanes[page]
                val tab = nodes.indexOfFirst { it.key == step }.takeIf { it >= 0 }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = width.gutter).padding(bottom = 120.dp)
                        // Off-screen pages are dimmed and not focusable, like the web's `inert`.
                        .graphicsLayer { alpha = if (page == pager.currentPage) 1f else 0.6f },
                ) {
                    LaneView(
                        nodes, view, sideBySide = false,
                        selectedTab = tab,
                        onTab = { index -> onStep(nodes[index].key) },
                    ) { node, modifier -> CookStep(node, context, width, viewModel, modifier) }
                }
            }
        }
        val label = "Part ${pager.currentPage + 1} of ${view.lanes.size}"
        val last = pager.currentPage >= view.lanes.lastIndex
        GlassToolbar(
            label = label,
            progress = (pager.currentPage + 1f) / view.lanes.size,
            nextLabel = if (last) "Done" else "Next",
            onPrevious = if (pager.currentPage > 0) ({ onStep(view.lanes[pager.currentPage - 1].first().key) }) else null,
            onNext = {
                if (last) onList() else scope.launch { onStep(view.lanes[pager.currentPage + 1].first().key) }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        )
    }
}

/** A large step. From expanded widths "what you need" sits beside "what to do", as on the web. */
@Composable
private fun CookStep(node: DraftNode, context: StepContext, width: WidthClass, viewModel: RecipeViewModel, modifier: Modifier) {
    StepView(
        node, context, large = true, modifier = modifier.widthIn(max = if (width >= WidthClass.Expanded) 1000.dp else 640.dp),
        footer = {
            HorizontalDivider()
            StepComments(node.key, context.view.comments(node.key), viewModel)
        },
    )
}

/** Running timers as input chips: mm:ss and the label, X to stop. Done turns error-container. */
@Composable
private fun TimerStrip(timers: CookTimersViewModel, modifier: Modifier) {
    val list by timers.timers.collectAsStateWithLifecycle()
    val now by timers.now.collectAsStateWithLifecycle()
    AnimatedVisibility(list.isNotEmpty()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth()) {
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
                        leadingIcon = { Icon(if (done) Tabler.Check else Tabler.Clock, contentDescription = null, Modifier.size(18.dp)) },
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
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val userId by viewModel.userId.collectAsStateWithLifecycle()
    val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val shell = LocalShell.current
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { open = !open }) {
            Icon(Tabler.MessageCircle, contentDescription = null, Modifier.size(18.dp))
            Text("Comments (${comments.size})", Modifier.padding(horizontal = 8.dp))
            Icon(Tabler.ChevronDown, contentDescription = null, Modifier.size(18.dp).graphicsLayer { rotationZ = if (open) 180f else 0f })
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
                            IconButton(onClick = {
                                scope.launch { viewModel.deleteComment(comment.id)?.let(shell::show) }
                            }) { Icon(Tabler.Trash, contentDescription = "Delete comment") }
                        }
                    }
                }
                if (signedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                scope.launch {
                                    val error = viewModel.comment(step, body)
                                    if (error == null) draft = "" else shell.show(error)
                                }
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
private fun formatDate(epochSeconds: Int): String {
    val local = Instant.fromEpochSeconds(epochSeconds.toLong()).toLocalDateTime(TimeZone.currentSystemDefault())
    fun two(n: Int) = n.toString().padStart(2, '0')
    return "${local.year}-${two(local.month.number)}-${two(local.day)} ${two(local.hour)}:${two(local.minute)}"
}
