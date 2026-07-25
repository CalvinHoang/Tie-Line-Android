package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable
fun ConceptDiagram(kind: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.55f)
            .semantics { contentDescription = "Schematic phase diagram" },
    ) {
        fun p(x: Float, y: Float) = Offset(x / 160f * size.width, y / 110f * size.height)
        fun line(a: Offset, b: Offset, color: androidx.compose.ui.graphics.Color = ink, width: Float = 2f) = drawLine(color, a, b, width)
        fun curve(a: Offset, c: Offset, b: Offset, color: androidx.compose.ui.graphics.Color = ink) = drawPath(
            Path().apply { moveTo(a.x, a.y); quadraticBezierTo(c.x, c.y, b.x, b.y) }, color, style = Stroke(2f),
        )
        line(p(16f, 8f), p(16f, 96f)); line(p(16f, 96f), p(144f, 96f)); line(p(144f, 96f), p(144f, 8f))
        when (kind) {
            "eutectic", "eutectoid", "peritectoid", "polymorph", "metatectic" -> {
                curve(p(16f, 26f), p(54f, 32f), p(78f, 58f)); curve(p(144f, 30f), p(106f, 34f), p(78f, 58f))
                line(p(24f, 58f), p(136f, 58f), accent, 2.5f)
                if (kind != "eutectic") { curve(p(78f, 58f), p(62f, 76f), p(52f, 96f)); curve(p(78f, 58f), p(96f, 76f), p(108f, 96f)) }
            }
            "peritectic", "compound-incongruent" -> {
                curve(p(16f, 58f), p(70f, 30f), p(144f, 12f)); curve(p(144f, 12f), p(112f, 24f), p(100f, 44f)); line(p(38f, 44f), p(118f, 44f), accent, 2.5f); line(p(96f, 44f), p(96f, 96f))
            }
            "monotectic", "syntectic", "liquid-immiscible", "spinodal-liquid", "spinodal" -> {
                curve(p(58f, 48f), p(72f, 16f), p(84f, 18f), accent); curve(p(84f, 18f), p(102f, 18f), p(110f, 48f), accent); line(p(40f, 48f), p(112f, 48f)); curve(p(16f, 28f), p(36f, 38f), p(50f, 68f)); curve(p(110f, 48f), p(128f, 36f), p(144f, 24f))
                if (kind == "spinodal" || kind == "spinodal-liquid") { curve(p(66f, 48f), p(82f, 24f), p(100f, 48f), accent) }
            }
            "miscibility-gap", "spinodal-solid" -> { curve(p(52f, 96f), p(60f, 58f), p(78f, 56f), accent); curve(p(78f, 56f), p(96f, 58f), p(104f, 96f), accent); curve(p(16f, 50f), p(84f, 30f), p(144f, 12f)) }
            "compound", "stability" -> { curve(p(16f, 34f), p(52f, 52f), p(78f, 28f)); curve(p(78f, 28f), p(110f, 58f), p(144f, 28f)); line(p(78f, 28f), p(78f, 96f), accent, 2.5f); if (kind == "stability") line(p(16f, 68f), p(144f, 68f), accent) }
            "solution", "solution-maximum", "solution-minimum" -> {
                val middleY = if (kind == "solution-maximum") 16f else if (kind == "solution-minimum") 64f else 36f
                curve(p(16f, 52f), p(82f, middleY), p(144f, 18f)); curve(p(16f, 52f), p(88f, middleY + 18f), p(144f, 18f), accent)
            }
            "partial", "secondary" -> { curve(p(16f, 28f), p(54f, 34f), p(76f, 56f)); curve(p(144f, 30f), p(108f, 36f), p(76f, 56f)); line(p(34f, 56f), p(118f, 56f), accent); curve(p(34f, 56f), p(28f, 76f), p(24f, 96f)); curve(p(118f, 56f), p(130f, 76f), p(134f, 96f)) }
            "state-change" -> { curve(p(24f, 84f), p(84f, 52f), p(136f, 20f), accent) }
            "triple" -> { line(p(80f, 55f), p(31f, 84f)); line(p(80f, 55f), p(74f, 14f)); line(p(80f, 55f), p(134f, 24f)); drawCircle(accent, 5f, p(80f, 55f)) }
            else -> { curve(p(16f, 34f), p(78f, 48f), p(144f, 20f), accent) }
        }
    }
}
