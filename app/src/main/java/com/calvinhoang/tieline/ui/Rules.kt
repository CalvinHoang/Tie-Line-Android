package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.calvinhoang.tieline.core.REACTION_RULES
import java.util.concurrent.ConcurrentHashMap

data class RuleConcept(
    val id: String,
    val title: String,
    val category: String,
    val diagram: String,
    val rule: String,
    val reaction: String? = null,
    val direction: String? = null,
    val transitionNote: String? = null,
    val cue: String,
)

data class RuleGroup(
    val title: String,
    val description: String,
    val conceptIds: List<String>,
)

private fun reaction(type: String) = REACTION_RULES.getValue(type).coolingEquation

val RULE_CONCEPTS = listOf(
    RuleConcept("eutectic-point", "Eutectic point", "Critical points", "eutectic", "One liquid becomes two solid phases on cooling.", reaction("eutectic"), "On cooling", "Liquid is consumed; alpha and beta form simultaneously.", "Two liquidus branches meet a horizontal invariant line at a low point."),
    RuleConcept("eutectoid-point", "Eutectoid point", "Critical points", "eutectoid", "One solid phase separates into two different solids on cooling.", reaction("eutectoid"), "On cooling", "Gamma is consumed; two different solid phases form.", "The three-phase invariant lies wholly below the solidus."),
    RuleConcept("monotectic-point", "Monotectic point", "Critical points", "monotectic", "One liquid transforms into a second liquid and a solid on cooling. The 2L dome above the invariant closes at a liquid consolute point.", reaction("monotectic"), "On cooling", "One liquid is consumed; a second liquid and alpha form.", "A 2L dome capped by its consolute point stands on the monotectic horizontal; the reaction point is the open circle where dome and horizontal meet."),
    RuleConcept("monotectoid-point", "Monotectoid point", "Critical points", "monotectoid", "One solid solution becomes a second composition of that solid plus another solid.", reaction("monotectoid"), "On cooling", "One solid composition is consumed; another solid composition and beta form.", "A solid-state decomposition invariant with the parent composition between both products."),
    RuleConcept("metatectic-point", "Inverse peritectic (metatectic/catatectic)", "Critical points", "metatectic", "A solid separates into a different solid and liquid on cooling.", reaction("metatectic"), "On cooling", "The parent solid is consumed; a different solid and liquid form.", "The parent-solid composition lies between the product-solid and liquid compositions; liquid remains below the invariant."),
    RuleConcept("liquid-spinodal", "Spinodal decomposition", "Critical points", "spinodal-liquid", "A liquid becomes unstable and separates continuously into two liquid compositions.", "L₁ → L₂ + L₃", "On cooling", "The homogeneous liquid becomes unstable and separates continuously into two liquid compositions.", "An inner spinodal curve nests inside the 2L dome and touches it only at the marked critical point."),
    RuleConcept("solid-spinodal", "Solid spinodal", "Critical points", "spinodal-solid", "A solid solution decomposes continuously into two solid compositions.", "α₁ → α₂ + α₃", "On cooling", "The homogeneous solid becomes unstable and separates continuously into two solid compositions.", "An inner spinodal curve nests inside the solvus dome and touches it only at the marked critical point."),
    RuleConcept("consolute-point", "Consolute (critical) point", "Critical points", "miscibility-gap", "A miscibility gap closes at its consolute point—the dome's temperature maximum, where the compositions of the two coexisting phases become identical and tie-lines shrink to zero length. It is not a three-phase invariant: no horizontal reaction line passes through it.", "α ⇌ α₁ + α₂", "On heating or cooling", "On cooling below the consolute point the single phase separates into two compositions; on heating the two compositions merge back into one.", "The marked dot capping a solvus or 2L dome, with single-phase solution everywhere above it."),
    RuleConcept("peritectic-point", "Peritectic point", "Critical points", "peritectic", "A liquid and one solid react to form a different solid on cooling.", reaction("peritectic"), "On cooling", "Liquid and alpha are consumed; beta forms.", "A liquidus branch terminates on a horizontal invariant beside another boundary."),
    RuleConcept("peritectoid-point", "Peritectoid point", "Critical points", "peritectoid", "Two solids react to form a third solid on cooling.", reaction("peritectoid"), "On cooling", "Alpha and beta are consumed; gamma forms.", "The invariant and all adjoining fields are below the solidus."),
    RuleConcept("syntectic-point", "Syntectic point", "Critical points", "syntectic", "Two liquids combine to form one solid phase on cooling.", reaction("syntectic"), "On cooling", "Two immiscible liquids are consumed; alpha forms.", "A liquid miscibility gap closes onto a compound or solid field."),
    RuleConcept("subsolidus-polymorphism", "Subsolidus polymorphism", "Transformations", "polymorph", "A crystal structure changes below every melting boundary.", "α ⇌ β", cue = "An extra solid-state horizontal crosses beneath the eutectic or solidus."),
    RuleConcept("supersolidus-polymorphism", "Supersolidus polymorphism", "Transformations", "polymorph-super", "A polymorphic transition intersects or lies above part of the solidus.", "α ⇌ β", cue = "The structural-change boundary reaches a liquid-containing field."),
    RuleConcept("superlattice", "Completely miscible primary solid solution with superlattice", "Transformations", "superlattice-ordering", "An ordered superlattice forms from a disordered parent solid without changing the basic phase family.", "α ⇌ α′", cue = "An ordered α′ field is nested inside the disordered α solid solution; it is not a two-solid miscibility gap."),
    RuleConcept("congruent-melting", "Congruent melting", "Transformations", "compound", "A compound melts to liquid of the same composition.", "γ ⇌ L", cue = "A vertical compound line reaches a liquidus maximum."),
    RuleConcept("degenerate-eutectic", "Terminal (degenerate) eutectic", "Transformations", "degenerate-eutectic", "The eutectic composition coincides with, or lies extremely close to, an end member or compound.", "L → α + β", cue = "The invariant point is visibly pushed against a limiting composition."),
    RuleConcept("monotectic-disused", "Monotectic (disused terminology)", "Transformations", "monotectic-disused", "The reference notes use this historical name for a limiting melting topology. It is retained for source review and is distinct from the modern monotectic reaction L₁ → L₂ + α.", cue = "A single rising melting boundary leaves an isothermal line at the A end member."),
    RuleConcept("boiling-point", "Boiling point", "Transformations", "boiling", "Liquid and gas coexist along a pressure-temperature boundary; a normal boiling point is its intersection with 1 atm.", "L ⇌ G", cue = "The L-G coexistence curve separates liquid from gas in a T-P diagram."),
    RuleConcept("sublimation-point", "Sublimation point", "Transformations", "sublimation", "A solid changes directly to gas along the solid-gas coexistence boundary.", "S ⇌ G", cue = "The S-G boundary lies below the triple-point pressure and never enters the liquid field."),
    RuleConcept("triple-point", "Triple point", "Transformations", "triple", "Solid, liquid and gas coexist at one unique pressure-temperature condition.", "S + L + G", cue = "Three state boundaries meet at a single point in a T-P diagram."),
    RuleConcept("simple-eutectic", "Simple eutectic", "Diagram families", "eutectic", "The liquid field divides into L + α and L + β above one eutectic invariant; α + β lies below it.", cue = "A clean V-shaped pair of liquidus curves over one horizontal."),
    RuleConcept("congruent-compound", "Congruently melting intermediate compound", "Diagram families", "compound", "An intermediate compound is stable up to a liquidus maximum at its own composition.", cue = "A central vertical compound line meets a peak and divides two eutectic subsystems."),
    RuleConcept("incongruent-compound", "Incongruently melting intermediate compound", "Diagram families", "compound-incongruent", "The compound decomposes or forms through a peritectic rather than melting directly to equal-composition liquid.", cue = "The vertical compound line terminates at an invariant horizontal below the liquidus."),
    RuleConcept("complete-solid-solution", "Continuous primary solid solution", "Diagram families", "solution", "One solid solution spans the full composition range; liquidus and solidus bound a continuous two-phase lens.", cue = "No eutectic invariant interrupts the liquidus-solidus pair."),
    RuleConcept("maximum-melting", "Maximum melting point primary solid solution", "Diagram families", "solution-maximum", "A continuous solid solution has an interior composition whose melting temperature exceeds both end members.", cue = "Liquidus and solidus meet at an internal maximum."),
    RuleConcept("minimum-melting", "Minimum melting point primary solid solution", "Diagram families", "solution-minimum", "A continuous solid solution has an interior composition whose melting temperature is below both end members.", cue = "Liquidus and solidus meet at an internal minimum without an invariant reaction."),
    RuleConcept("solid-miscibility-gap", "Completely miscible primary solid solution with miscibility gap (exsolution)", "Diagram families", "miscibility-gap", "A nominally continuous solid solution separates into two solid compositions inside a solvus dome. The gap closes at the marked consolute point, above which one continuous solid solution remains.", cue = "A two-solid dome below the solidus, capped by its consolute point."),
    RuleConcept("partial-miscibility", "Partial solid miscibility", "Diagram families", "partial-solvus", "Terminal solid solutions have limited composition ranges, leaving a two-solid field between their solvus boundaries.", cue = "A solid-state α + β field lies between two terminal solvus boundaries; no particular liquid invariant is implied."),
    RuleConcept("secondary-solution", "Secondary solid solution", "Diagram families", "secondary", "An additional solid-solution field exists between or beside the primary terminal solutions.", cue = "A separate intermediate field is bounded within the solid region."),
    RuleConcept("liquid-immiscibility", "Liquid immiscibility", "Diagram families", "liquid-binodal", "A single liquid separates into two liquids over a composition-temperature range.", cue = "The binodal encloses a 2L field and closes at a liquid critical point; no solid reaction is implied."),
    RuleConcept("metastable-immiscibility", "Metastable liquid immiscibility", "Diagram families", "spinodal", "A hidden or metastable miscibility gap is pre-empted by a more stable phase reaction.", cue = "A dashed continuation lies beneath the stable equilibrium boundaries."),
    RuleConcept("upper-stability-limit", "Dissociation with upper temperature limit of stability", "Simple eutectic family", "stability-upper", "An intermediate compound is stable only below an upper-temperature dissociation reaction.", cue = "The compound line ends upward at a solid-state invariant beneath the eutectic horizontal."),
    RuleConcept("lower-stability-limit", "Dissociation with lower temperature limit of stability", "Simple eutectic family", "stability-lower", "An intermediate compound forms only above a lower-temperature reaction and is absent at low temperature.", cue = "The compound line begins above a lower invariant and continues to its melting field."),
    RuleConcept("bounded-stability", "Dissociation with upper and lower temperature limits of stability", "Simple eutectic family", "stability-bounded", "An intermediate compound is stable only through a bounded temperature interval.", cue = "The compound line is isolated between two horizontal solid-state reactions."),
    RuleConcept("compound-subsolidus-polymorphism", "Subsolidus polymorphism of intermediate compound", "Simple eutectic family", "compound-polymorph-sub", "An intermediate compound changes crystal structure below all of its melting boundaries.", "γ ⇌ δ", cue = "A polymorphic horizontal crosses the compound line below both neighbouring eutectics."),
    RuleConcept("compound-supersolidus-polymorphism", "Supersolidus polymorphism of intermediate compound", "Simple eutectic family", "compound-polymorph-super", "An intermediate compound changes structure within a temperature range that also contains liquid.", "γ ⇌ δ", cue = "The polymorphic boundary cuts the compound primary field above a neighbouring invariant."),
    RuleConcept("inverse-peritectic-compound", "Intermediate phase with inverse peritectic", "Simple eutectic family", "compound-inverse-peritectic", "An intermediate phase decomposes on cooling into a different solid and a liquid.", reaction("metatectic"), cue = "The intermediate phase terminates at a catatectic horizontal, with a re-entrant liquid-containing field below it."),
    RuleConcept("continuous-ascending", "Continuous ascending solution", "Complete primary solid solutions", "solution-ascending", "Liquidus and solidus rise continuously from A to B while one solid solution spans the full range.", cue = "Both lens boundaries connect the end-member melting points without an interior extremum."),
    RuleConcept("continuous-descending", "Continuous descending solution", "Complete primary solid solutions", "solution-descending", "Liquidus and solidus fall continuously from A to B while one solid solution spans the full range.", cue = "Both lens boundaries descend between the end members without an invariant."),
    RuleConcept("partial-eutectic", "Partial miscibility with eutectic", "Partial solid miscibility", "partial-eutectic", "Two terminal solid solutions have finite solubility and meet through a eutectic reaction.", reaction("eutectic"), cue = "Solvi descend from the eutectic endpoints toward both composition edges."),
    RuleConcept("partial-peritectic", "Partial miscibility with peritectic", "Partial solid miscibility", "partial-peritectic", "Two terminal solid solutions are connected by an incongruent peritectic reaction.", reaction("peritectic"), cue = "One terminal solution narrows into the product side of an offset invariant."),
    RuleConcept("partial-eutectoid", "Partial miscibility with eutectoid", "Partial solid miscibility", "partial-eutectoid", "A high-temperature solid decomposes into two terminal solid solutions below the solidus.", reaction("eutectoid"), cue = "A solid-state parent field terminates at an invariant between two terminal solvi."),
    RuleConcept("partial-peritectoid", "Partial miscibility with peritectoid", "Partial solid miscibility", "partial-peritectoid", "An A-rich solid and the high-temperature B-rich solid react to form a low-temperature B-rich solid solution below the solidus.", "α + β ⇌ β′", cue = "The β′ product remains attached to the B edge below a three-composition solid-state invariant."),
    RuleConcept("partial-congruent-compound", "Partial miscibility with congruently melting intermediate compound", "Partial solid miscibility", "partial-compound-congruent", "A finite-width intermediate solid solution melts congruently inside its own primary field.", cue = "A hatched intermediate field reaches a liquidus maximum and is separated from terminal solutions by eutectics."),
    RuleConcept("partial-incongruent-compound", "Partial miscibility with incongruently melting intermediate compound", "Partial solid miscibility", "partial-compound-incongruent", "A finite-width intermediate solid solution forms or decomposes through a peritectic.", reaction("peritectic"), cue = "The intermediate solution field terminates on an offset invariant rather than a liquidus maximum."),
    RuleConcept("partial-inverse-peritectic-compound", "Partial solutions with inverse peritectic", "Partial solid miscibility", "partial-compound-inverse-peritectic", "A finite-width intermediate solid solution decomposes on cooling into a neighbouring solid solution and liquid.", reaction("metatectic"), cue = "The intermediate field ends at a catatectic horizontal and liquid reappears below the invariant."),
    RuleConcept("partial-eutectoid-compound", "Partial solutions with eutectoid intermediate phase", "Partial solid miscibility", "partial-compound-eutectoid", "A high-temperature intermediate solid solution decomposes into two neighbouring solids.", reaction("eutectoid"), cue = "The finite-width parent field closes onto a solid-state eutectoid horizontal."),
    RuleConcept("partial-peritectoid-compound", "Partial miscibility with peritectoid reaction of intermediate compound", "Partial solid miscibility", "partial-compound-peritectoid", "An intermediate solid-solution field is created by a central peritectoid; the terminal high-temperature solids each undergo a eutectoid reaction beneath an upper liquid eutectic.", reaction("peritectoid"), cue = "One liquid eutectic feeds a central peritectoid, with a separate lower eutectoid joining each terminal solution to the intermediate field."),
    RuleConcept("liquid-immiscibility-monotectic", "Liquid immiscibility with monotectic", "Liquid immiscibility", "liquid-monotectic", "A two-liquid dome terminates at a monotectic where one liquid becomes another liquid plus solid on cooling.", reaction("monotectic"), cue = "The 2L dome stands on a horizontal that also joins a solid field."),
    RuleConcept("liquid-immiscibility-syntectic", "Liquid immiscibility with syntectic", "Liquid immiscibility", "liquid-syntectic", "Two liquids react to form a solid at the base of their miscibility gap.", reaction("syntectic"), cue = "The 2L dome closes onto a compound or intermediate solid field."),
    RuleConcept("liquid-decreasing-solubility", "Liquid immiscibility with lower critical temperature", "Liquid immiscibility", "liquid-lcst", "Two liquids become less mutually soluble on heating and merge into one liquid on cooling below a lower critical solution temperature.", cue = "An inverted binodal opens toward higher temperature, with 2L above its minimum."),
    RuleConcept("liquid-closed-solubility", "Closed liquid miscibility loop", "Liquid immiscibility", "liquid-closed-loop", "A two-liquid field exists only between lower and upper critical solution temperatures.", cue = "A closed 2L loop has a critical point at both its top and bottom."),
)

