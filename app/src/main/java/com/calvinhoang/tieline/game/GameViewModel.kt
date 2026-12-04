package com.calvinhoang.tieline.game

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.Difficulty
import com.calvinhoang.tieline.core.RealSystemCatalogue
import com.calvinhoang.tieline.core.RealSystemSummary
import com.calvinhoang.tieline.core.isRealDifficulty
import com.calvinhoang.tieline.core.realDifficultyOf
import com.calvinhoang.tieline.core.GeneratedRound
import com.calvinhoang.tieline.core.PointerPosition
import com.calvinhoang.tieline.core.ViewportState
import com.calvinhoang.tieline.core.activeMilliseconds
import com.calvinhoang.tieline.core.clearPhaseLabels
import com.calvinhoang.tieline.core.createLabelingState
import com.calvinhoang.tieline.core.createPuzzleSeed
import com.calvinhoang.tieline.core.expectedLabels
import com.calvinhoang.tieline.core.generateRound
import com.calvinhoang.tieline.core.maximumViewportScale
import com.calvinhoang.tieline.core.pauseTimer
import com.calvinhoang.tieline.core.pointInPolygon
import com.calvinhoang.tieline.core.resumeTimer
import com.calvinhoang.tieline.core.sameLogicalPoint
import com.calvinhoang.tieline.core.setTool
import com.calvinhoang.tieline.core.togglePhaseInCell
import com.calvinhoang.tieline.core.validateSubmit
import com.calvinhoang.tieline.core.zoomViewportAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

private val generatedDifficulties: List<Difficulty> = listOf("easy", "normal", "hard")
private const val PERSIST_DEBOUNCE_MILLISECONDS = 500L

