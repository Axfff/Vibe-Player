package com.iven.musicplayergo.raptor

/** Input decision shared by photo acceptance drivers; never changes game physics. */
internal object RaptorPhotoJumpDriver {
    fun shouldJump(run: RaptorRun): Boolean {
        if (run.phase != RaptorPhase.RUNNING || run.jumpsUsed != 0) return false
        val next = run.obstacles.firstOrNull { it.x + it.w >= run.player.x } ?: return false
        // A 55-unit trigger can land inside the third (32-unit wide/tall) obstacle
        // when score sampling and 30fps physics steps align. Jump slightly later so
        // that crossing stays within the airborne interval; keep real button input.
        return next.x - run.player.x <= 45f
    }
}