/**
 * The visual review order from MATS2008 Notes.pdf pages 6-12.
 * Keep this as one uninterrupted sequence: it is intentionally not grouped by
 * reaction type or by the app's broader concept taxonomy.
 */
val REFERENCE_NOTE_DIAGRAM_IDS = listOf(
    "simple-eutectic",
    "subsolidus-polymorphism",
    "supersolidus-polymorphism",
    "congruent-compound",
    "incongruent-compound",
    "upper-stability-limit",
    "lower-stability-limit",
    "bounded-stability",
    "compound-subsolidus-polymorphism",
    "compound-supersolidus-polymorphism",
    "monotectic-disused",
    "complete-solid-solution",
    "maximum-melting",
    "minimum-melting",
    "solid-miscibility-gap",
    "superlattice",
    "partial-eutectic",
    "partial-peritectic",
    "partial-eutectoid",
    "partial-peritectoid",
    "partial-congruent-compound",
    "partial-incongruent-compound",
    "partial-peritectoid-compound",
    "secondary-solution",
    "liquid-immiscibility-monotectic",
    "liquid-immiscibility-syntectic",
    "metastable-immiscibility",
    "liquid-spinodal",
)

// The review catalogue is deliberately limited to the 28 diagrams reproduced
// from the reference notes. The remaining concepts still support rule details
// and classification tests, but they are not additional review tiles.
val RULE_CATALOGUE_ORDER = REFERENCE_NOTE_DIAGRAM_IDS

val INVARIANT_RULE_GROUPS = listOf(
    RuleGroup(
        "Three-phase decomposition invariants",
        "At one temperature, one phase is consumed and two phases form on cooling (P₁ → P₂ + P₃).",
        listOf("eutectic-point", "eutectoid-point", "monotectic-point", "monotectoid-point", "metatectic-point"),
    ),
    RuleGroup(
        "Three-phase combination invariants",
        "At one temperature, two phases react to form one phase on cooling (P₁ + P₂ → P₃).",
        listOf("peritectic-point", "peritectoid-point", "syntectic-point"),
    ),
    RuleGroup(
        "Critical points and spinodal boundaries",
        "Binodals describe equilibrium coexistence; spinodals mark loss of local stability. Neither is a three-phase invariant.",
        listOf("consolute-point", "liquid-spinodal", "solid-spinodal"),
    ),
    RuleGroup(
        "Crystallographic transformations",
        "Crystal structure or ordering changes on heating or cooling.",
        listOf("subsolidus-polymorphism", "supersolidus-polymorphism", "superlattice"),
    ),
    RuleGroup(
        "State transformations",
        "Melting, boiling and sublimation change the physical state of a phase.",
        listOf("congruent-melting", "boiling-point", "sublimation-point"),
    ),
    RuleGroup(
        "Triple point (T-P diagrams)",
        "Solid, liquid and gas coexist at one pressure-temperature condition.",
        listOf("triple-point"),
    ),
)

val DIAGRAM_FAMILY_GROUPS = listOf(
    RuleGroup(
        "Simple eutectic family",
        "Add polymorphism, intermediate compounds and stability limits to the simple eutectic backbone.",
        listOf(
            "simple-eutectic", "subsolidus-polymorphism", "supersolidus-polymorphism",
            "congruent-compound", "incongruent-compound", "inverse-peritectic-compound", "upper-stability-limit",
            "lower-stability-limit", "bounded-stability", "compound-subsolidus-polymorphism",
            "compound-supersolidus-polymorphism", "monotectic-disused", "degenerate-eutectic",
        ),
    ),
    RuleGroup(
        "Complete primary solid solutions",
        "One primary solid solution spans the whole composition range.",
        listOf(
            "complete-solid-solution", "continuous-ascending", "continuous-descending",
            "maximum-melting", "minimum-melting", "solid-miscibility-gap", "superlattice",
        ),
    ),
    RuleGroup(
        "Partial solid miscibility",
        "Terminal or intermediate solid solutions have finite composition ranges.",
        listOf(
            "partial-miscibility", "partial-eutectic", "partial-peritectic",
            "partial-eutectoid", "partial-peritectoid", "partial-congruent-compound",
            "partial-incongruent-compound", "partial-inverse-peritectic-compound",
            "partial-eutectoid-compound", "partial-peritectoid-compound", "secondary-solution",
        ),
    ),
    RuleGroup(
        "Liquid immiscibility",
        "Upper-critical, lower-critical and closed-loop binodals describe the possible two-liquid topologies.",
        listOf(
            "liquid-immiscibility", "liquid-immiscibility-monotectic",
            "liquid-immiscibility-syntectic", "metastable-immiscibility", "liquid-spinodal",
            "liquid-decreasing-solubility", "liquid-closed-solubility",
        ),
    ),
)

fun ruleGroupTitle(conceptId: String): String {
    val noteIndex = REFERENCE_NOTE_DIAGRAM_IDS.indexOf(conceptId)
    if (noteIndex >= 0) return "Reference notes · diagram ${noteIndex + 1} of ${REFERENCE_NOTE_DIAGRAM_IDS.size}"
    return (INVARIANT_RULE_GROUPS + DIAGRAM_FAMILY_GROUPS)
        .firstOrNull { conceptId in it.conceptIds }
        ?.title
        ?: "Reference concept"
}

data class FoundationRule(val title: String, val summary: String, val points: List<String>)

val BINARY_FOUNDATION_RULES = listOf(
    FoundationRule("Melting behaviour", "At sufficiently high temperature most complete binary diagrams reach one homogeneous liquid field; liquid-immiscibility systems can retain a 2L region over part of the plotted range.", listOf("A solid-only top edge is valid only in an explicitly cropped subsolidus section.", "A congruently melting phase reaches a liquidus extremum at the same composition.", "An incongruently melting phase terminates at a peritectic or inverse-peritectic reaction rather than melting directly to equal-composition liquid.")),
    FoundationRule("Binary lever rule", "Phase fractions are read from inverse tie-line segment lengths about the bulk composition.", listOf("Draw one tie-line between the two equilibrium compositions.", "The fraction of either phase is proportional to the length of the segment on the opposite side of the bulk composition.")),
    FoundationRule("Diagram classification", "Binary diagrams are organised by simple eutectic, solid-solution and liquid-immiscibility families.", listOf("Look for polymorphism, intermediate phases, miscibility limits, melting extrema and stability limits within those families.", "First distinguish invariant reactions from critical, binodal, spinodal and ordering boundaries.")),
)

val TERNARY_FOUNDATION_RULES = listOf(
    FoundationRule("Compatibility triangles", "Inside a subsolidus compatibility triangle, the stable phases are the phases at its three corners.", listOf("Each compatibility triangle has an invariant point where its three primary crystallisation fields meet.", "A eutectic lies inside its parent triangle; a peritectic lies outside it and changes which triangles share an edge.")),
    FoundationRule("Ternary lever rule", "Three-phase fractions are read from the position of the bulk composition inside its compatibility triangle.", listOf("Draw through the composition from each triangle corner to its opposite side.", "For an equilateral triangle, parallel 100% divisions can be read directly.")),
    FoundationRule("Isothermal sections", "An isothermal section contains single-phase regions, two-phase wedges and three-phase triangles.", listOf("First outline liquid homogeneity regions, then construct solid–liquid equilibria, then retain compatible solid–solid tie-lines.", "When liquid envelops a complete primary field, that solid and any impossible tie-lines disappear.")),
    FoundationRule("Crystallisation paths", "On cooling, the liquid composition moves downhill across a primary field and then along boundary lines.", listOf("The first solid is named by the starting primary crystallisation field.", "At a matching invariant point, three solids precipitate together and the path stops; otherwise resorption continues toward the matching invariant.")),
)

