package com.overplayer.app

import android.net.Uri

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val uri: Uri,
    val albumId: Long = -1L,
    val folder: String = "",
    val dateAdded: Long = 0L
) {
    val folderName: String get() = folder.substringAfterLast('/').ifBlank { "Internal storage" }
}
