package com.iven.musicplayergo.raptor

import com.iven.musicplayergo.game.ChallengeRun
import com.iven.musicplayergo.game.ObstacleType

internal const val RAPTOR_WORLD_WIDTH = 480f
internal const val RAPTOR_WORLD_HEIGHT = 222f
internal const val RAPTOR_GROUND = 177f

internal enum class RaptorPhase { READY, RUNNING, PAUSED, OVER }

internal class RaptorPlayer {
    val x = 84f
    val w = 25f
    val h = 29f
    var y = RAPTOR_GROUND - h
        internal set
}

internal class RaptorObstacle(
    var x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val kind: String,
    val arrivalSeconds: Double = 0.0,
    var cleared: Boolean = false
)

/** Frame-stepped runner simulation in the web demo's logical coordinate space. */
internal class RaptorRun {
    val player = RaptorPlayer()
    private val activeObstacles = mutableListOf<RaptorObstacle>()
    val obstacles: List<RaptorObstacle> get() = activeObstacles

    var phase = RaptorPhase.READY
    val time: Float get() = elapsedSeconds.toFloat()
    val travel: Float get() = distanceTravelled.toFloat()
    val score: Int get() = challenge?.result?.score ?: (distanceTravelled / 8).toInt()
    var challenge: ChallengeRun? = null
        private set

    var clearedCheckpoints = 0
        private set

    private var elapsedSeconds = 0.0
    private var distanceTravelled = 0.0
    private var velocity = 0f
    var jumpsUsed = 0
        private set
    private var nextObstacle = 0

    private var course: RaptorBeatCourse? = null
    private var nextArrival = 0.0
    private var lap = 0L
    private var lastPosition = 0.0
    private var playbackOrigin = 0.0

    init {
        reset()
    }

    fun reset(beatCourse: RaptorBeatCourse? = null, playbackPosition: Double = 0.0) {
        require(playbackPosition.isFinite() && playbackPosition >= 0.0 &&
            (beatCourse == null || playbackPosition <= beatCourse.duration))
        challenge = null
        course = beatCourse
        playbackOrigin = if (beatCourse == null) 0.0 else playbackPosition
        lastPosition = playbackOrigin
        lap = 0L
        phase = RaptorPhase.READY
        player.y = RAPTOR_GROUND - player.h
        clearedCheckpoints = 0
        elapsedSeconds = 0.0
        distanceTravelled = 0.0
        velocity = 0f
        jumpsUsed = 0
        nextObstacle = 0
        activeObstacles.clear()
        if (beatCourse == null) {
            addObstacle(370f)
        } else {
            nextArrival = beatCourse.nextArrival(playbackOrigin + RaptorBeatCourse.OPENING_SECONDS) - playbackOrigin
            placeBeatObstacles(beatCourse)
        }
    }

    fun startChallenge(game: ChallengeRun) {
        reset()
        challenge = game
        activeObstacles.clear()
    }

    fun updateChallenge(position: Double) {
        val game = challenge ?: return
        if (phase != RaptorPhase.RUNNING || !position.isFinite()) return
        game.advance((position * 1000).toLong())
        elapsedSeconds = position
        distanceTravelled = distanceAt(position)
        player.y = RAPTOR_GROUND - player.h - if (game.jumping) 35f else 0f
        clearedCheckpoints = game.result.avoided
        activeObstacles.clear()
        game.visibleObstacles().forEach { obstacle ->
            val remaining = (obstacle.impactTimeMs / 1000.0 - position).coerceAtLeast(0.0)
            val x = player.x + remaining.toFloat() * 300f
            val kind = if (obstacle.type == ObstacleType.CACTUS) "cactus" else "spike"
            activeObstacles.add(RaptorObstacle(x, RAPTOR_GROUND - 28f, 25f, 28f, kind))
        }
        if (game.result.failed || game.completed) phase = RaptorPhase.OVER
    }

    fun jump(): Boolean {
        if (phase != RaptorPhase.RUNNING || jumpsUsed >= 2) {
            return false
        }
        jumpsUsed++
        velocity = -267f
        return true
    }

    fun step(seconds: Float) {
        if (phase != RaptorPhase.RUNNING || course != null || !seconds.isFinite() || seconds <= 0f) return

        // Bound movement across a slow frame so a narrow obstacle cannot be skipped.
        advance(minOf(seconds.toDouble(), 1.0 / 30.0))
    }