val FOUNDATION_RULES = BINARY_FOUNDATION_RULES + TERNARY_FOUNDATION_RULES

val PROCESSING_RULES = listOf(
    "Solid-state sintering" to "Diffusion densifies particles at high temperature without a liquid.",
    "Liquid-phase sintering" to "A small liquid fraction improves rearrangement, solution–precipitation and bonding; it may remain glassy or recrystallise.",
    "Casting" to "A metal or alloy is poured while liquid and solidifies in a mould; many casting alloys freeze through a liquid-plus-solid interval rather than congruently.",
    "Czochralski growth" to "A seed is rotated and withdrawn from a controlled melt to grow one oriented crystal; segregation must be managed when solid and liquid compositions differ.",
    "Flux growth" to "A target crystal precipitates from a compatible liquid flux; slower cooling generally produces larger crystals.",
)

// The original schematics are transcribed from src/ui/ConceptDiagram.tsx; the
// expanded family variants follow the reference-note drawings on pages 6-12.
// Both use the same convention:
// ink strokes draw the skeleton, the accent stroke marks the feature the card
// teaches, dashed is reserved for metastable features, hatching marks
// solid-solution regions, and an open circle marks the reaction point while a
// filled one marks a critical or consolute point. The path data is kept as the
// source's SVG strings so each schematic can be diffed against it directly.
private enum class MarkStyle { Ink, Axes, Accent, AccentDashed, Hatch }

private sealed interface ConceptMark
private data class MarkPath(val d: String, val style: MarkStyle = MarkStyle.Ink) : ConceptMark
private data class MarkCircle(val x: Float, val y: Float, val radius: Float = 3f, val filled: Boolean = false) : ConceptMark
private data class MarkText(val x: Float, val y: Float, val value: String, val small: Boolean = false) : ConceptMark

private const val CONCEPT_FRAME = "M16 8V96H144V8"
private val CONCEPT_VIEWBOX = Size(160f, 110f)

