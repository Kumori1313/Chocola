@file:OptIn(FlowPreview::class)

package com.sosauce.chocola.feature.playlists.presentation

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sosauce.chocola.R
import com.sosauce.chocola.core.data.datastore.UserPreferences
import com.sosauce.chocola.core.data.library.AbstractTracksScanner
import com.sosauce.chocola.core.data.local.Playlist
import com.sosauce.chocola.core.data.local.PlaylistDao
import com.sosauce.chocola.core.data.local.ordered
import com.sosauce.chocola.core.domain.util.combine
import com.sosauce.chocola.feature.playlists.data.M3uImport
import com.sosauce.chocola.feature.playlists.data.M3uImporter
import com.sosauce.chocola.feature.playlists.presentation.model.PlaylistUi
import com.sosauce.chocola.feature.playlists.presentation.model.toEntity
import com.sosauce.chocola.feature.playlists.presentation.model.toUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

class PlaylistViewModel(
    private val application: Application,
    private val dao: PlaylistDao,
    private val userPreferences: UserPreferences,
    private val abstractTracksScanner: AbstractTracksScanner
) : AndroidViewModel(application) {

    val textFieldState = TextFieldState()
    private val userQuery = snapshotFlow { textFieldState.text }.debounce(250.milliseconds)

    private val _state = MutableStateFlow(PlaylistsState(isLoading = true))
    val state = _state.asStateFlow()


    init {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                dao.getPlaylists(),
                abstractTracksScanner.latestTracks,
                userPreferences.getPlaylistsSort,
                userPreferences.getRegexFilter,
                userPreferences.getMatchCaseFilter,
                userPreferences.sortPlaylistsAscending,
                userQuery
            ) { playlists, tracks, sort, regex, matchCase, ascending, query ->

                val sortedPlaylists =
                    playlists.ordered(sort, regex, matchCase, ascending, query.toString())
                        .sortedByDescending { it.isFavorite }
                        .map { it.toUi(tracks) }
                val (favoritePlaylists, nonFavoritePlaylists) = sortedPlaylists.partition { it.isFavorite }

                PlaylistsState(
                    playlists = sortedPlaylists,
                    favoritePlaylists = favoritePlaylists,
                    nonFavoritePlaylists = nonFavoritePlaylists,
                    isLoading = false
                )

            }.collectLatest { newState -> _state.update { newState } }
        }
    }


    fun handlePlaylistActions(action: PlaylistActions) {
        when (action) {
            is PlaylistActions.SetFavorite -> viewModelScope.launch(Dispatchers.IO) {
                dao.setFavorite(action.playlistId, action.isFavorite)
            }

            is PlaylistActions.DeletePlaylists -> {
                viewModelScope.launch(Dispatchers.IO) {
                    dao.deletePlaylist(action.playlists.map { it.toEntity() })
                    action.playlists.forEach { it.banner?.deleteBannerFile() }
                }
            }

            is PlaylistActions.CreatePlaylist -> {
                viewModelScope.launch(Dispatchers.IO) {
                    dao.upsertPlaylist(action.playlist.withStoredBanner().toEntity())
                }
            }

            is PlaylistActions.UpsertPlaylist -> {
                viewModelScope.launch(Dispatchers.IO) {
                    dao.updateMetadata(action.playlist.withStoredBanner().toEntity())
                }
            }

            is PlaylistActions.AddTracksToPlaylist -> viewModelScope.launch(Dispatchers.IO) {
                dao.addTracks(action.playlist.id, action.mediaIds)
            }

            is PlaylistActions.ImportM3uPlaylist -> viewModelScope.launch(Dispatchers.IO) {
                importPlaylist(action.uri)
            }

            is PlaylistActions.RemoveTracks, is PlaylistActions.SaveManualOrder,
            is PlaylistActions.SetManualSort -> Unit

            is PlaylistActions.ExportM3uPlaylist -> {
                viewModelScope.launch(Dispatchers.IO) {
                    application.contentResolver.openOutputStream(action.uri)?.bufferedWriter()
                        ?.use { writer ->
                            action.tracks.forEach { track ->
                                getFilePathFromMediaId(track)?.let { writer.write("$it\n") }
                            }
                        }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            application,
                            application.getString(R.string.m3u_saved_good),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    private fun PlaylistUi.withStoredBanner(): PlaylistUi {
        val previous = _state.value.playlists.find { it.id == id }?.banner
        val picked = banner?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }
        val stored = if (picked == null) banner else {
            val file =
                File(application.filesDir, "playlist_banner_${System.currentTimeMillis()}.jpg")
            runCatching {
                application.contentResolver.openInputStream(picked)?.use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
            }
            file.takeIf { it.exists() }?.toUri()
        }
        if (previous != stored) previous?.deleteBannerFile()
        return copy(banner = stored)
    }

    private fun Uri.deleteBannerFile() {
        if (scheme == ContentResolver.SCHEME_FILE) path?.let { File(it).delete() }
    }

    private suspend fun importPlaylist(uri: Uri) {
        val message = try {
            when (val result = M3uImporter(application).read(uri)) {
                M3uImport.UnsupportedFile -> application.getString(R.string.not_m3u_file)
                is M3uImport.Tracks -> {
                    if (result.mediaIds.isEmpty()) {
                        application.getString(R.string.playlist_import_no_matches)
                    } else {
                        dao.upsertPlaylist(Playlist(
                            name = result.name?.takeIf { it.isNotBlank() }
                                ?: application.getString(R.string.imported_playlist),
                            musics = result.mediaIds,
                            useManualOrder = true
                        ))
                        application.getString(
                            R.string.playlist_import_result, result.mediaIds.size, result.unmatched
                        )
                    }
                }
            }
        } catch (_: IOException) {
            application.getString(R.string.playlist_import_unreadable)
        } catch (_: SecurityException) {
            application.getString(R.string.playlist_import_unreadable)
        } catch (_: IllegalArgumentException) {
            application.getString(R.string.playlist_import_unreadable)
        }
        withContext(Dispatchers.Main) {
            Toast.makeText(application, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun getFilePathFromMediaId(mediaId: String): String? {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA
        )

        val selection = "${MediaStore.Audio.Media._ID} = ?"
        val selectionArgs = arrayOf(mediaId)

        application.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val path = cursor.getString(pathColumn)
                return path
            }
        }

        return null
    }
}

@Stable
data class PlaylistsState(
    val isLoading: Boolean = false,
    val playlists: List<PlaylistUi> = emptyList(),
    val favoritePlaylists: List<PlaylistUi> = emptyList(),
    val nonFavoritePlaylists: List<PlaylistUi> = emptyList()
)
