package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// Translation of src/domain/phase-identity.test.ts and phase-identity-adapter.test.ts cases
// not already covered by PhaseIdentityParityTest / PhaseIdentityAdapterParityTest.
class PhaseIdentitySourceSuiteParityTest {
    private fun facts(
        key: String,
        composition: Double,
        touchesA: Boolean = false,
        touchesB: Boolean = false,
        site: String? = null,
        fixed: Double? = null,
        temperature: String? = null,
        derivativeOf: String? = null,
        liquidRole: String? = null,
        anchored: Boolean? = null,
    ) = InferredPhaseFacts(key, touchesA, touchesB, composition, site, fixed, temperature, derivativeOf, liquidRole, anchored)

    private fun phase(
        key: String,
        contract: String,
        state: String = "solid-solution",
        family: String? = null,
        temperature: String? = null,
        formula: String? = null,
        relationship: PhaseRelationship? = null,
    ) = SemanticPhaseRecord(key, state, contract, temperature, family, formula, relationship)

    @Test fun derivesTerminalRolesInteriorGammaAndOneAutomorphism() {
        val plan = derivePhaseIdentity(
            listOf(phase("left terminal", "a-terminal"), phase("peritectic product", "intermediate"), phase("right polymorph", "b-terminal")),
            listOf(
                facts("left terminal", 4.0, touchesA = true),
                facts("peritectic product", 54.0),
                facts("right polymorph", 94.0, touchesB = true),
            ),
        )
        assertEquals(
            listOf(
                Triple("left-terminal", "α", "a-terminal"),
                Triple("peritectic-product", "γ", "intermediate"),
                Triple("right-polymorph", "β", "b-terminal"),
            ),
            plan.phases.map { Triple(it.id, it.symbol, it.compositionRole) },
        )
        assertEquals(1, plan.answerAutomorphisms.size)
    }

