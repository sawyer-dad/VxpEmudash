package com.vxpemu.android.emulator

import android.content.Context
import android.net.Uri
import com.vxpemu.android.data.AppSettings
import java.io.File
import java.io.FileOutputStream

/** Creates the private, real paths required by the libretro core. */
object GameRuntime {
    data class PreparedGame(
        val packageFile: File,
        val saveDirectory: File,
        val stateFile: File,
    )

    fun prepare(
        context: Context,
        sourceUri: String,
        fileName: String,
        gameKey: String,
        profile: AppSettings.ScreenProfile,
    ): PreparedGame {
        val safeName = fileName
            .substringAfterLast('/')
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "game.vxp" }
        val runtimeDirectory = File(context.filesDir, "runtime/$gameKey/${profile.directory}")
        if (!runtimeDirectory.exists() && !runtimeDirectory.mkdirs()) {
            throw IllegalStateException("Could not create the game runtime directory")
        }
        val target = File(runtimeDirectory, safeName)
        val temporary = File(runtimeDirectory, "$safeName.importing")
        val input = context.contentResolver.openInputStream(Uri.parse(sourceUri))
            ?: throw IllegalStateException("The selected game is no longer available")
        input.use { source ->
            FileOutputStream(temporary).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    if (count > 0) output.write(buffer, 0, count)
                }
                output.fd.sync()
            }
        }
        if (target.exists() && !target.delete()) {
            temporary.delete()
            throw IllegalStateException("Could not replace the previous game copy")
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IllegalStateException("Could not finalize the game copy")
        }

        val saveDirectory = File(context.filesDir, "saves/$gameKey")
        if (!saveDirectory.exists() && !saveDirectory.mkdirs()) {
            throw IllegalStateException("Could not create guest-file storage")
        }
        val stateFile = File(context.filesDir, "states/$gameKey.state")
        stateFile.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) {
                throw IllegalStateException("Could not create save-state storage")
            }
        }
        return PreparedGame(target, saveDirectory, stateFile)
    }
}