private val CONCEPT_DIAGRAMS: Map<String, List<ConceptMark>> = mapOf(
    "eutectic" to listOf(
        MarkPath("M16 26Q52 32 76 58M144 30Q104 34 76 58"),
        MarkPath("M16 58H144", MarkStyle.Accent),
        MarkCircle(76f, 58f),
        MarkText(76f, 20f, "L"),
    ),
    "degenerate-eutectic" to listOf(
        MarkPath("M16 34Q24 40 32 58M144 24Q84 30 32 58"),
        MarkPath("M16 58H144", MarkStyle.Accent),
        MarkCircle(32f, 58f),
        MarkText(82f, 18f, "L"),
    ),
    "monotectic-disused" to listOf(
        MarkPath("M16 58Q58 34 144 18", MarkStyle.Accent),
        MarkPath("M16 58H144"),
        MarkText(82f, 18f, "L"),
    ),
    "peritectic" to listOf(
        MarkPath("M16 58Q38 50 58 44Q102 26 144 12"),
        MarkPath("M144 12Q128 28 118 44"),
        MarkPath("M58 44H118", MarkStyle.Accent),
        MarkPath("M58 44Q52 68 50 96M118 44Q124 68 126 96"),
        MarkCircle(58f, 44f),
        MarkText(34f, 24f, "L"), MarkText(122f, 34f, "β"),
    ),
    "eutectoid" to listOf(
        MarkPath("M16 22Q48 34 78 62M144 26Q108 36 78 62"),
        MarkPath("M48 62H108", MarkStyle.Accent),
        MarkPath("M48 62Q42 78 38 96M108 62Q116 78 120 96"),
        MarkPath("M66 34L90 34M70 46L86 46", MarkStyle.Hatch),
        MarkCircle(78f, 62f),
        MarkText(78f, 20f, "γ"), MarkText(30f, 90f, "α"), MarkText(124f, 90f, "β"),
    ),
    "peritectoid" to listOf(
        MarkPath("M16 24Q42 34 58 56M144 28Q126 38 118 56"),
        MarkPath("M58 56H118", MarkStyle.Accent),
        MarkPath("M76 56Q68 78 64 96M96 56Q104 78 108 96"),
        MarkPath("M76 70L96 62M72 82L102 70", MarkStyle.Hatch),
        MarkCircle(86f, 56f),
        MarkText(34f, 26f, "α"), MarkText(118f, 30f, "β"), MarkText(77f, 86f, "γ"),
    ),
    "monotectic" to listOf(
        MarkPath("M16 26Q28 32 40 46Q50 58 56 70"),
        MarkPath("M64 46Q70 22 86 20Q104 22 110 46"),
        MarkPath("M40 46H110", MarkStyle.Accent),
        MarkPath("M110 46Q126 36 144 24"),
        MarkPath("M16 70H144"),
        MarkCircle(110f, 46f),
        MarkCircle(86f, 20f, filled = true),
        MarkText(87f, 38f, "2L"), MarkText(128f, 14f, "L"),
    ),
    "monotectoid" to listOf(
        MarkPath("M16 22Q48 34 78 62M144 26Q108 36 78 62"),
        MarkPath("M48 62H108", MarkStyle.Accent),
        MarkPath("M48 62Q42 78 38 96M108 62Q116 78 120 96"),
        MarkPath("M66 34L90 34M70 46L86 46", MarkStyle.Hatch),
        MarkCircle(78f, 62f),
        MarkText(78f, 20f, "α₁"), MarkText(30f, 90f, "α₂"), MarkText(124f, 90f, "β"),
    ),
    // Catatectic: the invariant sits below the boundary junction and liquid
    // survives beneath it, which is what separates this from a eutectoid.
    "metatectic" to listOf(
        MarkPath("M16 22Q48 30 76 62M144 26Q108 34 76 62"),
        MarkPath("M46 62Q40 78 36 96M118 62Q112 78 108 96"),
        MarkPath("M46 62H118", MarkStyle.Accent),
        MarkCircle(76f, 62f),
        MarkText(76f, 42f, "β"), MarkText(34f, 88f, "α"), MarkText(112f, 88f, "L"),
    ),
    "syntectic" to listOf(
        MarkPath("M56 44Q62 16 80 14Q98 16 104 44"),
        MarkPath("M56 44H104", MarkStyle.Accent),
        MarkPath("M80 44V96"),
        MarkPath("M16 32Q36 40 48 58Q52 50 56 44M16 58H80"),
        MarkPath("M104 44Q112 52 118 62Q132 46 144 34M80 62H144"),
        MarkCircle(80f, 44f),
        MarkText(80f, 34f, "2L"), MarkText(128f, 16f, "L"),
    ),
    // Metastable immiscibility: the hidden dome is dashed and parenthesised,
    // exactly as the reference notes draw it.
    "spinodal" to listOf(
        // Continue the stable liquidus from the A-side eutectic into the
        // left end of the 2L binodal; it is one connected boundary.
        MarkPath("M16 26Q30 38 48 64Q54 52 60 44"),
        MarkPath("M60 44Q66 20 80 18Q94 20 100 44"),
        MarkPath("M60 44H144M100 44Q122 32 144 22"),
        MarkPath("M16 64H144"),
        // The hidden gap is a dashed dome with an explicit apex slightly
        // above the stable eutectic, matching the reference note.
        MarkPath("M56 96Q62 58 80 58Q98 58 104 96", MarkStyle.AccentDashed),
        MarkText(80f, 12f, "L"), MarkText(80f, 36f, "2L"), MarkText(80f, 86f, "(2L)"),
    ),
    "spinodal-liquid" to listOf(
        MarkPath("M16 26Q30 36 48 62Q54 52 60 46"),
        MarkPath("M60 46Q64 16 82 16Q100 16 106 46"),
        MarkPath("M60 46H144M106 46Q124 36 144 24"),
        MarkPath("M16 62H144"),
        MarkPath("M66 46Q70 16 82 16Q94 16 100 46", MarkStyle.Accent),
        // Only the consolute point is marked: the card teaches the nested
        // spinodal/binodal relationship, not the secondary invariants.
        MarkCircle(82f, 16f, filled = true),
        MarkText(83f, 40f, "2L"), MarkText(128f, 14f, "L"),
    ),
    "spinodal-solid" to listOf(
        MarkPath("M16 50Q84 30 144 12"),
        MarkPath("M16 50Q96 46 144 12"),
        MarkPath("M16 64L144 32", MarkStyle.Hatch),
        MarkPath("M52 96Q60 56 78 56Q96 56 104 96"),
        MarkPath("M60 96Q66 56 78 56Q90 56 96 96", MarkStyle.Accent),
        MarkCircle(78f, 56f, filled = true),
        MarkText(52f, 22f, "L"), MarkText(78f, 88f, "2S"),
    ),
    "polymorph" to listOf(
        MarkPath("M16 24Q52 30 76 54M144 28Q104 32 76 54"),
        MarkPath("M16 54H144"),
        MarkPath("M16 74H144", MarkStyle.Accent),
        MarkCircle(76f, 54f),
        MarkText(76f, 16f, "L"), MarkText(25f, 70f, "β"), MarkText(25f, 86f, "α"),
    ),
    "polymorph-super" to listOf(
        MarkPath("M16 34Q28 36 40 42Q58 48 72 60M144 36Q102 40 72 60"),
        MarkPath("M16 60H144"),
        MarkPath("M16 42H40", MarkStyle.Accent),
        MarkCircle(72f, 60f),
        MarkText(76f, 20f, "L"), MarkText(24f, 38f, "β"), MarkText(24f, 50f, "α"),
    ),
    "compound" to listOf(
        MarkPath("M16 30Q34 36 46 56Q60 34 78 30Q92 36 102 64Q124 40 144 26"),
        MarkPath("M78 30V96", MarkStyle.Accent),
        MarkPath("M16 56H78M78 64H144"),
        MarkCircle(78f, 30f),
        MarkText(126f, 14f, "L"),
    ),
    "compound-incongruent" to listOf(
        MarkPath("M16 22Q28 30 40 60Q52 48 64 40Q104 24 144 16"),
        // The note's peritectic ties liquid at x=64 to the B terminal phase,
        // crossing the compound composition at x=96. It must therefore reach
        // the B composition edge rather than hanging inside the diagram.
        MarkPath("M64 40H144", MarkStyle.Accent),
        MarkPath("M96 40V96"),
        MarkPath("M16 60H96"),
        MarkCircle(64f, 40f),
        MarkText(116f, 10f, "L"),
    ),
    "compound-inverse-peritectic" to listOf(
        MarkPath("M16 28Q34 36 48 52Q66 40 82 34Q102 38 120 52Q134 38 144 28"),
        MarkPath("M82 34V52"),
        MarkPath("M48 52H120", MarkStyle.Accent),
        MarkPath("M48 52Q42 72 36 96M82 52Q96 68 110 96"),
        MarkPath("M16 58H82M110 60H144"),
        MarkCircle(82f, 52f),
        MarkText(124f, 16f, "L"), MarkText(76f, 30f, "γ"), MarkText(96f, 84f, "L"),
    ),
    "stability" to listOf(
        MarkPath("M16 24Q52 30 80 50Q108 30 144 24"),
        MarkPath("M16 50H144"),
        MarkPath("M16 68H144M16 84H144", MarkStyle.Accent),
        MarkPath("M80 68V84"),
        MarkText(80f, 16f, "L"),
    ),
    "stability-upper" to listOf(
        MarkPath("M16 24Q48 30 78 52Q108 30 144 24"),
        MarkPath("M16 52H144"),
        MarkPath("M16 70H144", MarkStyle.Accent),
        MarkPath("M80 70V96", MarkStyle.Accent),
        MarkText(80f, 16f, "L"), MarkText(87f, 88f, "γ"),
    ),
    "stability-lower" to listOf(
        MarkPath("M16 24Q44 32 58 54Q78 34 92 30Q112 36 122 62Q134 38 144 28"),
        MarkPath("M16 54H92M92 62H144"),
        MarkPath("M16 82H144", MarkStyle.Accent),
        MarkPath("M92 30V82", MarkStyle.Accent),
        MarkText(80f, 16f, "L"), MarkText(99f, 72f, "γ"),
    ),
    "stability-bounded" to listOf(
        MarkPath("M16 24Q52 30 80 52Q108 30 144 24"),
        MarkPath("M16 52H144"),
        MarkPath("M16 68H144M16 86H144", MarkStyle.Accent),
        MarkPath("M80 68V86", MarkStyle.Accent),
        MarkText(80f, 16f, "L"), MarkText(87f, 80f, "γ"),
    ),
    "compound-polymorph-sub" to listOf(
        MarkPath("M16 30Q34 36 46 56Q60 34 78 30Q92 36 102 64Q124 40 144 26"),
        MarkPath("M78 30V96"),
        MarkPath("M16 56H78M78 64H144"),
        MarkPath("M16 82H144", MarkStyle.Accent),
        MarkText(126f, 14f, "L"), MarkText(70f, 78f, "β"), MarkText(70f, 92f, "α"),
    ),
    "compound-polymorph-super" to listOf(
        MarkPath("M16 30Q34 36 46 56Q54 46 64 42Q74 38 78 30Q86 34 92 42Q98 50 102 64Q124 40 144 26"),
        MarkPath("M78 30V96"),
        MarkPath("M16 56H78M78 64H144"),
        MarkPath("M64 42H92", MarkStyle.Accent),
        MarkText(126f, 14f, "L"), MarkText(70f, 39f, "β"), MarkText(70f, 53f, "α"),
    ),
    "solution" to listOf(
        MarkPath("M16 56Q84 30 144 14"),
        MarkPath("M16 56Q96 50 144 14"),
        MarkPath("M16 68L144 34M16 82L144 52M16 96L144 70", MarkStyle.Hatch),
        MarkText(56f, 24f, "L"),
    ),
    "solution-ascending" to listOf(
        MarkPath("M16 62Q76 34 144 18"),
        MarkPath("M16 62Q82 52 144 18"),
        MarkPath("M16 74L144 38M16 88L144 56", MarkStyle.Hatch),
        MarkText(54f, 28f, "L"),
    ),
    "solution-descending" to listOf(
        MarkPath("M16 18Q80 34 144 62"),
        MarkPath("M16 18Q78 52 144 62"),
        MarkPath("M16 40L144 74M16 58L144 90", MarkStyle.Hatch),
        MarkText(104f, 28f, "L"),
    ),
    "solution-maximum" to listOf(
        MarkPath("M16 48Q72 14 102 14Q126 16 144 24"),
        MarkPath("M16 48Q84 30 102 16Q124 20 144 24"),
        MarkPath("M16 62L144 38M16 78L144 56", MarkStyle.Hatch),
        MarkCircle(102f, 14f, filled = true),
        MarkText(36f, 16f, "L"),
    ),
    "solution-minimum" to listOf(
        MarkPath("M16 40Q60 62 84 64Q118 60 144 22"),
        MarkPath("M16 40Q64 52 84 62Q116 50 144 22"),
        MarkPath("M16 76L144 60M16 90L144 76", MarkStyle.Hatch),
        MarkCircle(84f, 64f, filled = true),
        MarkText(80f, 16f, "L"),
    ),
    "miscibility-gap" to listOf(
        MarkPath("M16 50Q84 30 144 12"),
        MarkPath("M16 50Q96 46 144 12"),
        MarkPath(
            "M16 62L144 30M16 72L60 61M98 58L144 46M16 82L54 72M104 68L144 58" +
                "M16 92L50 82M108 78L144 68M22 96L48 88M110 88L140 80",
            MarkStyle.Hatch,
        ),
        MarkPath("M52 96Q60 58 78 56Q96 58 104 96", MarkStyle.Accent),
        MarkCircle(78f, 56f, filled = true),
        MarkText(78f, 84f, "2S"), MarkText(52f, 22f, "L"),
    ),
    "superlattice-ordering" to listOf(
        MarkPath("M16 50Q84 30 144 12"),
        MarkPath("M16 50Q96 46 144 12"),
        MarkPath(
            "M16 62L144 30M16 72L60 61M98 58L144 46M16 82L54 72M104 68L144 58" +
                "M16 92L50 82M108 78L144 68M22 96L48 88M110 88L140 80",
            MarkStyle.Hatch,
        ),
        MarkPath("M52 96Q60 58 78 56Q96 58 104 96", MarkStyle.Accent),
        MarkPath("M60 96Q66 64 78 60Q90 64 96 96"),
        MarkPath("M64 92L86 72M68 96L92 78M78 96L96 84", MarkStyle.Hatch),
        MarkCircle(78f, 56f, filled = true),
        MarkText(78f, 84f, "α′"), MarkText(116f, 84f, "α"), MarkText(52f, 22f, "L"),
    ),
    "partial-solvus" to listOf(
        MarkPath("M42 24Q34 56 26 96M118 24Q128 58 136 96", MarkStyle.Accent),
        MarkText(27f, 52f, "α"), MarkText(128f, 52f, "β"),
        MarkText(58f, 70f, "α + β"),
    ),
    // Terminal solid solutions: liquidus and solidus both descend from each
    // melting point, and the solvus falls from the invariant to the base.
    "partial" to listOf(
        MarkPath("M16 26Q50 32 74 54M144 30Q106 34 74 54"),
        MarkPath("M16 26Q24 40 34 54M144 30Q128 42 118 54"),
        MarkPath("M34 54H118", MarkStyle.Accent),
        MarkPath("M34 54Q28 72 24 96M118 54Q128 74 132 96"),
        MarkPath("M18 70L30 62M18 84L28 76M138 68L126 60M140 82L130 74", MarkStyle.Hatch),
        MarkCircle(74f, 54f),
        MarkText(76f, 18f, "L"),
    ),
    "partial-eutectic" to listOf(
        MarkPath("M16 26Q50 32 74 54M144 30Q106 34 74 54"),
        MarkPath("M16 26Q24 40 34 54M144 30Q128 42 118 54"),
        MarkPath("M34 54H118", MarkStyle.Accent),
        MarkPath("M34 54Q28 72 24 96M118 54Q128 74 132 96"),
        MarkPath(
            "M17 38L22 34M17 48L29 40M17 62L32 54M17 76L29 68M17 90L26 82" +
                "M143 40L138 36M143 50L131 42M143 64L120 56M143 78L127 68M143 92L131 82",
            MarkStyle.Hatch,
        ),
        MarkCircle(74f, 54f), MarkText(76f, 18f, "L"),
    ),
    "partial-peritectic" to listOf(
        MarkPath("M16 78Q38 58 62 48Q104 28 144 18"),
        MarkPath("M16 78Q44 70 82 48M144 18Q132 34 122 48"),
        MarkPath("M62 48H122", MarkStyle.Accent),
        MarkPath("M82 48Q60 72 46 96M122 48Q130 72 136 96"),
        MarkPath(
            "M18 76L46 60M18 86L58 62M18 94L70 56M32 96L78 50" +
                "M142 34L136 30M142 48L130 40M142 62L124 54M142 78L128 68M142 92L132 82",
            MarkStyle.Hatch,
        ),
        MarkCircle(62f, 48f), MarkText(78f, 16f, "L"),
    ),
    "partial-eutectoid" to listOf(
        MarkPath("M16 18Q66 28 112 50Q130 38 144 28"),
        MarkPath("M16 18Q48 34 80 50M144 28Q136 40 128 50"),
        MarkPath("M80 50H128"),
        // The high-temperature parent solution remains connected to the
        // A-rich edge; these two boundaries meet at its eutectoid composition.
        MarkPath("M16 54Q44 64 72 78"),
        MarkPath("M80 50Q76 64 72 78"),
        MarkPath("M50 78H128", MarkStyle.Accent),
        MarkPath("M16 54Q34 68 50 78Q34 88 24 96"),
        MarkPath("M128 50Q126 64 128 78Q134 88 138 96"),
        MarkPath(
            "M18 26L30 31M18 36L44 40M18 46L60 49M22 56L70 67M40 62L72 73" +
                "M18 64L31 59M18 76L41 67M18 88L48 76M20 95L35 86" +
                "M142 40L136 36M142 52L130 46M142 64L130 56M142 78L129 68M142 92L134 84",
            MarkStyle.Hatch,
        ),
        MarkCircle(72f, 78f), MarkText(104f, 16f, "L"),
    ),
    "partial-peritectoid" to listOf(
        MarkPath("M16 22Q50 30 78 50M144 24Q110 32 78 50"),
        MarkPath("M16 22Q24 38 34 50M144 24Q134 40 126 50"),
        MarkPath("M34 50H126"),
        // The upper eutectic produces the broad alpha + beta reactant field.
        // The source note collapses beta and beta-prime at the lower-right
        // junction; keep the two reactant compositions distinct instead.
        MarkPath("M34 50V72M126 50V72"),
        MarkPath("M34 72H126", MarkStyle.Accent),
        MarkPath("M34 72Q30 84 28 96"),
        // The high-temperature beta terminal field and low-temperature
        // beta-prime terminal field are separated by a finite beta+beta-prime
        // region that closes at the pure-B polymorphic point.
        MarkPath("M126 72Q136 80 144 90"),
        MarkPath("M112 72Q128 82 144 90"),
        // Physical peritectoid: alpha + beta -> beta-prime. The B-rich product
        // composition lies strictly inside the invariant; its other boundary
        // opens toward A while the phase itself stays attached to B.
        MarkPath("M112 72Q100 84 94 96"),
        MarkPath(
            "M17 34L21 31M17 46L26 40M17 58L32 50M17 70L32 62M17 82L30 74M17 94L27 86" +
                "M143 36L139 32M143 48L134 42M143 60L128 52M143 72L130 64M143 84L140 78" +
                "M110 78L116 75M105 86L124 80M99 94L136 87M112 95L142 90",
            MarkStyle.Hatch,
        ),
        MarkCircle(112f, 72f), MarkText(80f, 16f, "L"),
    ),
    "partial-compound-congruent" to listOf(
        MarkPath("M16 24Q30 32 40 52Q60 34 78 26Q96 40 108 62Q128 38 144 24"),
        MarkPath("M16 24Q24 40 30 52Q26 72 24 96M144 24Q134 42 126 62Q132 78 136 96"),
        MarkPath("M78 26Q68 38 64 52Q62 74 62 96M78 26Q88 42 92 62Q96 78 98 96", MarkStyle.Accent),
        MarkPath("M30 52H64M92 62H126"),
        MarkPath(
            "M17 36L24 32M17 48L29 40M17 64L28 56M17 80L26 70M17 92L25 84" +
                "M143 36L137 32M143 50L132 42M143 66L128 56M143 80L131 70M143 92L135 84" +
                "M66 60L90 52M64 72L94 62M64 84L96 72M64 94L98 82",
            MarkStyle.Hatch,
        ),
        MarkText(80f, 18f, "L"), MarkText(80f, 82f, "γ"),
    ),
    "partial-compound-incongruent" to listOf(
        // The note has three independent reactions. The A-side liquidus,
    // solidus and eutectoid wing are three different boundaries. Liquidus
    // and solidus close at the single melting point of pure A.
    MarkPath("M16 20Q54 26 96 40Q104 54 112 70Q130 42 144 24"),
        // A + liquid / A: this solidus terminates at the solid reactant
        // composition of the peritectic and does not pass through the
        // subsolidus eutectoid.
    MarkPath("M16 20Q44 30 72 40"),
        // A-side eutectoid: a complete eutectic-shaped V wholly beneath the
        // solidus, with its left wing meeting the A terminal at lower T.
        MarkPath("M16 48Q36 50 54 58Q62 48 72 40"),
        MarkPath("M16 48Q24 54 30 58Q26 76 24 96M144 24Q134 48 126 70Q132 84 136 96"),
        // Incongruent melting: the finite-width intermediate field tapers to
        // the product composition on the peritectic, not to a liquidus peak.
        MarkPath("M80 40Q70 50 64 58Q62 78 62 96", MarkStyle.Accent),
        MarkPath("M80 40Q94 54 104 70Q104 84 98 96", MarkStyle.Accent),
        MarkPath("M72 40H96M30 58H64M104 70H126"),
        MarkPath(
            "M17 34L24 30M17 48L29 40M17 64L28 56M17 80L26 70M17 92L25 84" +
                "M143 38L137 34M143 52L132 44M143 68L128 58M143 82L131 72M143 94L135 86" +
                "M66 62L96 50M64 74L100 60M64 86L102 72M66 96L100 82",
            MarkStyle.Hatch,
        ),
        MarkCircle(80f, 40f), MarkText(92f, 16f, "L"),
    ),
    "partial-compound-inverse-peritectic" to listOf(
        MarkPath("M16 24Q34 34 44 48Q62 38 84 30Q100 38 110 48Q130 36 144 26"),
        MarkPath("M16 24Q26 42 34 58M70 48Q74 34 84 30Q94 36 98 48M144 26Q134 44 126 62"),
        MarkPath("M44 48H110", MarkStyle.Accent),
        MarkPath("M44 48Q38 72 34 96M70 48Q66 72 64 96M84 30V48M98 48Q106 76 112 96M110 48Q120 72 126 96", MarkStyle.Accent),
        MarkPath("M72 66L102 56M68 82L108 68", MarkStyle.Hatch),
        MarkPath("M16 58H34M126 62H144"),
        MarkCircle(84f, 48f), MarkText(124f, 16f, "L"), MarkText(78f, 42f, "γ"),
        MarkText(92f, 88f, "L"),
    ),
    "partial-compound-eutectoid" to listOf(
        MarkPath("M16 22Q48 32 78 48M144 24Q112 34 78 48"),
        MarkPath("M16 22Q26 38 34 50M144 24Q134 40 126 50"),
        MarkPath("M34 50H126"),
        MarkPath("M64 50Q68 38 78 36Q90 38 96 50"),
        MarkPath("M58 72H104", MarkStyle.Accent),
        MarkPath("M64 50Q62 62 58 72M96 50Q100 62 104 72"),
        MarkPath("M80 50V72"),
        MarkPath("M58 72Q50 84 46 96M104 72Q114 84 120 96"),
        MarkPath("M66 54L96 46M62 64L102 52", MarkStyle.Hatch),
        MarkCircle(80f, 72f), MarkText(80f, 16f, "L"), MarkText(78f, 60f, "γ"),
    ),
    "partial-compound-peritectoid" to listOf(
        MarkPath("M16 20Q50 28 80 44M144 20Q110 28 80 44"),
        MarkPath("M16 20Q44 34 66 44M144 20Q112 34 92 44"),
        // Supporting eutectic: keep black. This card highlights only the
        // peritectoid reaction below it.
        MarkPath("M66 44H92"),
        // The trapezoid between the liquid eutectic and the peritectoid is one
        // two-solid reactant field. Do not split it with an invented boundary.
        MarkPath("M66 44Q64 50 64 56"),
        MarkPath("M92 44Q94 50 96 56"),
        // Each terminal eutectoid has a finite parent-phase wedge above its
        // reaction composition. These paired wings are phase-field boundaries;
        // neither reaction is represented by a single line rising upward.
        MarkPath("M16 54Q32 62 48 72"),
        MarkPath("M64 56Q54 64 48 72"),
        MarkPath("M96 56Q106 66 112 78"),
        MarkPath("M144 56Q128 66 112 78"),
        // The second branch from each terminal transition closes the outer
        // α+α′ and β+β′ two-phase wedges onto the eutectoid endpoints.
        MarkPath("M16 54Q24 64 30 72"),
        MarkPath("M144 56Q136 68 130 78"),
        MarkPath("M64 56H96", MarkStyle.Accent),
        // Supporting terminal eutectoids remain black.
        MarkPath("M30 72H62M98 78H130"),
        MarkPath("M80 56Q68 64 62 72Q60 84 60 96M80 56Q90 66 98 78Q100 88 100 96"),
        MarkPath("M30 72Q26 84 24 96M130 78Q134 88 136 96"),
        MarkPath(
            // Every endpoint lies inside one solid-solution region. In
            // particular, no hatch crosses either terminal eutectoid wedge.
            "M17 32L30 27M17 44L43 34M17 50L29 46M17 84L27 78M17 94L25 88" +
                "M143 32L130 27M143 44L117 34M143 50L131 46M143 84L132 78M143 94L135 88" +
                "M72 66L84 62M65 76L89 68M62 86L94 74M61 95L98 82",
            MarkStyle.Hatch,
        ),
        // Mark only the reaction this teaching diagram is about.
        MarkCircle(80f, 56f),
        MarkText(72f, 53f, "α+β", small = true),
        MarkText(76f, 84f, "γ", small = true),
    ),
    "secondary" to listOf(
        // Reference note p.11: the secondary solution melts incongruently on
        // its A side. The peritectic product (gamma at x=66) lies strictly
        // between the alpha reactant (x=36) and liquid (x=78); do not collapse
        // the gamma corner onto the liquidus.
        MarkPath("M16 18Q44 24 78 42Q96 46 112 58Q128 48 144 54"),
        MarkPath("M16 18Q30 32 36 42Q34 64 30 78Q26 88 24 96"),
        MarkPath("M144 54Q134 56 126 58Q126 68 126 78Q132 88 136 96"),
        MarkPath("M36 42H78M96 58H126M30 78H126"),
        MarkPath("M66 42Q82 48 96 58L80 78L66 42", MarkStyle.Accent),
        MarkPath(
            "M17 30L22 27M17 42L30 36M17 56L31 48M17 70L29 62M17 84L26 76M17 94L23 88" +
                "M143 60L136 56M143 72L130 64M143 84L130 76M143 94L135 86" +
                "M70 48L76 50M72 54L86 58M74 61L88 65M77 69L84 71",
            MarkStyle.Hatch,
        ),
    ),
    "liquid-binodal" to listOf(
        MarkPath("M44 84Q52 30 80 22Q108 30 116 84", MarkStyle.Accent),
        MarkCircle(80f, 22f, filled = true),
        MarkText(80f, 60f, "2L"), MarkText(126f, 28f, "L"),
    ),
    "liquid-immiscible" to listOf(
        MarkPath("M16 26Q34 34 56 70"),
        MarkPath("M64 46Q70 22 86 20Q104 22 110 46", MarkStyle.Accent),
        MarkPath("M40 46H110M110 46Q126 36 144 24"),
        MarkPath("M16 70H144"),
        MarkCircle(86f, 20f, filled = true),
        MarkText(87f, 38f, "2L"), MarkText(128f, 14f, "L"),
    ),
    "liquid-monotectic" to listOf(
        MarkPath("M16 28Q28 34 38 46Q46 58 52 68Q56 56 62 46"),
        MarkPath("M62 46Q68 18 84 18Q102 18 108 46", MarkStyle.Accent),
        MarkPath("M62 46H144M108 46Q126 34 144 22"),
        MarkPath("M16 68H144"),
        MarkCircle(108f, 46f), MarkCircle(84f, 18f, filled = true),
        MarkText(84f, 40f, "2L"), MarkText(126f, 14f, "L"),
    ),
    "liquid-syntectic" to listOf(
        // Reference note p.12: the syntectic compound divides two terminal
        // eutectic subsystems.  Each liquidus therefore runs through its own
        // eutectic minimum and joins the corresponding side of the 2L dome.
        MarkPath("M16 26Q32 38 48 64Q52 54 58 46"),
        MarkPath("M58 46Q64 18 80 18Q98 18 104 46", MarkStyle.Accent),
        MarkPath("M104 46Q110 58 116 72Q128 42 144 24"),
        MarkPath("M58 46H104", MarkStyle.Accent),
        MarkPath("M80 46V96", MarkStyle.Accent),
        MarkPath("M16 64H80M80 72H144"),
        // Keep the syntectic marker; the terminal eutectics remain visible in
        // the skeleton but are not separately circled on this teaching card.
        MarkCircle(80f, 46f),
        MarkCircle(80f, 18f, filled = true),
        MarkText(80f, 40f, "2L"), MarkText(126f, 14f, "L"),
    ),
    "liquid-lcst" to listOf(
        MarkPath("M42 28Q54 72 80 78Q106 72 118 28", MarkStyle.Accent),
        MarkCircle(80f, 78f, filled = true),
        MarkText(80f, 48f, "2L"), MarkText(126f, 84f, "L"),
    ),
    "liquid-closed-loop" to listOf(
        MarkPath("M80 20Q112 28 116 56Q108 84 80 90Q52 84 44 56Q48 28 80 20Z", MarkStyle.Accent),
        MarkCircle(80f, 20f, filled = true),
        MarkCircle(80f, 90f, filled = true),
        MarkText(80f, 58f, "2L"), MarkText(126f, 26f, "L"),
    ),
    "boiling" to listOf(
        MarkPath("M28 86Q66 66 92 48Q116 32 136 18", MarkStyle.Accent),
        MarkText(46f, 48f, "L"), MarkText(112f, 72f, "G"),
    ),
    "sublimation" to listOf(
        MarkPath("M24 86Q54 72 78 58Q98 48 118 34", MarkStyle.Accent),
        MarkText(42f, 48f, "S"), MarkText(102f, 76f, "G"),
    ),
    "state-change" to listOf(
        MarkPath("M24 84Q60 60 84 52Q112 44 136 20"),
        MarkPath("M84 52H136", MarkStyle.Accent),
        MarkCircle(84f, 52f),
        MarkText(38f, 78f, "S"), MarkText(102f, 42f, "L/G"),
    ),
    "triple" to listOf(
        MarkPath("M80 55L31 84M80 55L74 14M80 55L134 24"),
        MarkCircle(80f, 55f, radius = 4f, filled = true),
        MarkText(38f, 72f, "S"), MarkText(86f, 28f, "L"), MarkText(120f, 46f, "G"),
    ),
)