    @Test fun unanchoredPolymorphSwapMapsEachIdentityToTheOther() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("high solid", "complete-range", family = "complete polymorph", temperature = "high-temperature"),
                phase("low solid", "complete-range", family = "complete polymorph", temperature = "low-temperature"),
            ),
            listOf(
                facts("high solid", 50.0, touchesA = true, touchesB = true, temperature = "high-temperature"),
                facts("low solid", 50.0, touchesA = true, touchesB = true, temperature = "low-temperature"),
            ),
        )
        assertEquals(2, plan.answerAutomorphisms.size)
        val swapped = plan.answerAutomorphisms[1]
        assertEquals("high-solid", swapped["low-solid"])
        assertEquals("low-solid", swapped["high-solid"])
    }

    @Test fun numbersIntermediateIdentitiesLeftToRightIndependentlyOfInputOrder() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("right compound", "fixed-composition", state = "line-compound", formula = "AB₃"),
                phase("left compound", "fixed-composition", state = "line-compound", formula = "AB"),
            ),
            listOf(
                facts("right compound", 75.0, site = "AB3", fixed = 75.0),
                facts("left compound", 50.0, site = "AB", fixed = 50.0),
            ),
        )
        assertEquals("γ", plan.phases.single { it.sourceKey == "left compound" }.symbol)
        assertEquals("δ", plan.phases.single { it.sourceKey == "right compound" }.symbol)
    }

    @Test fun alignsFixedCompositionPolymorphsAtOneSiteWithOneUnanchoredGlobalSwap() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("low AB", "fixed-composition", state = "line-compound", family = "AB polymorph", temperature = "low-temperature", formula = "AB"),
                phase("high AB", "fixed-composition", state = "line-compound", family = "AB polymorph", temperature = "high-temperature", formula = "AB"),
            ),
            listOf(
                facts("low AB", 50.0, site = "AB", fixed = 50.0, temperature = "low-temperature"),
                facts("high AB", 50.0, site = "AB", fixed = 50.0, temperature = "high-temperature"),
            ),
        )
        assertEquals(listOf("γ", "γ′"), plan.phases.map { it.symbol })
        assertEquals(2, plan.answerAutomorphisms.size)
    }

    @Test fun formsACartesianProductOfIndependentSwapsThatRemainGloballyBijective() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("full low", "complete-range", family = "full", temperature = "low-temperature"),
                phase("full high", "complete-range", family = "full", temperature = "high-temperature"),
                phase("site low", "fixed-composition", state = "line-compound", family = "site", temperature = "low-temperature"),
                phase("site high", "fixed-composition", state = "line-compound", family = "site", temperature = "high-temperature"),
            ),
            listOf(
                facts("full low", 50.0, touchesA = true, touchesB = true, temperature = "low-temperature"),
                facts("full high", 50.0, touchesA = true, touchesB = true, temperature = "high-temperature"),
                facts("site low", 60.0, site = "site", fixed = 60.0, temperature = "low-temperature"),
                facts("site high", 60.0, site = "site", fixed = 60.0, temperature = "high-temperature"),
            ),
        )
        assertEquals(4, plan.answerAutomorphisms.size)
        for (mapping in plan.answerAutomorphisms) {
            assertEquals(plan.phases.size, mapping.values.toSet().size)
            assertTrue(mapping.getValue("full-low").startsWith("full-"))
            assertTrue(mapping.getValue("site-low").startsWith("site-"))
        }
    }

    private fun expectRejection(phases: List<SemanticPhaseRecord>, inferred: List<InferredPhaseFacts>, rule: String) {
        try {
            derivePhaseIdentity(phases, inferred)
            fail("Expected the identity contract to be rejected with $rule")
        } catch (error: PhaseIdentityError) {
            assertTrue("$rule in ${error.issues.map { it.ruleId }}", error.issues.any { it.ruleId == rule })
        }
    }

    @Test fun rejectsDeclaredTerminalRoleContradictingEdgeIncidence() {
        expectRejection(
            listOf(phase("wrong side", "a-terminal")),
            listOf(facts("wrong side", 95.0, touchesB = true)),
            "composition-contract-mismatch",
        )
    }

    @Test fun rejectsTemperatureContractContradictingReconstructedOrdering() {
        expectRejection(
            listOf(phase("solid", "complete-range", temperature = "low-temperature")),
            listOf(facts("solid", 50.0, touchesA = true, touchesB = true, temperature = "high-temperature")),
            "temperature-contract-mismatch",
        )
    }

    @Test fun rejectsOrderedDerivativeAtAnotherCompositionDomain() {
        expectRejection(
            listOf(
                phase("base", "a-terminal", family = "f"),
                phase("ordered", "b-terminal", family = "f", relationship = PhaseRelationship("ordered-derivative", "base")),
            ),
            listOf(
                facts("base", 5.0, touchesA = true),
                facts("ordered", 95.0, touchesB = true, derivativeOf = "base"),
            ),
            "derivative-domain-mismatch",
        )
    }

    @Test fun rejectsFixedPolymorphsClaimingOneSiteAtDifferentCompositions() {
        expectRejection(
            listOf(
                phase("one", "fixed-composition", state = "line-compound", family = "f", temperature = "low-temperature"),
                phase("two", "fixed-composition", state = "line-compound", family = "f", temperature = "high-temperature"),
            ),
            listOf(
                facts("one", 40.0, site = "same", fixed = 40.0, temperature = "low-temperature"),
                facts("two", 41.0, site = "same", fixed = 41.0, temperature = "high-temperature"),
            ),
            "fixed-site-misalignment",
        )
    }

    @Test fun adapterNormalizesEveryCurrentGeneratedFamilyAcrossManySeeds() {
        val pools: Map<String, List<(UInt) -> GeneratedRound>> = mapOf(
            "easy" to listOf(
                { generateCompoundRound(it, "easy") },
                { generateIncongruentCompoundRound(it, "easy") },
                { generateLimitedRound(it, "easy") },
                { generateSimpleRound(it) },
                { generatePeritectoidSystem(it, "easy") },
                { generateSubsolidusPolymorph(it, "easy") },
                { generateCompleteSolidDecompositionRound(it, "easy", "eutectoid") },
            ),
            "normal" to listOf(
                { generateCompoundRound(it, "normal") },
                { generateIncongruentCompoundRound(it, "normal") },
                { generateLimitedRound(it, "normal") },
                { generatePeritectoidSystem(it, "normal") },
                { generateSubsolidusPolymorph(it, "normal") },
                { generateCoupledEutecticPeritectic(it, "normal") },
                { generateSuperlatticeSolution(it, "normal") },
                { generateCompleteSolidDecompositionRound(it, "normal", "eutectoid") },
                { generateCompleteSolidDecompositionRound(it, "normal", "monotectoid") },
                { generateCompleteSolidDecompositionRound(it, "normal", "metatectic") },
            ),
            "hard" to listOf({ generateRuleComposedRound(it, "hard") }),
        )
        for ((difficulty, pool) in pools) {
            pool.forEachIndexed { familyIndex, generator ->
                for (sample in 0 until 12) {
                    val seed = (sample * pool.size + familyIndex).toUInt()
                    val round = generator(seed)
                    val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
                    val puzzle = adapted.puzzle; val solution = adapted.solution
                    val defined = puzzle.phases.map { it.id }.toSet()
                    val referenced = solution.expectedFields.flatMap { it.expectedAssemblage } + solution.invariants.flatMap { invariant ->
                        invariant.expectedAssemblage + (invariant.reactantPhaseIds ?: emptyList()) + (invariant.productPhaseIds ?: emptyList()) + (invariant.phaseCompositionRoleIds?.keys ?: emptySet())
                    }
                    assertTrue("$difficulty $seed ${round.family}", referenced.all { it in defined })
                    assertTrue("$difficulty $seed ${round.family}", puzzle.phases.all { it.symbol.isNotEmpty() })
                    val audit = auditPhaseEquilibria(puzzle, solution)
                    assertEquals("$difficulty $seed ${round.family}: ${audit.violations.joinToString { it.ruleId }}", emptyList<RuleViolation>(), audit.violations)
                }
            }
        }
    }
}
