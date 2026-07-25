package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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

private fun reaction(type: String) = REACTION_RULES.getValue(type).coolingEquation

val RULE_CATEGORIES = listOf("Critical points", "Transformations", "Diagram families")

val RULE_CONCEPTS = listOf(
    RuleConcept("eutectic-point", "Eutectic point", "Critical points", "eutectic", "One liquid becomes two solid phases on cooling.", reaction("eutectic"), "On cooling", "Liquid is consumed; alpha and beta form simultaneously.", "Two liquidus branches meet a horizontal invariant line at a low point."),
    RuleConcept("eutectoid-point", "Eutectoid point", "Critical points", "eutectoid", "One solid phase separates into two different solids on cooling.", reaction("eutectoid"), "On cooling", "Gamma is consumed; two different solid phases form.", "The three-phase invariant lies wholly below the solidus."),
    RuleConcept("monotectic-point", "Monotectic point", "Critical points", "monotectic", "One liquid transforms into a second liquid and a solid on cooling. The 2L dome above the invariant closes at a liquid consolute point.", reaction("monotectic"), "On cooling", "One liquid is consumed; a second liquid and alpha form.", "A 2L dome capped by its consolute point stands on the monotectic horizontal; the reaction point is the open circle where dome and horizontal meet."),
    RuleConcept("monotectoid-point", "Monotectoid point", "Critical points", "monotectoid", "One solid solution becomes a second composition of that solid plus another solid.", reaction("monotectoid"), "On cooling", "One solid composition is consumed; another solid composition and beta form.", "A solid-state decomposition invariant with the parent composition between both products."),
    RuleConcept("metatectic-point", "Metatectic (catatectic) point", "Critical points", "metatectic", "A solid separates into a different solid and liquid on cooling.", reaction("metatectic"), "On cooling", "The parent solid is consumed; a different solid and liquid form.", "The parent-solid composition lies between the product-solid and liquid compositions; liquid remains below the invariant."),
    RuleConcept("liquid-spinodal", "Liquid spinodal", "Critical points", "spinodal-liquid", "A liquid becomes unstable and separates continuously into two liquid compositions.", "L₁ → L₂ + L₃", "On cooling", "The homogeneous liquid becomes unstable and separates continuously into two liquid compositions.", "An inner spinodal curve nests inside the 2L dome and touches it only at the marked critical point."),
    RuleConcept("solid-spinodal", "Solid spinodal", "Critical points", "spinodal-solid", "A solid solution decomposes continuously into two solid compositions.", "α₁ → α₂ + α₃", "On cooling", "The homogeneous solid becomes unstable and separates continuously into two solid compositions.", "An inner spinodal curve nests inside the solvus dome and touches it only at the marked critical point."),
    RuleConcept("consolute-point", "Consolute (critical) point", "Critical points", "miscibility-gap", "A miscibility gap closes at its consolute point—the dome's temperature maximum, where the compositions of the two coexisting phases become identical and tie-lines shrink to zero length. It is not a three-phase invariant: no horizontal reaction line passes through it.", "α ⇌ α₁ + α₂", "On heating or cooling", "On cooling below the consolute point the single phase separates into two compositions; on heating the two compositions merge back into one.", "The marked dot capping a solvus or 2L dome, with single-phase solution everywhere above it."),
    RuleConcept("peritectic-point", "Peritectic point", "Critical points", "peritectic", "A liquid and one solid react to form a different solid on cooling.", reaction("peritectic"), "On cooling", "Liquid and alpha are consumed; beta forms.", "A liquidus branch terminates on a horizontal invariant beside another boundary."),
    RuleConcept("peritectoid-point", "Peritectoid point", "Critical points", "peritectoid", "Two solids react to form a third solid on cooling.", reaction("peritectoid"), "On cooling", "Alpha and beta are consumed; gamma forms.", "The invariant and all adjoining fields are below the solidus."),
    RuleConcept("syntectic-point", "Syntectic point", "Critical points", "syntectic", "Two liquids combine to form one solid phase on cooling.", reaction("syntectic"), "On cooling", "Two immiscible liquids are consumed; alpha forms.", "A liquid miscibility gap closes onto a compound or solid field."),
    RuleConcept("subsolidus-polymorphism", "Subsolidus polymorphism", "Transformations", "polymorph", "A crystal structure changes below every melting boundary.", "α ⇌ β", cue = "An extra solid-state horizontal crosses beneath the eutectic or solidus."),
    RuleConcept("supersolidus-polymorphism", "Supersolidus polymorphism", "Transformations", "polymorph-super", "A polymorphic transition intersects or lies above part of the solidus.", "α ⇌ β", cue = "The structural-change boundary reaches a liquid-containing field."),
    RuleConcept("superlattice", "Superlattice ordering", "Transformations", "miscibility-gap", "An ordered superlattice forms from a disordered parent solid without changing the basic phase family.", "α ⇌ α′", cue = "A smaller ordering dome or boundary appears inside a solid solution."),
    RuleConcept("congruent-melting", "Congruent melting", "Transformations", "compound", "A compound melts to liquid of the same composition.", "γ ⇌ L", cue = "A vertical compound line reaches a liquidus maximum."),
    RuleConcept("degenerate-eutectic", "Degenerate eutectic", "Transformations", "eutectic", "The eutectic composition coincides with, or lies extremely close to, an end member or compound.", "L → α + β", cue = "The invariant point is pushed against a limiting composition."),
    RuleConcept("boiling-point", "Boiling point", "Transformations", "state-change", "Liquid and gas coexist at the boiling condition.", "L ⇌ G", cue = "The state change is between liquid and gas rather than between condensed phases."),
    RuleConcept("sublimation-point", "Sublimation point", "Transformations", "state-change", "A solid changes directly to gas without passing through a liquid state.", "S ⇌ G", cue = "The equilibrium joins solid and gas fields."),
    RuleConcept("triple-point", "Triple point", "Transformations", "triple", "Solid, liquid and gas coexist at one unique pressure-temperature condition.", "S + L + G", cue = "Three state boundaries meet at a single point in a T-P diagram."),
    RuleConcept("simple-eutectic", "Simple eutectic", "Diagram families", "eutectic", "The liquid field divides into L + α and L + β above one eutectic invariant; α + β lies below it.", cue = "A clean V-shaped pair of liquidus curves over one horizontal."),
    RuleConcept("congruent-compound", "Congruent compound", "Diagram families", "compound", "An intermediate compound is stable up to a liquidus maximum at its own composition.", cue = "A central vertical compound line meets a peak and divides two eutectic subsystems."),
    RuleConcept("incongruent-compound", "Incongruent compound", "Diagram families", "compound-incongruent", "The compound decomposes or forms through a peritectic rather than melting directly to equal-composition liquid.", cue = "The vertical compound line terminates at an invariant horizontal below the liquidus."),
    RuleConcept("compound-stability", "Compound stability limits", "Diagram families", "stability", "A compound may have an upper limit, a lower limit, or both limits to its stable temperature range.", cue = "The vertical compound field begins or ends at one or two horizontal reactions."),
    RuleConcept("complete-solid-solution", "Complete solid solution", "Diagram families", "solution", "One solid solution spans the full composition range; liquidus and solidus bound a continuous two-phase lens.", cue = "No eutectic invariant interrupts the liquidus-solidus pair."),
    RuleConcept("maximum-melting", "Maximum melting point", "Diagram families", "solution-maximum", "A continuous solid solution has an interior composition whose melting temperature exceeds both end members.", cue = "Liquidus and solidus meet at an internal maximum."),
    RuleConcept("minimum-melting", "Minimum melting point", "Diagram families", "solution-minimum", "A continuous solid solution has an interior composition whose melting temperature is below both end members.", cue = "Liquidus and solidus meet at an internal minimum without an invariant reaction."),
    RuleConcept("solid-miscibility-gap", "Solid miscibility gap", "Diagram families", "miscibility-gap", "A nominally continuous solid solution separates into two solid compositions inside a solvus dome. The gap closes at the marked consolute point, above which one continuous solid solution remains.", cue = "A two-solid dome below the solidus, capped by its consolute point."),
    RuleConcept("partial-miscibility", "Partial solid miscibility", "Diagram families", "partial", "Terminal solid solutions have limited composition ranges, leaving a two-solid field between their solvus boundaries.", cue = "Curved solvus boundaries rise from the low-temperature corners."),
    RuleConcept("secondary-solution", "Secondary solid solution", "Diagram families", "secondary", "An additional solid-solution field exists between or beside the primary terminal solutions.", cue = "A separate intermediate field is bounded within the solid region."),
    RuleConcept("liquid-immiscibility", "Liquid immiscibility", "Diagram families", "liquid-immiscible", "A single liquid separates into two liquids over a composition-temperature range.", cue = "A 2L miscibility dome appears inside the liquid field."),
    RuleConcept("metastable-immiscibility", "Metastable immiscibility", "Diagram families", "spinodal", "A hidden or metastable miscibility gap is pre-empted by a more stable phase reaction.", cue = "A dashed continuation lies beneath the stable equilibrium boundaries."),
)