internal fun conceptDiagramSkeletonPathData(kind: String): List<String> =
    CONCEPT_DIAGRAMS.getValue(kind)
        .filterIsInstance<MarkPath>()
        .filter { it.style != MarkStyle.Hatch }
        .map { it.d }

internal fun conceptDiagramDashedPathData(kind: String): List<String> =
    CONCEPT_DIAGRAMS.getValue(kind)
        .filterIsInstance<MarkPath>()
        .filter { it.style == MarkStyle.AccentDashed }
        .map { it.d }

internal fun conceptDiagramOpenCirclePoints(kind: String): List<Pair<Float, Float>> =
    CONCEPT_DIAGRAMS.getValue(kind)
        .filterIsInstance<MarkCircle>()
        .filterNot { it.filled }
        .map { it.x to it.y }

internal data class ConceptReactionGeometry(
    val reaction: String,
    val leftCompositionX: Float,
    val middleCompositionX: Float,
    val rightCompositionX: Float,
    val temperatureY: Float,
)

private val CONCEPT_REACTION_GEOMETRIES = mapOf(
    "partial-peritectoid" to listOf(
        ConceptReactionGeometry("eutectic", 34f, 78f, 126f, 50f),
        ConceptReactionGeometry("peritectoid", 34f, 112f, 126f, 72f),
    ),
    "partial-compound-incongruent" to listOf(
        ConceptReactionGeometry("peritectic", 72f, 80f, 96f, 40f),
        ConceptReactionGeometry("eutectoid", 30f, 54f, 64f, 58f),
        ConceptReactionGeometry("eutectic", 104f, 112f, 126f, 70f),
    ),
    "liquid-monotectic" to listOf(
        ConceptReactionGeometry("monotectic", 62f, 108f, 144f, 46f),
        ConceptReactionGeometry("eutectic", 16f, 52f, 144f, 68f),
    ),
    "liquid-syntectic" to listOf(
        ConceptReactionGeometry("syntectic", 58f, 80f, 104f, 46f),
        ConceptReactionGeometry("eutectic", 16f, 48f, 80f, 64f),
        ConceptReactionGeometry("eutectic", 80f, 116f, 144f, 72f),
    ),
    "spinodal" to listOf(
        ConceptReactionGeometry("monotectic", 60f, 100f, 144f, 44f),
        ConceptReactionGeometry("eutectic", 16f, 48f, 144f, 64f),
    ),
    "spinodal-liquid" to listOf(
        ConceptReactionGeometry("monotectic", 60f, 106f, 144f, 46f),
        ConceptReactionGeometry("eutectic", 16f, 48f, 144f, 62f),
    ),
    "secondary" to listOf(
        ConceptReactionGeometry("peritectic", 36f, 66f, 78f, 42f),
        ConceptReactionGeometry("eutectic", 96f, 112f, 126f, 58f),
        ConceptReactionGeometry("eutectoid", 30f, 80f, 126f, 78f),
    ),
)

