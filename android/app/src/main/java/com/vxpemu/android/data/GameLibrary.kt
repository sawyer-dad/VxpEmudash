package com.vxpemu.android.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.vxpemu.android.emulator.NativeBridge
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** Reads a user-selected SAF tree without requiring broad storage permission. */
class GameLibrary(private val context: Context) {
    data class ScanResult(
        val folderName: String,
        val entries: List<GameEntry>,
        val error: String? = null,
    )

    fun scan(tree: Uri): ScanResult {
        val root = DocumentFile.fromTreeUri(context, tree)
            ?: return ScanResult("Game folder", emptyList(), "The selected folder is not available")
        val entries = mutableListOf<GameEntry>()
        var failed = 0
        try {
            walk(root, "", 0, entries) { failed++ }
        } catch (error: Exception) {
            return ScanResult(
                root.name ?: "Game folder",
                entries,
                error.message ?: "The game folder could not be read",
            )
        }
        entries.sortBy { it.displayName.lowercase() }
        return ScanResult(root.name ?: "Game folder", entries, if (failed > 0) "$failed package(s) could not be inspected" else null)
    }

    private fun walk(
        directory: DocumentFile,
        prefix: String,
        depth: Int,
        output: MutableList<GameEntry>,
        onFailure: () -> Unit,
    ) {
        if (depth > 12 || output.size >= MAX_PACKAGES) return
        val children = directory.listFiles()
        for (child in children) {
            if (output.size >= MAX_PACKAGES) return
            val name = child.name ?: continue
            if (child.isDirectory) {
                walk(child, prefix + name + "/", depth + 1, output, onFailure)
                continue
            }
            if (!isPackage(name) || !child.canRead()) continue
            val relativePath = prefix + name
            val uri = child.uri.toString()
            val bytes = readPackage(child)
            val metadata = bytes?.let { inspect(it, name) }
            val size = child.length().let { length ->
                if (length > 0) length else bytes?.size?.toLong() ?: 0L
            }
            val key = sha256(uri)
            val icon = metadata?.iconPng?.let(::decodeIcon)
            val displayName = metadata?.name?.takeIf { it.isNotBlank() }
                ?: name.substringBeforeLast('.', name)
            output += GameEntry(
                key = key,
                sourceUri = uri,
                fileName = name,
                relativePath = relativePath,
                displayName = displayName,
                kind = metadata?.kind ?: "VRE/MRE package",
                width = metadata?.width ?: 0,
                height = metadata?.height ?: 0,
                size = size.coerceAtLeast(0),
                icon = icon,
                inspectionError = metadata?.error ?: if (bytes == null) "Package data could not be read" else null,
            )
            if (metadata?.error != null) onFailure()
        }
    }

    private fun inspect(bytes: ByteArray, name: String) = try {
        NativeBridge.nativeInspect(bytes, name)
    } catch (_: UnsatisfiedLinkError) {
        null
    } catch (_: Exception) {
        null
    }

    private fun readPackage(file: DocumentFile): ByteArray? {
        try {
            val stream = context.contentResolver.openInputStream(file.uri) ?: return null
            return stream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    if (output.size() + count > MAX_INSPECT_BYTES) return null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } catch (_: Exception) {
            return null
        }
    }

    private fun decodeIcon(bytes: ByteArray): Bitmap? {
        try {
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val largest = maxOf(decoded.width, decoded.height)
            if (largest <= 256) return decoded
            val scale = 256f / largest
            return Bitmap.createScaledBitmap(
                decoded,
                maxOf(1, (decoded.width * scale).toInt()),
                maxOf(1, (decoded.height * scale).toInt()),
                true,
            )
        } catch (_: Exception) {
            return null
        }
    }

    private fun isPackage(name: String): Boolean {
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension == "vxp" || extension == "axf"
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_PACKAGES = 2000
        private const val MAX_INSPECT_BYTES = 64 * 1024 * 1024
    }
}
