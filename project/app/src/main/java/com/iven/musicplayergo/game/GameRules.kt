package com.iven.musicplayergo.game

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Central defaults for first-round play; keep prototype tuning out of UI and collision code. */
data class GameTuning(
    val perfectWindowMs: Long = 45,
    val greatWindowMs: Long = 80,
    val goodWindowMs: Long = 130,
    val initialRhythmHp: Int = 100,
    val rhythmMissHpLoss: Int = 10,
    val scorePerRhythmNote: Int = 1_000,
    val perfectWeight: Float = 1f,
    val greatWeight: Float = .8f,
    val goodWeight: Float = .5f,
    val missWeight: Float = 0f,
    val comboBonusPerHit: Float = .01f,
    val comboMultiplierCap: Float = 2f,
    val initialRunnerHp: Int = 1,
    val runnerCollisionHpLoss: Int = 1,
    val runnerAvoidScore: Int = 100,
    val runnerCollisionScoreLoss: Int = 100,
    val runnerReactionTimeMs: Long = 1_000,
    val runnerGuardDurationMs: Long = 450,
    val runnerJumpShortMs: Long = 350,
    val runnerJumpLongMs: Long = 700,
    val runnerDeflectFadeMs: Long = 350,
    val calmSpeedMultiplier: Float = .90f,
    val energeticSpeedMultiplier: Float = 1.10f,
    val calmBeatDensityMultiplier: Float = .75f,
    val energeticBeatDensityMultiplier: Float = 1.10f
) {
    init {
        require(perfectWindowMs <= greatWindowMs && greatWindowMs <= goodWindowMs)
        require(initialRhythmHp > 0 && initialRunnerHp > 0)
        require(rhythmMissHpLoss >= 0 && runnerCollisionHpLoss >= 0)
        require(runnerReactionTimeMs > 0)
    }
}

data class GameplayTuning(val speedMultiplier: Float, val beatDensityMultiplier: Float)

fun gameplayTuningFor(moodLabel: String?, tuning: GameTuning = GameTuning()): GameplayTuning {
    return when (moodLabel?.lowercase()) {
        "calm", "relaxing", "soft", "slow", "meditative" -> GameplayTuning(
            tuning.calmSpeedMultiplier, tuning.calmBeatDensityMultiplier
        )
        "energetic", "fast", "upbeat", "party", "powerful" -> GameplayTuning(
            tuning.energeticSpeedMultiplier, tuning.energeticBeatDensityMultiplier
        )
        else -> GameplayTuning(1f, 1f)
    }
}

fun judgeRhythmHit(deltaMs: Long, tuning: GameTuning = GameTuning()): Judgment = when {
    abs(deltaMs) <= tuning.perfectWindowMs -> Judgment.PERFECT
    abs(deltaMs) <= tuning.greatWindowMs -> Judgment.GREAT
    abs(deltaMs) <= tuning.goodWindowMs -> Judgment.GOOD
    else -> Judgment.MISS
}

/** Pure score/HP state: callers send judgments here; presentation never changes game state. */
class RhythmScoreState(private val ruleSet: RuleSet, private val tuning: GameTuning = GameTuning()) {
    private var score = 0
    private var hp = tuning.initialRhythmHp
    private var combo = 0
    private var maxCombo = 0
    private var weightedPoints = 0.0
    private var noteCount = 0
    private val counts = Judgment.values().associateWith { 0 }.toMutableMap()
    private var failed = false

    fun record(judgment: Judgment): RhythmResult {
        if (failed) return snapshot()
        counts[judgment] = counts.getValue(judgment) + 1
        noteCount++
        weightedPoints += weightFor(judgment).toDouble()
        when (judgment) {
            Judgment.MISS -> {
                combo = 0
                if (ruleSet == RuleSet.HP) hp = (hp - tuning.rhythmMissHpLoss).coerceAtLeast(0)
            }
            else -> {
                combo++
                maxCombo = maxOf(maxCombo, combo)
                val multiplier = (1f + combo * tuning.comboBonusPerHit).coerceAtMost(tuning.comboMultiplierCap)
                score += (tuning.scorePerRhythmNote * weightFor(judgment) * multiplier).roundToInt()
            }
        }
        failed = ruleSet == RuleSet.HP && hp == 0
        return snapshot()
    }

