package com.iven.musicplayergo.fragments

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.*
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.MusicViewModel
import com.iven.musicplayergo.R
import com.iven.musicplayergo.databinding.FragmentMusicContainersBinding
import com.iven.musicplayergo.databinding.GenericItemBinding
import com.iven.musicplayergo.extensions.handleViewVisibility
import com.iven.musicplayergo.extensions.loadWithError
import com.iven.musicplayergo.extensions.setTitleColor
import com.iven.musicplayergo.extensions.toAlbumAndSongCount
import com.iven.musicplayergo.extensions.toSongCount
import com.iven.musicplayergo.extensions.waitForCover
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.covers.loadCover
import com.iven.musicplayergo.player.MediaPlayerHolder
import com.iven.musicplayergo.ui.MediaControlInterface
import com.iven.musicplayergo.ui.UIControlInterface
import com.iven.musicplayergo.utils.Lists
import com.iven.musicplayergo.utils.Theming
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import me.zhanghai.android.fastscroll.PopupTextProvider


/**
 * A simple [Fragment] subclass.
 * Use the [MusicContainersFragment.newInstance] factory method to
 * create an instance of this fragment.
 */
class MusicContainersFragment : Fragment(),
    SearchView.OnQueryTextListener {

    private var _musicContainerListBinding: FragmentMusicContainersBinding? = null

    // View model
    private lateinit var mMusicViewModel: MusicViewModel

    private var mLaunchedBy = GoConstants.ARTIST_VIEW

    private var mList: MutableList<String>? = null

    private lateinit var mListAdapter: MusicContainersAdapter

    private lateinit var mUiControlInterface: UIControlInterface
    private lateinit var mMediaControlInterface: MediaControlInterface

    private lateinit var mSortMenuItem: MenuItem
    private var mSorting = GoConstants.DESCENDING_SORTING

    private val sLaunchedByArtistView get() = mLaunchedBy == GoConstants.ARTIST_VIEW
    private val sLaunchedByAlbumView get() = mLaunchedBy == GoConstants.ALBUM_VIEW

    private val sIsFastScrollerPopup get() = mSorting == GoConstants.ASCENDING_SORTING || mSorting == GoConstants.DESCENDING_SORTING

    private var actionMode: ActionMode? = null
    private val isActionMode get() = actionMode != null

    override fun onAttach(context: Context) {
        super.onAttach(context)

        arguments?.getString(TAG_LAUNCHED_BY)?.let { launchedBy ->
            mLaunchedBy = launchedBy
        }

        // This makes sure that the container activity has implemented
        // the callback interface. If not, it throws an exception
        try {
            mUiControlInterface = activity as UIControlInterface
            mMediaControlInterface = activity as MediaControlInterface
        } catch (e: ClassCastException) {
            e.printStackTrace()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _musicContainerListBinding = null
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        _musicContainerListBinding = FragmentMusicContainersBinding.inflate(inflater, container, false)
        return _musicContainerListBinding?.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        mMusicViewModel =
            ViewModelProvider(requireActivity())[MusicViewModel::class.java].apply {
                deviceMusic.observe(viewLifecycleOwner) { returnedMusic ->
                    if (returnedMusic != null) {
                        mSorting = getSortingMethodFromPrefs()
                        mList = getSortedList() ?: mutableListOf()
                        if (_musicContainerListBinding?.artistsFoldersRv?.adapter == null) {
                            finishSetup()
                        } else {
                            stopActionMode()
                            val search = _musicContainerListBinding?.searchToolbar?.menu
                                ?.findItem(R.id.action_search)?.actionView as? SearchView
                            if (!search?.query.isNullOrEmpty()) {
                                mList = Lists.processQueryForStringsLists(search?.query.toString(), mList)
                                    .orEmpty().toMutableList()
                            }
                            mListAdapter.swapList(mList)
                        }
                    }
                }
            }
    }

    private fun finishSetup() {

        _musicContainerListBinding?.artistsFoldersRv?.run {
            setHasFixedSize(true)
            itemAnimator = null
            mListAdapter = MusicContainersAdapter()
            adapter = mListAdapter
            FastScrollerBuilder(this).useMd2Style().build()
            if (sLaunchedByAlbumView) recycledViewPool.setMaxRecycledViews(0, 0)
        }

        _musicContainerListBinding?.searchToolbar?.let { stb ->

            stb.menu.clear()
            stb.inflateMenu(R.menu.menu_search)
            stb.title = getFragmentTitle()
            stb.overflowIcon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_sort)

            with (stb.menu) {

                mSortMenuItem = Lists.getSelectedSorting(mSorting, this).apply {
                    setTitleColor(Theming.resolveThemeColor(resources))
                }

                with(findItem(R.id.action_search).actionView as SearchView) {
                    setOnQueryTextListener(this@MusicContainersFragment)
                    setOnQueryTextFocusChangeListener { _, hasFocus ->
                        stb.menu.setGroupVisible(R.id.sorting, !hasFocus)
                        stb.menu.findItem(R.id.sleeptimer).isVisible = !hasFocus
                    }
                }
                setMenuOnItemClickListener(this)
            }
        }

        tintSleepTimerIcon(enabled = MediaPlayerHolder.getInstance().isSleepTimer)
    }

    fun tintSleepTimerIcon(enabled: Boolean) {
        _musicContainerListBinding?.searchToolbar?.run {
            Theming.tintSleepTimerMenuItem(this, enabled)
        }
    }

    private fun getSortedList(): MutableList<String>? {
        return when (mLaunchedBy) {
            GoConstants.ARTIST_VIEW ->
                Lists.getSortedList(
                    mSorting,
                    mMusicViewModel.deviceAlbumsByArtist?.keys?.toMutableList()
                )
            GoConstants.FOLDER_VIEW ->
                Lists.getSortedList(
                    mSorting,
                    mMusicViewModel.deviceMusicByFolder?.keys?.toMutableList()
                )
            else ->
                Lists.getSortedListWithNull(
                    mSorting,
                    mMusicViewModel.deviceMusicByAlbum?.keys?.toMutableList()
                )
        }
    }

    private fun getSortingMethodFromPrefs(): Int {
        return when (mLaunchedBy) {
            GoConstants.ARTIST_VIEW ->
                GoPreferences.getPrefsInstance().artistsSorting
            GoConstants.FOLDER_VIEW ->
                GoPreferences.getPrefsInstance().foldersSorting
            else ->
                GoPreferences.getPrefsInstance().albumsSorting
        }
    }

    private fun getFragmentTitle(): String {
        val stringId = when (mLaunchedBy) {
            GoConstants.ARTIST_VIEW ->
                R.string.artists
            GoConstants.FOLDER_VIEW ->
                R.string.folders
            else ->
                R.string.albums
        }
        return getString(stringId)
    }

    private fun setListDataSource(selectedList: List<String>?) {
        if (selectedList != null) mListAdapter.swapList(selectedList)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun onUpdateCoverOption() {
        _musicContainerListBinding?.artistsFoldersRv?.adapter?.notifyDataSetChanged()
    }

    override fun onQueryTextChange(newText: String?): Boolean {
        setListDataSource(Lists.processQueryForStringsLists(newText, getSortedList()) ?: mList)
        return false
    }

    override fun onQueryTextSubmit(query: String?) = false

    private fun setMenuOnItemClickListener(menu: Menu) {
        _musicContainerListBinding?.searchToolbar?.setOnMenuItemClickListener {

            when (it.itemId) {
                R.id.sleeptimer -> mUiControlInterface.onOpenSleepTimerDialog()
                else -> if (it.itemId != R.id.action_search) {
                    mSorting = it.order

                    mList = getSortedList()
                    setListDataSource(mList)

                    mSortMenuItem.setTitleColor(
                        Theming.resolveColorAttr(
                            requireContext(),
                            android.R.attr.textColorPrimary
                        )
                    )

                    mSortMenuItem = Lists.getSelectedSorting(mSorting, menu).apply {
                        setTitleColor(Theming.resolveThemeColor(resources))
                    }

                    saveSortingMethodToPrefs(mSorting)
                }
            }
            return@setOnMenuItemClickListener true
        }
    }

    private fun saveSortingMethodToPrefs(sortingMethod: Int) {
        with(GoPreferences.getPrefsInstance()) {
            when (mLaunchedBy) {
                GoConstants.ARTIST_VIEW -> artistsSorting = sortingMethod
                GoConstants.FOLDER_VIEW -> foldersSorting = sortingMethod
                else -> albumsSorting = sortingMethod
            }
        }
    }

    companion object {

        private const val TAG_LAUNCHED_BY = "SELECTED_FRAGMENT"

        /**
         * Use this factory method to create a new instance of
         * this fragment using the provided parameters.
         *
         * @return A new instance of fragment MusicContainersListFragment.
         */
        @JvmStatic
        fun newInstance(launchedBy: String) = MusicContainersFragment().apply {
            arguments = bundleOf(TAG_LAUNCHED_BY to launchedBy)
        }
    }

    // Height of the selection bar, which takes the theme's action bar size.
    private fun actionBarHeight(): Int {
        val value = TypedValue()
        return if (requireActivity().theme.resolveAttribute(androidx.appcompat.R.attr.actionBarSize, value, true)) {
            TypedValue.complexToDimensionPixelSize(value.data, resources.displayMetrics)
        } else {
            0
        }
    }

    fun stopActionMode() {
        actionMode?.finish()
        actionMode = null
    }

    private inner class MusicContainersAdapter : RecyclerView.Adapter<MusicContainersAdapter.ArtistHolder>(), PopupTextProvider {

        private val itemsToHide = mutableListOf<String>()

        val actionModeCallback = object : ActionMode.Callback {

            override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                requireActivity().menuInflater.inflate(R.menu.menu_action_mode, menu)
                // The bar is pinned to the top of the window; with the shortcut row gone it covers the toolbar.
                // During a scan the row stays and its pills grow to the bar's height, so the bar covers only
                // the pills and the progress and result below them stay on screen.
                if (requireActivity().findViewById<View>(R.id.library_scan_progress)?.isVisible != true) {
                    requireActivity().findViewById<View>(R.id.library_actions).handleViewVisibility(show = false)
                    // The tab's toolbar is now under the opaque bar: keep screen readers off it too.
                    _musicContainerListBinding?.searchToolbar?.importantForAccessibility =
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                } else {
                    requireActivity().findViewById<View>(R.id.library_action_buttons)?.minimumHeight = actionBarHeight()
                }
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                return false
            }

            override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
                return when (item?.itemId) {
                    R.id.action_hide -> {
                        mUiControlInterface.onAddToFilter(itemsToHide)
                        true
                    }
                    R.id.action_play -> {
                        val itemToFind = itemsToHide.first()
                        val songs = when {
                            sLaunchedByArtistView -> mMusicViewModel.deviceSongsByArtist?.get(itemToFind)
                            sLaunchedByAlbumView -> mMusicViewModel.deviceMusicByAlbum?.get(itemToFind)
                            else -> mMusicViewModel.deviceMusicByFolder?.get(itemToFind)
                        }
                        mMediaControlInterface.onAddAlbumToQueue(songs, forcePlay = Pair(first = true, second = null))
                        stopActionMode()
                    true
                    }
                    else -> false
                }
            }

            @SuppressLint("NotifyDataSetChanged")
            override fun onDestroyActionMode(mode: ActionMode?) {
                actionMode = null
                itemsToHide.clear()
                notifyDataSetChanged()
                activity?.findViewById<View>(R.id.library_actions)?.handleViewVisibility(show = true)
                activity?.findViewById<View>(R.id.library_action_buttons)?.minimumHeight = 0
                _musicContainerListBinding?.searchToolbar?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            }
        }

        @SuppressLint("NotifyDataSetChanged")
        fun swapList(newItems: List<String>?) {
            mList = newItems?.toMutableList()
            notifyDataSetChanged()
        }

        override fun getPopupText(position: Int): String {
            if (sIsFastScrollerPopup) {
                mList?.get(position)?.run {
                    if (isNotEmpty()) return first().toString()
                }
            }
            return ""
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ArtistHolder {
            val binding = GenericItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ArtistHolder(binding)
        }

        override fun getItemCount(): Int {
            return mList?.size!!
        }

        override fun onBindViewHolder(holder: ArtistHolder, position: Int) {
            holder.bindItems(mList?.get(holder.absoluteAdapterPosition)!!)
        }

        inner class ArtistHolder(private val binding: GenericItemBinding): RecyclerView.ViewHolder(binding.root) {

            fun bindItems(item: String) {

                with(binding) {

                    albumCover.background.alpha = Theming.getAlbumCoverAlpha(requireContext())
                    if (sLaunchedByAlbumView) {
                        mMusicViewModel.deviceMusicByAlbum?.get(item)?.firstOrNull()?.let { song ->
                            albumCover.loadCover(CoverTarget.Album(song.albumId ?: 0, song.artist, song.album))
                        }
                    } else {
                        albumCover.setImageResource(
                            if (sLaunchedByArtistView) R.drawable.ic_artist_tile else R.drawable.ic_folder_tile
                        )
                    }

                    title.text = item
                    subtitle.text = getItemsSubtitle(item)

                    selector.handleViewVisibility(show = itemsToHide.contains(item))

                    root.setOnClickListener {
                        if (isActionMode) {
                            setItemViewSelected(item, absoluteAdapterPosition)
                            return@setOnClickListener
                        }
                        mUiControlInterface.onArtistOrFolderSelected(item, mLaunchedBy)
                    }
                    root.setOnLongClickListener {
                        startActionMode()
                        setItemViewSelected(item, absoluteAdapterPosition)
                        return@setOnLongClickListener true
                    }
                }
            }
        }

        private fun getItemsSubtitle(item: String): String? {
            return when (mLaunchedBy) {
                GoConstants.ARTIST_VIEW ->
                    getArtistSubtitle(item)
                GoConstants.FOLDER_VIEW ->
                    resources.toSongCount(mMusicViewModel.deviceMusicByFolder?.getValue(item)?.size)
                else -> mMusicViewModel.deviceMusicByAlbum?.get(item)?.first()?.artist
            }
        }

        private fun getArtistSubtitle(item: String) = resources.toAlbumAndSongCount(
            mMusicViewModel.deviceAlbumsByArtist?.getValue(item)?.size,
            mMusicViewModel.deviceSongsByArtist?.getValue(item)?.size
        )

        private fun startActionMode() {
            if (!isActionMode) actionMode = _musicContainerListBinding?.searchToolbar?.startActionMode(actionModeCallback)
        }

        private fun setItemViewSelected(itemTitle: String, position: Int) {
            if (!itemsToHide.remove(itemTitle)) {
                itemsToHide.add(itemTitle)
                mList?.run {
                    if (itemsToHide.size - 1 >= size - 1) itemsToHide.remove(itemTitle)
                }
            }
            actionMode?.title = resources.getQuantityString(R.plurals.library_selected_count, itemsToHide.size, itemsToHide.size)
            notifyItemChanged(position)
            if (itemsToHide.isEmpty()) {
                stopActionMode()
            } else {
                actionMode?.menu?.findItem(R.id.action_play)?.isVisible = itemsToHide.size < 2
            }
        }
    }
}
