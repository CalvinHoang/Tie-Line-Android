package com.calvinhoang.tieline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.calvinhoang.tieline.core.Difficulty
import com.calvinhoang.tieline.core.DiagramLabelDefinition
import com.calvinhoang.tieline.core.activeMilliseconds
import com.calvinhoang.tieline.core.formatElapsed
import com.calvinhoang.tieline.core.maximumViewportScale
import com.calvinhoang.tieline.core.realDifficultyOf
import com.calvinhoang.tieline.game.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private data class DifficultyInfo(val id: Difficulty, val label: String, val detail: String)
private val DIFFICULTIES = listOf(
    DifficultyInfo("easy", "Easy", "Complete systems · simpler invariants"),
    DifficultyInfo("normal", "Normal", "Composed systems · smaller reaction budget"),
    DifficultyInfo("hard", "Hard", "Large systems · full invariant grammar"),
)

@Composable
fun TieLineApp(game: GameViewModel = viewModel()) {
    val ui = game.state
    val settings = ui.profile.settings
    TieLineTheme(theme = settings.theme, reducedMotion = settings.reducedMotion) {
        LaunchedEffect(Unit) {
            // Rules.kt contains the immutable geometry for the full reference
            // catalogue. Initialise it off the UI thread once the first Home
            // frame has had a chance to draw, rather than on the first Rules tap.
            delay(250)
            withContext(Dispatchers.Default) {
                check(warmRuleCatalogue() > 0)
            }
        }
        LifecycleTimerEffect(game)
        // .game-shell paints --paper; the board plate inside it paints --surface.
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            when {
                ui.atHome -> HomeScreen(game)
                ui.round == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> GameScreen(game)
            }

            ui.panel?.let { GamePanel(it, ui.profile, game::updateSettings, game::closePanel) }
            if (!ui.atHome && !ui.profile.onboardingComplete) OnboardingDialog(game)

            ui.feedback?.let { message ->
                LaunchedEffect(message) { delay(2_600); game.consumeFeedback() }
                Box(Modifier.fillMaxSize().padding(bottom = 88.dp), contentAlignment = Alignment.BottomCenter) {
                    Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 8.dp, modifier = Modifier.semantics { contentDescription = message }) {
                        Text(message, Modifier.padding(horizontal = 18.dp, vertical = 11.dp), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun LifecycleTimerEffect(game: GameViewModel) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, game) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> game.setForeground(true)
                Lifecycle.Event.ON_STOP -> game.setForeground(false)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        game.setForeground(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose {
            owner.lifecycle.removeObserver(observer)
            game.setForeground(false)
        }
    }
}

@Composable
private fun HomeScreen(game: GameViewModel) {
    var drawingOpen by rememberSaveable { mutableStateOf(false) }
    if (drawingOpen) {
        DrawingPractice { drawingOpen = false }
        return
    }
    val ui = game.state
    val info = DIFFICULTIES.firstOrNull { it.id == ui.difficulty }
        ?: ui.realSystems.firstOrNull { realDifficultyOf(it.id) == ui.difficulty }?.let { system ->
            DifficultyInfo(ui.difficulty, system.title, "${system.fieldCount} fields · ${system.tags.joinToString(" · ")}")
        }
        ?: DIFFICULTIES[1]
    Box(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp).testTag("home-screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // .home-title takes the root face in each theme — Courier Prime in the
            // light print plate, Geist in dark — not the serif heading face.
            Text(
                "TIE-LINE",
                fontSize = 42.sp,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
                modifier = Modifier.semantics { heading() },
            )
            if (ui.realSystems.isNotEmpty()) {
                ModeSwitch(real = ui.realMode, onSelect = game::setRealMode)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { game.cycleDifficulty(-1) }, modifier = Modifier.semantics { contentDescription = "Previous difficulty" }.testTag("previous-difficulty")) { Text("‹", fontSize = 32.sp) }
                // The source carries a detail string per difficulty but the home
                // switcher renders the label alone.
                Column(Modifier.width(230.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // .difficulty-switcher holds a plain span, so it keeps the root
                    // face rather than the serif heading face.
                    Text(
                        info.label,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                        textAlign = TextAlign.Center,
                    )
                    // Real systems are picked by name, so they show what the board holds.
                    if (ui.realMode) {
                        Text(info.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
                IconButton(onClick = { game.cycleDifficulty(1) }, modifier = Modifier.semantics { contentDescription = "Next difficulty" }.testTag("next-difficulty")) { Text("›", fontSize = 32.sp) }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { game.start(resume = false) }, modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start-button")) { Text("Start") }
                if (ui.difficulty in ui.resumableDifficulties) {
                    OutlinedButton(onClick = { game.start(resume = true) }, modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume-button")) { Text("Resume") }
                }
                OutlinedButton(onClick = { drawingOpen = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Drawing practice") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                HomeAction("⚙", "Settings") { game.openPanel("settings") }
                HomeAction("≡", "Rules") { game.openPanel("rules") }
                HomeAction("●", "Statistics") { game.openPanel("statistics") }
            }
        }
    }
}

@Composable
private fun ModeSwitch(real: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(50)),
    ) {
        listOf(false to "Generated", true to "Real").forEach { (value, label) ->
            val selected = value == real
            Box(
                Modifier
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .semantics { this.selected = selected; contentDescription = "$label diagrams" }
                    .testTag("mode-${label.lowercase()}")
                    .padding(horizontal = 20.dp, vertical = 9.dp),
            ) {
                Text(label, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun HomeAction(glyph: String, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp).semantics { contentDescription = label }.testTag("home-${label.lowercase()}") ) {
        Text(glyph, fontSize = 22.sp)
    }
}

@Composable
private fun GameScreen(game: GameViewModel) {
    val ui = game.state
    val round = ui.round ?: return
    val state = ui.construction ?: return
    val failureOpen = state.metrics.scoredAttemptEnded && !state.metrics.continuingUnscored && !state.revealed
    val completionOpen = state.solved && !ui.studyingResult
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.metrics.timerStartedAt) {
        while (isActive && state.metrics.timerStartedAt != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val elapsed = formatElapsed(activeMilliseconds(state, now))

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 620.dp
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopRail(game, elapsed, compact)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().padding(horizontal = if (ui.difficulty == "hard") 2.dp else 8.dp)) {
                PhaseDiagram(
                    puzzle = round.puzzle,
                    state = state,
                    onFieldTap = game::tapField,
                    onViewportChange = game::setViewport,
                    modifier = Modifier.fillMaxSize().testTag("phase-diagram"),
                    onSelectPhase = game::selectPhase,
                    interactionDisabled = failureOpen,
                )
            }
            when {
                state.revealed || (state.solved && ui.studyingResult) -> ReviewRail(game, if (state.revealed) "Solution shown" else "Diagram solved")
                !state.solved && !state.revealed && !failureOpen -> ControlRail(game, compact)
            }
        }
    }

    if (failureOpen) FailureDialog(game, elapsed)
    if (completionOpen) CompletionDialog(game, elapsed)
}

@Composable
private fun TopRail(game: GameViewModel, elapsed: String, compact: Boolean) {
    val ui = game.state
    val state = ui.construction ?: return
    val round = ui.round ?: return
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 8.dp, vertical = if (compact) 2.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            IconButton(game::goHome, modifier = Modifier.semantics { contentDescription = "Main menu" }) { Text("‹", fontSize = 30.sp) }
            if (!state.solved && !state.revealed && !state.metrics.scoredAttemptEnded) {
                IconButton(game::clear, enabled = state.cells.any { it.phaseOrder.isNotEmpty() }, modifier = Modifier.semantics { contentDescription = "Clear all labels" }) { Text("≠", fontSize = 21.sp) }
                IconButton(game::toggleErase, modifier = Modifier.semantics { contentDescription = "Erase labels" }) { Text("⌫", color = if (state.activeTool == "erase") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontSize = 21.sp) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(elapsed, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { contentDescription = "Elapsed time $elapsed" })
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.semantics { contentDescription = "${state.metrics.submissionsRemaining} submissions remaining" }) {
                repeat(3) { index ->
                    Box(
                        Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(
                            if (index < state.metrics.submissionsRemaining) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                    )
                }
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { game.zoom(1 / 1.35) }, enabled = state.viewport.scale > 1.001, modifier = Modifier.semantics { contentDescription = "Zoom out" }) { Text("−", fontSize = 22.sp) }
            TextButton(onClick = game::resetViewport, modifier = Modifier.semantics { contentDescription = "Reset view" }) { Text("${(state.viewport.scale * 100).toInt()}%", fontSize = 10.sp) }
            IconButton(onClick = { game.zoom(1.35) }, enabled = state.viewport.scale < maximumViewportScale(round.puzzle.expectedFieldCount) - .001, modifier = Modifier.semantics { contentDescription = "Zoom in" }) { Text("+", fontSize = 22.sp) }
        }
    }
}

@Composable
private fun ControlRail(game: GameViewModel, compact: Boolean) {
    val ui = game.state
    val state = ui.construction ?: return
    val puzzle = ui.round?.puzzle ?: return
    val leftHanded = ui.profile.settings.leftHanded
    val submit: @Composable () -> Unit = {
        Button(game::submit, Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp).testTag("submit-button")) { Text("✓", fontSize = 23.sp) }
    }
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (leftHanded) submit()
        OutlinedButton(game::undo, modifier = Modifier.sizeIn(minHeight = 48.dp)) { Text("Undo") }
        PhasePalette(
            phases = puzzle.diagramLabels,
            activePhaseId = state.activePhaseId,
            onSelect = game::selectPhase,
            modifier = Modifier.weight(1f),
        )
        if (!leftHanded) submit()
    }
}

@Composable
private fun PhasePalette(
    phases: List<DiagramLabelDefinition>,
    activePhaseId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { androidx.compose.runtime.mutableStateOf(false) }
    val active = phases.firstOrNull { it.id == activePhaseId } ?: phases.first()
    val index = phases.indexOfFirst { it.id == active.id }.coerceAtLeast(0)
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics {
                contentDescription = "Choose phase, currently ${active.name}"
            },
        ) {
            Text(active.symbol, fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
            Text(active.name, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1)
            Text("${index + 1}/${phases.size}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 280.dp, max = 360.dp),
        ) {
            phases.forEach { phase ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(phase.symbol, Modifier.width(42.dp), color = MaterialTheme.colorScheme.primary, fontSize = 20.sp)
                            Text(phase.name, Modifier.weight(1f))
                            if (phase.id == active.id) Text("✓")
                        }
                    },
                    onClick = { onSelect(phase.id); expanded = false },
                    modifier = Modifier.semantics { contentDescription = "${phase.name} phase" },
                )
            }
        }
    }
}

@Composable
private fun ReviewRail(game: GameViewModel, label: String) {
    Surface(tonalElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(game::goHome) { Text("Menu") }
            Button(game::newPuzzle) { Text("Next") }
        }
    }
}

@Composable
private fun FailureDialog(game: GameViewModel, elapsed: String) {
    val state = game.state.construction ?: return
    val round = game.state.round ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Column { Text("Scored attempt ended", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall); Text("Choose what happens next") } },
        text = { OutcomeSummary(elapsed, state.metrics.submitCount, round.puzzle.expectedFieldCount, round.puzzle.title, round.seed.toString()) },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(game::continueUnscored, Modifier.weight(1f)) { Text("Continue") }
                    OutlinedButton(game::reveal, Modifier.weight(1f)) { Text("Reveal") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(game::newPuzzle, Modifier.weight(1f)) { Text("New") }
                    OutlinedButton(game::goHome, Modifier.weight(1f)) { Text("Menu") }
                }
            }
        },
    )
}