data class FoundationRule(val title: String, val summary: String, val points: List<String>)

val FOUNDATION_RULES = listOf(
    FoundationRule("Compatibility triangles", "Inside a subsolidus compatibility triangle, the stable phases are the phases at its three corners.", listOf("Each compatibility triangle has an invariant point where its three primary crystallisation fields meet.", "A eutectic lies inside its parent triangle; a peritectic lies outside it and changes which triangles share an edge.")),
    FoundationRule("Melting behaviour", "A complete diagram starts in one homogeneous liquid field; melting behaviour determines how the solid fields connect below it.", listOf("The complete high-temperature edge must belong to one connected single-liquid field; a solid-only top edge is valid only in an explicitly cropped subsolidus section.", "A congruently melting phase sits inside its own primary crystallisation field.", "An incongruently melting phase lies outside its own field and decomposes at a peritectic temperature.")),
    FoundationRule("Lever rules", "Phase fractions are read from inverse segment lengths about the bulk composition.", listOf("Binary: draw one tie-line between the two equilibrium compositions.", "Ternary: draw through the composition from each triangle corner to its opposite side; equilateral 100% divisions can be read directly.")),
    FoundationRule("Isothermal sections", "An isothermal section contains single-phase regions, two-phase wedges and three-phase triangles.", listOf("First outline liquid homogeneity regions, then construct solid–liquid equilibria, then retain compatible solid–solid tie-lines.", "When liquid envelops a complete primary field, that solid and any impossible tie-lines disappear.")),
    FoundationRule("Crystallisation paths", "On cooling, the liquid composition moves downhill across a primary field and then along boundary lines.", listOf("The first solid is named by the starting primary crystallisation field.", "At a matching invariant point, three solids precipitate together and the path stops; otherwise resorption continues toward the matching invariant.")),
    FoundationRule("Diagram classification", "Binary diagrams are organised by simple eutectic, solid-solution and liquid-immiscibility families.", listOf("Look for polymorphism, compounds, miscibility limits, melting extrema and stability limits within those families.", "Invariant points split into eutectic-type decompositions on cooling and peritectic-type reactions on heating.")),
)

