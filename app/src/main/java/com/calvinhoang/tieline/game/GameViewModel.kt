package com.calvinhoang.tieline.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.calvinhoang.tieline.domain.PhaseId
import com.calvinhoang.tieline.domain.PuzzleDefinition
import com.calvinhoang.tieline.domain.ValidationResult
import com.calvinhoang.tieline.domain.goldenEutecticPuzzle
import com.calvinhoang.tieline.domain.validateLabels

data class GameUiState(
    val labels: Map<String, List<PhaseId>> = emptyMap(),
    val activePhaseId: PhaseId = "L",
    val eraseMode: Boolean = false,
    val submissionsRemaining: Int = 3,
    val solved: Boolean = false,
    val feedback: String? = null,
)

class GameViewModel : ViewModel() {
    val puzzle: PuzzleDefinition = goldenEutecticPuzzle

    var state by mutableStateOf(GameUiState())
        private set

    private val undoHistory = ArrayDeque<GameUiState>()

    fun selectPhase(phaseId: PhaseId) {
        state = state.copy(activePhaseId = phaseId, eraseMode = false, feedback = null)
    }

    fun selectErase() {
        state = state.copy(eraseMode = true, feedback = null)
    }

    fun tapField(fieldId: String) {
        if (state.solved) return
        rememberForUndo()
        val current = state.labels[fieldId].orEmpty()
        val next = if (state.eraseMode) {
            emptyList()
        } else if (state.activePhaseId in current) {
            current - state.activePhaseId
        } else {
            (current + state.activePhaseId).distinct().sortedBy { phaseId ->
                puzzle.phases.indexOfFirst { it.id == phaseId }.let { if (it < 0) Int.MAX_VALUE else it }
            }
        }
        state = state.copy(labels = state.labels + (fieldId to next), feedback = null)
    }

    fun clear() {
        if (state.labels.values.none { it.isNotEmpty() } || state.solved) return
        rememberForUndo()
        state = state.copy(labels = emptyMap(), feedback = "Labels cleared")
    }

    fun undo() {
        val previous = undoHistory.removeLastOrNull() ?: return
        state = previous.copy(feedback = "Undone")
    }

    fun submit() {
        if (state.solved || state.submissionsRemaining == 0) return
        when (val result = validateLabels(puzzle, state.labels)) {
            ValidationResult.Solved -> state = state.copy(solved = true, feedback = "Diagram solved")
            is ValidationResult.Incomplete -> state = state.copy(
                feedback = "Label ${result.emptyFieldCount} remaining field${if (result.emptyFieldCount == 1) "" else "s"}",
            )
            ValidationResult.Incorrect -> {
                val remaining = state.submissionsRemaining - 1
                state = state.copy(
                    submissionsRemaining = remaining,
                    feedback = if (remaining == 0) "Scored attempt complete" else "Some assemblages are incorrect",
                )
            }
        }
    }

    private fun rememberForUndo() {
        undoHistory.addLast(state.copy(feedback = null))
        if (undoHistory.size > 80) undoHistory.removeFirst()
    }
}

