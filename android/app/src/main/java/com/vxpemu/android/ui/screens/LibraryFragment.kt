package com.vxpemu.android.ui.screens

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.vxpemu.android.R
import com.vxpemu.android.data.FolderPermissions
import com.vxpemu.android.data.GameEntry
import com.vxpemu.android.data.GameLibrary
import com.vxpemu.android.data.LibraryViewModel
import com.vxpemu.android.ui.components.GameAdapter

class LibraryFragment : Fragment() {
    private val viewModel: LibraryViewModel by activityViewModels()
    private lateinit var adapter: GameAdapter
    private lateinit var recycler: RecyclerView
    private lateinit var emptyState: View
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var rescanButton: MaterialButton
    private var allGames: List<GameEntry> = emptyList()
    private var query = ""

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            FolderPermissions.remember(requireContext(), uri)
            viewModel.importFolder(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_library, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        recycler = view.findViewById(R.id.game_list)
        emptyState = view.findViewById(R.id.empty_state)
        progress = view.findViewById(R.id.scan_progress)
        status = view.findViewById(R.id.library_status)
        rescanButton = view.findViewById(R.id.rescan_button)
        adapter = GameAdapter(::openGame)
        recycler.adapter = adapter
        recycler.layoutManager = GridLayoutManager(requireContext(), 2)
        recycler.setHasFixedSize(false)

        view.findViewById<MaterialButton>(R.id.import_button).setOnClickListener { folderPicker.launch(null) }
        view.findViewById<MaterialButton>(R.id.empty_import_button).setOnClickListener { folderPicker.launch(null) }
        rescanButton.setOnClickListener { viewModel.rescan() }
        view.findViewById<TextInputEditText>(R.id.search_input).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {
                query = text?.toString().orEmpty()
                applyFilter()
            }
            override fun afterTextChanged(text: Editable?) = Unit
        })

        viewModel.scanning.observe(viewLifecycleOwner) { scanning ->
            progress.visibility = if (scanning == true) View.VISIBLE else View.GONE
            rescanButton.visibility = if (viewModel.treeUri != null) View.VISIBLE else View.GONE
            if (scanning == true) status.setText(R.string.scanning)
        }
        viewModel.snapshot.observe(viewLifecycleOwner) { result ->
            if (result == null) return@observe
            showResult(result)
        }
        if (viewModel.snapshot.value == null && viewModel.treeUri != null) viewModel.rescan()
    }

    private fun showResult(result: GameLibrary.ScanResult) {
        allGames = result.entries
        applyFilter()
        rescanButton.visibility = if (viewModel.treeUri != null) View.VISIBLE else View.GONE
        val count = result.entries.size
        status.text = when {
            result.error != null -> result.error
            count == 0 -> getString(R.string.folder_empty)
            else -> "${result.folderName} · $count game${if (count == 1) "" else "s"}"
        }
        emptyState.visibility = if (allGames.isEmpty() && viewModel.scanning.value != true) View.VISIBLE else View.GONE
        recycler.visibility = if (allGames.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun applyFilter() {
        val normalized = query.trim().lowercase()
        val filtered = if (normalized.isEmpty()) allGames else allGames.filter { game ->
            listOf(game.displayName, game.fileName, game.relativePath).any {
                it.lowercase().contains(normalized)
            }
        }
        adapter.submitList(filtered)
        if (allGames.isNotEmpty()) {
            emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            recycler.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    private fun openGame(game: GameEntry) {
        val intent = Intent(requireContext(), GameActivity::class.java)
            .putExtra(GameActivity.EXTRA_GAME_URI, game.sourceUri)
            .putExtra(GameActivity.EXTRA_FILE_NAME, game.fileName)
            .putExtra(GameActivity.EXTRA_GAME_KEY, game.key)
            .putExtra(GameActivity.EXTRA_GAME_NAME, game.displayName)
        startActivity(intent)
    }
}
