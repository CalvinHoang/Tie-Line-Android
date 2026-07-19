package com.calvinhoang.tieline.game

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.calvinhoang.tieline.core.*
import kotlinx.coroutines.launch

data class GameUiState(
    val profile: PlayerProfile = defaultProfile(), val difficulty: Difficulty = "normal", val round: GeneratedRound? = null,
    val construction: ConstructionState? = null, val atHome: Boolean = true, val panel: String? = null, val feedback: String? = null,
)

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val persistence = GamePersistence(application); private val undo = ArrayDeque<ConstructionState>()
    var state by mutableStateOf(GameUiState()); private set

    init { viewModelScope.launch { val profile = persistence.loadProfile(); val seed = persistence.loadPuzzleSeed(profile.lastDifficulty) ?: createPuzzleSeed().also { persistence.savePuzzleSeed(it, profile.lastDifficulty) }; val round = generateRound(seed, profile.lastDifficulty); state = state.copy(profile = profile, difficulty = profile.lastDifficulty, round = round) } }

    fun cycleDifficulty(delta: Int) { val values = listOf("easy", "normal", "hard"); val index = values.indexOf(state.difficulty); state = state.copy(difficulty = values[(index + delta + values.size) % values.size]) }
    fun openPanel(value: String) { state = state.copy(panel = value) }
    fun closePanel() { state = state.copy(panel = null) }
    fun start(resume: Boolean = false) = viewModelScope.launch {
        val seed = if (resume) persistence.loadPuzzleSeed(state.difficulty) else createPuzzleSeed().also { persistence.clearConstruction(state.difficulty); persistence.savePuzzleSeed(it, state.difficulty) }
        val round = generateRound(seed ?: createPuzzleSeed(), state.difficulty); val construction = if (resume) persistence.loadConstruction(round.puzzle.id, state.difficulty) else null
        val profile = state.profile.copy(lastDifficulty = state.difficulty); persistence.saveProfile(profile); undo.clear()
        state = state.copy(profile = profile, round = round, construction = construction ?: createLabelingState(round.puzzle, round.solution), atHome = false, panel = null)
    }
    fun goHome() { state.construction?.let { current -> viewModelScope.launch { persistence.saveConstruction(current, state.difficulty) } }; state = state.copy(atHome = true, panel = null) }
    fun finishOnboarding() { val profile = state.profile.copy(onboardingComplete = true); state = state.copy(profile = profile); viewModelScope.launch { persistence.saveProfile(profile) } }
    private fun commit(block: (ConstructionState) -> ConstructionState) { val current = state.construction ?: return; val next = block(current); if (next == current) return; undo += current; if (undo.size > 80) undo.removeFirst(); state = state.copy(construction = next); viewModelScope.launch { persistence.saveConstruction(next, state.difficulty) } }
    fun selectPhase(id: String) { state.construction?.let { state = state.copy(construction = setTool(it, "label").copy(activePhaseId = id)) } }
    fun toggleErase() { state.construction?.let { state = state.copy(construction = setTool(it, if (it.activeTool == "erase") "label" else "erase")) } }
    fun tapField(id: String) { val round = state.round ?: return; commit { current -> if (current.activeTool == "erase") current.copy(cells = current.cells.map { if (it.id == id) it.copy(phaseOrder = emptyList()) else it }) else togglePhaseInCell(current, id, current.activePhaseId ?: round.puzzle.diagramLabels.first().id, round.puzzle.diagramLabels.map { it.id }) } }
    fun clear() = commit(::clearPhaseLabels)
    fun undo() { val prior = undo.removeLastOrNull() ?: return; state = state.copy(construction = prior.copy(metrics = prior.metrics.copy(undoCount = prior.metrics.undoCount + 1))) }
    fun submit() { val round = state.round ?: return; val current = state.construction ?: return; val result = validateSubmit(current, round.puzzle, round.solution); commit { value ->
        if (result.status == "solved") pauseTimer(value).copy(solved = true, lastSubmitStatus = "solved", metrics = value.metrics.copy(submitCount = value.metrics.submitCount + 1))
        else { val last = !value.metrics.continuingUnscored && value.metrics.submissionsRemaining <= 1; (if (last) pauseTimer(value) else value).copy(lastSubmitStatus = if (last) "failed-scored-attempt" else result.status, metrics = value.metrics.copy(submitCount = value.metrics.submitCount + 1, submissionsRemaining = if (value.metrics.continuingUnscored) value.metrics.submissionsRemaining else maxOf(0, value.metrics.submissionsRemaining - 1), scoredAttemptEnded = last)) }
    } }
    fun continueUnscored() { state.construction?.let { state = state.copy(construction = resumeTimer(it.copy(metrics = it.metrics.copy(continuingUnscored = true)))) } }
    fun reveal() { val round = state.round ?: return; commit { current -> pauseTimer(current).copy(cells = current.cells.map { cell -> val field = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) } ?: round.solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }; cell.copy(phaseOrder = field?.let(::expectedLabels) ?: emptyList()) }, revealed = true) } }
}
