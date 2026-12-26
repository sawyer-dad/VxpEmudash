package com.vxpemu.android

import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vxpemu.android.data.AppSettings
import com.vxpemu.android.data.FolderPermissions
import com.vxpemu.android.data.LibraryViewModel
import com.vxpemu.android.ui.screens.AboutFragment
import com.vxpemu.android.ui.screens.LibraryFragment
import com.vxpemu.android.ui.screens.SettingsFragment
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onFolderSelected(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val navigation = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        navigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_library -> showPage(LibraryFragment(), R.id.nav_library)
                R.id.nav_settings -> showPage(SettingsFragment(), R.id.nav_settings)
                R.id.nav_about -> showPage(AboutFragment(), R.id.nav_about)
                else -> false
            }
        }
        if (savedInstanceState == null) {
            showPage(LibraryFragment(), R.id.nav_library)
            navigation.selectedItemId = R.id.nav_library
            val savedFolder = AppSettings(this).folderUri
            if (savedFolder != null) {
                libraryViewModel.importFolder(Uri.parse(savedFolder))
            } else {
                showImportPrompt()
            }
        }
    }

    fun chooseFolder() {
        folderPicker.launch(null)
    }

    private fun onFolderSelected(uri: Uri) {
        FolderPermissions.remember(this, uri)
        libraryViewModel.importFolder(uri)
        findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = R.id.nav_library
    }

    private fun showImportPrompt() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.import_title)
            .setMessage(R.string.import_message)
            .setPositiveButton(R.string.choose_folder) { _, _ -> chooseFolder() }
            .setNegativeButton(R.string.not_now, null)
            .show()
    }

    private fun showPage(fragment: Fragment, itemId: Int): Boolean {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        if (findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId != itemId) {
            findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = itemId
        }
        return true
    }
}