internal fun conceptDiagramReactionGeometries(kind: String): List<ConceptReactionGeometry> =
    CONCEPT_REACTION_GEOMETRIES[kind].orEmpty()

// Junctions that must be shared by at least two independently drawn paths.
// Keeping these coordinates explicit prevents reaction horizontals, solvi and
// liquidus branches from drifting a few pixels apart as a schematic evolves.
private val CONCEPT_REQUIRED_JUNCTIONS: Map<String, List<Pair<Float, Float>>> = mapOf(
    "eutectoid" to listOf(48f to 62f, 78f to 62f, 108f to 62f),
    "peritectoid" to listOf(58f to 56f, 76f to 56f, 96f to 56f, 118f to 56f),
    "monotectic" to listOf(40f to 46f, 110f to 46f),
    "monotectoid" to listOf(48f to 62f, 78f to 62f, 108f to 62f),
    "metatectic" to listOf(46f to 62f, 76f to 62f, 118f to 62f),
    "polymorph-super" to listOf(40f to 42f, 72f to 60f),
    "compound-incongruent" to listOf(
        40f to 60f, 64f to 40f, 96f to 40f, 144f to 40f,
    ),
    "compound-polymorph-super" to listOf(
        46f to 56f, 64f to 42f, 78f to 42f, 92f to 42f, 102f to 64f,
    ),
    "compound-inverse-peritectic" to listOf(48f to 52f, 82f to 52f, 120f to 52f),
    "partial-eutectic" to listOf(34f to 54f, 74f to 54f, 118f to 54f),
    "partial-peritectic" to listOf(16f to 78f, 62f to 48f, 82f to 48f, 122f to 48f),
    "partial-eutectoid" to listOf(
        16f to 18f, 144f to 28f,
        80f to 50f, 112f to 50f, 128f to 50f,
        16f to 54f, 50f to 78f, 72f to 78f, 128f to 78f,
    ),
    "partial-peritectoid" to listOf(
        34f to 50f, 78f to 50f, 126f to 50f,
        34f to 72f, 112f to 72f, 126f to 72f, 144f to 90f,
    ),
    "partial-compound-congruent" to listOf(
        30f to 52f, 40f to 52f, 64f to 52f, 78f to 26f,
        92f to 62f, 108f to 62f, 126f to 62f,
    ),
    "partial-compound-incongruent" to listOf(
        16f to 20f, 16f to 48f, 144f to 24f,
        30f to 58f, 54f to 58f, 64f to 58f,
        72f to 40f, 80f to 40f, 96f to 40f,
        104f to 70f, 112f to 70f, 126f to 70f,
    ),
    "partial-compound-inverse-peritectic" to listOf(44f to 48f, 84f to 48f, 110f to 48f),
    "partial-compound-eutectoid" to listOf(58f to 72f, 80f to 72f, 104f to 72f),
    "partial-compound-peritectoid" to listOf(
        66f to 44f, 80f to 44f, 92f to 44f,
        64f to 56f, 80f to 56f, 96f to 56f,
        16f to 54f, 30f to 72f, 48f to 72f, 62f to 72f,
        144f to 56f, 98f to 78f, 112f to 78f, 130f to 78f,
    ),
    "secondary" to listOf(
        16f to 18f, 144f to 54f,
        36f to 42f, 66f to 42f, 96f to 58f, 126f to 58f,
        30f to 78f, 80f to 78f, 126f to 78f,
    ),
    "liquid-monotectic" to listOf(
        16f to 28f, 144f to 22f,
        62f to 46f, 108f to 46f, 144f to 46f,
        16f to 68f, 52f to 68f, 144f to 68f,
    ),
    "liquid-syntectic" to listOf(
        16f to 26f, 144f to 24f,
        58f to 46f, 80f to 46f, 104f to 46f,
        16f to 64f, 48f to 64f, 80f to 64f,
        80f to 72f, 116f to 72f, 144f to 72f,
        80f to 96f,
    ),
    "spinodal" to listOf(
        16f to 26f, 144f to 22f,
        60f to 44f, 100f to 44f, 144f to 44f,
        16f to 64f, 48f to 64f, 144f to 64f,
        56f to 96f, 104f to 96f,
    ),
    "spinodal-liquid" to listOf(
        16f to 26f, 144f to 24f,
        60f to 46f, 106f to 46f, 144f to 46f,
        16f to 62f, 48f to 62f, 144f to 62f,
        82f to 16f,
    ),
)

// Most required nodes join two independently drawn paths.
private val CONCEPT_REQUIRED_JUNCTION_PATH_COUNTS = mapOf(
    "partial-peritectoid" to mapOf(
        (34f to 50f) to 3,
        (126f to 50f) to 3,
        (34f to 72f) to 3,
        (112f to 72f) to 3,
        (126f to 72f) to 3,
        (144f to 90f) to 3,
    ),
    "partial-compound-incongruent" to mapOf(
        (16f to 20f) to 3,
        (80f to 40f) to 3,
    ),
    "partial-compound-peritectoid" to mapOf(
        (16f to 54f) to 3,
        (30f to 72f) to 3,
        (48f to 72f) to 3,
        (112f to 78f) to 3,
        (130f to 78f) to 3,
        (144f to 56f) to 3,
    ),
    "liquid-syntectic" to mapOf(
        (58f to 46f) to 3,
        (104f to 46f) to 3,
    ),
)

internal data class ConceptInvariantTopology(
    val reactionType: String,
    val leftComposition: Float,
    val reactionComposition: Float,
    val rightComposition: Float,
    val temperatureY: Float,
)

private val CONCEPT_INVARIANT_TOPOLOGIES = mapOf(
    "partial-peritectoid" to listOf(
        ConceptInvariantTopology("eutectic", 34f, 78f, 126f, 50f),
        ConceptInvariantTopology("peritectoid", 34f, 112f, 126f, 72f),
    ),
    "liquid-monotectic" to listOf(
        ConceptInvariantTopology("monotectic", 62f, 108f, 144f, 46f),
        ConceptInvariantTopology("eutectic", 16f, 52f, 144f, 68f),
    ),
    "liquid-syntectic" to listOf(
        ConceptInvariantTopology("syntectic", 58f, 80f, 104f, 46f),
        ConceptInvariantTopology("eutectic", 16f, 48f, 80f, 64f),
        ConceptInvariantTopology("eutectic", 80f, 116f, 144f, 72f),
    ),
    "spinodal" to listOf(
        ConceptInvariantTopology("monotectic", 60f, 100f, 144f, 44f),
        ConceptInvariantTopology("eutectic", 16f, 48f, 144f, 64f),
    ),
    "spinodal-liquid" to listOf(
        ConceptInvariantTopology("monotectic", 60f, 106f, 144f, 46f),
        ConceptInvariantTopology("eutectic", 16f, 48f, 144f, 62f),
    ),
    "partial-compound-peritectoid" to listOf(
        ConceptInvariantTopology("eutectic", 66f, 80f, 92f, 44f),
        ConceptInvariantTopology("peritectoid", 64f, 80f, 96f, 56f),
        ConceptInvariantTopology("eutectoid", 30f, 48f, 62f, 72f),
        ConceptInvariantTopology("eutectoid", 98f, 112f, 130f, 78f),
    ),
    "secondary" to listOf(
        ConceptInvariantTopology("peritectic", 36f, 66f, 78f, 42f),
        ConceptInvariantTopology("eutectic", 96f, 112f, 126f, 58f),
        ConceptInvariantTopology("eutectoid", 30f, 80f, 126f, 78f),
    ),
)

internal fun conceptDiagramInvariantTopologies(kind: String): List<ConceptInvariantTopology> =
    CONCEPT_INVARIANT_TOPOLOGIES[kind].orEmpty()

/**
 * Checks that each declared three-phase reaction is represented by one
 * horizontal spanning its ordered phase compositions. Junction ownership is
 * checked separately by [conceptDiagramJunctionIssues].
 */
internal fun conceptDiagramInvariantTopologyIssues(): List<String> {
    val horizontal = Regex("""M(-?\d*\.?\d+) (-?\d*\.?\d+)H(-?\d*\.?\d+)""")
    return buildList {
        CONCEPT_INVARIANT_TOPOLOGIES.forEach { (kind, invariants) ->
            val spans = CONCEPT_DIAGRAMS.getValue(kind)
                .filterIsInstance<MarkPath>()
                .flatMap { path ->
                    horizontal.findAll(path.d).map { match ->
                        Triple(
                            match.groupValues[1].toFloat(),
                            match.groupValues[2].toFloat(),
                            match.groupValues[3].toFloat(),
                        )
                    }
                }
            invariants.forEach { invariant ->
                val hasSpan = spans.any { (left, y, right) ->
                    left == invariant.leftComposition &&
                        y == invariant.temperatureY &&
                        right == invariant.rightComposition
                }
                if (!hasSpan) {
                    add(
                        "$kind ${invariant.reactionType} at y=${invariant.temperatureY} " +
                            "does not span ${invariant.leftComposition}..${invariant.rightComposition}",
                    )
                }
                if (
                    invariant.leftComposition >= invariant.reactionComposition ||
                    invariant.reactionComposition >= invariant.rightComposition
                ) {
                    add("$kind ${invariant.reactionType} has unordered phase compositions")
                }
            }
        }
    }
}

