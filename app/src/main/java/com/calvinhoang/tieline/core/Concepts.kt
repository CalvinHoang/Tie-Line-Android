package com.calvinhoang.tieline.core

typealias ConceptCategory = String
typealias ConceptDiagramKind = String

data class RuleConcept(
    val id: String,
    val title: String,
    val category: ConceptCategory,
    val diagram: ConceptDiagramKind,
    val rule: String,
    val reaction: String? = null,
    val direction: String? = null,
    val transitionNote: String? = null,
    val cue: String,
)

private fun invariantReaction(type: ReactionType) = REACTION_RULES.getValue(type).coolingEquation

/** Direct content translation of domain/concepts.ts. */
val RULE_CONCEPTS = listOf(
    RuleConcept("eutectic-point", "Eutectic point", "Critical points", "eutectic", "One liquid becomes two solid phases on cooling.", invariantReaction("eutectic"), "On cooling", "Liquid is consumed; alpha and beta form simultaneously.", "Two liquidus branches meet a horizontal invariant line at a low point."),
    RuleConcept("eutectoid-point", "Eutectoid point", "Critical points", "eutectoid", "One solid phase separates into two different solids on cooling.", invariantReaction("eutectoid"), "On cooling", "Gamma is consumed; two different solid phases form.", "The three-phase invariant lies wholly below the solidus."),
    RuleConcept("monotectic-point", "Monotectic point", "Critical points", "monotectic", "One liquid transforms into a second liquid and a solid on cooling. The 2L dome above the invariant closes at a liquid consolute point.", invariantReaction("monotectic"), "On cooling", "One liquid is consumed; a second liquid and alpha form.", "A 2L dome capped by its consolute point stands on the monotectic horizontal; the reaction point is the open circle where dome and horizontal meet."),
    RuleConcept("monotectoid-point", "Monotectoid point", "Critical points", "monotectoid", "One solid solution becomes a second composition of that solid plus another solid.", invariantReaction("monotectoid"), "On cooling", "One solid composition is consumed; another solid composition and beta form.", "A solid-state decomposition invariant with the parent composition between both products."),
    RuleConcept("metatectic-point", "Metatectic (catatectic) point", "Critical points", "metatectic", "A solid separates into a different solid and liquid on cooling.", invariantReaction("metatectic"), "On cooling", "The parent solid is consumed; a different solid and liquid form.", "The parent-solid composition lies between the product-solid and liquid compositions; liquid remains below the invariant."),
    RuleConcept("liquid-spinodal", "Liquid spinodal", "Critical points", "spinodal-liquid", "A liquid becomes unstable and separates continuously into two liquid compositions.", "L₁ → L₂ + L₃", "On cooling", "The homogeneous liquid becomes unstable and separates continuously into two liquid compositions.", "An inner spinodal curve nests inside the 2L dome and touches it only at the marked critical point."),
    RuleConcept("solid-spinodal", "Solid spinodal", "Critical points", "spinodal-solid", "A solid solution decomposes continuously into two solid compositions.", "α₁ → α₂ + α₃", "On cooling", "The homogeneous solid becomes unstable and separates continuously into two solid compositions.", "An inner spinodal curve nests inside the solvus dome and touches it only at the marked critical point."),
    RuleConcept("consolute-point", "Consolute (critical) point", "Critical points", "miscibility-gap", "A miscibility gap closes at its consolute point — the dome's temperature maximum, where the compositions of the two coexisting phases become identical and tie-lines shrink to zero length. It is not a three-phase invariant: no horizontal reaction line passes through it.", "α ⇌ α₁ + α₂", "On heating or cooling", "On cooling below the consolute point the single phase separates into two compositions; on heating the two compositions merge back into one.", "The marked dot capping a solvus or 2L dome, with single-phase solution everywhere above it."),
    RuleConcept("peritectic-point", "Peritectic point", "Critical points", "peritectic", "A liquid and one solid react to form a different solid on cooling.", invariantReaction("peritectic"), "On cooling", "Liquid and alpha are consumed; beta forms.", "A liquidus branch terminates on a horizontal invariant beside another boundary."),
    RuleConcept("peritectoid-point", "Peritectoid point", "Critical points", "peritectoid", "Two solids react to form a third solid on cooling.", invariantReaction("peritectoid"), "On cooling", "Alpha and beta are consumed; gamma forms.", "The invariant and all adjoining fields are below the solidus."),
    RuleConcept("syntectic-point", "Syntectic point", "Critical points", "syntectic", "Two liquids combine to form one solid phase on cooling.", invariantReaction("syntectic"), "On cooling", "Two immiscible liquids are consumed; alpha forms.", "A liquid miscibility gap closes onto a compound or solid field."),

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

val RULE_CATEGORIES: List<ConceptCategory> = listOf("Critical points", "Transformations", "Diagram families")