val PROCESSING_RULES = listOf(
    "Solid-state sintering" to "Diffusion densifies particles at high temperature without a liquid.",
    "Liquid-phase sintering" to "A small liquid fraction improves rearrangement, solution–precipitation and bonding; it may remain glassy or recrystallise.",
    "Casting" to "A homogeneous, congruently melting liquid is fully melted and poured into a mould.",
    "Czochralski growth" to "A seed is rotated and withdrawn from a homogeneous, congruently melting melt to grow one oriented crystal.",
    "Flux growth" to "A target crystal precipitates from a compatible liquid flux; slower cooling generally produces larger crystals.",
)

// Schematics transcribed from src/ui/ConceptDiagram.tsx. The source convention:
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
    "peritectic" to listOf(
        MarkPath("M16 58Q64 30 144 12"),
        MarkPath("M144 12Q112 24 100 44"),
        MarkPath("M38 44H118", MarkStyle.Accent),
        MarkPath("M58 44Q52 68 50 96M118 44Q124 68 126 96"),
        MarkCircle(58f, 44f),
        MarkText(34f, 24f, "L"), MarkText(122f, 34f, "β"),
    ),
    "eutectoid" to listOf(
        MarkPath("M16 22Q48 34 78 62M144 26Q108 36 78 62"),
        MarkPath("M24 62H136", MarkStyle.Accent),
        MarkPath("M78 62Q60 78 50 96M78 62Q98 78 108 96"),
        MarkPath("M66 34L90 34M70 46L86 46", MarkStyle.Hatch),
        MarkCircle(78f, 62f),
        MarkText(78f, 20f, "γ"), MarkText(30f, 90f, "α"), MarkText(124f, 90f, "β"),
    ),
    "peritectoid" to listOf(
        MarkPath("M16 24Q48 34 76 56M144 28Q108 38 76 56"),
        MarkPath("M26 56H130", MarkStyle.Accent),
        MarkPath("M76 56Q64 78 58 96M76 56Q90 78 96 96"),
        MarkPath("M70 78L84 78M68 88L88 88", MarkStyle.Hatch),
        MarkCircle(76f, 56f),
        MarkText(34f, 26f, "α"), MarkText(118f, 30f, "β"), MarkText(77f, 86f, "γ"),
    ),
    "monotectic" to listOf(
        MarkPath("M16 26Q34 34 56 70"),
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
        MarkPath("M24 62H136", MarkStyle.Accent),
        MarkPath("M78 62Q60 78 50 96M78 62Q98 78 108 96"),
        MarkPath("M66 34L90 34M70 46L86 46", MarkStyle.Hatch),
        MarkCircle(78f, 62f),
        MarkText(78f, 20f, "α₁"), MarkText(30f, 90f, "α₂"), MarkText(124f, 90f, "β"),
    ),
    // Catatectic: the invariant sits below the boundary junction and liquid
    // survives beneath it, which is what separates this from a eutectoid.
    "metatectic" to listOf(
        MarkPath("M16 22Q48 30 76 52M144 26Q108 34 76 52"),
        MarkPath("M76 52Q58 66 46 96M76 52Q102 68 118 96"),
        MarkPath("M34 62H122", MarkStyle.Accent),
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
        MarkPath("M16 26Q30 38 48 64"),
        MarkPath("M60 44Q66 20 80 18Q94 20 100 44"),
        MarkPath("M37 44H100M100 44Q122 32 144 22"),
        MarkPath("M16 64H144"),
        MarkPath("M56 96Q80 56 104 96", MarkStyle.AccentDashed),
        MarkText(80f, 36f, "2L"), MarkText(80f, 86f, "(2L)"),
    ),
    "spinodal-liquid" to listOf(
        MarkPath("M16 26Q30 36 48 62"),
        MarkPath("M60 46Q64 16 82 16Q100 16 106 46"),
        MarkPath("M38 46H106M106 46Q124 36 144 24"),
        MarkPath("M16 62H144"),
        MarkPath("M66 46Q70 16 82 16Q94 16 100 46", MarkStyle.Accent),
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
        MarkPath("M16 34Q48 40 72 60M144 36Q102 40 72 60"),
        MarkPath("M16 60H144"),
        MarkPath("M16 26H44", MarkStyle.Accent),
        MarkCircle(72f, 60f),
        MarkText(76f, 20f, "L"), MarkText(24f, 22f, "β"), MarkText(24f, 40f, "α"),
    ),
    "compound" to listOf(
        MarkPath("M16 30Q34 36 46 56Q60 34 78 30Q92 36 102 64Q124 40 144 26"),
        MarkPath("M78 30V96", MarkStyle.Accent),
        MarkPath("M16 56H78M78 64H144"),
        MarkCircle(78f, 30f),
        MarkText(126f, 14f, "L"),
    ),
    "compound-incongruent" to listOf(
        MarkPath("M16 22Q28 30 40 60Q76 30 144 16"),
        MarkPath("M64 40H132", MarkStyle.Accent),
        MarkPath("M96 40V96"),
        MarkPath("M16 60H96"),
        MarkCircle(64f, 40f),
        MarkText(116f, 10f, "L"),
    ),
    "stability" to listOf(
        MarkPath("M16 24Q52 30 80 50Q108 30 144 24"),
        MarkPath("M16 50H144"),
        MarkPath("M16 68H144M16 84H144", MarkStyle.Accent),
        MarkPath("M80 68V84"),
        MarkText(80f, 16f, "L"),
    ),
    "solution" to listOf(
        MarkPath("M16 56Q84 30 144 14"),
        MarkPath("M16 56Q96 50 144 14"),
        MarkPath("M16 68L144 34M16 82L144 52M16 96L144 70", MarkStyle.Hatch),
        MarkText(56f, 24f, "L"),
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
        MarkPath("M16 64L144 32", MarkStyle.Hatch),
        MarkPath("M52 96Q60 58 78 56Q96 58 104 96", MarkStyle.Accent),
        MarkCircle(78f, 56f, filled = true),
        MarkText(78f, 84f, "2S"), MarkText(52f, 22f, "L"),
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
    "secondary" to listOf(
        MarkPath("M16 18Q56 24 92 42Q120 36 144 30"),
        MarkPath("M48 42H144"),
        MarkPath("M16 74H144"),
        MarkPath("M56 42L90 42Q80 62 72 66Q64 58 56 42Z", MarkStyle.Accent),
        MarkPath("M62 48L74 56M68 46L80 54", MarkStyle.Hatch),
        MarkText(112f, 16f, "L"),
    ),
    "liquid-immiscible" to listOf(
        MarkPath("M16 26Q34 34 56 70"),
        MarkPath("M64 46Q70 22 86 20Q104 22 110 46", MarkStyle.Accent),
        MarkPath("M40 46H110M110 46Q126 36 144 24"),
        MarkPath("M16 70H144"),
        MarkCircle(86f, 20f, filled = true),
        MarkText(87f, 38f, "2L"), MarkText(128f, 14f, "L"),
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

/**
 * Builds a [Path] from the absolute-command subset of SVG path data the
 * schematics use (M, L, H, V, Q, Z), mapping viewbox units to canvas pixels.
 */
private fun conceptPath(d: String, mapX: (Float) -> Float, mapY: (Float) -> Float): Path {
    val path = Path()
    val tokens = Regex("[MLHVQZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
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
                path.moveTo(mapX(x), mapY(y))
                // A repeated coordinate pair after M is an implicit lineto.
                command = "L"
            }
            "L" -> { x = next(); y = next(); path.lineTo(mapX(x), mapY(y)) }
            "H" -> { x = next(); path.lineTo(mapX(x), mapY(y)) }
            "V" -> { y = next(); path.lineTo(mapX(x), mapY(y)) }
            "Q" -> {
                val cx = next(); val cy = next(); x = next(); y = next()
                path.quadraticBezierTo(mapX(cx), mapY(cy), mapX(x), mapY(y))
            }
            else -> index++
        }
    }
    return path
}

