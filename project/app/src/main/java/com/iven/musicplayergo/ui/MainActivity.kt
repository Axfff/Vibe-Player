package com.iven.musicplayergo.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.animation.doOnEnd
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.iven.musicplayergo.*
import com.iven.musicplayergo.photos.SongPhotoSlideshow
import com.iven.musicplayergo.databinding.MainActivityBinding
import com.iven.musicplayergo.databinding.PlayerControlsPanelBinding
import com.iven.musicplayergo.dialogs.Dialogs
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.dialogs.RecyclerSheet
import com.iven.musicplayergo.equalizer.EqualizerActivity
import com.iven.musicplayergo.equalizer.EqualizerFragment
import com.iven.musicplayergo.extensions.*
import com.iven.musicplayergo.fragments.AllMusicFragment
import com.iven.musicplayergo.fragments.DetailsFragment
import com.iven.musicplayergo.fragments.ErrorFragment
import com.iven.musicplayergo.fragments.MusicContainersFragment
import com.iven.musicplayergo.models.Music
import com.iven.musicplayergo.player.MediaPlayerHolder
import com.iven.musicplayergo.player.MediaPlayerInterface
import com.iven.musicplayergo.player.PlayerService
import com.iven.musicplayergo.playlists.PlaylistsDialogFragment
import com.iven.musicplayergo.preferences.SettingsFragment
import com.iven.musicplayergo.utils.*


// Alpha (0-255) of the accent highlight drawn behind the selected tab.
internal const val TAB_HIGHLIGHT_ALPHA = 46

private const val MAX_TAB_LABEL_FONT_SCALE = 1.5f

class MainActivity : BaseActivity(), UIControlInterface, MediaControlInterface {

    // View binding classes
    private lateinit var mMainActivityBinding: MainActivityBinding
    private lateinit var mPlayerControlsPanelBinding: PlayerControlsPanelBinding

    // View model
    private val mMusicViewModel: MusicViewModel by viewModels()

    // Preferences
    private val mGoPreferences get() = GoPreferences.getPrefsInstance()

    // Fragments
    private var mArtistsFragment: MusicContainersFragment? = null
    private var mAllMusicFragment: AllMusicFragment? = null
    private var mFoldersFragment: MusicContainersFragment? = null
    private var mAlbumsFragment: MusicContainersFragment? = null
    private var mSettingsFragment: SettingsFragment? = null
    private var mDetailsFragment: DetailsFragment? = null

    // Booleans
    private val sDetailsFragmentExpanded get() = supportFragmentManager.isFragment(GoConstants.DETAILS_FRAGMENT_TAG)
    private var sAllowCommit = true
    private val sLaunchedByTile get() = intent != null && intent.hasExtra(GoConstants.LAUNCHED_BY_TILE)

    private var sCloseDetailsFragment = true

    private var sRevealAnimationRunning = false

    private var mTabToRestore = -1
    private var isLibraryUiInitialized = false
    private var isLibraryObserved = false
    private var pendingPlaylist: List<Music>? = null
    private var songNameRevision = -1L
    private var songPhotos: SongPhotoSlideshow? = null

    // Queue dialog
    private var mQueueDialog: RecyclerSheet? = null

    // Now playing
    private var mNpDialog: NowPlaying? = null

    // Favorites dialog
    private var mFavoritesDialog: RecyclerSheet? = null

    // Sleep timer dialog
    private var mSleepTimerDialog: RecyclerSheet? = null

    // Music player things
    private val mMediaPlayerHolder get() = MediaPlayerHolder.getInstance()

    // Our PlayerService
    private lateinit var mPlayerService: PlayerService
    private var sBound = false
    private lateinit var mBindingIntent: Intent

    private fun checkIsPlayer(showError: Boolean): Boolean {
        if (!mMediaPlayerHolder.isMediaPlayer && !mMediaPlayerHolder.isSongFromPrefs && showError) {
            Toast.makeText(this, R.string.error_bad_id, Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    // Defines callbacks for service binding, passed to bindService()
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(componentName: ComponentName, service: IBinder) {
            // get bound service and instantiate MediaPlayerHolder
            val binder = service as PlayerService.LocalBinder
            mPlayerService = binder.getService()
            sBound = true

            mMediaPlayerHolder.mediaPlayerInterface = mMediaPlayerInterface

            // load music and setup UI
            if (!isLibraryObserved) {
                isLibraryObserved = true
                mMusicViewModel.deviceMusic.observe(this@MainActivity) { returnedMusic ->
                    finishSetup(returnedMusic)
                    if (!returnedMusic.isNullOrEmpty()) {
                        pendingPlaylist?.let { songs ->
                            pendingPlaylist = null
                            onPlaylistSelected(songs)
                        }
                    }
                }
            }
            mMusicViewModel.getDeviceMusic()
        }

        override fun onServiceDisconnected(componentName: ComponentName) {
            sBound = false
        }
    }

    private val equalizerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == EqualizerFragment.EQUALIZER_CANCELED_RESULT) {
            mSettingsFragment?.getPreferencesFragment()?.enableEqualizerOption()
        }
    }

    override fun onEnableEqualizer() {
        mSettingsFragment?.getPreferencesFragment()?.enableEqualizerOption()
    }

    override fun onUpdateSortings() {
        mSettingsFragment?.getPreferencesFragment()?.updateResetSortingsOption()
    }

    private fun doBindService() {
        mBindingIntent = Intent(this, PlayerService::class.java).also {
            bindService(it, connection, Context.BIND_AUTO_CREATE)
        }
    }

