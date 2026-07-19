package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest
import java.util.Locale

class CrossLanguageGoldenSeedTest {
    private fun fixed(value: Double) = String.format(Locale.US, "%.6f", value)
    private fun nullable(value: String?) = value ?: "~"
    private fun nullable(value: Boolean?) = value?.toString() ?: "~"
    private fun nullable(value: Double?) = value?.let(::fixed) ?: "~"
    private fun nullableList(value: List<String>?) = value?.joinToString(",") ?: "~"
    private fun nullableMap(value: Map<String, String>?) = value?.toSortedMap()?.entries?.joinToString(",") { "${it.key}=${it.value}" } ?: "~"
    private fun incidence(value: InvariantIncidence?) = value?.let { item ->
        "above:${item.above.joinToString(";") { it.joinToString("+") }};below:${item.below.joinToString(";") { it.joinToString("+") }}"
    } ?: "~"

    private fun fingerprint(round: GeneratedRound): String {
        val phases = round.puzzle.phases.joinToString("|") { phase ->
            listOf(
                phase.id, phase.symbol, phase.name, phase.kind, phase.required.toString(),
                nullable(phase.compositionGroupId), nullable(phase.phaseFamilyId), nullable(phase.compositionRole),
                nullable(phase.temperatureRole), nullable(phase.labelEquivalenceGroup), nullable(phase.compositionSiteId),
                nullable(phase.fixedCompositionBPercent), nullable(phase.intermediateThermalMode), nullable(phase.partialSolubility),
            ).joinToString(":")
        }
        val sites = round.puzzle.intermediateCompositions.joinToString("|") { site ->
            "${site.id}:${site.label}:${fixed(site.compositionBPercent)}:${site.phaseIds.joinToString("+")}"
        }
        val labels = round.puzzle.diagramLabels.joinToString("|") { label ->
            listOf(label.id, label.symbol, label.name, label.phaseIds.joinToString("+"), label.scope, label.colorPhaseId, nullable(label.labelEquivalenceGroup)).joinToString(":")
        }
        val points = round.solution.points.joinToString("|") { item ->
            "${item.roleId}:${fixed(item.point.compositionBPercent)},${fixed(item.point.temperatureCelsius)}"
        }
        val curves = round.solution.curves.joinToString("|") { curve ->
            listOf(
                "${curve.startRoleId}>${curve.endRoleId}",
                "${fixed(curve.recommendedControl.compositionBPercent)},${fixed(curve.recommendedControl.temperatureCelsius)}",
                nullable(curve.semanticRole), nullable(curve.boundaryKind), nullable(curve.compositionSiteId), nullable(curve.fieldBoundary),
            ).joinToString(":")
        }
        val invariants = round.solution.invariants.joinToString("|") { item ->
            listOf(
                "${item.startRoleId}>${item.interiorRoleIds.joinToString(",")}>${item.endRoleId}", fixed(item.temperatureCelsius),
                item.expectedAssemblage.joinToString("+"), item.reactionType, incidence(item.incidence),
                nullableList(item.reactantPhaseIds), nullableList(item.productPhaseIds),
                nullableMap(item.phaseCompositionRoleIds), nullableMap(item.participantNotation),
            ).joinToString(":")
        }
        val fields = round.solution.expectedFields.joinToString("|") { item ->
            listOf(
                item.role, item.expectedAssemblage.joinToString("+"), nullableList(item.expectedLabelIds),
                "${fixed(item.witnessPoint.compositionBPercent)},${fixed(item.witnessPoint.temperatureCelsius)}", nullable(item.texture),
            ).joinToString(":")
        }
        return listOf(round.family, round.puzzle.id, round.puzzle.expectedFieldCount, phases, sites, labels, points, curves, invariants, fields).joinToString("#")
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    @Test fun androidRoundsMatchTypeScriptGoldenSeeds() {
        val sourceHashes = listOf(
            Triple(0u, "easy", "7560eca91b9c3c6cdc9070a219bd9631ff733abe737cfb4aa1e5073d96c00e37"),
            Triple(1u, "easy", "44f56a1f0633075f67b46d4be2cec3865f136928555173c1f26b2cf4e8a29d49"),
            Triple(42u, "normal", "283ad59720738ef744698e8813dfb95a5b0bf00db51ef58bdf4bc3c5d8d96e96"),
            Triple(20_260_719u, "normal", "aacf7bc46e044a7e7e247cb349bd562cfe655cf04b70b3c0a5b9103225f50970"),
            Triple(7u, "hard", "76a9dbaa2fa1a49901f30c9b6a9f81111ec7d4a534d2660ef87599ea4922142e"),
            Triple(UInt.MAX_VALUE, "hard", "c433e95b89353c6192906041968a51320b4c63948cf10a80c525010efd465726"),
        )

        sourceHashes.forEach { (seed, difficulty, expectedHash) ->
            val canonical = fingerprint(generateRound(seed, difficulty))
            if (System.getProperty("golden.verbose") == "true") println("GOLDEN[$difficulty:$seed]=$canonical")
            assertEquals("$difficulty seed $seed", expectedHash, sha256(canonical))
        }
    }
}
