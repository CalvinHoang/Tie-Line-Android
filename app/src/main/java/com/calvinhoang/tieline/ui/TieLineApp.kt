package com.calvinhoang.tieline.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calvinhoang.tieline.core.activeMilliseconds
import com.calvinhoang.tieline.core.formatElapsed
import com.calvinhoang.tieline.game.GameViewModel

@Composable
fun TieLineApp(game: GameViewModel = viewModel()) {
    val ui = game.state; val round = ui.round
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            round == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            ui.atHome -> HomeScreen(ui.difficulty, { game.cycleDifficulty(it) }, { game.start() }, game::openPanel)
            else -> GameScreen(game)
        }
        ui.panel?.let { PanelDialog(it, game::closePanel) }
        if (!ui.atHome && !ui.profile.onboardingComplete) AlertDialog(
            onDismissRequest = {}, title = { Text("Label the phase diagram.") },
            text = { Text("1. Choose a phase symbol.\n2. Tap every field where it belongs.\n3. Label each invariant line when one is present.") },
            confirmButton = { Button(onClick = game::finishOnboarding) { Text("Start labelling") } },
        )
    }
}

@Composable private fun HomeScreen(difficulty: String, cycle: (Int) -> Unit, start: () -> Unit, panel: (String) -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Text("TIE-LINE", fontSize = 42.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            Row(verticalAlignment = Alignment.CenterVertically) { IconButton({ cycle(-1) }) { Text("‹", fontSize = 30.sp) }; Text(difficulty.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleLarge); IconButton({ cycle(1) }) { Text("›", fontSize = 30.sp) } }
            Button(start, Modifier.width(220.dp).heightIn(min = 52.dp)) { Text("Start") }
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                OutlinedButton({ panel("settings") }) { Text("Settings") }; OutlinedButton({ panel("rules") }) { Text("Rules") }; OutlinedButton({ panel("statistics") }) { Text("Statistics") }
            }
        }
    }
}

@Composable private fun GameScreen(game: GameViewModel) {
    val ui = game.state; val round = ui.round ?: return; val state = ui.construction ?: return
    val failed = state.metrics.scoredAttemptEnded && !state.metrics.continuingUnscored && !state.revealed
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row { IconButton(game::goHome) { Text("‹", fontSize = 28.sp) }; IconButton(game::clear, enabled = state.cells.any { it.phaseOrder.isNotEmpty() }) { Text("≠") }; IconButton(game::toggleErase) { Text("⌫") } }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(formatElapsed(activeMilliseconds(state)), fontWeight = FontWeight.Bold); Text("${state.metrics.submissionsRemaining} submissions", style = MaterialTheme.typography.labelSmall) }
            Row { IconButton({}) { Text("−") }; TextButton({}) { Text("${(state.viewport.scale * 100).toInt()}%") }; IconButton({}) { Text("+") } }
        }
        Box(Modifier.weight(1f).padding(8.dp)) { PhaseDiagram(round.puzzle, state, game::tapField) }
        if (!state.solved && !state.revealed && !failed) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(game::undo) { Text("Undo") }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) { round.puzzle.diagramLabels.forEach { label -> FilterChip(state.activePhaseId == label.id, { game.selectPhase(label.id) }, { Text(label.symbol, fontSize = 18.sp) }) } }
                Button(game::submit, Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp)) { Text("✓", fontSize = 22.sp) }
            }
        }
    }
    if (failed) AlertDialog(onDismissRequest = {}, title = { Text("Choose what happens next") }, text = { Text("${round.puzzle.title}\nSeed ${round.seed}") }, confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { TextButton(game::continueUnscored) { Text("Continue") }; TextButton(game::reveal) { Text("Reveal") }; TextButton({ game.start() }) { Text("New") }; TextButton(game::goHome) { Text("Menu") } } })
    if (state.solved) AlertDialog(onDismissRequest = {}, title = { Text("Diagram solved") }, text = { Text("${formatElapsed(activeMilliseconds(state))} · ${state.metrics.submitCount} submissions") }, confirmButton = { TextButton({ game.start() }) { Text("Next") } }, dismissButton = { TextButton(game::goHome) { Text("Menu") } })
}

@Composable private fun PanelDialog(panel: String, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text(panel.replaceFirstChar { it.uppercase() }) }, text = {
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (panel) {
                "rules" -> { Text("Read, classify, then label", style = MaterialTheme.typography.titleLarge); Text("Compatibility triangles", style = MaterialTheme.typography.titleMedium); Text("Use equilibrium geometry first: identify the diagram family, locate the invariant reaction, and only then assign phase assemblages."); Text("Processing definitions", style = MaterialTheme.typography.titleMedium); Text("Solid-state sintering · Liquid-phase sintering · Casting · Czochralski growth · Flux growth") }
                "statistics" -> listOf("Easy", "Normal", "Hard").forEach { Text(it, style = MaterialTheme.typography.titleMedium); Text("0 solved · 0% no-error · — best time") }
                else -> { Text("Theme: Light / Dark / System"); Text("Reduce motion"); Text("Left-handed controls") }
            }
        }
    }, confirmButton = { TextButton(close) { Text("Close") } })
}
