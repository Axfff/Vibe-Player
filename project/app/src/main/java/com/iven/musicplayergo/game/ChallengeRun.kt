package com.iven.musicplayergo.game

/** Runner state advanced only by the foreground audio position. */
class ChallengeRun(val excerpt: RunnerExcerpt, rule: RuleSet) {
    private val scores = RunnerScoreState(rule)
    private var actions = RunnerActionWindow()
    private var next = 0
    private var lastPosition = 0L
    private var heldFrom: Long? = null
    var completed = false
        private set
    val result get() = scores.snapshot()
    val jumping get() = actions.isJumping(lastPosition)
    val guarding get() = actions.isGuarding(lastPosition)

    fun jumpDown(): Boolean {
        if (completed || result.failed || heldFrom != null || actions.isJumping(lastPosition)) return false
        heldFrom = lastPosition
        actions = actions.jump(lastPosition, 0)
        return true
    }

    fun jumpUp() { heldFrom = null }

    fun guard() {
        if (!completed && !result.failed) actions = actions.guard(lastPosition)
    }

    fun advance(positionMs: Long) {
        if (completed || result.failed || positionMs < lastPosition) return
        val position = positionMs.coerceAtMost(excerpt.durationMs)
        heldFrom?.let { start ->
            // While held, extend smoothly up to the prototype's 700 ms limit.
            actions = actions.copy(jumpUntilMs = maxOf(actions.jumpUntilMs, minOf(start + 700, position + 350)))
        }
        while (next < excerpt.obstacles.size && excerpt.obstacles[next].impactTimeMs <= position) {
            val obstacle = excerpt.obstacles[next++]
            if (isObstacleAvoided(obstacle.type, obstacle.impactTimeMs, actions)) scores.avoided()
            else scores.collided()
            if (result.failed) break
        }
        lastPosition = position
        completed = !result.failed && position >= excerpt.durationMs
    }

    fun visibleObstacles(): List<RunnerObstacle> = excerpt.obstacles.drop(next)
        .takeWhile { it.beatTimeMs <= lastPosition }
}