data class GameUiState(
    val profile: PlayerProfile = defaultProfile(),
    val difficulty: Difficulty = "normal",
    val round: GeneratedRound? = null,
    val construction: ConstructionState? = null,
    val atHome: Boolean = true,
    val panel: String? = null,
    val feedback: String? = null,
    val resumableDifficulties: Set<Difficulty> = emptySet(),
    val studyingResult: Boolean = false,
    val foreground: Boolean = true,
    /** Real systems bundled with the app, featured first. Empty until the catalogue loads. */
    val realSystems: List<RealSystemSummary> = emptyList(),
) {
    val realMode: Boolean get() = isRealDifficulty(difficulty)
    val modeDifficulties: List<Difficulty>
        get() = if (realMode) realSystems.map { realDifficultyOf(it.id) } else generatedDifficulties
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val persistence = GamePersistence(application)
    private val undo = ArrayDeque<ConstructionState>()
    private var persistJob: Job? = null

    var state by mutableStateOf(GameUiState())
        private set

    init {
        val assets = application.assets
        RealSystemCatalogue.install { name -> assets.open("real-systems/$name").bufferedReader().use { it.readText() } }
        viewModelScope.launch {
            val (home, realSystems) = withContext(Dispatchers.IO) {
                val realSystems = RealSystemCatalogue.index()
                persistence.loadHomeState(generatedDifficulties + realSystems.map { realDifficultyOf(it.id) }) to realSystems
            }
            val last = home.profile.lastDifficulty
            val available = last in generatedDifficulties || realSystems.any { realDifficultyOf(it.id) == last }
            state = state.copy(
                profile = home.profile,
                difficulty = if (available) last else "normal",
                resumableDifficulties = home.resumableDifficulties,
                realSystems = realSystems,
            )
        }
    }

    private fun failureOpen(value: GameUiState = state): Boolean = value.construction?.let {
        it.metrics.scoredAttemptEnded && !it.metrics.continuingUnscored && !it.revealed
    } == true

    private fun completionOpen(value: GameUiState = state): Boolean =
        value.construction?.solved == true && !value.studyingResult

    private fun overlayOpen(value: GameUiState = state): Boolean =
        value.atHome || value.panel != null || !value.profile.onboardingComplete || failureOpen(value) || completionOpen(value)

    private fun synchronizeTimer(value: GameUiState): GameUiState {
        val construction = value.construction ?: return value
        val next = if (value.foreground && !overlayOpen(value)) resumeTimer(construction) else pauseTimer(construction)
        return value.copy(construction = next)
    }

    /**
     * Mirrors the source's deferred persistence (`useDeferredConstructionPersistence`):
     * edits coalesce for [PERSIST_DEBOUNCE_MILLISECONDS] before one write, and
     * navigation or lifecycle boundaries flush immediately. Saving is a full
     * serialize-and-fsync of the construction, so a write per pointer sample —
     * which is what a pan or pinch produces — stalls the gesture.
     */
    private fun persistConstruction(construction: ConstructionState?, immediate: Boolean = false) {
        if (construction == null) return
        val difficulty = state.difficulty
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            if (!immediate) delay(PERSIST_DEBOUNCE_MILLISECONDS)
            persistence.saveConstruction(construction, difficulty)
        }
    }

    private fun updateResumeFlag(construction: ConstructionState?) {
        if (construction == null) return
        state = state.copy(
            resumableDifficulties = if (constructionHasProgress(construction)) {
                state.resumableDifficulties + state.difficulty
            } else {
                state.resumableDifficulties - state.difficulty
            },
        )
    }

    fun cycleDifficulty(delta: Int) {
        val options = state.modeDifficulties
        if (options.isEmpty()) return
        val current = options.indexOf(state.difficulty).coerceAtLeast(0)
        state = state.copy(difficulty = options[(current + delta + options.size) % options.size])
    }

    /** Switches between procedurally generated diagrams and the real-system database. */
    fun setRealMode(real: Boolean) {
        if (real == state.realMode) return
        val target = if (real) {
            state.realSystems.firstOrNull()?.let { realDifficultyOf(it.id) } ?: return
        } else {
            "normal"
        }
        state = state.copy(difficulty = target)
    }

    fun openPanel(value: String) {
        state = synchronizeTimer(state.copy(panel = value))
        persistConstruction(state.construction, immediate = true)
    }

    fun closePanel() {
        state = synchronizeTimer(state.copy(panel = null))
        persistConstruction(state.construction, immediate = true)
    }

    fun start(resume: Boolean = false) {
        viewModelScope.launch {
            val difficulty = state.difficulty
            val previousSeed = state.round?.takeIf { it.difficulty == difficulty }?.seed
            val seed = withContext(Dispatchers.IO) {
                val selected = if (resume) {
                    persistence.loadPuzzleSeed(difficulty) ?: createPuzzleSeed()
                } else {
                    generateSequence(::createPuzzleSeed).first { it != previousSeed }
                        .also { persistence.clearConstruction(difficulty) }
                }
                persistence.savePuzzleSeed(selected, difficulty)
                selected
            }
            val round = withContext(Dispatchers.Default) { generateRound(seed, difficulty) }
            val stored = if (resume) {
                withContext(Dispatchers.IO) {
                    persistence.loadConstruction(round.puzzle.id, difficulty)
                }
            } else {
                null
            }
            val construction = stored ?: withContext(Dispatchers.Default) {
                createLabelingState(round.puzzle, round.solution)
            }
            val profile = state.profile.copy(lastDifficulty = difficulty)
            undo.clear()
            state = synchronizeTimer(
                state.copy(
                    profile = profile,
                    round = round,
                    construction = construction,
                    atHome = false,
                    panel = null,
                    studyingResult = false,
                    feedback = null,
                ),
            )
            viewModelScope.launch(Dispatchers.IO) { persistence.saveProfile(profile) }
            persistConstruction(state.construction, immediate = true)
            updateResumeFlag(state.construction)
        }
    }

    fun newPuzzle() {
        start(resume = false)
        state = state.copy(feedback = if (state.realMode) "Board cleared" else "New diagram generated")
    }

    fun goHome() {
        state = synchronizeTimer(state.copy(atHome = true, panel = null, studyingResult = false))
        persistConstruction(state.construction, immediate = true)
        updateResumeFlag(state.construction)
    }

    fun setForeground(foreground: Boolean) {
        if (state.foreground == foreground) return
        state = synchronizeTimer(state.copy(foreground = foreground))
        if (!foreground) persistConstruction(state.construction, immediate = true)
    }

    fun finishOnboarding() {
        val profile = state.profile.copy(onboardingComplete = true)
        state = synchronizeTimer(state.copy(profile = profile))
        viewModelScope.launch { persistence.saveProfile(profile) }
        persistConstruction(state.construction, immediate = true)
    }

    fun updateSettings(settings: GameSettings) {
        val profile = state.profile.copy(settings = settings)
        state = state.copy(profile = profile)
        viewModelScope.launch { persistence.saveProfile(profile) }
    }

    fun consumeFeedback() {
        if (state.feedback != null) state = state.copy(feedback = null)
    }

    private fun commit(block: (ConstructionState) -> ConstructionState) {
        val current = state.construction ?: return
        val next = block(current)
        if (next == current) return
        undo += current
        if (undo.size > 80) undo.removeFirst()
        state = state.copy(construction = next)
        persistConstruction(next)
        updateResumeFlag(next)
    }

    private fun updateTransient(block: (ConstructionState) -> ConstructionState) {
        val current = state.construction ?: return
        val next = block(current)
        if (next == current) return
        state = state.copy(construction = next)
        persistConstruction(next)
    }

    fun selectPhase(id: String) = updateTransient { setTool(it, "label").copy(activePhaseId = id) }

    fun toggleErase() = updateTransient {
        setTool(it, if (it.activeTool == "erase") "label" else "erase")
    }

    fun tapField(id: String) {
        val round = state.round ?: return
        commit { current ->
            if (current.activeTool == "erase") {
                val removed = current.cells.firstOrNull { it.id == id }?.phaseOrder?.size ?: 0
                if (removed == 0) current else current.copy(
                    cells = current.cells.map { if (it.id == id) it.copy(phaseOrder = emptyList()) else it },
                    metrics = current.metrics.copy(phaseDeleteCount = current.metrics.phaseDeleteCount + removed),
                )
            } else {
                togglePhaseInCell(
                    current,
                    id,
                    current.activePhaseId ?: round.puzzle.diagramLabels.first().id,
                    round.puzzle.diagramLabels.map { it.id },
                )
            }
        }
    }

    fun clear() {
        commit(::clearPhaseLabels)
        state = state.copy(feedback = "All labels cleared")
    }

    fun undo() {
        val prior = undo.removeLastOrNull() ?: return
        if (state.construction?.solved == true) return
        val restored = prior.copy(metrics = prior.metrics.copy(undoCount = prior.metrics.undoCount + 1))
        state = state.copy(construction = restored, feedback = "Undone")
        persistConstruction(restored)
        updateResumeFlag(restored)
    }

    fun setViewport(viewport: ViewportState) = updateTransient { it.copy(viewport = viewport) }

    fun zoom(factor: Double, anchor: PointerPosition? = null) {
        val round = state.round ?: return
        updateTransient { current ->
            current.copy(
                viewport = zoomViewportAt(
                    current.viewport,
                    current.viewport.scale * factor,
                    anchor ?: PointerPosition(500.0, 500.0),
                    maximumViewportScale(round.puzzle.expectedFieldCount),
                ),
            )
        }
    }

    fun resetViewport() = updateTransient { it.copy(viewport = ViewportState(1.0, 0.0, 0.0)) }

    private fun addRecord(outcome: String, scored: Boolean, construction: ConstructionState) {
        val round = state.round ?: return
        val record = SolveRecord(
            puzzleId = round.puzzle.id,
            seed = round.seed,
            difficulty = round.difficulty,
            family = round.family,
            outcome = outcome,
            scored = scored,
            noError = outcome == "solved" && construction.metrics.submitCount == 1,
            elapsedMilliseconds = activeMilliseconds(construction),
            submissions = construction.metrics.submitCount,
            completedAt = Instant.now().toString(),
        )
        val profile = state.profile.withRecord(record)
        state = state.copy(profile = profile)
        viewModelScope.launch { persistence.saveProfile(profile) }
    }

    fun submit() {
        val round = state.round ?: return
        val current = state.construction ?: return
        if (current.solved || current.revealed) return
        val result = validateSubmit(current, round.puzzle, round.solution)
        val submissions = current.metrics.submitCount + 1
        val next = when {
            result.status == "solved" -> {
                val paused = pauseTimer(current)
                paused.copy(
                    solved = true,
                    lastSubmitStatus = "solved",
                    metrics = paused.metrics.copy(submitCount = submissions, solvedAt = Instant.now().toString()),
                )
            }
            current.metrics.continuingUnscored -> current.copy(
                lastSubmitStatus = result.status,
                metrics = current.metrics.copy(submitCount = submissions),
            )
            else -> {
                val lastAttempt = current.metrics.submissionsRemaining <= 1
                val timed = if (lastAttempt) pauseTimer(current) else current
                timed.copy(
                    lastSubmitStatus = if (lastAttempt) "failed-scored-attempt" else result.status,
                    metrics = timed.metrics.copy(
                        submitCount = submissions,
                        submissionsRemaining = (timed.metrics.submissionsRemaining - 1).coerceAtLeast(0),
                        scoredAttemptEnded = lastAttempt,
                    ),
                )
            }
        }
        commit { next }
        state = synchronizeTimer(state.copy(
            studyingResult = false,
            feedback = when {
                result.status == "solved" && current.metrics.continuingUnscored -> "Labels complete · unscored"
                result.status == "solved" -> "Diagram solved"
                next.metrics.scoredAttemptEnded -> "Scored attempt ended"
                result.status == "incomplete" -> "Incomplete"
                else -> "Not correct"
            },
        ))
        persistConstruction(state.construction, immediate = true)
        if (result.status == "solved" && !current.metrics.continuingUnscored) addRecord("solved", true, next)
        else if (next.metrics.scoredAttemptEnded) addRecord("failed", true, next)
    }

    fun continueUnscored() {
        val construction = state.construction ?: return
        state = synchronizeTimer(
            state.copy(
                construction = construction.copy(metrics = construction.metrics.copy(continuingUnscored = true)),
                feedback = "Continuing unscored",
            ),
        )
        persistConstruction(state.construction, immediate = true)
    }

    fun reveal() {
        val round = state.round ?: return
        commit { current ->
            pauseTimer(current).copy(
                cells = current.cells.map { cell ->
                    val field = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                        ?: round.solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
                    cell.copy(phaseOrder = field?.let(::expectedLabels) ?: emptyList())
                },
                revealed = true,
                solved = false,
            )
        }
        state = state.copy(studyingResult = true, feedback = "Solution revealed")
    }

    fun studyResult() {
        state = state.copy(studyingResult = true)
    }
}