@Composable
private fun CompletionDialog(game: GameViewModel, elapsed: String) {
    val state = game.state.construction ?: return
    val round = game.state.round ?: return
    AlertDialog(
        onDismissRequest = {},
        title = { Column { Text(if (state.metrics.continuingUnscored) "Unscored" else "Round complete", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall); Text("Diagram solved") } },
        text = { OutcomeSummary(elapsed, state.metrics.submitCount, round.puzzle.expectedFieldCount, round.puzzle.title, round.seed.toString()) },
        confirmButton = { Button(game::studyResult) { Text("Study diagram") } },
        dismissButton = { Row { TextButton(game::goHome) { Text("Menu") }; TextButton(game::newPuzzle) { Text("Next") } } },
    )
}

@Composable
private fun OutcomeSummary(elapsed: String, submissions: Int, fields: Int, title: String, seed: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutcomeMetric("Time", elapsed, Modifier.weight(1f))
            OutcomeMetric("Submissions", submissions.toString(), Modifier.weight(1f))
            OutcomeMetric("Fields", fields.toString(), Modifier.weight(1f))
        }
        Text("$title\nSeed $seed")
    }
}

@Composable
private fun OutcomeMetric(label: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OnboardingDialog(game: GameViewModel) {
    AlertDialog(
        onDismissRequest = {},
        title = { Column { Text("Tie-Line", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall); Text("Label the phase diagram.") } },
        text = { Text("1. Choose a phase symbol.\n2. Tap every field where it belongs.\n3. Label each invariant line when one is present.") },
        confirmButton = { Button(game::finishOnboarding, Modifier.fillMaxWidth()) { Text("Start labelling") } },
    )
}
