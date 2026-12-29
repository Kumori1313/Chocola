package com.sosauce.chocola.feature.playlists.data

import java.io.File

private val primaryStorageAliases =
    listOf("/sdcard/", "/storage/self/primary/", "/storage/emulated/legacy/")

internal fun Sequence<String>.playlistEntries(): Sequence<String> =
    mapIndexed { index, line -> if (index == 0) line.removePrefix("\uFEFF") else line }
        .filterNot { it.isBlank() || it.trimStart().startsWith('#') }

internal fun playlistPathCandidates(path: String, documentFolder: File?, primary: File): List<String> =
    if (path.startsWith('/')) {
        listOf(normalizeMediaPath(path, primary))
    } else {
        listOfNotNull(
            documentFolder?.resolve(path)?.path?.let { normalizeMediaPath(it, primary) },
            primary.resolve(path).normalize().path.takeIf { path.startsWith("Audio/Music/") }
        ).distinct()
    }

internal fun normalizeMediaPath(path: String, primary: File): String {
    val alias = primaryStorageAliases.firstOrNull(path::startsWith)
    return (if (alias == null) File(path) else primary.resolve(path.removePrefix(alias)))
        .normalize().path
}
