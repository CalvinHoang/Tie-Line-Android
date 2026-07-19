package com.calvinhoang.tieline.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calvinhoang.tieline.game.GameViewModel
import kotlinx.coroutines.delay

@Composable
fun TieLineApp(game: GameViewModel = viewModel()) {
    val state = game.state
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    val startedAt = remember { SystemClock.elapsedRealtime() }

    LaunchedEffect(state.solved) {
        while (!state.solved) {
            elapsedSeconds = (SystemClock.elapsedRealtime() - startedAt) / 1000
            delay(1000)
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("TIE-LINE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Binary labelling", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(formatElapsed(elapsedSeconds), fontWeight = FontWeight.Medium)
                    Text("Easy · ${state.submissionsRemaining} submits", style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(Modifier.height(12.dp))
            ElevatedCard(Modifier.fillMaxWidth()) {
                PhaseDiagram(
                    puzzle = game.puzzle,
                    labels = state.labels,
                    onFieldTap = game::tapField,
                    modifier = Modifier.padding(8.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text("Select a phase, then tap every field", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                game.puzzle.phases.forEach { phase ->
                    val selected = !state.eraseMode && state.activePhaseId == phase.id
                    OutlinedButton(
                        onClick = { game.selectPhase(phase.id) },
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(phase.symbol, fontSize = 20.sp)
                    }
                }
                OutlinedButton(
                    onClick = game::selectErase,
                    border = BorderStroke(if (state.eraseMode) 2.dp else 1.dp, if (state.eraseMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Erase")
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = game::undo, enabled = !state.solved, modifier = Modifier.weight(1f)) { Text("Undo") }
                OutlinedButton(onClick = game::clear, enabled = !state.solved, modifier = Modifier.weight(1f)) { Text("Clear") }
                Button(
                    onClick = game::submit,
                    enabled = !state.solved && state.submissionsRemaining > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1.35f),
                ) { Text(if (state.solved) "Solved" else "Submit") }
            }

            state.feedback?.let {
                Text(
                    it,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    color = if (state.solved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun formatElapsed(seconds: Long): String = "%02d:%02d".format(seconds / 60, seconds % 60)

