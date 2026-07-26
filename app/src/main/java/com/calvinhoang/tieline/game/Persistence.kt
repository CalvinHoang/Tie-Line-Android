package com.calvinhoang.tieline.game

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.CONSTRUCTION_VERSION
import com.calvinhoang.tieline.core.Difficulty
import com.calvinhoang.tieline.core.pauseTimer
import com.calvinhoang.tieline.core.resumeTimer
import kotlinx.coroutines.flow.first
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64

private val Context.tieLineDataStore by preferencesDataStore(name = "tie_line_full_1")

data class GameSettings(
    val theme: String = "light",
    val reducedMotion: Boolean = false,
    val leftHanded: Boolean = false,
) : Serializable

data class SolveRecord(
    val puzzleId: String,
    val seed: UInt,
    val difficulty: Difficulty,
    val family: String,
    val outcome: String,
    val scored: Boolean,
    val noError: Boolean,
    val elapsedMilliseconds: Long,
    val submissions: Int,
    val completedAt: String,
) : Serializable

data class PlayerProfile(
    val version: Int = 1,
    val lastDifficulty: Difficulty = "normal",
    val onboardingComplete: Boolean = false,
    val settings: GameSettings = GameSettings(),
    val history: List<SolveRecord> = emptyList(),
) : Serializable

fun defaultProfile() = PlayerProfile()

data class HomePersistenceState(
    val profile: PlayerProfile,
    val resumableDifficulties: Set<Difficulty>,
)

data class DifficultyStatistics(
    val solved: Int,
    val noErrorRate: Int,
    val bestTimeMilliseconds: Long?,
)

fun statisticsFor(history: List<SolveRecord>, difficulty: Difficulty): DifficultyStatistics {
    val solved = history.filter { it.difficulty == difficulty && it.outcome == "solved" && it.scored }
    return DifficultyStatistics(
        solved = solved.size,
        noErrorRate = if (solved.isEmpty()) 0 else solved.count { it.noError } * 100 / solved.size,
        bestTimeMilliseconds = solved.minOfOrNull { it.elapsedMilliseconds },
    )
}

fun PlayerProfile.withRecord(record: SolveRecord): PlayerProfile =
    if (history.any { it.puzzleId == record.puzzleId }) this
    else copy(history = (history + record).takeLast(200))

private fun encode(value: Serializable): String {
    val bytes = ByteArrayOutputStream().use { buffer ->
        ObjectOutputStream(buffer).use { it.writeObject(value) }
        buffer.toByteArray()
    }
    return Base64.getEncoder().encodeToString(bytes)
}

private inline fun <reified T> decode(value: String?): T? = try {
    if (value == null) null else ObjectInputStream(ByteArrayInputStream(Base64.getDecoder().decode(value))).use { it.readObject() as? T }
} catch (_: Exception) {
    null
}

/** Native DataStore equivalent of game/persistence.ts. */
class GamePersistence(context: Context) {
    private val store = context.applicationContext.tieLineDataStore
    private val profileKey = stringPreferencesKey("profile")
    private fun constructionKey(difficulty: Difficulty) = stringPreferencesKey("construction:$difficulty")
    private fun seedKey(difficulty: Difficulty) = stringPreferencesKey("seed:$difficulty")

    /**
     * Reads the home-screen persistence state from one DataStore snapshot.
     * Startup previously collected the same flow once for the profile and
     * another three times for resume flags.
     */
    suspend fun loadHomeState(difficulties: Collection<Difficulty>): HomePersistenceState {
        val preferences = runCatching { store.data.first() }.getOrNull()
        val stored = runCatching { decode<PlayerProfile>(preferences?.get(profileKey)) }.getOrNull()
        val profile = if (stored == null || stored.version != 1) {
            defaultProfile()
        } else {
            stored.copy(lastDifficulty = if (stored.lastDifficulty == "advanced") "hard" else stored.lastDifficulty)
        }
        val resumable = if (preferences == null) {
            emptySet()
        } else {
            difficulties.filterTo(mutableSetOf()) { difficulty ->
                decode<ConstructionState>(preferences[constructionKey(difficulty)])
                    ?.let(::constructionHasProgress) == true
            }
        }
        return HomePersistenceState(profile, resumable)
    }

    suspend fun loadProfile(): PlayerProfile = loadHomeState(emptyList()).profile

    suspend fun saveProfile(profile: PlayerProfile) {
        runCatching { store.edit { it[profileKey] = encode(profile.copy(history = profile.history.takeLast(200))) } }
    }

    suspend fun saveConstruction(state: ConstructionState, difficulty: Difficulty = "normal", now: Long = System.currentTimeMillis()) {
        runCatching { store.edit { it[constructionKey(difficulty)] = encode(pauseTimer(state, now)) } }
    }

    suspend fun hasResumableConstruction(difficulty: Difficulty = "normal"): Boolean = runCatching {
        decode<ConstructionState>(store.data.first()[constructionKey(difficulty)])?.let(::constructionHasProgress) == true
    }.getOrDefault(false)

    suspend fun loadConstruction(puzzleId: String, difficulty: Difficulty = "normal", now: Long = System.currentTimeMillis()): ConstructionState? = runCatching {
        decode<ConstructionState>(store.data.first()[constructionKey(difficulty)])
            ?.takeIf { constructionCompatible(it, puzzleId) }
            ?.let { resumeTimer(it, now) }
    }.getOrNull()

    suspend fun clearConstruction(difficulty: Difficulty = "normal") {
        runCatching { store.edit { it.remove(constructionKey(difficulty)) } }
    }

    suspend fun loadPuzzleSeed(difficulty: Difficulty = "normal"): UInt? = runCatching {
        store.data.first()[seedKey(difficulty)]?.toULongOrNull()?.takeIf { it <= UInt.MAX_VALUE.toULong() }?.toUInt()
    }.getOrNull()

    suspend fun savePuzzleSeed(seed: UInt, difficulty: Difficulty = "normal") {
        runCatching { store.edit { it[seedKey(difficulty)] = seed.toString() } }
    }
}

fun constructionCompatible(state: ConstructionState, puzzleId: String): Boolean =
    state.version == CONSTRUCTION_VERSION && state.puzzleId == puzzleId

fun constructionHasProgress(state: ConstructionState): Boolean {
    if (state.solved || state.revealed || (state.metrics.scoredAttemptEnded && !state.metrics.continuingUnscored)) return false
    return state.metrics.submitCount > 0 || state.metrics.pointMoveCount > 0 || state.metrics.geometryDeleteCount > 0 ||
        state.metrics.phaseDeleteCount > 0 || state.metrics.undoCount > 0 || state.cells.any { it.phaseOrder.isNotEmpty() }
}

fun currentStreak(history: List<SolveRecord>, today: LocalDate = LocalDate.now()): Int {
    val dates = history.asSequence().filter { it.outcome == "solved" && it.scored }.mapNotNull {
        runCatching { Instant.parse(it.completedAt).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrNull()
    }.toSet()
    var cursor = today; var streak = 0
    while (cursor in dates) { streak += 1; cursor = cursor.minusDays(1) }
    return streak
}
