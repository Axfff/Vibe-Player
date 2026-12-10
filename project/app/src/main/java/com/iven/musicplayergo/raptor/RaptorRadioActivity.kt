package com.iven.musicplayergo.raptor

import android.animation.ValueAnimator
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.PreferenceManager
import com.iven.musicplayergo.R
import com.iven.musicplayergo.analysis.RaptorTrackAnalyzer
import com.iven.musicplayergo.databinding.RaptorRadioActivityBinding
import com.iven.musicplayergo.extensions.toContentUri
import com.iven.musicplayergo.player.MediaPlayerHolder
import com.iven.musicplayergo.utils.SongNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RaptorRadioActivity : AppCompatActivity() {
    private data class Selection(val uri: Uri, val title: String?, val buttonId: Int = View.NO_ID)
    private data class PreparedTrack(
        val selection: Selection,
        val title: String,
        val bpm: Int?,
        val timeline: RaptorTimeline,
        val course: RaptorBeatCourse?,
        val playback: RaptorPlayback,
        val albumName: String?
    )

    private lateinit var binding: RaptorRadioActivityBinding
    private val analyzer by lazy { RaptorTrackAnalyzer(applicationContext) }
    private val preferences by lazy { getSharedPreferences("raptor_radio", MODE_PRIVATE) }
    private val companionPreferences by lazy { PreferenceManager.getDefaultSharedPreferences(this) }
    private var companionForeground = false
    private var companionResult: CompanionPose? = null
    private val run = RaptorRun()
    private val photoSession by lazy {
        RaptorPhotoSession(binding.raptorGamePhotos, lifecycleScope, ::updateControls) {
            run.phase == RaptorPhase.RUNNING
        }
    }
    private var foreground = false
    private var track: PreparedTrack? = null
    private var pendingSelection: Selection? = null
    private var loadJob: Job? = null
    private var loadRevision = 0
    private var muted = false
    private var playbackMode = false
    private var followingLibrary = false
    private var autoStartPending = false
    private var resumeFollowing = false
    private var editingTrack = false
    private var resumeAfterEdit = false
    private val library get() = MediaPlayerHolder.getInstance()
    private val libraryWatch = object : Runnable {
        override fun run() {
            if (!foreground) return
            if (followingLibrary) {
                library.playbackSnapshot()?.let { snapshot ->
                    val selection = Selection(snapshot.song.id!!.toContentUri(), snapshot.song.title ?: snapshot.song.displayName)
                    if ((pendingSelection ?: track?.selection)?.uri != selection.uri) {
                        selectTrack(selection, follow = true, autoStart = playbackMode && snapshot.playing)
                    } else if (!snapshot.playing && (run.phase == RaptorPhase.RUNNING || restartAtNanos != 0L)) {
                        pauseRun(pauseAudio = false)
                    }
                }
            }
            if (autoStartPending && !editingTrack && pendingSelection == null && !photoSession.preparing &&
                (!followingLibrary || !playbackMode || library.playbackSnapshot()?.playing == true)) startRun()
            renderCompanion()
            binding.raptorGameStage.postDelayed(this, 100)
        }
    }
    private var restartPending = false
    private var restartAtNanos = 0L
    private var restartSeconds = 0
    private var best = 0
    private var lastFrameNanos = 0L
    private var displayedScore = -1
    private var displayedTheme: String? = null

    private val documentPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { selectTrack(Selection(it, null)) }
    }

    private val frame = object : Runnable {
        override fun run() {
            if (run.phase != RaptorPhase.RUNNING && restartAtNanos == 0L) return
            if (followingLibrary && library.playbackSnapshot()?.song?.id?.toContentUri() != track?.selection?.uri) return
            if (track?.playback?.yieldToLibrary() == true) return
            val now = System.nanoTime()
            val current = track ?: return
            val position = current.playback.positionSeconds
            if (restartAtNanos != 0L) {
                if (now >= restartAtNanos) {
                    startRun()
                    if (run.phase != RaptorPhase.RUNNING && restartAtNanos != 0L) binding.raptorGameStage.postOnAnimation(this)
                    return
                }
                val remaining = kotlin.math.ceil((restartAtNanos - now) / 1_000_000_000.0).toInt()
                if (remaining != restartSeconds) { restartSeconds = remaining; updateControls() }
                renderFrame(position)
                binding.raptorGameStage.postOnAnimation(this)
                return
            }
            if (current.course != null) {
                run.stepToPlayback(position)
            } else if (lastFrameNanos != 0L) {
                run.step(((now - lastFrameNanos) / 1_000_000_000.0).toFloat())
            }
            lastFrameNanos = now
            if (run.phase == RaptorPhase.OVER) {
                companionResult = RaptorCompanion.settlement(run.score, best)
                binding.raptorGamePhotos.stopMotion()
                if (playbackMode) {
                    restartPending = true
                    restartSeconds = AUTO_RESTART_SECONDS
                    restartAtNanos = now + AUTO_RESTART_SECONDS * 1_000_000_000L
                } else current.playback.pause()
                saveBest()
                updateControls()
            }
            renderFrame(position)
            if (run.phase == RaptorPhase.RUNNING || restartAtNanos != 0L) binding.raptorGameStage.postOnAnimation(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = RaptorRadioActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        best = preferences.getInt(KEY_BEST, 0)
        muted = savedInstanceState?.getBoolean(KEY_MUTED) ?: false
        editingTrack = savedInstanceState?.getBoolean("editing_track") ?: false
        resumeAfterEdit = savedInstanceState?.getBoolean("resume_after_edit") ?: false
        playbackMode = preferences.getBoolean(KEY_PLAYBACK_MODE, true)
        updateModeLabel()
        renderBest()
        updateMute()
        renderFrame()

        binding.raptorGameSelect.setOnClickListener {
            pauseRun()
            binding.raptorGameChoicesPanel.isVisible = !binding.raptorGameChoicesPanel.isVisible
        }
        binding.raptorGameBack.setOnClickListener { finish() }
        binding.raptorGameMode.setOnClickListener { showModeMenu() }
        binding.raptorGamePhotos.setOnClickListener { openTrackActions() }
        binding.raptorGamePhotos.contentDescription = getString(R.string.raptor_song_actions_description)
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentDetached(fm: FragmentManager, fragment: Fragment) {
                binding.raptorGameStage.post { finishTrackEditIfClosed() }
            }
        }, false)
        binding.raptorGameStage.setOnClickListener { jumpOrStart() }
        binding.raptorGamePrimary.setOnClickListener { startRun() }
        binding.raptorGameJump.setOnClickListener { run.jump() }
        binding.raptorGamePause.setOnClickListener { pauseRun() }
        binding.raptorGameMute.setOnClickListener {
            muted = !muted
            track?.playback?.muted = muted
            updateMute()
        }
        binding.raptorGameOpenAudio.setOnClickListener {
            pauseRun()
            documentPicker.launch(arrayOf("audio/*"))
        }
        val afterglow = bundled(R.raw.raptor_afterglow, R.string.raptor_game_afterglow, R.id.raptor_game_afterglow)
        val signalHop = bundled(R.raw.raptor_signal_hop, R.string.raptor_game_signal_hop, R.id.raptor_game_signal_hop)
        val meteor = bundled(R.raw.raptor_meteor_fm, R.string.raptor_game_meteor_fm, R.id.raptor_game_meteor_fm)
        binding.raptorGameAfterglow.setOnClickListener { selectTrack(afterglow) }
        binding.raptorGameSignalHop.setOnClickListener { selectTrack(signalHop) }
        binding.raptorGameMeteorFm.setOnClickListener { selectTrack(meteor) }

        val restored = savedInstanceState?.getString(KEY_URI)?.let { uri ->
            Selection(Uri.parse(uri), savedInstanceState.getString(KEY_TITLE), savedInstanceState.getInt(KEY_BUTTON, View.NO_ID))
        }
        val librarySong = intent.data?.let { uri -> Selection(uri, intent.getStringExtra(KEY_TITLE)) }
        val playing = library.playbackSnapshot()?.takeIf { it.playing && it.song.id != null }
        if (playbackMode && playing != null && (intent.data == null || intent.data == playing.song.id!!.toContentUri() || savedInstanceState?.getBoolean(KEY_FOLLOW) == true)) {
            selectTrack(Selection(playing.song.id!!.toContentUri(), playing.song.title ?: playing.song.displayName), follow = true, autoStart = true)
        } else selectTrack(restored ?: librarySong ?: afterglow)
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        binding.raptorGameStage.post(libraryWatch)
        if (pendingSelection == null) refreshPhotos()
    }

    override fun onStop() {
        foreground = false
        binding.raptorGameStage.removeCallbacks(libraryWatch)
        photoSession.select(null, track?.albumName, 0)
        super.onStop()
    }

    private fun refreshPhotos() {
        photoSession.select(track?.selection?.uri, track?.albumName, run.clearedCheckpoints)
    }

    override fun onPause() {
        companionForeground = false
        binding.raptorGamePhotos.suspendCompanion()
        resumeFollowing = followingLibrary && playbackMode && (run.phase == RaptorPhase.RUNNING || restartAtNanos != 0L)
        pauseRun(pauseAudio = !resumeFollowing && !(editingTrack && playbackMode))
        saveBest()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        companionForeground = true
        if (resumeFollowing) { autoStartPending = true; resumeFollowing = false; restartPending = true }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        (pendingSelection ?: track?.selection)?.let { selection ->
            outState.putString(KEY_URI, selection.uri.toString())
            outState.putString(KEY_TITLE, selection.title)
            outState.putInt(KEY_BUTTON, selection.buttonId)
        }
        outState.putBoolean(KEY_MUTED, muted)
        outState.putBoolean(KEY_FOLLOW, followingLibrary)
        outState.putBoolean("editing_track", editingTrack)
        outState.putBoolean("resume_after_edit", resumeAfterEdit)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        loadJob?.cancel()
        binding.raptorGameStage.removeCallbacks(frame)
        track?.playback?.close()
        track = null
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0 && keyCode in JUMP_KEYS) {
            jumpOrStart()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun bundled(resource: Int, title: Int, button: Int) =
        Selection(Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://$packageName/$resource"), getString(title), button)

    private fun selectTrack(selection: Selection, follow: Boolean = false, autoStart: Boolean = false) {
        if (followingLibrary == follow && (pendingSelection == selection || (pendingSelection == null && track?.selection == selection))) return
        pauseRun(pauseAudio = !follow)
        companionResult = null
        followingLibrary = follow
        autoStartPending = autoStart
        restartAtNanos = 0L
        val revision = ++loadRevision
        loadJob?.cancel()
        if (!follow) photoSession.select(null, track?.albumName, 0)
        if (track?.selection == selection && track?.playback?.followsLibrary == follow) {
            pendingSelection = null
            if (foreground) refreshPhotos()
            updateTrackLabel()
            updateControls()
            showStatus(null)
            return
        }

        pendingSelection = selection
        updateTrackLabel()
        updateControls()
        showStatus(R.string.raptor_game_loading)
        loadJob = lifecycleScope.launch {
            lateinit var playback: RaptorPlayback
            playback = RaptorPlayback(this@RaptorRadioActivity,
                onInterruption = { if (track?.playback === playback) pauseRun() },
                onError = { if (track?.playback === playback) handlePlaybackError() })
            try {
                val title = selection.title ?: displayName(selection.uri)
                val analysis = analyzer.analyze(selection.uri) { seconds ->
                    withContext(Dispatchers.Main.immediate) {
                        if (loadRevision == revision) {
                            binding.raptorGameStatus.text = getString(R.string.raptor_analysis_progress, seconds.toInt())
                        }
                    }
                }
                val albumName = loadRaptorAlbumName(this@RaptorRadioActivity, selection.uri)
                if (follow) playback.followLibrary(analysis.durationSeconds)
                else playback.prepare(selection.uri, analysis.durationSeconds)
                ensureActive()
                track?.playback?.close()
                playback.muted = muted
                val course = RaptorBeatCourse.from(playback.durationSeconds, analysis.beats)
                track = PreparedTrack(selection, title, analysis.bpm, RaptorTimeline(analysis), course, playback, albumName)
                binding.raptorGameChoicesPanel.isVisible = false
                saveBest()
                run.reset(course)
                restartPending = false
                restartAtNanos = 0L
                showStatus(null)
                if (follow && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())) {
                    binding.raptorGameStage.alpha = .65f
                    binding.raptorGameStage.animate().alpha(1f).setDuration(180).start()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (loadRevision == revision) showStatus(R.string.raptor_game_load_error)
            } finally {
                if (track?.playback !== playback) playback.close()
                if (loadRevision == revision) {
                    pendingSelection = null
                    if (foreground) refreshPhotos()
                    updateTrackLabel()
                    updateControls()
                    renderFrame()
                }
            }
        }
    }

    private suspend fun displayName(uri: Uri): String {
        val name = withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull()
        }
        return name?.takeIf(String::isNotBlank) ?: getString(R.string.raptor_game_local_audio)
    }

    private fun startRun() {
        val current = track ?: return
        if (editingTrack || pendingSelection != null || photoSession.preparing || run.phase == RaptorPhase.RUNNING ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val resetAttempt = run.phase != RaptorPhase.PAUSED || restartPending
        val keepPosition = current.playback.followsLibrary || playbackMode && (restartPending || run.phase == RaptorPhase.OVER)
        if (resetAttempt && !keepPosition) current.playback.rewind()
        if (track !== current) return
        if (!current.playback.play()) {
            showStatus(R.string.raptor_game_audio_unavailable)
            return
        }
        if (track !== current) return
        if (resetAttempt) {
            run.reset(current.course, if (keepPosition) current.playback.positionSeconds else 0.0)
            companionResult = null
        }
        restartPending = false
        autoStartPending = false
        restartAtNanos = 0L
        run.phase = RaptorPhase.RUNNING
        lastFrameNanos = 0L
        showStatus(null)
        updateControls()
        renderFrame()
        binding.raptorGameStage.postOnAnimation(frame)
    }

    private fun jumpOrStart() {
        if (run.phase == RaptorPhase.RUNNING) run.jump() else startRun()
    }

    private fun pauseRun(pauseAudio: Boolean = true) {
        if (run.phase != RaptorPhase.RUNNING && restartAtNanos == 0L) return
        restartAtNanos = 0L
        run.phase = RaptorPhase.PAUSED
        binding.raptorGameStage.removeCallbacks(frame)
        if (pauseAudio) track?.playback?.pause()
        binding.raptorGamePhotos.stopMotion()
        updateControls()
        renderFrame()
    }

    private fun openTrackActions() {
        val current = track ?: return
        if (pendingSelection != null || editingTrack || supportFragmentManager.isStateSaved) return
        editingTrack = true
        resumeAfterEdit = run.phase == RaptorPhase.RUNNING || restartAtNanos != 0L
        pauseRun(pauseAudio = !playbackMode)
        RaptorTrackActionsDialog.newInstance(current.selection.uri,
            SongNames.display(this, current.selection.uri, current.title) ?: current.title)
            .show(supportFragmentManager, "raptor-track-actions")
    }

    private fun finishTrackEditIfClosed() {
        if (!editingTrack || isFinishing || supportFragmentManager.isDestroyed ||
            supportFragmentManager.fragments.any { it is DialogFragment && it.isAdded && !it.isRemoving }) return
        editingTrack = false
        updateTrackLabel()
        if (foreground) refreshPhotos()
        if (resumeAfterEdit) {
            restartPending = playbackMode
            autoStartPending = true
        }
        resumeAfterEdit = false
        updateControls()
    }

    private fun handlePlaybackError() {
        pauseRun()
        track?.playback?.close()
        track = null
        photoSession.select(null, null, 0)
        run.reset()
        companionResult = null
        restartPending = false
        restartAtNanos = 0L
        showStatus(R.string.raptor_game_load_error)
        updateTrackLabel()
        updateControls()
        renderFrame()
    }

    private fun updateTrackLabel() {
        val current = track
        binding.raptorGameTrack.text = current?.let { SongNames.display(this, it.selection.uri, it.title) }
            ?: pendingSelection?.title ?: getString(R.string.raptor_game_local_audio)
        binding.raptorGameTempo.text = when {
            current == null -> ""
            current.bpm == null -> getString(R.string.raptor_game_no_beat)
            else -> getString(R.string.raptor_game_tempo, current.bpm)
        }
        val button = (pendingSelection ?: current?.selection)?.buttonId ?: View.NO_ID
        if (button == View.NO_ID) binding.raptorGameSoundtrackChoices.clearCheck()
        else binding.raptorGameSoundtrackChoices.check(button)
    }

    private fun updateControls() {
        val running = run.phase == RaptorPhase.RUNNING
        binding.root.keepScreenOn = foreground && (running || restartAtNanos != 0L || editingTrack || pendingSelection != null)
        binding.raptorGameOverlay.isVisible = !running
        binding.raptorGamePause.isEnabled = running || restartAtNanos != 0L
        binding.raptorGameJump.isEnabled = running
        binding.raptorGamePrimary.isEnabled = !running && pendingSelection == null && track != null && !photoSession.preparing
        val (message, action) = when (run.phase) {
            RaptorPhase.PAUSED -> R.string.raptor_game_paused to R.string.raptor_game_resume
            RaptorPhase.OVER -> R.string.raptor_game_over to R.string.raptor_game_retry
            RaptorPhase.READY, RaptorPhase.RUNNING -> R.string.raptor_game_ready to R.string.raptor_game_start
        }
        binding.raptorGameMessage.text = if (restartAtNanos != 0L) getString(R.string.raptor_game_auto_restart, restartSeconds) else getString(message)
        binding.raptorGamePrimary.setText(if (restartAtNanos != 0L) R.string.raptor_game_resume_now else action)
    }

    private fun showModeMenu() {
        PopupMenu(this, binding.raptorGameMode).apply {
            inflate(R.menu.raptor_modes)
            menu.findItem(if (playbackMode) R.id.raptor_mode_playback else R.id.raptor_mode_game).isChecked = true
            setOnMenuItemClickListener { item ->
                if (item.itemId == R.id.raptor_companion_settings) {
                    if (!supportFragmentManager.isStateSaved && supportFragmentManager.findFragmentByTag("raptor-companion-settings") == null)
                        RaptorCompanionSettingsDialog().show(supportFragmentManager, "raptor-companion-settings")
                    return@setOnMenuItemClickListener true
                }
                val selected = item.itemId == R.id.raptor_mode_playback
                if (selected != playbackMode) {
                    if (restartAtNanos != 0L) pauseRun()
                    playbackMode = selected
                    if (!playbackMode) autoStartPending = false
                    if (playbackMode && !followingLibrary) library.playbackSnapshot()?.takeIf { it.playing && it.song.id != null }?.let {
                        selectTrack(Selection(it.song.id!!.toContentUri(), it.song.title ?: it.song.displayName), follow = true, autoStart = true)
                    }
                    if (!playbackMode && restartPending) {
                        restartPending = false
                        run.phase = RaptorPhase.OVER
                    }
                    preferences.edit().putBoolean(KEY_PLAYBACK_MODE, playbackMode).apply()
                    updateModeLabel()
                    updateControls()
                }
                true
            }
            show()
        }
    }

    private fun updateModeLabel() {
        binding.raptorGameMode.setText(if (playbackMode) R.string.raptor_mode_playback_button else R.string.raptor_mode_game_button)
    }

    private fun renderFrame(seconds: Double = if (run.phase == RaptorPhase.READY) 0.0 else track?.playback?.positionSeconds ?: 0.0) {
        val signal = track?.timeline?.signalAt(seconds) ?: RaptorSignal()
        val motionEnabled = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()
        binding.raptorGamePhotos.present(run.clearedCheckpoints, signal.theme, run.phase == RaptorPhase.RUNNING && motionEnabled)
        renderCompanion()
        if (foreground && pendingSelection == null) photoSession.update(run.clearedCheckpoints)
        binding.raptorGameStage.present(run,
            if (run.phase == RaptorPhase.RUNNING && motionEnabled) signal else signal.copy(pulse = 0f))
        if (displayedScore != run.score) {
            displayedScore = run.score
            binding.raptorGameScore.text = getString(R.string.raptor_game_score, run.score)
        }
        if (displayedTheme != signal.theme) {
            displayedTheme = signal.theme
            val name = when (signal.theme) {
                "drift" -> R.string.raptor_analysis_drift
                "groove" -> R.string.raptor_analysis_groove
                "surge" -> R.string.raptor_analysis_surge
                else -> R.string.raptor_analysis_neutral
            }
            binding.raptorGameScene.text = "${RaptorSceneArt.symbol(signal.theme)} ${getString(name)}"
            binding.raptorGameScene.setTextColor(RaptorSceneArt.accent(signal.theme))
        }
    }

    private fun renderCompanion() {
        val current = track
        val seconds = current?.playback?.positionSeconds ?: 0.0
        val motionEnabled = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
            else Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        val playing = current?.playback?.isPlaying == true
        binding.raptorGamePhotos.presentCompanion(
            companionPreferences.getBoolean(RaptorCompanion.ENABLED, false),
            companionPreferences.getBoolean(RaptorCompanion.ALTERNATE, false),
            current?.timeline?.signalAt(seconds) ?: RaptorSignal(), seconds,
            playing, motionEnabled, companionResult,
            companionForeground && (run.phase != RaptorPhase.PAUSED || playing))
    }

    private fun showStatus(message: Int?) {
        binding.raptorGameStatus.isVisible = message != null
        binding.raptorGameStatus.text = message?.let(::getString).orEmpty()
    }

    private fun saveBest() {
        if (run.score <= best) return
        best = run.score
        preferences.edit().putInt(KEY_BEST, best).apply()
        renderBest()
    }

    private fun renderBest() {
        binding.raptorGameBest.text = getString(R.string.raptor_game_best, best)
    }

    private fun updateMute() {
        binding.raptorGameMute.setText(if (muted) R.string.raptor_game_unmute else R.string.raptor_game_mute)
    }

    companion object {
        private const val KEY_URI = "track_uri"
        private const val KEY_TITLE = "track_title"
        private const val KEY_BUTTON = "track_button"
        private const val KEY_BEST = "best_score"
        private const val KEY_MUTED = "muted"
        private const val KEY_PLAYBACK_MODE = "playback_mode"
        private const val KEY_FOLLOW = "follow_library"
        private const val AUTO_RESTART_SECONDS = 3
        private val JUMP_KEYS = setOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A)

        fun intent(context: Context, uri: Uri? = null, title: String? = null): Intent =
            Intent(context, RaptorRadioActivity::class.java).apply {
                data = uri
                putExtra(KEY_TITLE, title)
            }
    }
}
