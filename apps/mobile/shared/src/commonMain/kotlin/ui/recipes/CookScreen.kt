package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.background
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.ui.glass.NavMotion
import com.bieniucieniu.cookbook.mobile.ui.nav.CookPart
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
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassToolbar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/**
 * `/recipes/:id/:step` on the web: one page per lane, stepped with the floating toolbar. The
 * lanes are a nested navigation ([CookPart]) that slides under a stable frame: the shared top
 * bar, timers, the List / Cook toggle, and the toolbar do not move between parts. Span badges
 * start timers that run across steps; step comments sit under each step.
 */
@Composable
fun CookScreen(
    id: Int,
    step: String?,
    timers: CookTimersViewModel,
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
    Scaffold(topBar = { ScreenBar(title = view?.detail?.title ?: "Cook", onBack = onBack) }) { padding ->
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
                CookParts(view, context, step, timers, viewModel, padding, onList)
            }
        }
    }
}

@Composable
private fun CookParts(
    view: RecipeView,
    context: StepContext,
    step: String?,
    timers: CookTimersViewModel,
    viewModel: RecipeViewModel,
    padding: PaddingValues,
    onList: () -> Unit,
) {
    val parts = rememberNavController()
    val currentEntry by parts.currentBackStackEntryAsState()
    val lane = currentEntry?.toRoute<CookPart>()?.lane ?: view.laneOf(step)
    // Each part replaces the last, so system back leaves cook mode, as before.
    val goTo = { target: Int ->
        parts.navigate(CookPart(target)) { popUpTo<CookPart> { inclusive = true } }
    }
    val width = widthClass()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            TimerStrip(timers, Modifier.padding(horizontal = width.gutter))
            ViewToggle(cooking = true, onList = onList, onCook = {}, modifier = Modifier.padding(horizontal = width.gutter, vertical = 8.dp))
            NavHost(
                navController = parts,
                startDestination = CookPart(view.laneOf(step), step),
                modifier = Modifier.weight(1f).swipeParts(
                    onNext = { if (lane < view.lanes.lastIndex) goTo(lane + 1) },
                    onPrevious = { if (lane > 0) goTo(lane - 1) },
                ),
                // Forward or back by lane order (every move is a replace, so never a pop).
                enterTransition = { if (forward()) NavMotion.enter else NavMotion.backEnter },
                exitTransition = { if (forward()) NavMotion.exit else NavMotion.backExit },
            ) {
                composable<CookPart> { entry ->
                    val part = entry.toRoute<CookPart>()
                    val nodes = view.lanes.getOrNull(part.lane) ?: return@composable
                    var tab by rememberSaveable { mutableStateOf(nodes.indexOfFirst { it.key == part.step }.coerceAtLeast(0)) }
                    Column(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)
                            .verticalScroll(rememberScrollState())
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

/**
 * Horizontal swipe between parts: left for [onNext], right for [onPrevious]. A swipe counts past
 * [SWIPE_DISTANCE] or as a quick flick. Only horizontal-leading drags are claimed, so the part's
 * vertical scroll keeps working.
 */
private fun Modifier.swipeParts(onNext: () -> Unit, onPrevious: () -> Unit): Modifier = composed {
    val currentNext by rememberUpdatedState(onNext)
    val currentPrevious by rememberUpdatedState(onPrevious)
    pointerInput(Unit) {
        val tracker = VelocityTracker()
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = {
                dragged = 0f
                tracker.resetTracking()
            },
            onHorizontalDrag = { change, amount ->
                dragged += amount
                tracker.addPosition(change.uptimeMillis, change.position)
            },
            onDragEnd = {
                val velocity = tracker.calculateVelocity().x
                val distance = SWIPE_DISTANCE.toPx()
                val flick = SWIPE_VELOCITY.toPx()
                when {
                    dragged < -distance || velocity < -flick -> currentNext()
                    dragged > distance || velocity > flick -> currentPrevious()
                }
            },
        )
    }
}

private val SWIPE_DISTANCE = 72.dp

/** Per second. */
private val SWIPE_VELOCITY = 600.dp

/** True when the transition moves to a later lane. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.forward(): Boolean =
    targetState.toRoute<CookPart>().lane >= initialState.toRoute<CookPart>().lane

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
