package com.vxpemu.android.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Remembers read access to a user-selected document tree across launches. */
object FolderPermissions {
    fun remember(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Some document providers do not offer persistable permission. The
            // URI still works for this session and the next import can be repeated.
        }
        AppSettings(context).folderUri = uri.toString()
    }

    fun clear(context: Context) {
        AppSettings(context).folderUri = null
    }
}
