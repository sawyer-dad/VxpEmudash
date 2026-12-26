package com.vxpemu.android.data

import android.graphics.Bitmap

/** One importable VRE/MRE package and its extracted library artwork. */
data class GameEntry(
    val key: String,
    val sourceUri: String,
    val fileName: String,
    val relativePath: String,
    val displayName: String,
    val kind: String,
    val width: Int,
    val height: Int,
    val size: Long,
    val icon: Bitmap?,
    val inspectionError: String?,
) {
    val subtitle: String
        get() = buildString {
            append(kind)
            if (width > 0 && height > 0) append(" · ${width}×${height}")
            if (size > 0) append(" · ${formatSize(size)}")
        }

    companion object {
        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