// Some note geometries require a phase field to remain connected to a
// composition edge. Merely checking coincident endpoints cannot distinguish
// that topology from an artificial enclosed secondary field.
private val CONCEPT_REQUIRED_PATH_CONNECTIONS = mapOf(
    "partial-eutectoid" to listOf(
        (16f to 54f) to (72f to 78f),
        (80f to 50f) to (72f to 78f),
    ),
    "partial-compound-incongruent" to listOf(
        // Continuous liquidus through the intermediate peritectic and B-side
        // eutectic.
        (16f to 20f) to (96f to 40f),
        (96f to 40f) to (112f to 70f),
        (112f to 70f) to (144f to 24f),
        // The A-side melting solidus is independent of the subsolidus
        // eutectoid. The eutectoid has two wings that converge below it.
        (16f to 20f) to (72f to 40f),
        (16f to 48f) to (54f to 58f),
        (54f to 58f) to (72f to 40f),
        // Both sides of the intermediate phase terminate on actual reaction
        // nodes rather than floating beside their invariant horizontals.
        (80f to 40f) to (64f to 58f),
        (80f to 40f) to (104f to 70f),
    ),
    "partial-peritectoid" to listOf(
        // The upper alpha + beta reactant field remains unsplit.
        (34f to 50f) to (34f to 72f),
        (126f to 50f) to (126f to 72f),
        // Alpha persists below the peritectoid beside a distinct B-rich
        // beta-prime product field.
        (34f to 72f) to (28f to 96f),
        (112f to 72f) to (94f to 96f),
        // Beta and beta-prime remain terminal B-rich phases. Their two-phase
        // field is bounded by separate curves that meet on the pure-B edge.
        (126f to 72f) to (144f to 90f),
        (112f to 72f) to (144f to 90f),
    ),
    "partial-compound-peritectoid" to listOf(
        // The eutectoid parent phase is a finite wedge. Its inner wing changes
        // ownership at the peritectoid reactant composition; do not collapse
        // the two joined boundaries into one line standing in for a phase.
        (66f to 44f) to (64f to 56f),
        (64f to 56f) to (48f to 72f),
        (16f to 54f) to (48f to 72f),
        (16f to 54f) to (30f to 72f),
        (92f to 44f) to (96f to 56f),
        (96f to 56f) to (112f to 78f),
        (144f to 56f) to (112f to 78f),
        (144f to 56f) to (130f to 78f),
    ),
    "secondary" to listOf(
        // The liquidus reaches a liquid composition distinct from the
        // peritectic gamma product, then reaches the B-side eutectic before
        // rising to pure B.
        (16f to 18f) to (78f to 42f),
        (78f to 42f) to (112f to 58f),
        (112f to 58f) to (144f to 54f),
        // Both secondary-solution boundaries terminate on the lower
        // isotherm and its right boundary terminates on the B-side isotherm.
        (66f to 42f) to (80f to 78f),
        (66f to 42f) to (96f to 58f),
        (96f to 58f) to (80f to 78f),
    ),
    "liquid-syntectic" to listOf(
        // Both terminal liquidus boundaries pass continuously through their
        // eutectic minima and terminate at the two sides of the 2L dome.
        (16f to 26f) to (58f to 46f),
        (104f to 46f) to (144f to 24f),
        // The syntectic product is one continuous intermediate compound.
        (80f to 46f) to (80f to 96f),
    ),
    "spinodal" to listOf(
        (16f to 26f) to (48f to 64f),
        (48f to 64f) to (60f to 44f),
        (100f to 44f) to (144f to 22f),
    ),
    "spinodal-liquid" to listOf(
        (16f to 26f) to (48f to 62f),
        (48f to 62f) to (60f to 46f),
        (106f to 46f) to (144f to 24f),
    ),
)

private val CONCEPT_EXACT_PATH_TOUCH_COUNTS = mapOf(
    // The gamma product and liquid composition are two separate peritectic
    // nodes. This rejects the former degenerate three-path junction.
    "secondary" to mapOf(
        (66f to 42f) to 2,
        (78f to 42f) to 2,
    ),
)

/**
 * Verifies that a spinodal is nested inside its equilibrium binodal and that
 * the two curves share only their critical apex.
 */
internal fun conceptDiagramNestedDomeIssues(kind: String): List<String> {
    data class Dome(
        val leftX: Float,
        val baseY: Float,
        val apexX: Float,
        val apexY: Float,
        val rightX: Float,
        val style: MarkStyle,
    )

    val pattern = Regex(
        """M(-?\d*\.?\d+) (-?\d*\.?\d+)Q-?\d*\.?\d+ -?\d*\.?\d+ (-?\d*\.?\d+) (-?\d*\.?\d+)Q-?\d*\.?\d+ -?\d*\.?\d+ (-?\d*\.?\d+) (-?\d*\.?\d+)""",
    )
    val domes = CONCEPT_DIAGRAMS.getValue(kind).filterIsInstance<MarkPath>().mapNotNull { path ->
        pattern.matchEntire(path.d)?.let { match ->
            val leftX = match.groupValues[1].toFloat()
            val baseY = match.groupValues[2].toFloat()
            val apexX = match.groupValues[3].toFloat()
            val apexY = match.groupValues[4].toFloat()
            val rightX = match.groupValues[5].toFloat()
            val rightY = match.groupValues[6].toFloat()
            if (baseY == rightY) Dome(leftX, baseY, apexX, apexY, rightX, path.style) else null
        }
    }.sortedBy { it.rightX - it.leftX }
    if (domes.size != 2) {
        return listOf("$kind must contain exactly one outer binodal and one inner spinodal")
    }
    val inner = domes[0]
    val outer = domes[1]
    return buildList {
        if (inner.style != MarkStyle.Accent || outer.style == MarkStyle.Accent) {
            add("$kind must accent only the inner spinodal")
        }
        if (inner.baseY != outer.baseY || inner.apexX != outer.apexX || inner.apexY != outer.apexY) {
            add("$kind binodal and spinodal must meet at one shared critical apex on the same base")
        }
        if (inner.leftX <= outer.leftX || inner.rightX >= outer.rightX) {
            add("$kind spinodal feet must lie strictly inside the binodal feet")
        }
    }
}

// A polymorphic boundary may intersect the liquidus, but it cannot introduce
// a kink into that equilibrium boundary. At these junctions the adjacent
// quadratic Bézier control vectors must be equal and point in the same
// direction (C1 continuity).
private val CONCEPT_REQUIRED_SMOOTH_QUADRATIC_JUNCTIONS = mapOf(
    "compound-polymorph-super" to listOf(64f to 42f, 92f to 42f),
)

internal fun conceptDiagramSmoothJunctionIssues(): List<String> {
    data class QuadraticSegment(
        val startX: Float,
        val startY: Float,
        val controlX: Float,
        val controlY: Float,
        val endX: Float,
        val endY: Float,
    )

    fun quadraticSegments(d: String): List<QuadraticSegment> {
        val tokens = Regex("[MLHVQZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
        val segments = mutableListOf<QuadraticSegment>()
        var index = 0
        var command = ""
        var x = 0f
        var y = 0f
        fun next() = tokens[index++].toFloat()
        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                command = token
                index++
            }
            when (command) {
                "M" -> {
                    x = next()
                    y = next()
                    command = "L"
                }
                "L" -> {
                    x = next()
                    y = next()
                }
                "H" -> x = next()
                "V" -> y = next()
                "Q" -> {
                    val controlX = next()
                    val controlY = next()
                    val endX = next()
                    val endY = next()
                    segments += QuadraticSegment(x, y, controlX, controlY, endX, endY)
                    x = endX
                    y = endY
                }
                "Z" -> command = ""
                else -> index++
            }
        }
        return segments
    }

    fun Float.near(other: Float) = kotlin.math.abs(this - other) < 0.01f

    return buildList {
        CONCEPT_REQUIRED_SMOOTH_QUADRATIC_JUNCTIONS.forEach { (kind, junctions) ->
            val segments = CONCEPT_DIAGRAMS.getValue(kind)
                .filterIsInstance<MarkPath>()
                .flatMap { quadraticSegments(it.d) }
            junctions.forEach { (x, y) ->
                val incoming = segments.singleOrNull { it.endX.near(x) && it.endY.near(y) }
                val outgoing = segments.singleOrNull { it.startX.near(x) && it.startY.near(y) }
                if (incoming == null || outgoing == null) {
                    add("$kind has no unique quadratic liquidus pair at ($x, $y)")
                } else {
                    val incomingX = incoming.endX - incoming.controlX
                    val incomingY = incoming.endY - incoming.controlY
                    val outgoingX = outgoing.controlX - outgoing.startX
                    val outgoingY = outgoing.controlY - outgoing.startY
                    if (!incomingX.near(outgoingX) || !incomingY.near(outgoingY)) {
                        add(
                            "$kind liquidus changes tangent at ($x, $y): " +
                                "incoming=($incomingX, $incomingY), outgoing=($outgoingX, $outgoingY)",
                        )
                    }
                }
            }
        }
    }
}

internal fun conceptDiagramJunctionIssues(
    additionalRequiredJunctions: Map<String, List<Pair<Float, Float>>> = emptyMap(),
): List<String> {
    fun Float.near(other: Float) = kotlin.math.abs(this - other) < 0.01f
    fun onSegment(
        px: Float,
        py: Float,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
    ): Boolean {
        val cross = (px - x1) * (y2 - y1) - (py - y1) * (x2 - x1)
        if (kotlin.math.abs(cross) >= 0.01f) return false
        return px >= minOf(x1, x2) - 0.01f && px <= maxOf(x1, x2) + 0.01f &&
            py >= minOf(y1, y2) - 0.01f && py <= maxOf(y1, y2) + 0.01f
    }

    fun pathTouches(d: String, px: Float, py: Float): Boolean {
        val tokens = Regex("[MLHVQZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
        var index = 0
        var command = ""
        var x = 0f
        var y = 0f
        var startX = 0f
        var startY = 0f
        fun next() = tokens[index++].toFloat()
        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                command = token
                index++
                if (command == "Z") {
                    if (onSegment(px, py, x, y, startX, startY)) return true
                    x = startX
                    y = startY
                    continue
                }
            }
            val oldX = x
            val oldY = y
            when (command) {
                "M" -> {
                    x = next()
                    y = next()
                    startX = x
                    startY = y
                    if (x.near(px) && y.near(py)) return true
                    command = "L"
                }
                "L" -> {
                    x = next()
                    y = next()
                    if (onSegment(px, py, oldX, oldY, x, y)) return true
                }
                "H" -> {
                    x = next()
                    if (onSegment(px, py, oldX, oldY, x, y)) return true
                }
                "V" -> {
                    y = next()
                    if (onSegment(px, py, oldX, oldY, x, y)) return true
                }
                "Q" -> {
                    next()
                    next()
                    x = next()
                    y = next()
                    if (x.near(px) && y.near(py)) return true
                }
                else -> index++
            }
        }
        return false
    }

    return buildList {
        (CONCEPT_REQUIRED_JUNCTIONS.entries + additionalRequiredJunctions.entries).forEach { (kind, junctions) ->
            // The composition edges are physical phase boundaries too. Include
            // the frame so a required terminal junction cannot pass merely
            // because a horizontal stops near, rather than on, the edge.
            val paths = CONCEPT_DIAGRAMS.getValue(kind).filterIsInstance<MarkPath>() +
                MarkPath(CONCEPT_FRAME, MarkStyle.Axes)
            junctions.forEach { (x, y) ->
                val touches = paths.count { pathTouches(it.d, x, y) }
                val requiredTouches = CONCEPT_REQUIRED_JUNCTION_PATH_COUNTS[kind]
                    ?.get(x to y)
                    ?: 2
                if (touches < requiredTouches) {
                    add(
                        "$kind junction ($x, $y) is touched by only $touches path(s); " +
                            "expected at least $requiredTouches",
                    )
                }
            }
        }
        CONCEPT_REQUIRED_PATH_CONNECTIONS.forEach { (kind, connections) ->
            val paths = CONCEPT_DIAGRAMS.getValue(kind).filterIsInstance<MarkPath>()
            connections.forEach { (start, end) ->
                val connected = paths.any { path ->
                    pathTouches(path.d, start.first, start.second) &&
                        pathTouches(path.d, end.first, end.second)
                }
                if (!connected) {
                    add("$kind has no single boundary joining $start to $end")
                }
            }
        }
        CONCEPT_EXACT_PATH_TOUCH_COUNTS.forEach { (kind, points) ->
            val paths = CONCEPT_DIAGRAMS.getValue(kind).filterIsInstance<MarkPath>()
            points.forEach { (point, expected) ->
                val touches = paths.count { pathTouches(it.d, point.first, point.second) }
                if (touches != expected) {
                    add("$kind interior point $point is touched by $touches path(s); expected exactly $expected")
                }
            }
        }
    }
}

