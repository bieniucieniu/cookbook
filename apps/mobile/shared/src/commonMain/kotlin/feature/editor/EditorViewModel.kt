package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.domain.*
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.ui.common.Message
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Everything the editor panes derive from the draft, recomputed on each edit. */
data class EditorState(
    val draft: RecipeDraft,
    val catalog: Catalog,
    val lanes: List<List<DraftNode>>,
    val numbers: Map<String, Int>,
    val issues: List<GraphIssue>,
    val summary: RecipeSummary,
    val warnings: List<Warning>,
) {
    val blocking: List<Warning> get() = warnings.filter { it.blocking }
}

/** A recipe to pick as a sub-recipe or a link. */
data class RecipeOption(val id: Long, val title: String)

/** The recipes the pickers offer, by title, and one title lookup for every place that shows a picked id. */
class RecipeOptions(val all: List<RecipeOption> = emptyList()) {
    private val titles = all.associate { it.id to it.title }

    /** The title, or "Recipe N" for one the user can no longer see. */
    fun title(id: Long): String = titles[id] ?: "Recipe $id"
}

/** What the right pane (or the whole screen on phones) shows. */
sealed interface Selection {
    data object Summary : Selection
    data object Details : Selection
    data class Step(val key: String) : Selection
}

/**
 * The web's `RecipeEditor`: one draft, edited through the pure `DraftActions` functions, autosaved
 * per recipe (`draft:<id|new>`) and restored on the next visit.
 */
@OptIn(FlowPreview::class)
class EditorViewModel(
    val recipeId: Long?,
    private val repository: RecipeRepository,
    private val prefs: Prefs,
    private val photos: PhotoPicker,
    private val messenger: Messenger,
) : ViewModel() {
    private val draft = MutableStateFlow<RecipeDraft?>(null)
    val selection: StateFlow<Selection>
        field = MutableStateFlow<Selection>(Selection.Summary)
    val saving: StateFlow<Boolean>
        field = MutableStateFlow(false)

    val uploading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    /**
     * Recipes the user can open, by title, for the sub-recipe and link pickers. This one is left
     * out. Read only while a picker or a picked title shows.
     */
    val recipes: StateFlow<RecipeOptions> = repository.recipes()
        .map { resource ->
            RecipeOptions(
                resource.data.orEmpty()
                    .filter { it.id != recipeId }
                    .map { RecipeOption(it.id, it.title) }
                    .sortedBy { it.title.lowercase() },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecipeOptions())

    val state: StateFlow<EditorState?> = combine(draft, repository.catalog) { draft, catalog ->
        draft?.let {
            val issues = validateGraph(it.nodes, it.edges)
            val summary = summarize(it.nodes, it.edges)
            EditorState(
                draft = it,
                catalog = catalog,
                lanes = lanes(it.nodes, it.edges),
                numbers = stepNumbers(it.nodes, it.edges),
                issues = issues,
                summary = summary,
                warnings = draftWarnings(it, issues, summary, catalog),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var original: RecipeDraft? = null

    init {
        viewModelScope.launch {
            val saved = prefs.draft(recipeId)
            val base = recipeId?.let { id ->
                repository.recipe(id).map { it.data }.filterNotNull().first().let(::detailToDraft)
            } ?: blankDraft()
            original = base
            draft.value = saved ?: base
            if (saved != null && saved != base) offerDiscard()
            // Autosave after edits settle. The first value is the load itself, not an edit.
            draft.drop(1).filterNotNull().debounce(400).collect { prefs.saveDraft(recipeId, it) }
        }
    }

    fun select(selection: Selection) {
        this.selection.value = selection
    }

    /** Applies one `DraftActions` edit. */
    fun edit(transform: (RecipeDraft) -> RecipeDraft) {
        draft.update { it?.let(transform) }
    }

    fun addStep(relation: Relation, anchor: String?): Boolean {
        val draft = draft.value ?: return false
        val added = draft.addStep(relation, anchor)
        val key = added.key ?: return false

        this.draft.value = added.draft
        this.selection.value = Selection.Step(key)

        return true
    }

    fun duplicate(key: String) {
        val added = draft.value?.duplicateStep(key) ?: return
        draft.value = added.draft
        added.key?.let { selection.value = Selection.Step(it) }
    }

    fun remove(key: String) {
        edit { it.removeStep(key) }
        selection.value = Selection.Summary
    }

    /** The draft came from autosave: say so, with Discard. Withdrawn when the editor closes. */
    private fun offerDiscard() {
        messenger.show(
            Message(
                "Unsaved changes from your last visit restored.",
                action = "Discard",
                onAction = ::discardRestored,
                indefinite = true,
                owner = viewModelScope.coroutineContext[Job],
            ),
        )
    }

    /** Drops the autosaved copy and goes back to the saved recipe (or a blank one). */
    private fun discardRestored() {
        viewModelScope.launch {
            prefs.saveDraft(recipeId, null)
            draft.value = original ?: blankDraft()
            selection.value = Selection.Summary
        }
    }

    /** A message for the user, such as why a step cannot go where they asked. */
    fun tell(text: String) {
        messenger.show(text)
    }

    /** Jumps to where [warning] is fixed. */
    fun goTo(target: Target) {
        selection.value = when (target) {
            is Target.Step -> Selection.Step(target.key)
            Target.Details -> Selection.Details
            Target.Title -> Selection.Summary
        }
    }

    /**
     * Saves the draft; the saved recipe's id, or null. A blocking warning jumps to its fix, and
     * it or a failure goes to the [Messenger].
     */
    suspend fun save(): Long? {
        val current = state.value ?: return null
        current.blocking.firstOrNull()?.let {
            goTo(it.target)
            messenger.show(it.text)
            return null
        }
        saving.value = true
        return try {
            val saved =
                if (recipeId == null) repository.create(current.draft) else repository.update(recipeId, current.draft)
            prefs.saveDraft(recipeId, null)
            saved.id
        } catch (error: Exception) {
            messenger.show("Could not save: ${error.userMessage()}")
            null
        } finally {
            saving.value = false
        }
    }

    /** Picks, re-encodes, and uploads one photo; it is attached when the recipe is saved. */
    fun addPhoto() {
        if (uploading.value) return
        viewModelScope.launch {
            uploading.value = true
            try {
                val jpeg = photos.pickJpeg() ?: return@launch
                val created = repository.uploadPhoto(jpeg)
                edit { it.copy(photos = it.photos + DraftPhoto(created.id)) }
            } catch (error: Exception) {
                messenger.show("Could not add the photo: ${error.userMessage()}")
            } finally {
                uploading.value = false
            }
        }
    }

    fun photoUrl(id: Long): String = repository.photoUrl(id)

    /** Adds an ingredient or tool to the shared catalog; null (and a message) when that fails. */
    suspend fun createItem(kind: ItemKind, name: String): CatalogItem? = try {
        repository.createItem(kind, name)
    } catch (error: Exception) {
        messenger.show("Could not create it: ${error.userMessage()}")
        null
    }
}
