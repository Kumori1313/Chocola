package com.sosauce.chocola.core.data.local

internal fun Playlist.manualTrackIds(): List<String> {
    val ordered = manualOrder.filterTo(linkedSetOf()) { it in musics }
    ordered.addAll(musics)
    return ordered.toList()
}

internal fun Playlist.withManualOrder(mediaIds: List<String>): Playlist {
    val visibleOrder = mediaIds.distinct().filter { it in musics }
    val visibleIds = visibleOrder.toSet()
    val reordered = visibleOrder.iterator()
    // Replace only the slots represented in the editor. Hidden and newly added tracks keep theirs.
    return copy(
        manualOrder = manualTrackIds().map { if (it in visibleIds) reordered.next() else it },
        useManualOrder = true
    )
}
