package com.iven.musicplayergo.game

import org.junit.Assert.assertEquals
import org.junit.Test

class GameSessionControllerTest {
    @Test fun countdownPauseResumeAndReplayShareOneLifecycle() {
        val session = GameSessionController()
        assertEquals(GamePhase.SELECTING, session.phase)
        session.start()
        assertEquals(GamePhase.COUNTDOWN, session.phase)
        session.countdownFinished()
        session.pause()
        assertEquals(GamePhase.PAUSED, session.phase)
        session.resume()
        assertEquals(GamePhase.RESUME_COUNTDOWN, session.phase)
        session.countdownFinished()
        session.complete()
        session.replay()
        assertEquals(GamePhase.COUNTDOWN, session.phase)
    }

    @Test fun failureReturnsToSelectionForAnotherSession() {
        val session = GameSessionController()
        session.start()
        session.countdownFinished()
        session.fail()
        session.returnToSelection()
        assertEquals(GamePhase.SELECTING, session.phase)
        session.start()
    }

    @Test(expected = IllegalStateException::class)
    fun cannotResumeBeforePause() {
        GameSessionController().resume()
    }
}
