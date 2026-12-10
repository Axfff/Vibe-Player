package com.iven.musicplayergo.raptor

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.photos.PhotoRecommendationsDialogFragment
import com.iven.musicplayergo.photos.PhotoSourcesDialogFragment
import com.iven.musicplayergo.utils.SongNames

/** Capture the song when opening; a playlist skip never redirects an in-flight edit. */
class RaptorTrackActionsDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val uri = requireArguments().getString("uri")!!
        val title = requireArguments().getString("title").orEmpty()
        val target = CoverTarget.Track(uri)
        return AlertDialog.Builder(requireContext()).setTitle(title)
            .setItems(arrayOf(getString(R.string.raptor_rename_song), getString(R.string.photo_choose_song_photos), getString(R.string.photo_recommend_song))) { _, which ->
                when (which) {
                    0 -> RaptorRenameSongDialog().apply { arguments = bundleOf("uri" to uri, "title" to title) }
                        .show(parentFragmentManager, "raptor-rename")
                    1 -> PhotoSourcesDialogFragment.newInstance(target, title).show(parentFragmentManager, "raptor-sources")
                    else -> PhotoRecommendationsDialogFragment.newInstance(target).apply { requireArguments().putString("track_title", title) }
                        .show(parentFragmentManager, "raptor-recommendations")
                }
            }.setNegativeButton(android.R.string.cancel, null).create()
    }
    companion object {
        fun newInstance(uri: Uri, title: String) = RaptorTrackActionsDialog().apply { arguments = bundleOf("uri" to uri.toString(), "title" to title) }
    }
}

class RaptorRenameSongDialog : DialogFragment() {
    private var input: EditText? = null
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val layout = LinearLayout(requireContext()).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 16) }
        layout.addView(TextView(requireContext()).apply { setText(R.string.raptor_rename_song_description) })
        input = EditText(requireContext()).apply {
            isSingleLine = true
            filters = arrayOf(android.text.InputFilter.LengthFilter(120))
            setText(savedInstanceState?.getString("draft") ?: requireArguments().getString("title"))
            setSelection(text.length)
        }.also { layout.addView(it) }
        return AlertDialog.Builder(requireContext()).setTitle(R.string.raptor_rename_song).setView(layout)
            .setPositiveButton(R.string.raptor_rename_song_save, null).setNegativeButton(android.R.string.cancel, null).create()
    }
    override fun onStart() {
        super.onStart()
        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = input?.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) { input?.error = getString(R.string.raptor_rename_song_empty); return@setOnClickListener }
            try { SongNames.save(requireContext(), Uri.parse(requireArguments().getString("uri")), name); dismiss() }
            catch (_: Exception) { input?.error = getString(R.string.raptor_rename_song_failed) }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) { outState.putString("draft", input?.text?.toString()); super.onSaveInstanceState(outState) }
    override fun onDestroyView() { input = null; super.onDestroyView() }
}
