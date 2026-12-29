package com.sosauce.chocola.feature.playlists.presentation.model

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.net.toUri
import com.sosauce.chocola.core.data.local.Playlist
import com.sosauce.chocola.core.data.local.manualTrackIds
import com.sosauce.chocola.core.domain.model.CuteTrack

@Immutable
data class PlaylistUi(
    val id: Int = 0,
    val emoji: String? = null,
    val name: String = "",
    val tracks: List<CuteTrack> = emptyList(),
    val color: Color? = null,
    val tags: Set<String> = emptySet(),
    val isFavorite: Boolean = false,
    val banner: Uri? = null,
    val manualTracks: List<CuteTrack> = emptyList(),
    val useManualOrder: Boolean = false
)

val PlaylistUi.exportTrackIds: List<String>
    get() = (if (useManualOrder) manualTracks else tracks).map { it.mediaId }

fun Playlist.toUi(allTracks: List<CuteTrack>): PlaylistUi {
    val byId = allTracks.associateBy { it.mediaId }
    return PlaylistUi(
        id = id,
        emoji = emoji.ifEmpty { null },
        name = name,
        tracks = musics.mapNotNull(byId::get),
        color = if (color == -1) null else Color(color),
        tags = tags,
        isFavorite = isFavorite,
        banner = banner.ifEmpty { null }?.toUri(),
        manualTracks = manualTrackIds().mapNotNull(byId::get),
        useManualOrder = useManualOrder
    )
}

fun PlaylistUi.toEntity(): Playlist = Playlist(
    id = id,
    emoji = emoji.orEmpty(),
    name = name,
    musics = tracks.mapTo(mutableSetOf()) { it.mediaId },
    color = color?.toArgb() ?: -1,
    tags = tags,
    isFavorite = isFavorite,
    banner = banner?.toString().orEmpty()
)
