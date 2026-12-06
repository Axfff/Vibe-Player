package com.iven.musicplayergo.game

/** A single analyzed excerpt; impact timestamps are measured beats, never generated beats. */
class RunnerExcerpt private constructor(
    val durationMs: Long,
    val obstacles: List<RunnerObstacle>
) {
    companion object {
        fun fromAnalysis(durationSeconds: Double, beats: List<Double>, seed: Long): RunnerExcerpt? {
            if (!durationSeconds.isFinite() || durationSeconds <= 0.0) return null
            val durationMs = (minOf(durationSeconds, 30.0) * 1000).toLong()
            val reactionMs = GameTuning().runnerReactionTimeMs
            val candidates = beats.asSequence()
                .filter { it.isFinite() && it >= reactionMs / 1000.0 && it < durationMs / 1000.0 }
                .map { (it * 1000).toLong() }
                .distinct().sorted().toList()
            val beatTimes = mutableListOf<Long>()
            candidates.forEach { beat -> if (beatTimes.isEmpty() || beat - beatTimes.last() >= 800) beatTimes.add(beat) }
            if (beatTimes.isEmpty()) return null
            // The prototype factory accepts spawn times. Shift by reaction time so impact
            // remains at the detected beat rather than one second after it.
            val obstacles = createRunnerObstacles(beatTimes.map { it - reactionMs }, seed, reactionMs)
            return RunnerExcerpt(durationMs, obstacles)
        }
    }
}