    fun stepToPlayback(position: Double) {
        val beatCourse = course ?: return
        if (phase != RaptorPhase.RUNNING || !position.isFinite() || position !in 0.0..beatCourse.duration) return
        // Excerpt playback wraps, while MediaPlayer can also report small backward jitter.
        if (lastPosition - position > beatCourse.duration / 2) lap++
        val target = lap * beatCourse.duration + position - playbackOrigin
        if (target <= elapsedSeconds) return
        lastPosition = position
        // Simulate a delayed display frame in small steps so collisions cannot be skipped.
        while (target - elapsedSeconds > 0.000001 && phase == RaptorPhase.RUNNING) {
            advance(minOf(1.0 / 60.0, target - elapsedSeconds))
        }
    }

    private fun advance(elapsed: Double) {
        elapsedSeconds += elapsed
        val distance = minOf(224.0, 118.0 + elapsedSeconds * 2.5) * elapsed
        distanceTravelled = if (course == null) distanceTravelled + distance else distanceAt(elapsedSeconds)

        val elapsedFrame = elapsed.toFloat()
        velocity += 730f * elapsedFrame
        player.y += velocity * elapsedFrame
        if (player.y + player.h >= RAPTOR_GROUND) {
            player.y = RAPTOR_GROUND - player.h
            velocity = 0f
            jumpsUsed = 0
        }

        val beatCourse = course
        if (beatCourse == null) {
            for (obstacle in activeObstacles) obstacle.x -= distance.toFloat()
            val nextX = activeObstacles.last().x + patterns[nextObstacle].gap
            if (nextX <= RAPTOR_WORLD_WIDTH + 20f) addObstacle(nextX)
        } else {
            activeObstacles.forEach { it.x = beatX(it.arrivalSeconds, it.w) }
            placeBeatObstacles(beatCourse)
        }
        if (activeObstacles.any(::collides)) {
            phase = RaptorPhase.OVER
        } else {
            activeObstacles.filter { !it.cleared && it.x + it.w < player.x }.forEach {
                it.cleared = true
                clearedCheckpoints++
            }
        }
        activeObstacles.removeAll { it.x + it.w < 0f }
    }

    private fun placeBeatObstacles(beatCourse: RaptorBeatCourse) {
        while (true) {
            val x = beatX(nextArrival, patterns[nextObstacle].w)
            if (x > RAPTOR_WORLD_WIDTH + 20f) return
            addObstacle(x, nextArrival)
            nextArrival = beatCourse.nextArrival(playbackOrigin + nextArrival + RaptorBeatCourse.MIN_GAP_SECONDS) - playbackOrigin
        }
    }

    private fun beatX(arrival: Double, width: Float): Float =
        player.x + (player.w - width) / 2f + (distanceAt(arrival) - distanceTravelled).toFloat()

    // Integral of the existing 118..224 units/s speed ramp.
    private fun distanceAt(time: Double): Double {
        val ramp = minOf(time, (224.0 - 118.0) / 2.5)
        return (118.0 + 1.25 * ramp) * ramp + 224.0 * (time - ramp)
    }

    private fun addObstacle(x: Float, arrival: Double = 0.0) {
        val pattern = patterns[nextObstacle]
        val kind = if (course != null) "cactus" else pattern.kind
        activeObstacles.add(RaptorObstacle(x, RAPTOR_GROUND - pattern.h, pattern.w, pattern.h, kind, arrival))
        nextObstacle = (nextObstacle + 1) % patterns.size
    }

    private fun collides(obstacle: RaptorObstacle): Boolean =
        player.x + player.w - 4f > obstacle.x + 3f &&
            player.x + 5f < obstacle.x + obstacle.w - 3f &&
            player.y + player.h - 3f > obstacle.y + 3f &&
            player.y + 6f < obstacle.y + obstacle.h

    private data class ObstaclePattern(val w: Float, val h: Float, val kind: String, val gap: Float)

    private companion object {
        val patterns = listOf(
            ObstaclePattern(23f, 28f, "crystal", 181f),
            ObstaclePattern(29f, 23f, "spike", 205f),
            ObstaclePattern(32f, 32f, "crystal", 213f),
            ObstaclePattern(22f, 21f, "spike", 174f),
            ObstaclePattern(27f, 31f, "crystal", 198f)
        )
    }
}
