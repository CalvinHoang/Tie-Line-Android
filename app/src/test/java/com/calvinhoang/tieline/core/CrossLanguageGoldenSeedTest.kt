package com.calvinhoang.tieline.core

import org.junit.Assert.assertTrue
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

    @Test fun androidRoundsMatchPinnedSourceOrDocumentedCorrections() {
        val sourceHashes = listOf(
            Triple(0u, "easy", "7560eca91b9c3c6cdc9070a219bd9631ff733abe737cfb4aa1e5073d96c00e37"),
            Triple(1u, "easy", "44f56a1f0633075f67b46d4be2cec3865f136928555173c1f26b2cf4e8a29d49"),
            Triple(2u, "easy", "0bc19e2a5892c3b3a23f7a1e8732d2fa0e60a03b72d9e2577956d863bff1808e"),
            Triple(3u, "easy", "c59f45aafd99e931b23b05ea543cf5c0e64d57f4d6ba013f3ca8402c16958396"),
            Triple(5u, "easy", "4d6a33a6450b5948f37a7b4a7320d4eced2e52053adcf6ca17cb4c108b90b6e4"),
            Triple(11u, "easy", "f2fc76cc977d7d33d50f3d07e557e909e0e143c4d337fde9745e8ea3e4dd1127"),
            Triple(97u, "easy", "c596d8fe83080c0b970170f156919cde36b8dd268e2721a69795861467b990c2"),
            Triple(1234u, "easy", "51de2e1fbf4522c5ad96dfdd8852101b5bffc687b1401863f98dbcaf32c92b0d"),
            Triple(987_654u, "easy", "c0ef8d042f101dfb4fdc72e3fa5b1ad0971ceda7c457e3666f44357642a6fa7a"),
            Triple(2_147_483_648u, "easy", "18234cb6c6b8d0437f4cb9756f96c0fc4bfb5b6315d6076cbbe4e19fb7d7cb8e"),
            Triple(4u, "normal", "b7d10942dc34c98f3deafde8126a900ab0276044d62fde3c8fb031f13f21b8a3"),
            Triple(6u, "normal", "e44cf9e298bc9c778f1f1498343df84e7781c6b87af067d9f21c1a5fcc93e437"),
            Triple(8u, "normal", "eb8b62a2239b0280881ccf9d00e5c5946bcf50921df244fe631448cd1a4d1fb5"),
            Triple(13u, "normal", "783a1ddd7e86a2f513cc7a81d9ac9288811cd0ce1b819080bf1a264de20ca81e"),
            Triple(42u, "normal", "283ad59720738ef744698e8813dfb95a5b0bf00db51ef58bdf4bc3c5d8d96e96"),
            Triple(77u, "normal", "5085599ba1f525263d5b8172483629a0c6c464b4585c1f843f6e95fe537b0eea"),
            Triple(31_337u, "normal", "d8989005368ed45e63b5a709e31217b981c80136e410f3ad6532d351d6846e09"),
            Triple(20_260_719u, "normal", "aacf7bc46e044a7e7e247cb349bd562cfe655cf04b70b3c0a5b9103225f50970"),
            Triple(2_147_483_647u, "normal", "e558c4404198050945a2bd8b46866920b58d40d563424327479a39916d219114"),
            Triple(4_000_000_000u, "normal", "a3ea3992564b077c06476ddcb683615c43fcccfa6fa25ad8d1a57a9109aab445"),
            Triple(7u, "hard", "76a9dbaa2fa1a49901f30c9b6a9f81111ec7d4a534d2660ef87599ea4922142e"),
            Triple(9u, "hard", "5c921c4c12a905d1147f361ca75ebd20fad17aa2755774e4c469ef6bd56b6db7"),
            Triple(10u, "hard", "da62746290501aec279c3df7afe81857b0eb96836356065fd8a980460534e5e8"),
            Triple(21u, "hard", "d104208a37d2133a362cd216dfb0a23159294b329519ba23448ef715a033ac3c"),
            Triple(99u, "hard", "38164c91982bfedafadf9fd88b49049eb6d4040f77f926c44dd4d0392aba203b"),
            Triple(555u, "hard", "c2d6fe381d76a83315d7c555a8a84501ccf19f7329164bedd3121422608988f6"),
            Triple(8_675_309u, "hard", "25b75767e0924787d938e818bd9d58497cd60715b2f59061581fa720f12777d9"),
            Triple(123_456_789u, "hard", "037ecf5d1154586cbf078886b39273c3602f3e01f36fd5baefc89688094ddc06"),
            Triple(3_000_000_000u, "hard", "ad11be747dd14850befb724bac8ffce6ecedf0f3f497162d786784f59bf88b9c"),
            Triple(UInt.MAX_VALUE, "hard", "c433e95b89353c6192906041968a51320b4c63948cf10a80c525010efd465726"),
        )

        // These source seeds exercise the deliberate terminal-solution seam
        // repair documented in SOURCE_PARITY.md. Their Android hashes pin the
        // corrected topology; every other seed must remain byte-identical to
        // the TypeScript source hash above.
        val correctedAndroidHashes = mapOf(
            Pair(77u, "normal") to "03376de6c4aa87ffc2421edbd1659e681b4a36ea43e4a9a951ea07642d44ae78",
            Pair(21u, "hard") to "d32bc1666322a738b921b47bc89f82c4ff85b381c193be7ecd8f0558c9388237",
        )

        val mismatches = sourceHashes.mapNotNull { (seed, difficulty, sourceHash) ->
            val canonical = fingerprint(generateRound(seed, difficulty))
            if (System.getProperty("golden.verbose") == "true") println("GOLDEN[$difficulty:$seed]=$canonical")
            val actualHash = sha256(canonical)
            val expectedHash = correctedAndroidHashes[Pair(seed, difficulty)] ?: sourceHash
            if (actualHash == expectedHash) null else "$difficulty seed $seed expected $expectedHash but was $actualHash"
        }
        assertTrue(mismatches.joinToString("\n"), mismatches.isEmpty())
    }
}
