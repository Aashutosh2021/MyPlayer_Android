package com.myplayer.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val source: String = SOURCE_MANUAL,
    val externalId: String? = null,
    val mixItEnabled: Boolean = false,
    val mixItFallback: String? = null,
) {
    companion object {
        const val SOURCE_MANUAL = "MANUAL"
        const val SOURCE_YOUTUBE = "YOUTUBE"
        const val SOURCE_SPOTIFY = "SPOTIFY"
    }
}
