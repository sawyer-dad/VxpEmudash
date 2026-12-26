package com.vxpemu.android.data

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val library = GameLibrary(application)
    val snapshot = androidx.lifecycle.MutableLiveData<GameLibrary.ScanResult>()
    val scanning = androidx.lifecycle.MutableLiveData<Boolean>()
    var treeUri: Uri? = null
        private set

    init {
        scanning.value = false
    }

    fun importFolder(uri: Uri) {
        treeUri = uri
        scan(uri)
    }

    fun rescan() {
        treeUri?.let(::scan)
    }

    fun clearFolder() {
        treeUri = null
        snapshot.value = GameLibrary.ScanResult("Game folder", emptyList())
        scanning.value = false
    }

    private fun scan(uri: Uri) {
        if (scanning.value == true) return
        scanning.value = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { library.scan(uri) }
                snapshot.value = result
            } catch (error: Exception) {
                snapshot.value = GameLibrary.ScanResult(
                    "Game folder",
                    emptyList(),
                    error.message ?: "The game folder could not be scanned",
                )
            } finally {
                scanning.value = false
            }
        }
    }
}
