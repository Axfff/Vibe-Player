package com.iven.musicplayergo.raptor

import android.app.Dialog
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.DialogFragment
import androidx.preference.PreferenceManager
import com.iven.musicplayergo.R

/** Uses the same keys as app Settings, without taking control of music playback. */
class RaptorCompanionSettingsDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val padding = (24 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, padding / 2)
        }
        val enabled = SwitchCompat(context).apply {
            id = R.id.raptor_companion_enabled
            setText(R.string.raptor_companion_enable)
            isChecked = preferences.getBoolean(RaptorCompanion.ENABLED, false)
            minHeight = padding * 2
        }
        val alternate = SwitchCompat(context).apply {
            id = R.id.raptor_companion_alternate
            setText(R.string.raptor_companion_alternate)
            isChecked = preferences.getBoolean(RaptorCompanion.ALTERNATE, false)
            isEnabled = enabled.isChecked
            minHeight = padding * 2
        }
        enabled.setOnCheckedChangeListener { _, checked ->
            preferences.edit().putBoolean(RaptorCompanion.ENABLED, checked).apply()
            alternate.isEnabled = checked
        }
        alternate.setOnCheckedChangeListener { _, checked ->
            preferences.edit().putBoolean(RaptorCompanion.ALTERNATE, checked).apply()
        }
        content.addView(enabled)
        content.addView(alternate)
        return AlertDialog.Builder(context).setTitle(R.string.raptor_companion_title)
            .setMessage(R.string.raptor_companion_summary).setView(content)
            .setPositiveButton(android.R.string.ok, null).create()
    }
}
