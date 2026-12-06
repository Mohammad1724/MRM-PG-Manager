package com.mrm.pgmanager.utils

import android.content.Context
import android.net.Uri

/** Automatic work needs a durable write grant, not just a displayed folder string. */
internal fun backupDestinationReady(context: Context, folder: String?): Boolean {
    if (folder.isNullOrBlank()) return false
    return runCatching {
        val uri = Uri.parse(folder)
        context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    }.getOrDefault(false)
}
