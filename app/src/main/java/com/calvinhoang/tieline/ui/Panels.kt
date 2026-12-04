package com.calvinhoang.tieline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.Difficulty
import com.calvinhoang.tieline.core.isRealDifficulty
import com.calvinhoang.tieline.core.realSystemIdOf
import com.calvinhoang.tieline.core.formatElapsed
import com.calvinhoang.tieline.game.GameSettings
import com.calvinhoang.tieline.game.PlayerProfile
import com.calvinhoang.tieline.game.currentStreak
import com.calvinhoang.tieline.game.statisticsFor

private val difficultyLabels: List<Pair<Difficulty, String>> = listOf("easy" to "Easy", "normal" to "Normal", "hard" to "Hard")

@Composable
fun GamePanel(
    panel: String,
    profile: PlayerProfile,
    onSettingsChange: (GameSettings) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scrimInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = .58f))
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = onClose,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier
                .fillMaxWidth(.94f)
                .fillMaxHeight(.9f)
                .widthIn(max = 760.dp)
                .clickable(
                    interactionSource = panelInteraction,
                    indication = null,
                    onClick = {},
                ),
            shape = MaterialTheme.shapes.extraLarge,
            // The source panel sits on --surface and its cards on the darker
            // --paper; surfaceVariant/surface are the translated tokens.
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tie-Line", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, letterSpacing = 2.sp)
                        Text(panel.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    }
                    IconButton(onClick = onClose, modifier = Modifier.semantics { role = Role.Button; contentDescription = "Close panel" }) { Text("×", fontSize = 28.sp) }
                }
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                when (panel) {
                    "rules" -> RulesPanel()
                    "statistics" -> StatisticsPanel(profile)
                    "settings" -> SettingsPanel(profile.settings, onSettingsChange)
                }
            }
        }
    }
}

/**
 * Translated `.foundation-card` / `.processing-rules article` / `.notation-key`
 * surface: --paper fill inside a hairline border, so every block in the notes
 * panel closes on all four sides.
 */
@Composable
private fun NotesCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), content = content)
    }
}

