package com.sosauce.chocola.feature.playlists.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.sosauce.chocola.R
import com.sosauce.chocola.core.domain.model.CuteTrack
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun ReorderPlaylistDialog(
    tracks: List<CuteTrack>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val draft = remember { tracks.toMutableStateList() }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        draft.add(to.index, draft.removeAt(from.index))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp).fillMaxWidth(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.playlist_reorder_tracks)) },
        text = {
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 420.dp)) {
                itemsIndexed(draft, key = { _, track -> track.mediaId }) { index, track ->
                    ReorderableItem(state = reorderState, key = track.mediaId) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = track.title,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { draft.add(index - 1, draft.removeAt(index)) },
                                enabled = index > 0
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.arrow_down),
                                    modifier = Modifier.rotate(180f),
                                    contentDescription = stringResource(R.string.playlist_move_track_up)
                                )
                            }
                            IconButton(
                                onClick = { draft.add(index + 1, draft.removeAt(index)) },
                                enabled = index < draft.lastIndex
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.arrow_down),
                                    contentDescription = stringResource(R.string.playlist_move_track_down)
                                )
                            }
                            IconButton(onClick = {}, modifier = Modifier.draggableHandle()) {
                                Icon(
                                    painter = painterResource(R.drawable.drag_handle),
                                    contentDescription = stringResource(R.string.playlist_drag_track)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft.map { it.mediaId }) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
