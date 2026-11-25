package com.iven.musicplayergo.game

enum class GameMode { RHYTHM_BLOCKS, RHYTHM_RUNNER }

enum class RuleSet { HP, SCORE }

enum class GamePhase { SELECTING, COUNTDOWN, PLAYING, PAUSED, RESUME_COUNTDOWN, FAILED, COMPLETED, EXITED }

enum class Judgment { PERFECT, GREAT, GOOD, MISS }

enum class ObstacleType { CACTUS, TUMBLEWEED }

enum class AnalysisDataSource { DEVELOPMENT_FIXTURE, REAL_ANALYSIS }

/** Music-analysis values consumed by gameplay. A fixture is always labeled at its source. */
data class GameplaySignals(
    val beatTimesMs: List<Long>,
    val moodLabel: String? = null,
    val source: AnalysisDataSource
)

data class RunnerObstacle(
    val id: Int,
    val type: ObstacleType,
    val beatTimeMs: Long,
    val impactTimeMs: Long,
    val seed: Long
)

data class RhythmResult(
    val score: Int,
    val hp: Int,
    val combo: Int,
    val maxCombo: Int,
    val perfect: Int,
    val great: Int,
    val good: Int,
    val miss: Int,
    val weightedAccuracy: Float,
    val failed: Boolean
)

data class RunnerResult(
    val score: Int,
    val hp: Int,
    val avoided: Int,
    val collisions: Int,
    val failed: Boolean
)
