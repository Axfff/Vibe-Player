package com.iven.musicplayergo.game

/** Owns legal lifecycle transitions shared by both gameplay modes. */
class GameSessionController {
    var phase: GamePhase = GamePhase.SELECTING
        private set

    fun start() {
        check(phase == GamePhase.SELECTING) { "A session can only start from selection" }
        phase = GamePhase.COUNTDOWN
    }

    fun countdownFinished() {
        check(phase == GamePhase.COUNTDOWN || phase == GamePhase.RESUME_COUNTDOWN) {
            "Countdown can only finish while counting down"
        }
        phase = GamePhase.PLAYING
    }

    fun pause() {
        check(phase == GamePhase.PLAYING) { "Only a playing session can pause" }
        phase = GamePhase.PAUSED
    }

    fun resume() {
        check(phase == GamePhase.PAUSED) { "Only a paused session can resume" }
        phase = GamePhase.RESUME_COUNTDOWN
    }

    fun fail() {
        check(phase == GamePhase.PLAYING) { "Only a playing session can fail" }
        phase = GamePhase.FAILED
    }

    fun complete() {
        check(phase == GamePhase.PLAYING) { "Only a playing session can complete" }
        phase = GamePhase.COMPLETED
    }

    fun replay() {
        check(phase == GamePhase.FAILED || phase == GamePhase.COMPLETED) {
            "Replay is only available from a result"
        }
        phase = GamePhase.COUNTDOWN
    }

    fun returnToSelection() {
        check(phase == GamePhase.FAILED || phase == GamePhase.COMPLETED) {
            "Return is only available from a result"
        }
        phase = GamePhase.SELECTING
    }

    fun exit() {
        check(phase != GamePhase.EXITED) { "Session already exited" }
        phase = GamePhase.EXITED
    }
}
