package com.bieniucieniu.cookbook.mobile.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.domain.Catalog
import com.bieniucieniu.cookbook.mobile.domain.CatalogItem
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.DraftPhoto
import com.bieniucieniu.cookbook.mobile.domain.GraphIssue
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.RecipeDraft
import com.bieniucieniu.cookbook.mobile.domain.RecipeSummary
import com.bieniucieniu.cookbook.mobile.domain.Relation
import com.bieniucieniu.cookbook.mobile.domain.Target
import com.bieniucieniu.cookbook.mobile.domain.Warning
import com.bieniucieniu.cookbook.mobile.domain.addStep
import com.bieniucieniu.cookbook.mobile.domain.blankDraft
import com.bieniucieniu.cookbook.mobile.domain.detailToDraft
import com.bieniucieniu.cookbook.mobile.domain.draftWarnings
import com.bieniucieniu.cookbook.mobile.domain.duplicateStep
import com.bieniucieniu.cookbook.mobile.domain.lanes
import com.bieniucieniu.cookbook.mobile.domain.removeStep
import com.bieniucieniu.cookbook.mobile.domain.stepNumbers
import com.bieniucieniu.cookbook.mobile.domain.summarize
import com.bieniucieniu.cookbook.mobile.domain.validateGraph
import com.bieniucieniu.cookbook.mobile.platform.PhotoPicker
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    val recipeId: Int?,
    private val repository: RecipeRepository,
    private val prefs: Prefs,
    private val photos: PhotoPicker,
) : ViewModel() {
    private val _draft = MutableStateFlow<RecipeDraft?>(null)
    private val _selection = MutableStateFlow<Selection>(Selection.Summary)
    val selection: StateFlow<Selection> = _selection.asStateFlow()

    private val _restored = MutableStateFlow(false)

    /** True when the draft came from autosave: the screen offers Discard. */
    val restored: StateFlow<Boolean> = _restored.asStateFlow()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _uploading = MutableStateFlow(false)
    val uploading: StateFlow<Boolean> = _uploading.asStateFlow()

    private val catalog = repository.catalog().stateIn(viewModelScope, SharingStarted.Eagerly, Catalog())

    val state: StateFlow<EditorState?> = combine(_draft, catalog) { draft, catalog ->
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
            val base = recipeId?.let { id -> repository.recipe(id).map { it.data }.filterNotNull().first().let(::detailToDraft) } ?: blankDraft()
            original = base
            _restored.value = saved != null && saved != base
            _draft.value = saved ?: base
            // Autosave after edits settle. The first value is the load itself, not an edit.
            _draft.drop(1).filterNotNull().debounce(400).collect { prefs.saveDraft(recipeId, it) }
        }
    }

    fun select(selection: Selection) {
        _selection.value = selection
    }

    /** Applies one `DraftActions` edit. */
    fun edit(transform: (RecipeDraft) -> RecipeDraft) {
        _draft.update { it?.let(transform) }
    }

    fun addStep(relation: Relation, anchor: String?): Boolean {
        val draft = _draft.value ?: return false
        val added = draft.addStep(relation, anchor)
        val key = added.key ?: return false
        _draft.value = added.draft
        _selection.value = Selection.Step(key)
        return true
    }

    fun duplicate(key: String) {
        val added = _draft.value?.duplicateStep(key) ?: return
        _draft.value = added.draft
        added.key?.let { _selection.value = Selection.Step(it) }
    }

    fun remove(key: String) {
        edit { it.removeStep(key) }
        _selection.value = Selection.Summary
    }

    /** Drops the autosaved copy and goes back to the saved recipe (or a blank one). */
    fun discardRestored() {
        viewModelScope.launch {
            prefs.saveDraft(recipeId, null)
            _draft.value = original ?: blankDraft()
            _restored.value = false
            _selection.value = Selection.Summary
        }
    }

    fun dismissRestored() {
        _restored.value = false
    }

    /** Jumps to where [warning] is fixed. */
    fun goTo(target: Target) {
        _selection.value = when (target) {
            is Target.Step -> Selection.Step(target.key)
            Target.Details -> Selection.Details
            Target.Title -> Selection.Summary
        }
    }

    sealed interface SaveResult {
        data class Saved(val id: Int) : SaveResult
        data class Blocked(val warning: Warning) : SaveResult
        data class Failed(val message: String) : SaveResult
    }

    suspend fun save(): SaveResult {
        val current = state.value ?: return SaveResult.Failed("Still loading")
        current.blocking.firstOrNull()?.let {
            goTo(it.target)
            return SaveResult.Blocked(it)
        }
        _saving.value = true
        return try {
            val saved = if (recipeId == null) repository.create(current.draft) else repository.update(recipeId, current.draft)
            prefs.saveDraft(recipeId, null)
            _restored.value = false
            SaveResult.Saved(saved.id)
        } catch (error: Exception) {
            SaveResult.Failed("Could not save: ${error.userMessage()}")
        } finally {
            _saving.value = false
        }
    }

    /** Picks, re-encodes, and uploads one photo; it is attached when the recipe is saved. */
    suspend fun addPhoto(): String? {
        _uploading.value = true
        return try {
            val jpeg = photos.pickJpeg() ?: return null
            val created = repository.uploadPhoto(jpeg)
            edit { it.copy(photos = it.photos + DraftPhoto(created.id)) }
            null
        } catch (error: Exception) {
            "Could not add the photo: ${error.userMessage()}"
        } finally {
            _uploading.value = false
        }
    }

    fun photoUrl(id: Int): String = repository.photoUrl(id)

    suspend fun createItem(kind: ItemKind, name: String): CatalogItem = repository.createItem(kind, name)
}
