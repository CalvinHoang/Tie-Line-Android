package com.calvinhoang.tieline.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesCatalogueTest {
    @Test
    fun `authoritative indexes resolve every concept and schematic`() {
        val conceptsById = RULE_CONCEPTS.associateBy { it.id }
        val groups = INVARIANT_RULE_GROUPS + DIAGRAM_FAMILY_GROUPS
        val indexedIds = groups.flatMap { it.conceptIds }.toSet()

        assertEquals("Concept ids must be unique", RULE_CONCEPTS.size, conceptsById.size)
        groups.forEach { group ->
            assertTrue("${group.title} must not be empty", group.conceptIds.isNotEmpty())
            group.conceptIds.forEach { id ->
                assertTrue("${group.title} references missing concept $id", conceptsById.containsKey(id))
            }
        }
        assertEquals("Every concept must appear in an authoritative index", conceptsById.keys, indexedIds)
        RULE_CONCEPTS.forEach { concept ->
            assertTrue("${concept.id} references missing diagram ${concept.diagram}", concept.diagram in CONCEPT_DIAGRAM_KINDS)
        }
    }

    @Test
    fun `critical boundaries are not classified as three phase invariants`() {
        val invariantIds = INVARIANT_RULE_GROUPS
            .filter { "invariant" in it.title.lowercase() }
            .flatMap { it.conceptIds }
            .toSet()
        val boundaryGroup = INVARIANT_RULE_GROUPS.first { "spinodal" in it.title.lowercase() }

        assertFalse("liquid spinodal must not be an invariant", "liquid-spinodal" in invariantIds)
        assertFalse("solid spinodal must not be an invariant", "solid-spinodal" in invariantIds)
        assertTrue("liquid spinodal must be a stability boundary", "liquid-spinodal" in boundaryGroup.conceptIds)
        assertTrue("solid spinodal must be a stability boundary", "solid-spinodal" in boundaryGroup.conceptIds)
    }

    @Test
    fun `misleading concepts use distinct recognition schematics`() {
        val concepts = RULE_CONCEPTS.associateBy { it.id }

        assertNotEquals(concepts.getValue("eutectic-point").diagram, concepts.getValue("degenerate-eutectic").diagram)
        assertNotEquals(concepts.getValue("solid-miscibility-gap").diagram, concepts.getValue("superlattice").diagram)
        assertNotEquals(concepts.getValue("boiling-point").diagram, concepts.getValue("sublimation-point").diagram)
        assertNotEquals(concepts.getValue("partial-miscibility").diagram, concepts.getValue("partial-eutectic").diagram)
        assertNotEquals(concepts.getValue("liquid-immiscibility").diagram, concepts.getValue("liquid-immiscibility-monotectic").diagram)
    }

    @Test
    fun `classification table complex families are represented`() {
        val ids = RULE_CONCEPTS.map { it.id }.toSet()
        val required = setOf(
            "inverse-peritectic-compound",
            "partial-inverse-peritectic-compound",
            "partial-eutectoid-compound",
            "liquid-decreasing-solubility",
            "liquid-closed-solubility",
        )

        assertTrue("Missing complex families: ${required - ids}", ids.containsAll(required))
    }

    @Test
    fun `reference note diagrams remain in one exact review sequence`() {
        val expected = listOf(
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

        assertEquals(expected, REFERENCE_NOTE_DIAGRAM_IDS)
        assertEquals(
            "The Rules review grid must stop at diagram 28.",
            expected,
            RULE_CATALOGUE_ORDER,
        )
    }

    @Test
    fun `reaction boundaries share exact junctions and required edge topology`() {
        val issues = conceptDiagramJunctionIssues()

        assertTrue("Misaligned schematic junctions:\n${issues.joinToString("\n")}", issues.isEmpty())
    }

    @Test
    fun `diagram five peritectic invariant meets the B terminal boundary`() {
        val terminalNode = 144f to 40f
        val issues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf("compound-incongruent" to listOf(terminalNode)),
        )

        assertFalse(
            "Diagram 5 must share its declared $terminalNode node between the peritectic invariant and B terminal boundary.",
            issues.any { it.startsWith("compound-incongruent junction (144.0, 40.0)") },
        )
    }

    @Test
    fun `diagram twenty five matches the note monotectic and eutectic skeleton`() {
        val kind = "liquid-monotectic"

        assertEquals(
            listOf(
                ConceptReactionGeometry("monotectic", 62f, 108f, 144f, 46f),
                ConceptReactionGeometry("eutectic", 16f, 52f, 144f, 68f),
            ),
            conceptDiagramReactionGeometries(kind),
        )
        assertEquals(
            listOf(
                ConceptInvariantTopology("monotectic", 62f, 108f, 144f, 46f),
                ConceptInvariantTopology("eutectic", 16f, 52f, 144f, 68f),
            ),
            conceptDiagramInvariantTopologies(kind),
        )

        val issues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf(
                kind to listOf(
                    16f to 28f,
                    144f to 22f,
                    62f to 46f,
                    108f to 46f,
                    144f to 46f,
                    16f to 68f,
                    52f to 68f,
                    144f to 68f,
                ),
            ),
        )
        assertTrue(
            "Diagram 25 has a detached terminal, liquidus, binodal or invariant node:\n${issues.joinToString("\n")}",
            issues.isEmpty(),
        )
        assertTrue(
            "Diagram 25 invariants must span the three ordered phase compositions.",
            conceptDiagramInvariantTopologyIssues().isEmpty(),
        )
    }

    @Test
    fun `diagram twenty six matches the note syntectic and two terminal eutectics`() {
        val kind = "liquid-syntectic"
        val expected = listOf(
            ConceptInvariantTopology("syntectic", 58f, 80f, 104f, 46f),
            ConceptInvariantTopology("eutectic", 16f, 48f, 80f, 64f),
            ConceptInvariantTopology("eutectic", 80f, 116f, 144f, 72f),
        )

        assertEquals(
            listOf(
                ConceptReactionGeometry("syntectic", 58f, 80f, 104f, 46f),
                ConceptReactionGeometry("eutectic", 16f, 48f, 80f, 64f),
                ConceptReactionGeometry("eutectic", 80f, 116f, 144f, 72f),
            ),
            conceptDiagramReactionGeometries(kind),
        )
        assertEquals(expected, conceptDiagramInvariantTopologies(kind))
        assertEquals(
            "The source has one syntectic followed by distinct A-side and B-side eutectics.",
            listOf("syntectic", "eutectic", "eutectic"),
            expected.map { it.reactionType },
        )

        val reactionNodes = expected.flatMap { invariant ->
            listOf(
                invariant.leftComposition to invariant.temperatureY,
                invariant.reactionComposition to invariant.temperatureY,
                invariant.rightComposition to invariant.temperatureY,
            )
        }
        val issues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf(
                kind to reactionNodes + listOf(
                    16f to 26f,
                    144f to 24f,
                    80f to 96f,
                ),
            ),
        )
        assertTrue(
            "Diagram 26 has a detached terminal eutectic, liquidus, binodal or compound node:\n" +
                issues.joinToString("\n"),
            issues.isEmpty(),
        )
        assertTrue(
            "All three diagram 26 invariants must span their ordered phase compositions.",
            conceptDiagramInvariantTopologyIssues().isEmpty(),
        )
        assertEquals(
            "Only the syntectic should be circled on the syntectic teaching card.",
            listOf(80f to 46f),
            conceptDiagramOpenCirclePoints(kind),
        )
    }

    @Test
    fun `diagram twenty seven restores both stable terminal reactions and the metastable dome`() {
        val kind = "spinodal"

        assertEquals(
            listOf("monotectic", "eutectic"),
            conceptDiagramInvariantTopologies(kind).map { it.reactionType },
        )
        assertEquals(
            listOf("M56 96Q62 58 80 58Q98 58 104 96"),
            conceptDiagramDashedPathData(kind),
        )
        assertTrue(
            "Diagram 27 has a detached stable liquidus or invariant node.",
            conceptDiagramJunctionIssues().none { it.startsWith("$kind ") },
        )
    }

    @Test
    fun `diagram twenty eight nests the spinodal and restores both terminal reaction branches`() {
        val kind = "spinodal-liquid"

        assertEquals(
            listOf("monotectic", "eutectic"),
            conceptDiagramInvariantTopologies(kind).map { it.reactionType },
        )
        assertTrue(
            "Diagram 28 has a detached reaction or terminal node.",
            conceptDiagramJunctionIssues().none { it.startsWith("$kind ") },
        )
        assertTrue(
            "Diagram 28 has an invalid binodal and spinodal relationship.",
            conceptDiagramNestedDomeIssues(kind).isEmpty(),
        )
        assertTrue(
            "The spinodal card should mark only its filled critical point, not secondary invariants.",
            conceptDiagramOpenCirclePoints(kind).isEmpty(),
        )
    }

    @Test
    fun `diagram twenty three matches the note reaction sequence and joins every phase boundary`() {
        val kind = "partial-compound-peritectoid"
        val invariants = conceptDiagramInvariantTopologies(kind)

        assertEquals(
            "The note has one liquid eutectic, one central peritectoid and two terminal-side eutectoids.",
            listOf("eutectic", "peritectoid", "eutectoid", "eutectoid"),
            invariants.map { it.reactionType },
        )
        assertEquals(listOf(44f, 56f, 72f, 78f), invariants.map { it.temperatureY })
        assertTrue(
            "Every declared invariant must be an ordered horizontal span.",
            conceptDiagramInvariantTopologyIssues().isEmpty(),
        )

        val reactionNodes = invariants.flatMap { invariant ->
            listOf(
                invariant.leftComposition to invariant.temperatureY,
                invariant.reactionComposition to invariant.temperatureY,
                invariant.rightComposition to invariant.temperatureY,
            )
        }
        val junctionIssues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf(kind to reactionNodes),
        )
        assertTrue(
            "Diagram 23 has detached invariant, liquidus or solvus nodes:\n${junctionIssues.joinToString("\n")}",
            junctionIssues.isEmpty(),
        )
        assertEquals(
            "Only the central peritectoid should be circled on the peritectoid teaching card.",
            listOf(80f to 56f),
            conceptDiagramOpenCirclePoints(kind),
        )
        assertEquals(
            "Only the central peritectoid invariant should be red.",
            listOf("M64 56H96"),
            conceptDiagramAccentPathData(kind),
        )
        assertFalse(
            "The two-solid reactant field above the peritectoid must not be split by an internal boundary.",
            "M80 44V56" in conceptDiagramSkeletonPathData(kind),
        )
        val skeleton = conceptDiagramSkeletonPathData(kind)
        assertTrue(
            "The left eutectoid parent must be a finite phase wedge with two independent upper wings.",
            "M16 54Q32 62 48 72" in skeleton &&
                "M64 56Q54 64 48 72" in skeleton,
        )
        assertTrue(
            "The right eutectoid parent must be a finite phase wedge with two independent upper wings.",
            "M96 56Q106 66 112 78" in skeleton &&
                "M144 56Q128 66 112 78" in skeleton,
        )
        assertEquals(
            "Only the highlighted peritectoid reactant and product fields should be labelled.",
            listOf("α+β", "γ"),
            conceptDiagramTextValues(kind),
        )
        assertTrue(
            "The α+α′ field must be a closed wedge, not a label beside one boundary.",
            "M16 54Q24 64 30 72" in skeleton &&
                "M16 54Q32 62 48 72" in skeleton,
        )
        assertTrue(
            "The β+β′ field must be a closed wedge, not a label beside one boundary.",
            "M144 56Q136 68 130 78" in skeleton &&
                "M144 56Q128 66 112 78" in skeleton,
        )
        val hatchIssues = conceptDiagramHatchContainmentIssues(kind)
        assertTrue(
            "Diagram 23 hatch strokes must remain inside their miscibility regions:\n" +
                hatchIssues.joinToString("\n"),
            hatchIssues.isEmpty(),
        )
    }

    @Test
    fun `supersolidus compound polymorph does not kink the liquidus`() {
        val issues = conceptDiagramSmoothJunctionIssues()

        assertTrue("Non-smooth schematic junctions:\n${issues.joinToString("\n")}", issues.isEmpty())
    }

    @Test
    fun `diagram twenty separates both peritectoid reactants from its product`() {
        val kind = "partial-peritectoid"

        assertEquals(
            listOf(
                ConceptReactionGeometry("eutectic", 34f, 78f, 126f, 50f),
                ConceptReactionGeometry("peritectoid", 34f, 112f, 126f, 72f),
            ),
            conceptDiagramReactionGeometries(kind),
        )
        val peritectoid = conceptDiagramReactionGeometries(kind).last()
        assertTrue(
            "The beta-prime product must lie strictly between the alpha and beta reactant compositions.",
            peritectoid.leftCompositionX < peritectoid.middleCompositionX &&
                peritectoid.middleCompositionX < peritectoid.rightCompositionX,
        )
        assertTrue(
            "The beta-prime product must be B-rich, not a central intermediate phase.",
            peritectoid.middleCompositionX >
                (peritectoid.leftCompositionX + peritectoid.rightCompositionX) / 2f,
        )
        assertEquals(
            listOf(
                "M16 22Q50 30 78 50M144 24Q110 32 78 50",
                "M16 22Q24 38 34 50M144 24Q134 40 126 50",
                "M34 50H126",
                "M34 50V72M126 50V72",
                "M34 72H126",
                "M34 72Q30 84 28 96",
                "M126 72Q136 80 144 90",
                "M112 72Q128 82 144 90",
                "M112 72Q100 84 94 96",
            ),
            conceptDiagramSkeletonPathData(kind),
        )
        assertTrue(
            "Diagram 20 must connect distinct terminal reactants and both beta-prime product boundaries.",
            conceptDiagramJunctionIssues().none { it.startsWith("$kind ") },
        )
        assertEquals(
            "Only the physical beta-prime product composition is marked.",
            listOf(112f to 72f),
            conceptDiagramOpenCirclePoints(kind),
        )
        assertEquals(
            "Only the peritectoid invariant is highlighted; its phase-field boundaries remain black.",
            listOf("M34 72H126"),
            conceptDiagramAccentPathData(kind),
        )
        assertTrue(
            "Diagram 20 invariant compositions are unordered or missing their full horizontal:\n" +
                conceptDiagramInvariantTopologyIssues().joinToString("\n"),
            conceptDiagramInvariantTopologyIssues().isEmpty(),
        )
        assertTrue(
            "Diagram 20 hatching spills outside a single-phase field:\n" +
                conceptDiagramHatchContainmentIssues(kind).joinToString("\n"),
            conceptDiagramHatchContainmentIssues(kind).isEmpty(),
        )
    }

    @Test
    fun `diagram twenty two preserves the three reference reactions and connected phase fields`() {
        val kind = "partial-compound-incongruent"
        val reactions = conceptDiagramReactionGeometries(kind)
        assertEquals(
            listOf("peritectic", "eutectoid", "eutectic"),
            reactions.map { it.reaction },
        )
        val peritectic = reactions.first()
        assertTrue(
            "The intermediate product composition must lie inside the peritectic horizontal.",
            peritectic.leftCompositionX < peritectic.middleCompositionX &&
                peritectic.middleCompositionX < peritectic.rightCompositionX,
        )
        val productToken =
            "M${peritectic.middleCompositionX.toInt()} ${peritectic.temperatureY.toInt()}"
        val liquidToken =
            "${peritectic.rightCompositionX.toInt()} ${peritectic.temperatureY.toInt()}"
        val skeleton = conceptDiagramSkeletonPathData(kind)
        assertEquals(
            "Both boundaries of the intermediate field must taper to the peritectic product composition.",
            2,
            skeleton.count { it.startsWith(productToken) },
        )
        assertTrue(
            "The liquidus must terminate at the distinct liquid composition of the peritectic.",
            liquidToken in skeleton.first(),
        )
        assertFalse(
            "The intermediate product composition must not be promoted to a liquidus maximum.",
            productToken.removePrefix("M") in skeleton.first(),
        )
        assertTrue(
            "Liquidus and solidus must meet at the single A melting point before diverging toward their peritectic compositions.",
            "M16 20Q44 30 72 40" in skeleton,
        )
        assertEquals(
            "Exactly the liquidus and solidus must leave the A melting point.",
            2,
            skeleton.count { it.startsWith("M16 20") },
        )
        assertTrue(
            "The eutectoid must form a complete V below the solidus and meet the A terminal at lower temperature.",
            "M16 48Q36 50 54 58Q62 48 72 40" in skeleton,
        )
        assertFalse(
            "The A melting point must not be connected directly through the eutectoid.",
            skeleton.any { it.startsWith("M16 20") && "54 58" in it },
        )
        assertTrue(
            "The eutectoid temperature must remain below the A-side solidus and peritectic.",
            reactions.first { it.reaction == "eutectoid" }.temperatureY >
                reactions.first { it.reaction == "peritectic" }.temperatureY,
        )

        val issues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf(
                kind to listOf(
            16f to 20f, 16f to 48f, 144f to 24f,
                    72f to 40f, 80f to 40f, 96f to 40f,
                    30f to 58f, 54f to 58f, 64f to 58f,
                    104f to 70f, 112f to 70f, 126f to 70f,
                ),
            ),
        )

        assertTrue(
            "Diagram 22 has a detached boundary or incorrect invariant:\n${issues.joinToString("\n")}",
            issues.isEmpty(),
        )
    }

    @Test
    fun `diagram twenty four keeps the secondary solution distinct from its peritectic liquid`() {
        val kind = "secondary"

        assertTrue(
            "Diagram 24 teaches the secondary-solution geometry without phase labels.",
            conceptDiagramTextValues(kind).isEmpty(),
        )
        assertEquals(
            "The note has a peritectic on the A side, a eutectic on the B side, " +
                "and a subsolidus eutectoid beneath the secondary solution.",
            listOf(
                ConceptReactionGeometry("peritectic", 36f, 66f, 78f, 42f),
                ConceptReactionGeometry("eutectic", 96f, 112f, 126f, 58f),
                ConceptReactionGeometry("eutectoid", 30f, 80f, 126f, 78f),
            ),
            conceptDiagramReactionGeometries(kind),
        )
        assertEquals(
            listOf(
                "M16 18Q44 24 78 42Q96 46 112 58Q128 48 144 54",
                "M16 18Q30 32 36 42Q34 64 30 78Q26 88 24 96",
                "M144 54Q134 56 126 58Q126 68 126 78Q132 88 136 96",
                "M36 42H78M96 58H126M30 78H126",
                "M66 42Q82 48 96 58L80 78L66 42",
            ),
            conceptDiagramSkeletonPathData(kind),
        )
        val peritectic = conceptDiagramReactionGeometries(kind).first()
        assertTrue(
            "The gamma product must lie strictly between alpha and liquid at the peritectic.",
            peritectic.leftCompositionX < peritectic.middleCompositionX &&
                peritectic.middleCompositionX < peritectic.rightCompositionX,
        )
        assertFalse(
            "The liquidus must not pass through the gamma product composition.",
            conceptDiagramSkeletonPathData(kind).first().contains("66 42"),
        )
        assertTrue(
            "The peritectic horizontal must continue beyond gamma to the distinct liquid composition.",
            conceptDiagramSkeletonPathData(kind).any { "M36 42H78" in it },
        )

        val issues = conceptDiagramJunctionIssues(
            additionalRequiredJunctions = mapOf(
                kind to listOf(
                    16f to 18f,
                    36f to 42f,
                    66f to 42f,
                    78f to 42f,
                    96f to 58f,
                    112f to 58f,
                    126f to 58f,
                    30f to 78f,
                    80f to 78f,
                    126f to 78f,
                    144f to 54f,
                ),
            ),
        )

        assertTrue(
            "Diagram 24 has a collapsed peritectic or detached phase boundary:\n" +
                issues.joinToString("\n"),
            issues.isEmpty(),
        )
        assertTrue(
            "Diagram 24 invariant phase compositions are not ordered or do not span their tie-lines:\n" +
                conceptDiagramInvariantTopologyIssues().joinToString("\n"),
            conceptDiagramInvariantTopologyIssues().isEmpty(),
        )
        assertTrue(
            "Diagram 24 hatching spills outside a solid-solution phase field:\n" +
                conceptDiagramHatchContainmentIssues(kind).joinToString("\n"),
            conceptDiagramHatchContainmentIssues(kind).isEmpty(),
        )
    }

    @Test
    fun `solid solution fields keep note density hatching`() {
        val issues = conceptDiagramTextureIssues()

        assertTrue("Under-textured schematic fields:\n${issues.joinToString("\n")}", issues.isEmpty())
    }
}