    private val onBackPressedCallback: OnBackPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            handleBackPressed()
        }
    }

    private fun handleBackPressed() {
        when {
            sDetailsFragmentExpanded -> closeDetailsFragment(isAnimation = mGoPreferences.isAnimations)
            else -> if (mMainActivityBinding.viewPager2.currentItem != 0) {
                mMainActivityBinding.viewPager2.currentItem = 0
            } else {
                onCloseActivity()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sAllowCommit = false
        outState.putInt(GoConstants.RESTORE_FRAGMENT, mMainActivityBinding.viewPager2.currentItem)
    }

    override fun onResumeFragments() {
        sAllowCommit = true
        super.onResumeFragments()
    }

    override fun onDestroy() {
        super.onDestroy()
        equalizerLauncher.unregister()
        // AndroidViewModel owns its job; rotation keeps it alive for the recreated activity.
        if (!isChangingConfigurations && !mMediaPlayerHolder.isPlaying &&
            ::mPlayerService.isInitialized && mPlayerService.isRunning &&
            !mMediaPlayerHolder.isSongFromPrefs) {
            ServiceCompat.stopForeground(mPlayerService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopService(mBindingIntent)
        }
        // Release this Activity's binding even when a started service keeps the snapshot alive.
        if (sBound) {
            unbindService(connection)
            sBound = false
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null && intent.hasExtra(GoConstants.LAUNCHED_BY_TILE)) {
            if (!mMediaPlayerHolder.isPlaying) mMediaPlayerHolder.resumeOrPause()
            return
        }
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val revision = SongNames.revision(this)
        if (songNameRevision != revision) {
            songNameRevision = revision
            if (isLibraryObserved) mMusicViewModel.refreshPlaylistLibrary()
            // Raptor can rename a playing song while this Activity is stopped.
            // Refresh its label without resetting progress or preparing playback again.
            if (isLibraryUiInitialized) {
                (mMediaPlayerHolder.currentSongFM ?: mMediaPlayerHolder.currentSong)
                    ?.let(::updatePlayingSongTitle)
            }
        }
        if (mMediaPlayerHolder.isMediaPlayer && !mMediaPlayerHolder.isSongFromPrefs) {
            mMediaPlayerHolder.onRestartSeekBarCallback()
        }
    }

    // Pause SeekBar callback
    override fun onPause() {
        super.onPause()

        if (mMediaPlayerHolder.isMediaPlayer && !mMediaPlayerHolder.isSongFromPrefs) {
            if (!mMediaPlayerHolder.isCurrentSongFM) {
                mMediaPlayerInterface.onBackupSong()
            }
            with(mMediaPlayerHolder) {
                onPauseSeekBarCallback()
                if (!isPlaying) giveUpAudioFocus()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // A system photo picker temporarily stops this Activity. Retain its
        // parent sheet so the captured song and picker result survive the trip.
        if (mNpDialog?.isEditingPhotos != true) mNpDialog?.dismissAllowingStateLoss()
        mQueueDialog?.dismissAllowingStateLoss()
        mFavoritesDialog?.dismissAllowingStateLoss()
        mSleepTimerDialog?.dismissAllowingStateLoss()
    }

    // Manage request permission result
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>, grantResults: IntArray
    ) {
        if (Versioning.isMarshmallow()) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
            when (requestCode) {
                GoConstants.PERMISSION_REQUEST_READ_EXTERNAL_STORAGE -> {
                    // If request is cancelled, the result arrays are empty.
                    if ((grantResults.isNotEmpty() && grantResults.first() != PackageManager.PERMISSION_GRANTED)) {
                        // Permission denied, boo! Error!
                        notifyError(GoConstants.TAG_NO_PERMISSION)
                        return
                    }
                    // Permission was granted, yay! Do bind service
                    doBindService()
                }
            }
        }
    }

    override fun onDenyPermission() {
        notifyError(GoConstants.TAG_NO_PERMISSION)
    }

    override fun onStart() {
        super.onStart()
        if (Permissions.hasToAskForReadStoragePermission(this)) {
            Permissions.manageAskForReadStoragePermission(this)
            return
        }
        doBindService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = Theming.getOrientation()

        var newTheme = Theming.resolveTheme(this)
        if (sLaunchedByTile) newTheme = R.style.BaseTheme_Transparent
        setTheme(newTheme)

        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        mMainActivityBinding = MainActivityBinding.inflate(layoutInflater)
        mPlayerControlsPanelBinding = PlayerControlsPanelBinding.bind(mMainActivityBinding.root)
        songPhotos?.close()
        songPhotos = SongPhotoSlideshow(mPlayerControlsPanelBinding.playingCover, this,
            { mMediaPlayerHolder.currentSongFM ?: mMediaPlayerHolder.currentSong },
            { mMediaPlayerHolder.playbackSnapshot()?.positionMs ?: 0 })

        setContentView(mMainActivityBinding.root)
        mPlayerControlsPanelBinding.playlistsButton.setOnClickListener { openPlaylists() }

        if (sLaunchedByTile) {
            mMainActivityBinding.loadingProgressBar.handleViewVisibility(false)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            mMainActivityBinding.root.applyEdgeToEdge()
        }

        sAllowCommit = true

        savedInstanceState?.run {
            mTabToRestore = getInt(GoConstants.RESTORE_FRAGMENT, -1)
        }

        if (intent.hasExtra(GoConstants.RESTORE_FRAGMENT) && mTabToRestore == -1) {
            mTabToRestore = intent.getIntExtra(GoConstants.RESTORE_FRAGMENT, -1)
        }
    }

    private fun notifyError(errorType: String) {

        mMainActivityBinding.mainView.animate().run {
            withStartAction {
                mPlayerControlsPanelBinding.playerView.handleViewVisibility(show = false)
                mMainActivityBinding.loadingProgressBar.handleViewVisibility(show = false)
                mMainActivityBinding.viewPager2.handleViewVisibility(show = false)
            }
            duration = 250
            alpha(1.0F)
            withEndAction {
                if (sAllowCommit && !supportFragmentManager.isStateSaved &&
                    supportFragmentManager.findFragmentByTag(GoConstants.ERROR_FRAGMENT_TAG) == null) {
                    supportFragmentManager.beginTransaction()
                        .add(R.id.container, ErrorFragment.newInstance(errorType), GoConstants.ERROR_FRAGMENT_TAG)
                        .commit()
                }
            }
        }
    }

    private fun finishSetup(music: MutableList<Music>?) {
        if (!music.isNullOrEmpty()) {
            mMainActivityBinding.loadingProgressBar.handleViewVisibility(show = false)

            supportFragmentManager.findFragmentByTag(GoConstants.ERROR_FRAGMENT_TAG)?.let {
                if (!supportFragmentManager.isStateSaved) {
                    supportFragmentManager.beginTransaction().remove(it).commitNow()
                }
            }
            mPlayerControlsPanelBinding.playerView.handleViewVisibility(show = true)
            mMainActivityBinding.viewPager2.handleViewVisibility(show = true)
            // Refreshing the library must not rebuild navigation or restore old playback.
            if (isLibraryUiInitialized) return

            // Be sure that prefs are initialized
            GoPreferences.initPrefs(this)

            if (!sLaunchedByTile) {

                initMediaButtons()
                initViewPager()
                isLibraryUiInitialized = true

                synchronized(handleRestore()) {
                    mMainActivityBinding.mainView.animate().run {
                        duration = 750
                        alpha(1.0F)
                    }
                }
            } else {
                handleRestore()
            }
            return
        }
        // The error screen has its own Playlists action, including when every audio file
        // has disappeared. Do not leave stale, previously populated library rows clickable.
        notifyError(if (mMusicViewModel.playlistLibraryState.value?.refreshFailed == true) {
            GoConstants.TAG_SD_NOT_READY
        } else {
            GoConstants.TAG_NO_MUSIC
        })
    }

    fun openPlaylists() {
        if (supportFragmentManager.isStateSaved ||
            supportFragmentManager.findFragmentByTag("custom_playlists") != null) return
        PlaylistsDialogFragment().show(supportFragmentManager, "custom_playlists")
    }

    // Handle restoring: handle intent data, if any, or restore playback
    private fun handleRestore() {
        synchronized(restorePlayerStatus()) {
            if (sLaunchedByTile) {
                finishAndRemoveTask()
                mMediaPlayerHolder.resumeMediaPlayer()
            }
        }
        handleIntent(intent)
    }

    private fun initViewPager() {
        val pagerAdapter = ScreenSlidePagerAdapter(this)
        with(mMainActivityBinding.viewPager2) {
            offscreenPageLimit = mGoPreferences.activeTabs.toList().size.minus(1)
            adapter = pagerAdapter
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    super.onPageSelected(position)
                    stopSelections()
                }
            })
            reduceDragSensitivity()
        }

        initTabLayout()
    }

    // Ends any artist, album or folder selection. Looked up live: the fragment fields are null after recreation.
    private fun stopSelections() = supportFragmentManager.fragments.forEach { (it as? MusicContainersFragment)?.stopActionMode() }

    private fun initTabLayout() {

        fun closeDetails() {
            if (sAllowCommit && sDetailsFragmentExpanded) {
                supportFragmentManager.goBackFromFragmentNow(mDetailsFragment)
            }
        }

        // Above 150% font size the labels no longer fit a phone-width tab; the icons keep their spoken names.
        val showLabels = resources.getBoolean(R.bool.show_tab_labels) && resources.configuration.fontScale <= MAX_TAB_LABEL_FONT_SCALE

        with(mPlayerControlsPanelBinding.tabLayout) {

            // Icon and label colors come from the layout's selected/unselected state list, where the
            // selected tab takes the readable accent; the raw accent tints the soft highlight behind it.
            setSelectedTabIndicatorColor(
                ColorUtils.setAlphaComponent(Theming.resolveThemeColor(resources), TAB_HIGHLIGHT_ALPHA)
            )

            TabLayoutMediator(this, mMainActivityBinding.viewPager2) { tab, position ->
                val selectedTab = mGoPreferences.activeTabs.toList()[position]
                tab.setIcon(Theming.getTabIcon(selectedTab))
                if (showLabels) tab.setText(Theming.getTabAccessibilityText(selectedTab))
                tab.setContentDescription(Theming.getTabAccessibilityText(selectedTab))
            }.attach()

            addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) = Unit

                override fun onTabUnselected(tab: TabLayout.Tab) {
                    closeDetails()
                }

                override fun onTabReselected(tab: TabLayout.Tab) {
                    closeDetails()
                }
            })
        }

        mMainActivityBinding.viewPager2.setCurrentItem(
            when {
                mTabToRestore != -1 -> mTabToRestore
                else -> 0
            },
            false
        )

        mPlayerControlsPanelBinding.tabLayout.getTabAt(mMainActivityBinding.viewPager2.currentItem)?.select()
    }

    private fun initFragmentAt(position: Int): Fragment {
        when (mGoPreferences.activeTabs.toList()[position]) {
            GoConstants.ARTISTS_TAB -> mArtistsFragment = MusicContainersFragment.newInstance(GoConstants.ARTIST_VIEW)
            GoConstants.ALBUM_TAB -> mAlbumsFragment = MusicContainersFragment.newInstance(GoConstants.ALBUM_VIEW)
            GoConstants.SONGS_TAB -> mAllMusicFragment = AllMusicFragment.newInstance()
            GoConstants.FOLDERS_TAB -> mFoldersFragment = MusicContainersFragment.newInstance(GoConstants.FOLDER_VIEW)
            else -> mSettingsFragment = SettingsFragment.newInstance()
        }
        return handleOnNavigationItemSelected(position)
    }

    private fun handleOnNavigationItemSelected(index: Int) = when (mGoPreferences.activeTabs.toList()[index]) {
        GoConstants.ARTISTS_TAB -> mArtistsFragment ?: initFragmentAt(index)
        GoConstants.ALBUM_TAB -> mAlbumsFragment ?: initFragmentAt(index)
        GoConstants.SONGS_TAB -> mAllMusicFragment ?: initFragmentAt(index)
        GoConstants.FOLDERS_TAB -> mFoldersFragment ?: initFragmentAt(index)
        else -> mSettingsFragment ?: initFragmentAt(index)
    }

    private fun openNowPlayingFragment() {
        if (checkIsPlayer(showError = true) && mMediaPlayerHolder.isCurrentSong && mNpDialog == null) {
            mNpDialog = NowPlaying.newInstance().apply {
                show(supportFragmentManager, NowPlaying.TAG_MODAL)
                onNowPlayingCancelled = {
                    mNpDialog = null
                }
            }
        }
    }

    private fun openQueueFragment() {
        if (checkIsPlayer(showError = false) && mMediaPlayerHolder.queueSongs.isNotEmpty() && mQueueDialog == null) {
            mQueueDialog = RecyclerSheet.newInstance(RecyclerSheet.QUEUE_TYPE).apply {
                show(supportFragmentManager, RecyclerSheet.TAG_MODAL_RV)
                onQueueCancelled = {
                    mQueueDialog = null
                }
            }
            return
        }
        Toast.makeText(this, R.string.error_no_queue, Toast.LENGTH_SHORT).show()
    }

    private fun openDetailsFragment(
        selectedArtistOrFolder: String?,
        launchedBy: String,
        selectedSongId: Long?
    ) {
        if (!sDetailsFragmentExpanded) {
            // A selection bar would otherwise cover the details toolbar.
            stopSelections()
            mDetailsFragment =
                DetailsFragment.newInstance(
                    selectedArtistOrFolder,
                    launchedBy,
                    MusicUtils.getPlayingAlbumPosition(
                        selectedArtistOrFolder,
                        mMusicViewModel.deviceAlbumsByArtist
                    ),
                    selectedSongId,
                    canUpdateSongs = mMediaPlayerHolder.currentSong?.artist == selectedArtistOrFolder
                )
            sCloseDetailsFragment = true
            if (sAllowCommit) {
                supportFragmentManager.addFragment(
                    mDetailsFragment,
                    GoConstants.DETAILS_FRAGMENT_TAG
                )
            }
        }
    }

    private fun closeDetailsFragment(isAnimation: Boolean) {
        if (isAnimation) {
            if (!sRevealAnimationRunning) {
                mDetailsFragment?.onHandleBackPressed()?.run {
                    sRevealAnimationRunning = true
                    doOnEnd {
                        if (sAllowCommit) {
                            supportFragmentManager.goBackFromFragmentNow(mDetailsFragment)
                        }
                        sRevealAnimationRunning = false
                    }
                }
            }
            return
        }
        if (sAllowCommit) {
            supportFragmentManager.goBackFromFragmentNow(mDetailsFragment)
        }
    }

    private fun initMediaButtons() {

        mPlayerControlsPanelBinding.playingCover.background.alpha = Theming.getAlbumCoverAlpha(this)
        // Long titles scroll in the narrow mini player instead of being cut off.
        mPlayerControlsPanelBinding.playingSong.isSelected = true
        mPlayerControlsPanelBinding.playingArtist.isSelected = true
        mPlayerControlsPanelBinding.playPauseButton.setOnClickListener { mMediaPlayerHolder.resumeOrPause() }

        with(mPlayerControlsPanelBinding.queueButton) {
            safeClickListener {
                openQueueFragment()
            }
            setOnLongClickListener {
                if (checkIsPlayer(showError = true) && mMediaPlayerHolder.queueSongs.isNotEmpty()) {
                    Dialogs.showClearQueueDialog(this@MainActivity)
                }
                return@setOnLongClickListener true
            }
        }

        with(mPlayerControlsPanelBinding.favoritesButton) {
            safeClickListener {
                if (!mGoPreferences.favorites.isNullOrEmpty() && mFavoritesDialog == null) {
                    mFavoritesDialog = RecyclerSheet.newInstance(RecyclerSheet.FAV_TYPE).apply {
                        show(supportFragmentManager, RecyclerSheet.TAG_MODAL_RV)
                        onFavoritesDialogCancelled = {
                            mFavoritesDialog = null
                        }
                    }
                } else {
                    Toast.makeText(this@MainActivity, R.string.error_no_favorites, Toast.LENGTH_SHORT).show()
                }
            }
            setOnLongClickListener {
                if (!mGoPreferences.favorites.isNullOrEmpty()) {
                    Dialogs.showClearFavoritesDialog(this@MainActivity)
                }
                return@setOnLongClickListener true
            }
        }

        onFavoritesUpdated(clear = false)

        with(mPlayerControlsPanelBinding.playingSongContainer) {
            safeClickListener {
                openNowPlayingFragment()
            }
            setOnLongClickListener {
                onOpenPlayingArtistAlbum()
                return@setOnLongClickListener true
            }
        }
    }

    override fun onAppearanceChanged(isThemeChanged: Boolean) {
        if (!mMediaPlayerHolder.isCurrentSongFM) mMediaPlayerInterface.onBackupSong()
        if (isThemeChanged) {
            AppCompatDelegate.setDefaultNightMode(
                Theming.getDefaultNightMode(this)
            )
            return
        }
        Theming.applyChanges(this, mMainActivityBinding.viewPager2.currentItem)
    }

    override fun onPlaybackSpeedToggled() {
        //avoid having user stuck at selected playback speed
        val isPlaybackPersisted = mGoPreferences.playbackSpeedMode != GoConstants.PLAYBACK_SPEED_ONE_ONLY
        var playbackSpeed = 1.0F
        if (isPlaybackPersisted) playbackSpeed = mGoPreferences.latestPlaybackSpeed
        mMediaPlayerHolder.setPlaybackSpeed(playbackSpeed)
    }

    private fun updatePlayingStatus() {
        if (mMediaPlayerHolder.isPlaying) {
            mPlayerControlsPanelBinding.playPauseButton.setImageResource(R.drawable.ic_pause)
            return
        }
        mPlayerControlsPanelBinding.playPauseButton.setImageResource(R.drawable.ic_play)
    }

    override fun onFavoriteAddedOrRemoved() {
        onFavoritesUpdated(clear = false)
        mNpDialog?.updateNpFavoritesIcon()
    }

    override fun onUpdatePositionFromNP(position: Int) {
        mPlayerControlsPanelBinding.songProgress.setProgressCompat(position, true)
    }

    override fun onFavoritesUpdated(clear: Boolean) {

        val favorites = mGoPreferences.favorites?.toMutableList()

        if (clear) {
            favorites?.clear()
            mGoPreferences.favorites = null
            mFavoritesDialog?.dismissAllowingStateLoss()
        }

        with(mPlayerControlsPanelBinding.favoritesButton) {
            if (favorites.isNullOrEmpty()) {
                setImageResource(R.drawable.ic_favorite_empty)
                updateIconTint(Theming.resolveWidgetsColorNormal(this@MainActivity))
            } else {
                setImageResource(R.drawable.ic_favorite)
                updateIconTint(Theming.resolveThemeColor(resources))
            }
        }
    }

    private fun restorePlayerStatus() {
        // If we are playing and the activity was restarted
        // update the controls panel
        with(mMediaPlayerHolder) {
            if (isMediaPlayer && (isPlaying || (isPlaylistPlayback && isCurrentSong))) {
                // A paused playlist still has its in-memory snapshot after activity rotation.
                onRestartSeekBarCallback()
                updatePlayingInfo(restore = true)
                return
            }

            val song = mGoPreferences.latestPlayedSong
            isSongFromPrefs = song != null

            if (!mGoPreferences.queue.isNullOrEmpty()) {
                queueSongs = mGoPreferences.queue?.toMutableList()!!
                setQueueEnabled(enabled = true, canSkip = false)
            }

            val preQueueSong = mGoPreferences.isQueue
            if (preQueueSong != null) {
                isQueue = preQueueSong
                isQueueStarted = true
                mediaPlayerInterface.onQueueStartedOrEnded(started = true)
            }

            song?.let { restoredSong ->

                if (restoredSong.launchedBy == MediaPlayerHolder.PLAYLIST_SOURCE) {
                    // The saved playlist is durable; the running snapshot is intentionally
                    // session-only. Resume the last track rather than guessing its old album.
                    queueSongs.clear()
                    setQueueEnabled(enabled = false, canSkip = false)
                    mGoPreferences.queue = null
                    mGoPreferences.isQueue = null
                    isPlay = false
                    updateCurrentSong(restoredSong, listOf(restoredSong), MediaPlayerHolder.PLAYLIST_SOURCE)
                    preparePlayback(restoredSong)
                    updatePlayingInfo(restore = false)
                    mPlayerControlsPanelBinding.songProgress.setProgressCompat(restoredSong.startFrom, true)
                    return
                }

                val sorting = restoredSong.findRestoreSorting(restoredSong.launchedBy)
                val songs = restoredSong.findRestoreSongs(sorting, mMusicViewModel)

                if (!songs.isNullOrEmpty()) {
                    isPlay = false
                    updateCurrentSong(restoredSong, songs, restoredSong.launchedBy)
                    preparePlayback(restoredSong)
                    updatePlayingInfo(restore = false)
                    mPlayerControlsPanelBinding.songProgress.setProgressCompat(
                        if (isCurrentSongFM) 0 else restoredSong.startFrom,
                        true
                    )
                    return
                }
                notifyError(GoConstants.TAG_SD_NOT_READY)
            }
        }
    }

    // method to update info on controls panel
    private fun updatePlayingInfo(restore: Boolean) {

        val selectedSong = mMediaPlayerHolder.currentSongFM ?: mMediaPlayerHolder.currentSong

        mPlayerControlsPanelBinding.songProgress.progress = 0
        mPlayerControlsPanelBinding.songProgress.max = selectedSong?.duration!!.toInt()

        updatePlayingSongTitle(selectedSong)

        mPlayerControlsPanelBinding.playingArtist.text =
            getString(R.string.artist_and_album, selectedSong.artist, selectedSong.album)

        mNpDialog?.run {
            updateRepeatStatus(onPlaybackCompletion = false)
            updateNpInfo()
        }

        if (restore) {

            if (mMediaPlayerHolder.queueSongs.isNotEmpty() && !mMediaPlayerHolder.isQueueStarted) {
                mMediaPlayerInterface.onQueueEnabled()
            } else {
                mMediaPlayerInterface.onQueueStartedOrEnded(started = mMediaPlayerHolder.isQueueStarted)
            }

            updatePlayingStatus()

            if (::mPlayerService.isInitialized) {
                //stop foreground if coming from pause state
                with(mPlayerService) {
                    if (isRestoredFromPause) {
                        ServiceCompat.stopForeground(mPlayerService, ServiceCompat.STOP_FOREGROUND_DETACH)
                        musicNotificationManager.updateNotification()
                        isRestoredFromPause = false
                    }
                }
            }
        }
    }

    private fun updatePlayingSongTitle(currentSong: Music) {
        var songTitle = currentSong.title
        if (GoPreferences.getPrefsInstance().songsVisualization == GoConstants.FN) {
            songTitle = currentSong.displayName.toFilenameWithoutExtension()
        }
        mPlayerControlsPanelBinding.playingSong.text = songTitle
    }

    private fun getSongSource(): String? {
        val selectedSong = (mMediaPlayerHolder.currentSongFM ?: mMediaPlayerHolder.currentSong)
        return when (mMediaPlayerHolder.launchedBy) {
            GoConstants.FOLDER_VIEW -> selectedSong?.relativePath
            GoConstants.ARTIST_VIEW, MediaPlayerHolder.PLAYLIST_SOURCE -> selectedSong?.artist
            else -> selectedSong?.album
        }
    }

    private fun getDetailsSource() = if (mMediaPlayerHolder.isPlaylistPlayback) {
        GoConstants.ARTIST_VIEW
    } else {
        mMediaPlayerHolder.launchedBy
    }

    override fun onOpenPlayingArtistAlbum() {
        if (mMediaPlayerHolder.isCurrentSong) {
            GoPreferences.getPrefsInstance().filters?.let { filters ->
                mMediaPlayerHolder.currentSongFM?.run {
                    if (filters.contains(artist) || filters.contains(album) || filters.contains(this.relativePath)) {
                        Toast.makeText(this@MainActivity, R.string.filters_error, Toast.LENGTH_SHORT).show()
                        return
                    }
                }
            }

            val selectedArtistOrFolder = getSongSource()

            if (sDetailsFragmentExpanded) {
                if (mDetailsFragment?.hasToUpdate(selectedArtistOrFolder)!!) {
                    closeDetailsFragment(isAnimation = false)
                } else {
                    mDetailsFragment?.tryToSnapToAlbumPosition(
                        MusicUtils.getPlayingAlbumPosition(
                            selectedArtistOrFolder,
                            mMusicViewModel.deviceAlbumsByArtist,
                        )
                    )
                }
                mDetailsFragment?.scrollToPlayingSong(mMediaPlayerHolder.currentSong?.id)
                return
            }
            openDetailsFragment(
                selectedArtistOrFolder,
                getDetailsSource(),
                mMediaPlayerHolder.currentSong?.id
            )
        }
    }

    override fun onCloseActivity() {
        if (mMediaPlayerHolder.isPlaying) {
            Dialogs.stopPlaybackDialog(this)
            return
        }
        finishAndRemoveTask()
    }

    override fun onHandleCoverOptionsUpdate() {
        songPhotos?.refresh()
        (mMediaPlayerHolder.currentSongFM ?: mMediaPlayerHolder.currentSong)?.let(::updatePlayingSongTitle)
        mMediaPlayerHolder.updateMediaSessionMetaData()
        mAlbumsFragment?.onUpdateCoverOption()
        mNpDialog?.refreshCover()
    }

    override fun onOpenNewDetailsFragment() {
        with(getSongSource()) {
            openDetailsFragment(
                this,
                getDetailsSource(),
                mMediaPlayerHolder.currentSong?.id
            )
        }
    }

    override fun onArtistOrFolderSelected(artistOrFolder: String, launchedBy: String) {
        openDetailsFragment(
            artistOrFolder,
            launchedBy,
            mMediaPlayerHolder.currentSong?.id
        )
    }

    private fun preparePlayback(song: Music?) {
        if (::mPlayerService.isInitialized && !mPlayerService.isRunning) {
            startService(mBindingIntent)
        }
        mMediaPlayerHolder.initMediaPlayer(song, forceReset = false)
    }

    override fun onPlaylistSelected(songs: List<Music>) {
        val snapshot = songs.filter { it.id != null }
            .distinctBy { it.id to it.albumId }
            .map { it.copy(startFrom = 0, launchedBy = MediaPlayerHolder.PLAYLIST_SOURCE) }
        if (snapshot.isEmpty()) {
            Toast.makeText(this, R.string.playlist_playback_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        if (!sBound || !::mPlayerService.isInitialized) {
            pendingPlaylist = snapshot
            if (!Permissions.hasToAskForReadStoragePermission(this)) doBindService()
            return
        }

        mQueueDialog?.dismissAllowingStateLoss()
        mQueueDialog = null
        with(mMediaPlayerHolder) {
            // These lists are session state, never the saved playlist's mutable membership.
            queueSongs = mutableListOf()
            setQueueEnabled(enabled = false, canSkip = false)
            mGoPreferences.queue = null
            mGoPreferences.isQueue = null
            mGoPreferences.hasCompletedPlayback = false
            currentSongFM = null
            isSongFromPrefs = false
            isPlay = true
            isRepeat1X = false
            isLooping = false
            updateCurrentSong(snapshot.first(), snapshot.toList(), MediaPlayerHolder.PLAYLIST_SOURCE)
            mGoPreferences.latestPlayedSong = snapshot.first()
            preparePlayback(snapshot.first())
        }
    }

    override fun onSongSelected(song: Music?, songs: List<Music>?, songLaunchedBy: String) {
        with(mMediaPlayerHolder) {
            if (isSongFromPrefs) isSongFromPrefs = false
            if (!isPlay) isPlay = true
            if (isQueue != null) setQueueEnabled(enabled = false, canSkip = false)
            val albumSongs = songs ?: MusicUtils.getAlbumSongs(
                song?.artist,
                song?.album,
                mMusicViewModel.deviceAlbumsByArtist
            )
            if (!isCurrentSongFM) {
                updateCurrentSong(song, albumSongs, songLaunchedBy)
            } else {
                mPlayerControlsPanelBinding.songProgress.progress = 0
                mPlayerControlsPanelBinding.songProgress.max = song?.duration!!.toInt()
                updatePlayingSongTitle(song)
                mPlayerControlsPanelBinding.playingArtist.text =
                    getString(R.string.artist_and_album, song.artist, song.album)
            }
            preparePlayback(song)
        }
    }

    override fun onOpenEqualizer() {
        if (checkIsPlayer(showError = true)) {
            if (mGoPreferences.isEqForced) {
                val eqIntent = Intent(this, EqualizerActivity::class.java)
                equalizerLauncher.launch(eqIntent)
            } else {
                mMediaPlayerHolder.openEqualizer(this, equalizerLauncher)
            }
            mNpDialog?.dismissAllowingStateLoss()
        }
    }

    override fun onOpenSleepTimerDialog() {
        if (mSleepTimerDialog == null) {
            mSleepTimerDialog = RecyclerSheet.newInstance(if (mMediaPlayerHolder.isSleepTimer) {
                RecyclerSheet.SLEEPTIMER_ELAPSED_TYPE
            } else {
                RecyclerSheet.SLEEPTIMER_TYPE
            }).apply {
                show(supportFragmentManager, RecyclerSheet.TAG_MODAL_RV)
                onSleepTimerEnabled = { enabled, value ->
                    updateSleepTimerIcon(isEnabled = enabled)
                    if (enabled) {
                        Toast.makeText(
                            this@MainActivity,
                            getString(R.string.sleeptimer_enabled, value),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                onSleepTimerDialogCancelled = {
                    mSleepTimerDialog = null
                }
            }
        }
    }

    private fun updateSleepTimerIcon(isEnabled: Boolean) {
        mDetailsFragment?.tintSleepTimerIcon(enabled = isEnabled)
        mArtistsFragment?.tintSleepTimerIcon(enabled = isEnabled)
        mAlbumsFragment?.tintSleepTimerIcon(enabled = isEnabled)
        mAllMusicFragment?.tintSleepTimerIcon(enabled = isEnabled)
        mFoldersFragment?.tintSleepTimerIcon(enabled = isEnabled)
    }

    override fun onAddToQueue(song: Music?) {
        with(mMediaPlayerHolder) {

            setCanRestoreQueue()

            song?.let { songToQueue ->

                // don't add duplicates
                val currentIndex = queueSongs.findIndex(songToQueue)
                if (currentIndex == RecyclerView.NO_POSITION) {
                    if (isQueue != null && !canRestoreQueue && isQueueStarted) {
                        val currentPosition = queueSongs.findIndex(currentSong)
                        queueSongs.add(currentPosition+1, songToQueue)
                    } else {
                        queueSongs.add(songToQueue)
                    }
                } else {
                    // song is already present but queue is already started
                    // move the song next to the played song
                    if (isQueue != null && !canRestoreQueue && isQueueStarted) {
                        queueSongs.remove(songToQueue)
                        val currentPosition = queueSongs.findIndex(currentSong)
                        queueSongs.add(currentPosition+1, songToQueue)
                    }
                }

                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.queue_song_add, songToQueue.title),
                    Toast.LENGTH_SHORT
                ).show()

                if (canRestoreQueue && restoreQueueSong == null) {
                    restoreQueueSong = songToQueue
                }

                if (!isPlaying || state == GoConstants.PAUSED) {
                    startSongFromQueue(songToQueue)
                }
            }
        }
    }

    override fun onAddAlbumToQueue(songs: List<Music>?, forcePlay: Pair<Boolean, Music?>) {
        if (checkIsPlayer(showError = true) && !songs?.isEmpty()!!) {

            with(mMediaPlayerHolder) {

                if (isCurrentSongFM) currentSongFM = null

                setCanRestoreQueue()

                // don't add duplicates
                addSongsToNextQueuePosition(if (restoreQueueSong != songs.first()) {
                    queueSongs.removeAll(songs.toSet())
                    songs
                } else {
                    songs.minus(songs.first())
                })

                val song = forcePlay.second ?: songs.first()
                if (canRestoreQueue && restoreQueueSong == null) {
                    restoreQueueSong = song
                }

                if (!isPlaying || forcePlay.first) startSongFromQueue(song)
            }
        }
    }

    override fun onSongsShuffled(songs: List<Music>?, songLaunchedBy: String) {
        val cutoff = 100
        songs?.run {
            onAddAlbumToQueue(
                if (size >= cutoff) shuffled().take(cutoff) else shuffled(),
                forcePlay = Pair(first = true, second = null)
            )
        }
    }

    override fun onUpdatePlayingAlbumSongs(songs: List<Music>?) {
        mMediaPlayerHolder.currentSong?.run {
            updatePlayingSongTitle(this)
        }
        if (!mMediaPlayerHolder.isPlaylistPlayback) {
            if (songs != null) {
                mMediaPlayerHolder.updateCurrentSongs(songs)
                return
            }
            val currentAlbumSize = mMediaPlayerHolder.getCurrentAlbumSize()
            if (currentAlbumSize != 0 && currentAlbumSize > 1) {
                // update current song to reflect this change
                mMediaPlayerHolder.updateCurrentSongs(null)
            }
        }
        if (mAllMusicFragment != null && !mAllMusicFragment?.onSongVisualizationChanged()!!) {
            Theming.applyChanges(this, mMainActivityBinding.viewPager2.currentItem)
        }
    }

    override fun onAddToFilter(stringsToFilter: List<String>?) {

        stringsToFilter?.run {
            Lists.hideItems(this)
        }

        // be sure to update queue, favorites and the controls panel
        MusicUtils.updateMediaPlayerHolderLists(this, mMusicViewModel.getRandomMusic())?.let { song ->
            val songs = MusicUtils.getAlbumSongs(
                song.artist,
                song.album,
                mMusicViewModel.deviceAlbumsByArtist
            )
            with(mMediaPlayerHolder) {
                isPlay = isPlaying
                updateCurrentSong(song, songs, GoConstants.ARTIST_VIEW)
                initMediaPlayer(song, forceReset = false)
            }
            updatePlayingInfo(restore = false)
        }
        Theming.applyChanges(this, mMainActivityBinding.viewPager2.currentItem)
    }

    override fun onFiltersCleared() {
        GoPreferences.getPrefsInstance().filters = null
        Theming.applyChanges(this, mMainActivityBinding.viewPager2.currentItem)
    }

    //method to handle intent to play audio file from external app
    private fun handleIntent(intent: Intent?) {

        intent?.let { it ->
            if (Intent.ACTION_VIEW == it.action) {
                it.data?.let { returnUri ->
                    contentResolver.query(returnUri, null, null, null, null)
                }?.use { cursor ->
                    try {
                        val displayNameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        cursor.moveToFirst()
                        mMediaPlayerHolder.currentSongFM = mMusicViewModel.getSongFromIntent(
                            cursor.getString(displayNameIndex)
                        )
                        onSongSelected(mMediaPlayerHolder.currentSongFM, null, GoConstants.ARTIST_VIEW)

                    } catch (e: Exception) {
                        e.printStackTrace()
                        notifyError(GoConstants.TAG_NO_MUSIC_INTENT)
                    }
                }
            }
        }
    }

    // interface to let MediaPlayerHolder update the UI media player controls.
    private val mMediaPlayerInterface = object : MediaPlayerInterface {

        override fun onUpdateRepeatStatus() {
            mNpDialog?.updateRepeatStatus(onPlaybackCompletion = false)
        }

        override fun onClose() {
            //finish activity if visible
            finishAndRemoveTask()
        }

        override fun onPositionChanged(position: Int) {
            mPlayerControlsPanelBinding.songProgress.setProgressCompat(position, true)
            mNpDialog?.updateProgress(position)
        }

        override fun onStateChanged() {
            updatePlayingStatus()
            mNpDialog?.updatePlayingStatus()
            if (mMediaPlayerHolder.state != GoConstants.RESUMED && mMediaPlayerHolder.state != GoConstants.PAUSED) {
                updatePlayingInfo(restore = false)
                if (mMediaPlayerHolder.isQueue != null) {
                    mQueueDialog?.swapQueueSong(mMediaPlayerHolder.currentSong)
                }
                if (sDetailsFragmentExpanded) {
                    mDetailsFragment?.swapSelectedSong(
                        mMediaPlayerHolder.currentSong?.id
                    )
                }
            }
        }

        override fun onQueueEnabled() {
            mPlayerControlsPanelBinding.queueButton.updateIconTint(
                ContextCompat.getColor(this@MainActivity, R.color.widgets_color)
            )
        }

        override fun onQueueStartedOrEnded(started: Boolean) {
            mPlayerControlsPanelBinding.queueButton.updateIconTint(
                when {
                    started -> Theming.resolveThemeColor(resources)
                    mMediaPlayerHolder.queueSongs.isEmpty() -> {
                        mQueueDialog?.dismissAllowingStateLoss()
                        Theming.resolveWidgetsColorNormal(this@MainActivity)
                    }
                    else -> {
                        mQueueDialog?.dismissAllowingStateLoss()
                        ContextCompat.getColor(
                            this@MainActivity,
                            R.color.widgets_color
                        )
                    }
                }
            )
        }

        override fun onBackupSong() {
            if (checkIsPlayer(showError = false) && !mMediaPlayerHolder.isPlaying) {
                mGoPreferences.latestPlayedSong =
                    mMediaPlayerHolder.currentSong?.copy(
                        startFrom = mMediaPlayerHolder.playerPosition,
                        launchedBy = mMediaPlayerHolder.launchedBy
                    )
            }
        }

        override fun onUpdateSleepTimerCountdown(value: Long) {
            mSleepTimerDialog?.run {
                if (sheetType == RecyclerSheet.SLEEPTIMER_ELAPSED_TYPE) {
                    val newValue = value.toFormattedDuration(isAlbum = false, isSeekBar = true)
                    updateCountdown(newValue)
                }
            }
        }

        override fun onStopSleepTimer() {
            mSleepTimerDialog?.dismissAllowingStateLoss()
            updateSleepTimerIcon(isEnabled = false)
        }

        override fun onUpdateFavorites() {
            onFavoriteAddedOrRemoved()
        }

        override fun onRepeat(toastMessage: Int) {
            Toast.makeText(this@MainActivity, toastMessage, Toast.LENGTH_SHORT).show()
        }

        override fun onListEnded() {
            Toast.makeText(this@MainActivity, R.string.error_list_ended, Toast.LENGTH_SHORT).show()
        }
    }

    // ViewPager2 adapter class
    private inner class ScreenSlidePagerAdapter(fa: FragmentActivity): FragmentStateAdapter(fa) {
        override fun getItemCount() = mGoPreferences.activeTabs.toList().size
        override fun createFragment(position: Int): Fragment = handleOnNavigationItemSelected(position)
    }
}
