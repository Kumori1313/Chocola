package com.sosauce.chocola.core.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Upsert
    suspend fun upsertPlaylist(playlist: Playlist)

    @Query("UPDATE playlist SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Int, favorite: Boolean)

    @Query("UPDATE playlist SET useManualOrder = :enabled WHERE id = :id")
    suspend fun setManualSort(id: Int, enabled: Boolean)

    @Query("SELECT * FROM playlist WHERE id = :id")
    suspend fun getPlaylist(id: Int): Playlist?

    @Transaction
    suspend fun updateMetadata(edited: Playlist) {
        val current = getPlaylist(edited.id) ?: return
        upsertPlaylist(current.copy(
            name = edited.name, emoji = edited.emoji, color = edited.color,
            tags = edited.tags, banner = edited.banner
        ))
    }

    @Transaction
    suspend fun addTracks(id: Int, mediaIds: List<String>) {
        val current = getPlaylist(id) ?: return
        upsertPlaylist(current.copy(musics = current.musics + mediaIds))
    }

    @Transaction
    suspend fun removeTracks(id: Int, mediaIds: Set<String>) {
        val current = getPlaylist(id) ?: return
        val remaining = current.musics - mediaIds
        if (remaining != current.musics) {
            upsertPlaylist(current.copy(
                musics = remaining,
                manualOrder = current.manualOrder.filter { it in remaining }
            ))
        }
    }

    @Transaction
    suspend fun saveManualOrder(id: Int, mediaIds: List<String>) {
        val current = getPlaylist(id) ?: return
        upsertPlaylist(current.withManualOrder(mediaIds))
    }

    @Delete
    suspend fun deletePlaylist(playlists: List<Playlist>)


    @Query("SELECT * FROM playlist ORDER BY name ASC")
    fun getPlaylists(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlist WHERE id = :id")
    fun getPlaylistDetails(id: Int): Flow<Playlist>


}