@Composable
private fun SettingsPanel(settings: GameSettings, onChange: (GameSettings) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Theme", fontWeight = FontWeight.SemiBold)
            Text("Dark, light, or follow the system", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("dark" to "Dark", "light" to "Light", "system" to "System").forEach { (value, label) ->
                    val selected = settings.theme == value
                    // The source uses a native select, which shows its value without
                    // decorating the label; the accent border carries that here.
                    OutlinedButton(
                        onClick = { onChange(settings.copy(theme = value)) },
                        modifier = Modifier.weight(1f).selectable(selected, onClick = { onChange(settings.copy(theme = value)) }, role = Role.RadioButton),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    ) { Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
        item { SettingSwitch("Reduce motion", "Minimise transitions and pops", settings.reducedMotion) { onChange(settings.copy(reducedMotion = it)) } }
        item { SettingSwitch("Left-handed controls", "Move the submit action to the left", settings.leftHanded) { onChange(settings.copy(leftHanded = it)) } }
    }
}

@Composable
private fun SettingSwitch(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StatisticsPanel(profile: PlayerProfile) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item {
            Text("${currentStreak(profile.history)} day streak", style = MaterialTheme.typography.titleMedium)
            Text("Only consecutive local-calendar days with scored solves count.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        // Real systems share one row: each is a single fixed board, not a difficulty.
        val realHistory = profile.history.filter { isRealDifficulty(it.difficulty) }.map { it.copy(difficulty = "real") }
        val rows = difficultyLabels.map { (difficulty, label) -> Triple(label, profile.history, difficulty) } +
            listOf(Triple("Real systems", realHistory, "real"))
        items(rows) { (label, history, difficulty) ->
            val statistics = statisticsFor(history, difficulty)
            Column {
                Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Row(Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Statistic("Solved", statistics.solved.toString(), Modifier.weight(1f))
                    Statistic("No-error", "${statistics.noErrorRate}%", Modifier.weight(1f))
                    Statistic("Best time", statistics.bestTimeMilliseconds?.let(::formatElapsed) ?: "—", Modifier.weight(1f))
                }
            }
        }
        item { Text("Recent", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }) }
        if (profile.history.isEmpty()) {
            item { Text("No scored rounds yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(profile.history.asReversed().take(8), key = { "${it.puzzleId}:${it.completedAt}" }) { record ->
                // The source's recent list carries the round and its outcome only.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        val title = if (isRealDifficulty(record.difficulty)) {
                            "Real · " + realSystemIdOf(record.difficulty).split('-').joinToString("–") { it.replaceFirstChar(Char::uppercase) }
                        } else {
                            "${record.difficulty.replaceFirstChar { it.uppercase() }} · ${record.family.replace('-', ' ')}"
                        }
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${record.outcome} · ${formatElapsed(record.elapsedMilliseconds)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Statistic(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RulesPanel() {
    var selected by remember { mutableStateOf<RuleConcept?>(null) }
    selected?.let { concept ->
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { OutlinedButton(onClick = { selected = null }) { Text("← All rules") } }
            item { ConceptDiagram(concept.diagram, Modifier.heightIn(max = 280.dp)) }
            item { Text(ruleGroupTitle(concept.id), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
            item { Text(concept.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() }) }
            concept.reaction?.let { reaction ->
                item {
                    NotesCard {
                        Text(concept.direction ?: "Phase transition", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        Text(reaction, style = MaterialTheme.typography.headlineSmall)
                        concept.transitionNote?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            item { Text(concept.rule) }
            item { Text("Recognise it", fontWeight = FontWeight.Bold); Text(concept.cue, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        return
    }

    val conceptsById = remember { RULE_CONCEPTS.associateBy { it.id } }
    val catalogue = remember { RULE_CATALOGUE_ORDER.mapNotNull(conceptsById::get) }
    val noteNumbers = remember { REFERENCE_NOTE_DIAGRAM_IDS.withIndex().associate { (index, id) -> id to index + 1 } }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / 132.dp).toInt().coerceIn(1, 4)
        val catalogueRows = remember(columns) { catalogue.chunked(columns) }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                NotesCard {
                    Text("Reference notes · pages 1–12", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                    Text("Read, classify, then label", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text("Use equilibrium geometry first: identify the diagram family, locate the invariant reaction, and only then assign the phase assemblages.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Text(
                    "Binary diagram catalogue",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 6.dp).semantics { heading() },
                )
                Text(
                    "The 28 diagrams follow reference-note pages 6–12 in order.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items(catalogueRows, key = { row -> row.first().id }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { concept ->
                        Card(
                            Modifier.weight(1f).height(244.dp).clickable { selected = concept },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Column(Modifier.padding(9.dp)) {
                                ConceptDiagram(concept.diagram)
                                Text(
                                    "${noteNumbers.getValue(concept.id)}. ${concept.title}",
                                    modifier = Modifier.padding(top = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 6,
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            item {
                Text(
                    "How to read binary diagrams",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 6.dp).semantics { heading() },
                )
            }
            item {
                NotesCard {
                    Text("Axes and notation", fontWeight = FontWeight.SemiBold)
                    Text(
                        "T temperature · X composition · L liquid · S solid or solid solution · primes/subscripts distinguish structures or compositions. T-P state diagrams use pressure P on the horizontal axis.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(BINARY_FOUNDATION_RULES) { foundation ->
                NotesCard {
                    Text(foundation.title, fontWeight = FontWeight.SemiBold)
                    Text(foundation.summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    foundation.points.forEach { Text("• $it", Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                Text(
                    "Ternary diagram foundations",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 6.dp).semantics { heading() },
                )
            }
            items(TERNARY_FOUNDATION_RULES) { foundation ->
                NotesCard {
                    Text(foundation.title, fontWeight = FontWeight.SemiBold)
                    Text(foundation.summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    foundation.points.forEach { Text("• $it", Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall) }
                }
            }
            item { Text("Processing definitions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }) }
            items(PROCESSING_RULES) { (title, detail) ->
                NotesCard {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}
