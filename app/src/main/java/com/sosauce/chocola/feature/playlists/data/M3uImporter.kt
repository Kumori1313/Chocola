package com.sosauce.chocola.feature.playlists.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

internal sealed interface M3uImport {
    data object UnsupportedFile : M3uImport
    data class Tracks(val name: String?, val mediaIds: Set<String>, val unmatched: Int) : M3uImport
}

internal class M3uImporter(private val context: Context) {
    private val resolver = context.contentResolver

    fun read(uri: Uri): M3uImport {
        val displayName = documentName(uri)
        val pathName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        val name = displayName ?: pathName?.takeIf(::hasPlaylistExtension)
        if (name?.let(::hasPlaylistExtension) == false ||
            (name == null && resolver.getType(uri) !in playlistMimeTypes)
        ) return M3uImport.UnsupportedFile

        val primary = Environment.getExternalStorageDirectory()
        val folder = documentFolder(uri, primary)
        val entries = resolver.openInputStream(uri)?.bufferedReader()?.useLines {
            it.playlistEntries().toList()
        } ?: throw IOException("Cannot open playlist")

        val paths = if (entries.isEmpty()) emptyMap() else indexedPaths(primary)
        val matched = linkedSetOf<String>()
        var unmatched = 0
        for (entry in entries) {
            val path = when {
                entry.startsWith("file:", ignoreCase = true) -> {
                    val fileUri = Uri.parse(entry)
                    fileUri.path?.takeIf {
                        (fileUri.host.isNullOrEmpty() || fileUri.host.equals("localhost", true)) &&
                            it.startsWith('/')
                    }
                }
                Uri.parse(entry).scheme == null || entry.startsWith('/') -> entry
                else -> null
            }
            val id = path?.let { playlistPathCandidates(it, folder, primary).firstNotNullOfOrNull(paths::get) }
            if (id == null) unmatched++ else matched.add(id)
        }
        return M3uImport.Tracks(name?.substringBeforeLast('.'), matched, unmatched)
    }

    private fun documentName(uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.lastPathSegment
        return resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameColumn >= 0 && cursor.moveToFirst()) cursor.getString(nameColumn) else null
            }
    }

    private fun documentFolder(uri: Uri, primary: File): File? {
        if (uri.scheme == ContentResolver.SCHEME_FILE) return uri.path?.let { File(it).parentFile }
        if (!DocumentsContract.isDocumentUri(context, uri)) return null

        val documentId = DocumentsContract.getDocumentId(uri)
        if (uri.authority == "com.android.providers.downloads.documents" &&
            documentId.startsWith("raw:/")
        ) return File(documentId.removePrefix("raw:")).parentFile
        if (uri.authority != "com.android.externalstorage.documents") return null

        val volume = documentId.substringBefore(':')
        val relativeName = documentId.substringAfter(':', "")
        if (relativeName.isEmpty()) return null
        val root = volumeRoot(volume, primary) ?: return null
        return root.resolve(relativeName).parentFile
    }

    private fun volumeRoot(volume: String, primary: File): File? {
        if (volume.equals("primary", true) || volume == "external_primary") return primary

        val removable = context.getSystemService(StorageManager::class.java)
            ?.storageVolumes?.firstOrNull { it.uuid.equals(volume, ignoreCase = true) }
            ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) removable.directory
        else removable.uuid?.let { File("/storage", it) }
    }

    private fun indexedPaths(primary: File): Map<String, String> {
        val supportsRelativePaths = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val columns = if (supportsRelativePaths) {
            arrayOf(
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.VOLUME_NAME, MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.DISPLAY_NAME
            )
        } else arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA)

        return resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, null, null, null)
            ?.use { cursor ->
                val volumeRoots = mutableMapOf<String, File?>()
                buildMap {
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val absolutePath = cursor.getString(1)
                        if (!absolutePath.isNullOrEmpty()) {
                            put(normalizeMediaPath(absolutePath, primary), id)
                        }
                        if (supportsRelativePaths) {
                            val volume = cursor.getString(2) ?: continue
                            val directory = cursor.getString(3) ?: continue
                            val filename = cursor.getString(4) ?: continue
                            if (volume !in volumeRoots) volumeRoots[volume] = volumeRoot(volume, primary)
                            val root = volumeRoots[volume] ?: continue
                            putIfAbsent(root.resolve(directory).resolve(filename).normalize().path, id)
                        }
                    }
                }
            } ?: throw IOException("Cannot query audio library")
    }

    private fun hasPlaylistExtension(name: String): Boolean =
        name.endsWith(".m3u", ignoreCase = true) || name.endsWith(".m3u8", ignoreCase = true)

    private companion object {
        val playlistMimeTypes = setOf(
            "audio/mpegurl", "audio/x-mpegurl", "application/mpegurl",
            "application/x-mpegurl", "application/vnd.apple.mpegurl"
        )
    }
}