    fun snapshot(): RhythmResult = RhythmResult(
        score = score,
        hp = hp,
        combo = combo,
        maxCombo = maxCombo,
        perfect = counts.getValue(Judgment.PERFECT),
        great = counts.getValue(Judgment.GREAT),
        good = counts.getValue(Judgment.GOOD),
        miss = counts.getValue(Judgment.MISS),
        weightedAccuracy = if (noteCount == 0) 0f else (weightedPoints / noteCount).toFloat(),
        failed = failed
    )

    private fun weightFor(judgment: Judgment): Float = when (judgment) {
        Judgment.PERFECT -> tuning.perfectWeight
        Judgment.GREAT -> tuning.greatWeight
        Judgment.GOOD -> tuning.goodWeight
        Judgment.MISS -> tuning.missWeight
    }
}

class RunnerScoreState(private val ruleSet: RuleSet, private val tuning: GameTuning = GameTuning()) {
    private var score = 0
    private var hp = tuning.initialRunnerHp
    private var avoided = 0
    private var collisions = 0
    private var failed = false

    fun avoided(): RunnerResult {
        if (failed) return snapshot()
        avoided++
        score += tuning.runnerAvoidScore
        return snapshot()
    }

    fun collided(): RunnerResult {
        if (failed) return snapshot()
        collisions++
        score = (score - tuning.runnerCollisionScoreLoss).coerceAtLeast(0)
        if (ruleSet == RuleSet.HP) {
            hp = (hp - tuning.runnerCollisionHpLoss).coerceAtLeast(0)
            failed = hp == 0
        }
        return snapshot()
    }

    fun snapshot() = RunnerResult(score, hp, avoided, collisions, failed)
}

/** Creates repeatable prototype obstacles from song beat times and a stable song seed. */
fun createRunnerObstacles(
    beatTimesMs: List<Long>,
    seed: Long,
    reactionTimeMs: Long = GameTuning().runnerReactionTimeMs,
    densityMultiplier: Float = 1f
): List<RunnerObstacle> {
    require(reactionTimeMs > 0)
    require(densityMultiplier > 0f)
    val random = Random(seed)
    val stride = (1f / densityMultiplier).roundToInt().coerceAtLeast(1)
    return beatTimesMs.sorted().filterIndexed { index, _ -> index % stride == 0 }
        .mapIndexed { index, beat ->
            val type = if (random.nextBoolean()) ObstacleType.CACTUS else ObstacleType.TUMBLEWEED
            RunnerObstacle(index, type, beat, beat + reactionTimeMs, seed)
        }
}

data class RunnerActionWindow(val jumpUntilMs: Long = 0, val guardUntilMs: Long = 0,
                              val jumpFromMs: Long = 0, val guardFromMs: Long = 0) {
    fun jump(nowMs: Long, heldMs: Long, tuning: GameTuning = GameTuning()): RunnerActionWindow {
        val duration = if (heldMs >= tuning.runnerJumpLongMs) tuning.runnerJumpLongMs else tuning.runnerJumpShortMs
        return copy(jumpFromMs = nowMs, jumpUntilMs = maxOf(jumpUntilMs, nowMs + duration))
    }

    fun guard(nowMs: Long, tuning: GameTuning = GameTuning()) =
        copy(guardFromMs = nowMs, guardUntilMs = maxOf(guardUntilMs, nowMs + tuning.runnerGuardDurationMs))

    fun isJumping(nowMs: Long) = nowMs >= jumpFromMs && nowMs < jumpUntilMs
    fun isGuarding(nowMs: Long) = nowMs >= guardFromMs && nowMs < guardUntilMs
}

data class ObstacleCollisionState(val deflectedAtMs: Long? = null) {
    val participatesInCollision: Boolean get() = deflectedAtMs == null

    fun deflect(nowMs: Long) = if (deflectedAtMs == null) copy(deflectedAtMs = nowMs) else this

    fun alpha(nowMs: Long, fadeDurationMs: Long = GameTuning().runnerDeflectFadeMs): Float {
        val start = deflectedAtMs ?: return 1f
        if (fadeDurationMs <= 0) return 0f
        return (1f - ((nowMs - start).toFloat() / fadeDurationMs)).coerceIn(0f, 1f)
    }
}

fun isObstacleAvoided(type: ObstacleType, nowMs: Long, actions: RunnerActionWindow): Boolean = when (type) {
    ObstacleType.CACTUS -> actions.isJumping(nowMs)
    ObstacleType.TUMBLEWEED -> actions.isGuarding(nowMs)
}