// Solid-solution fields in the source notes are identified by dense hatching.
// A minimum stroke count keeps those fields visible at card scale and prevents
// a future edit from silently reducing a field to a single decorative slash.
private val CONCEPT_MIN_HATCH_STROKES: Map<String, Int> = mapOf(
    "miscibility-gap" to 9,
    "superlattice-ordering" to 12,
    "partial-eutectic" to 10,
    "partial-peritectic" to 9,
    "partial-eutectoid" to 14,
    "partial-peritectoid" to 10,
    "partial-compound-congruent" to 14,
    "partial-compound-incongruent" to 14,
    "partial-compound-peritectoid" to 13,
    "secondary" to 12,
)

internal fun conceptDiagramTextureIssues(): List<String> = buildList {
    CONCEPT_MIN_HATCH_STROKES.forEach { (kind, minimum) ->
        val strokes = CONCEPT_DIAGRAMS.getValue(kind)
            .filterIsInstance<MarkPath>()
            .filter { it.style == MarkStyle.Hatch }
            .sumOf { path -> Regex("M").findAll(path.d).count() }
        if (strokes < minimum) {
            add("$kind has $strokes hatch stroke(s); expected at least $minimum")
        }
    }
}

internal fun conceptDiagramTextValues(kind: String): List<String> =
    CONCEPT_DIAGRAMS[kind].orEmpty()
        .filterIsInstance<MarkText>()
        .map { it.value }

internal fun conceptDiagramAccentPathData(kind: String): List<String> =
    CONCEPT_DIAGRAMS[kind].orEmpty()
        .filterIsInstance<MarkPath>()
        .filter { it.style == MarkStyle.Accent }
        .map { it.d }

private val CONCEPT_HATCH_REGIONS = mapOf(
    "partial-peritectoid" to listOf(
        listOf(16f to 22f, 34f to 50f, 34f to 72f, 28f to 96f, 16f to 96f),
        listOf(144f to 24f, 126f to 50f, 126f to 72f, 144f to 90f),
        listOf(112f to 72f, 144f to 90f, 144f to 96f, 94f to 96f),
    ),
    "partial-compound-peritectoid" to listOf(
        listOf(16f to 20f, 66f to 44f, 64f to 56f, 16f to 54f),
        listOf(144f to 20f, 92f to 44f, 96f to 56f, 144f to 56f),
        listOf(16f to 54f, 30f to 72f, 24f to 96f, 16f to 96f),
        listOf(144f to 56f, 130f to 78f, 136f to 96f, 144f to 96f),
        listOf(80f to 56f, 98f to 78f, 100f to 96f, 60f to 96f, 62f to 72f),
    ),
    "secondary" to listOf(
        listOf(16f to 18f, 36f to 42f, 30f to 78f, 24f to 96f, 16f to 96f),
        listOf(144f to 54f, 126f to 58f, 126f to 78f, 136f to 96f, 144f to 96f),
        listOf(66f to 42f, 96f to 58f, 80f to 78f),
    ),
)

private fun pointInConvexRegion(
    point: Pair<Float, Float>,
    polygon: List<Pair<Float, Float>>,
): Boolean {
    var sign = 0
    polygon.indices.forEach { index ->
        val a = polygon[index]
        val b = polygon[(index + 1) % polygon.size]
        val cross = (b.first - a.first) * (point.second - a.second) -
            (b.second - a.second) * (point.first - a.first)
        if (kotlin.math.abs(cross) > 0.01f) {
            val current = if (cross > 0f) 1 else -1
            if (sign != 0 && current != sign) return false
            sign = current
        }
    }
    return true
}

internal fun conceptDiagramHatchContainmentIssues(kind: String): List<String> {
    val regions = CONCEPT_HATCH_REGIONS[kind] ?: return emptyList()
    val segment = Regex(
        """M(-?\d*\.?\d+) (-?\d*\.?\d+)L(-?\d*\.?\d+) (-?\d*\.?\d+)""",
    )
    return CONCEPT_DIAGRAMS[kind].orEmpty()
        .filterIsInstance<MarkPath>()
        .filter { it.style == MarkStyle.Hatch }
        .flatMap { path -> segment.findAll(path.d).toList() }
        .mapNotNull { match ->
            val start = match.groupValues[1].toFloat() to match.groupValues[2].toFloat()
            val end = match.groupValues[3].toFloat() to match.groupValues[4].toFloat()
            if (regions.any { pointInConvexRegion(start, it) && pointInConvexRegion(end, it) }) {
                null
            } else {
                "${match.value} leaves its miscibility region"
            }
        }
}

internal val CONCEPT_DIAGRAM_KINDS: Set<String> = CONCEPT_DIAGRAMS.keys

private val PRESSURE_TEMPERATURE_DIAGRAMS = setOf("boiling", "sublimation", "triple")
private val CONCEPT_PATH_TOKEN_PATTERN = Regex("[MLHVQZ]|-?\\d*\\.?\\d+")

/**
 * Builds a [Path] in viewbox coordinates from the absolute-command subset of SVG
 * path data the schematics use (M, L, H, V, Q, Z).
 */
private fun conceptPath(d: String): Path {
    val tokens = CONCEPT_PATH_TOKEN_PATTERN.findAll(d).map { it.value }.toList()
    val path = Path()
    var index = 0
    var command = ""
    var x = 0f
    var y = 0f
    var startX = 0f
    var startY = 0f
    fun next(): Float = tokens[index++].toFloat()
    while (index < tokens.size) {
        val token = tokens[index]
        if (token.length == 1 && token[0].isLetter()) {
            command = token
            index++
            if (command == "Z") {
                path.close()
                x = startX
                y = startY
                continue
            }
        }
        when (command) {
            "M" -> {
                x = next(); y = next(); startX = x; startY = y
                path.moveTo(x, y)
                // A repeated coordinate pair after M is an implicit lineto.
                command = "L"
            }
            "L" -> { x = next(); y = next(); path.lineTo(x, y) }
            "H" -> { x = next(); path.lineTo(x, y) }
            "V" -> { y = next(); path.lineTo(x, y) }
            "Q" -> {
                val cx = next(); val cy = next(); x = next(); y = next()
                path.quadraticBezierTo(cx, cy, x, y)
            }
            else -> index++
        }
    }
    return path
}

/** One schematic's marks with its strokes already parsed into viewbox-space paths. */
private class ConceptGeometry(
    val frame: Path,
    val strokes: List<Pair<MarkPath, Path>>,
    val circles: List<MarkCircle>,
    val labels: List<MarkText>,
)

private val CONCEPT_GEOMETRY = ConcurrentHashMap<String, ConceptGeometry>()

private fun conceptGeometry(kind: String): ConceptGeometry =
    CONCEPT_GEOMETRY.computeIfAbsent(kind) { key ->
        val marks = CONCEPT_DIAGRAMS[key].orEmpty()
        ConceptGeometry(
            frame = conceptPath(CONCEPT_FRAME),
            strokes = marks.filterIsInstance<MarkPath>().map { it to conceptPath(it.d) },
            circles = marks.filterIsInstance<MarkCircle>(),
            labels = marks.filterIsInstance<MarkText>() +
                if (key in PRESSURE_TEMPERATURE_DIAGRAMS) {
                    listOf(MarkText(8f, 16f, "T", small = true), MarkText(141f, 106f, "P", small = true))
                } else {
                    listOf(MarkText(12f, 106f, "A", small = true), MarkText(141f, 106f, "B", small = true))
                },
        )
    }

/**
 * Holds the pixel-space copy of one schematic's strokes. Scaling is redone only
 * when the canvas changes size, so a card that is merely scrolling redraws paths
 * it already has rather than rebuilding them every frame.
 */
private class ScaledConcept {
    private var size = Size.Zero
    private var frame = Path()
    private var strokes: List<Pair<MarkPath, Path>> = emptyList()

    fun frame(geometry: ConceptGeometry, target: Size): Path = rescale(geometry, target).frame
    fun strokes(geometry: ConceptGeometry, target: Size): List<Pair<MarkPath, Path>> =
        rescale(geometry, target).strokes

    private fun rescale(geometry: ConceptGeometry, target: Size): ScaledConcept {
        if (target == size) return this
        val matrix = Matrix().apply {
            scale(target.width / CONCEPT_VIEWBOX.width, target.height / CONCEPT_VIEWBOX.height)
        }
        fun scaled(source: Path) = Path().apply { addPath(source); transform(matrix) }
        size = target
        frame = scaled(geometry.frame)
        strokes = geometry.strokes.map { (mark, path) -> mark to scaled(path) }
        return this
    }
}

/**
 * Forces the immutable rules catalogue and every schematic's stroke geometry to
 * build on a background dispatcher. The first Rules tap, and every row that later
 * scrolls into view, should only compose cards rather than parse path data.
 */
internal fun warmRuleCatalogue(): Int {
    CONCEPT_DIAGRAM_KINDS.forEach(::conceptGeometry)
    return RULE_CATALOGUE_ORDER.size + CONCEPT_GEOMETRY.size
}

@Composable
fun ConceptDiagram(kind: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val plate = MaterialTheme.colorScheme.surface
    val darkTheme = plate.luminance() < 0.5f
    val skeleton = if (darkTheme) Color(0xFFCDD3D6) else Color(0xFF2B2318)
    val axes = if (darkTheme) Color(0xFF626B72) else Color(0xFF6E5F45)
    val geometry = remember(kind) { conceptGeometry(kind) }
    val scaled = remember(kind) { ScaledConcept() }
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val density = LocalDensity.current

    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(CONCEPT_VIEWBOX.width / CONCEPT_VIEWBOX.height)
            .semantics { contentDescription = "Schematic phase diagram" },
    ) {
        val unit = size.width / CONCEPT_VIEWBOX.width
        fun mapX(value: Float) = value / CONCEPT_VIEWBOX.width * size.width
        fun mapY(value: Float) = value / CONCEPT_VIEWBOX.height * size.height
        fun stroke(width: Float, dashed: Boolean = false) = Stroke(
            width = with(density) { width.dp.toPx() },
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5f * unit, 5f * unit)) else null,
        )

        drawPath(scaled.frame(geometry, size), axes, style = stroke(1.3f))

        scaled.strokes(geometry, size).forEach { (mark, path) ->
            when (mark.style) {
                MarkStyle.Ink -> drawPath(path, skeleton, style = stroke(2f))
                MarkStyle.Axes -> drawPath(path, axes, style = stroke(1.3f))
                MarkStyle.Accent -> drawPath(path, accent, style = stroke(2.8f))
                MarkStyle.AccentDashed -> drawPath(path, accent, style = stroke(2.8f, dashed = true))
                MarkStyle.Hatch -> drawPath(path, skeleton.copy(alpha = .5f), style = stroke(1f))
            }
        }

        geometry.circles.forEach { mark ->
            val centre = Offset(mapX(mark.x), mapY(mark.y))
            drawCircle(if (mark.filled) accent else plate, mark.radius * unit, centre)
            drawCircle(accent, mark.radius * unit, centre, style = stroke(2f))
        }

        // paint-order: stroke — a plate-coloured halo keeps a label legible where a
        // boundary runs beneath it. The halo is the same layout redrawn around the
        // glyph rather than a Stroke draw style, because a stroked variant differs
        // from its fill only by colour and style and collides in the measure cache.
        fun label(mark: MarkText) {
            val layout = measurer.measure(
                mark.value,
                TextStyle(
                    color = ink,
                    fontSize = with(density) { ((if (mark.small) 7f else 10f) * unit).toSp() },
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
            )
            val topLeft = Offset(mapX(mark.x), mapY(mark.y) - layout.firstBaseline)
            val spread = 1.2f * unit
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                drawText(layout, color = plate, topLeft = topLeft + Offset(dx * spread, dy * spread))
            }
            drawText(layout, topLeft = topLeft)
        }

        geometry.labels.forEach(::label)
    }
}