@Composable
fun ConceptDiagram(kind: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val plate = MaterialTheme.colorScheme.surface
    val darkTheme = plate.luminance() < 0.5f
    val skeleton = if (darkTheme) Color(0xFFCDD3D6) else Color(0xFF2B2318)
    val axes = if (darkTheme) Color(0xFF626B72) else Color(0xFF6E5F45)
    val marks = CONCEPT_DIAGRAMS[kind].orEmpty()
    val measurer = rememberTextMeasurer(cacheSize = 64)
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

        drawPath(conceptPath(CONCEPT_FRAME, ::mapX, ::mapY), axes, style = stroke(1.3f))

        marks.filterIsInstance<MarkPath>().forEach { mark ->
            val path = conceptPath(mark.d, ::mapX, ::mapY)
            when (mark.style) {
                MarkStyle.Ink -> drawPath(path, skeleton, style = stroke(2f))
                MarkStyle.Axes -> drawPath(path, axes, style = stroke(1.3f))
                MarkStyle.Accent -> drawPath(path, accent, style = stroke(2.8f))
                MarkStyle.AccentDashed -> drawPath(path, accent, style = stroke(2.8f, dashed = true))
                MarkStyle.Hatch -> drawPath(path, skeleton.copy(alpha = .5f), style = stroke(1f))
            }
        }

        marks.filterIsInstance<MarkCircle>().forEach { mark ->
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

        marks.filterIsInstance<MarkText>().forEach(::label)
        label(MarkText(12f, 106f, "A", small = true))
        label(MarkText(141f, 106f, "B", small = true))
    }
}
