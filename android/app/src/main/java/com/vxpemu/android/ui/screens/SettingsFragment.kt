package com.vxpemu.android.ui.screens

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.Spinner
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.switchmaterial.SwitchMaterial
import com.vxpemu.android.R
import com.vxpemu.android.data.AppSettings
import com.vxpemu.android.data.FolderPermissions
import com.vxpemu.android.data.LibraryViewModel
import com.vxpemu.android.emulator.NativeBridge

class SettingsFragment : Fragment() {
    private val viewModel: LibraryViewModel by activityViewModels()
    private lateinit var settings: AppSettings

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = AppSettings(requireContext())
        val keypad = view.findViewById<SwitchMaterial>(R.id.switch_virtual_keypad)
        val persistence = view.findViewById<SwitchMaterial>(R.id.switch_persistence)
        val keepAwake = view.findViewById<SwitchMaterial>(R.id.switch_keep_awake)
        keypad.isChecked = settings.virtualKeypad
        persistence.isChecked = settings.persistence
        keepAwake.isChecked = settings.keepAwake
        keypad.setOnCheckedChangeListener { _, checked ->
            settings.virtualKeypad = checked
            try {
                NativeBridge.nativeSetVirtualKeypad(checked)
            } catch (_: Throwable) {
                // Settings remain usable when a native core is unavailable.
            }
        }
        persistence.setOnCheckedChangeListener { _, checked -> settings.persistence = checked }
        keepAwake.setOnCheckedChangeListener { _, checked -> settings.keepAwake = checked }

        val profiles = AppSettings.ScreenProfile.PROFILES
        val spinner = view.findViewById<Spinner>(R.id.screen_profile_spinner)
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            profiles.map { it.label },
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(profiles.indexOfFirst { it.id == settings.screenProfile }.coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, selected: View?, position: Int, id: Long) {
                settings.screenProfile = profiles[position].id
            }
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        view.findViewById<com.google.android.material.button.MaterialButton>(R.id.forget_folder_button)
            .setOnClickListener {
                FolderPermissions.clear(requireContext())
                viewModel.clearFolder()
                Toast.makeText(requireContext(), "Imported folder forgotten", Toast.LENGTH_SHORT).show()
            }
    }
}
