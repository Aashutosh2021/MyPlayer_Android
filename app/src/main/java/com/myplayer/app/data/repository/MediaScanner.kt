package com.myplayer.app.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.myplayer.app.data.local.dao.FolderDao
import com.myplayer.app.data.local.dao.SongDao
import com.myplayer.app.data.local.entity.FolderEntity
import com.myplayer.app.data.local.entity.SongEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Scans local device audio files from:
 * 1. User-selected folders (Storage Access Framework `content://` Tree URIs or file paths like `/storage/emulated/0/Music`)
 * 2. Android `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`
 */
@Singleton
class MediaScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val songDao: SongDao,
    private val folderDao: FolderDao
) {
    private val supportedExtensions = setOf("mp3", "m4a", "flac", "wav", "aac", "ogg", "opus", "wma")

    fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun extractNormalizedFileName(pathOrUri: String): String {
        val decoded = runCatching { Uri.decode(pathOrUri) }.getOrDefault(pathOrUri)
        val cleaned = decoded.replace('\\', '/').trimEnd('/')
        val afterSlash = cleaned.substringAfterLast('/')
        val afterColon = afterSlash.substringAfterLast(':')
        return afterColon.trim().lowercase()
    }

    private fun deduplicateSongs(songs: List<SongEntity>): List<SongEntity> {
        val seenIds = HashSet<String>(songs.size)
        val seenMeta = HashSet<Triple<String, String, Long>>(songs.size)
        val seenTitleDur = HashSet<Pair<String, Long>>(songs.size)
        val seenFiles = HashSet<String>(songs.size)
        val result = ArrayList<SongEntity>(songs.size)
        for (song in songs) {
            if (!seenIds.add(song.id)) continue
            val normFile = extractNormalizedFileName(song.path)
            val normTitle = song.title.trim().lowercase()
            val normArtist = song.artist.trim().lowercase()
            val durBucket = song.duration / 2000L
            // Include duration bucket with filename so distinct tracks sharing a generic filename
            // across different sub-folders (e.g. Track01.mp3 in Album A vs Album B) aren't dropped,
            // while MediaStore + SAF duplicates of the exact same file are still collapsed cleanly.
            val fileKey = if (song.duration > 0L) "$normFile#$durBucket" else "$normFile#${song.album.trim().lowercase()}"
            if (normFile.contains('.') && !seenFiles.add(fileKey)) continue
            val metaKey = Triple(normTitle, normArtist, song.duration / 1000L)
            if (!seenMeta.add(metaKey)) continue
            if (normTitle.isNotBlank() && song.duration > 0L && !seenTitleDur.add("$normTitle|$normArtist" to durBucket)) continue
            result.add(song)
        }
        return result
    }

    suspend fun scanAllFolders() = withContext(Dispatchers.IO) {
        try {
            val folders = folderDao.getFoldersSync()
            val hasPermission = hasAudioPermission()
            if (!hasPermission && folders.isEmpty()) {
                Log.i("MediaScanner", "Skipping local scan: audio permission not granted and no folders added")
                return@withContext
            }

            val discovered = mutableListOf<SongEntity>()
            if (folders.isNotEmpty()) {
                // Selected folder mode: scan audio files inside selected folders AND their nested sub-folders
                // (while still excluding unrelated device recordings outside selected folders).
                for (folder in folders) {
                    scanFolderInternal(folder, discovered)
                }
            } else if (hasPermission) {
                // Fallback only when NO folder is selected: scan device audio (excluding call recordings)
                scanMediaStoreAudio(pathFilter = null, outList = discovered)
                val defaultDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "myplayer")
                if (defaultDir.exists() && defaultDir.isDirectory) {
                    scanFileDirectoryDirect(defaultDir, discovered)
                }
            }

            val deduplicated = deduplicateSongs(discovered)
            songDao.clearAllLocalSongs()
            if (deduplicated.isNotEmpty()) {
                songDao.insertSongs(deduplicated)
            }
            Log.i("MediaScanner", "Scanned ${deduplicated.size} local songs (permission=$hasPermission, folders=${folders.size})")
        } catch (e: Exception) {
            Log.e("MediaScanner", "Error scanning local folders", e)
        }
    }

    suspend fun scanFolder(folder: FolderEntity) = withContext(Dispatchers.IO) {
        val discovered = mutableListOf<SongEntity>()
        scanFolderInternal(folder, discovered)
        val deduplicated = deduplicateSongs(discovered)
        if (deduplicated.isNotEmpty()) {
            songDao.insertSongs(deduplicated)
            Log.i("MediaScanner", "Scanned ${deduplicated.size} local songs from folder '${folder.name}' (${folder.uri})")
        }
    }

    private suspend fun scanFolderInternal(folder: FolderEntity, outList: MutableList<SongEntity>) {
        val uriStr = folder.uri.trim()
        if (uriStr.isBlank()) return

        val folderDiscovered = mutableListOf<SongEntity>()
        val indexedFileNames = HashSet<String>()
        try {
            if (uriStr.startsWith("content://")) {
                val treeUri = Uri.parse(uriStr)
                val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                val resolvedPath = if (treeDocId != null && treeDocId.startsWith("primary:", ignoreCase = true)) {
                    "${Environment.getExternalStorageDirectory().absolutePath}/${treeDocId.removePrefix("primary:").removePrefix("PRIMARY:").trimStart('/')}"
                } else null

                if (!resolvedPath.isNullOrBlank() && hasAudioPermission()) {
                    scanMediaStoreAudio(
                        pathFilter = resolvedPath,
                        outList = folderDiscovered,
                        indexedFileNames = indexedFileNames
                    )
                }
                // Only add direct SAF files not already indexed by MediaStore (prevents 2x duplicates!)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (rootDoc != null && rootDoc.exists()) {
                    scanDocumentFolderDirect(rootDoc, folder.name, folderDiscovered, indexedFileNames)
                }
            } else {
                val cleanPath = if (uriStr.startsWith("file://")) {
                    Uri.parse(uriStr).path ?: uriStr.removePrefix("file://")
                } else {
                    uriStr
                }
                if (hasAudioPermission()) {
                    scanMediaStoreAudio(
                        pathFilter = cleanPath,
                        outList = folderDiscovered,
                        indexedFileNames = indexedFileNames
                    )
                }
                // Only add direct filesystem files not already indexed by MediaStore (prevents 2x duplicates!)
                val dir = File(cleanPath)
                if (dir.exists() && dir.isDirectory) {
                    scanFileDirectoryDirect(dir, folderDiscovered, indexedFileNames)
                }
            }
            outList.addAll(folderDiscovered)
        } catch (e: Exception) {
            Log.e("MediaScanner", "Failed to scan folder $uriStr", e)
        }
    }

    private fun scanDocumentFolderDirect(
        dir: DocumentFile,
        albumFallback: String,
        out: MutableList<SongEntity>,
        skipFileNames: MutableSet<String> = mutableSetOf(),
        depth: Int = 0
    ) {
        if (depth > 8) return
        // Recursively scan audio files inside the selected folder and its nested sub-folders.
        for (doc in dir.listFiles()) {
            val name = doc.name ?: continue
            if (name.startsWith(".")) continue
            if (doc.isDirectory) {
                scanDocumentFolderDirect(doc, name.ifBlank { albumFallback }, out, skipFileNames, depth + 1)
                continue
            }
            if (!doc.isFile) continue
            val normKey = "${doc.uri.toString().lowercase()}|${name.trim().lowercase()}"
            if (normKey in skipFileNames) continue
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = doc.type ?: ""
            if (ext in supportedExtensions || mime.startsWith("audio/")) {
                parseDocumentAudioFile(doc, albumFallback)?.let {
                    skipFileNames.add(normKey)
                    out.add(it)
                }
            }
        }
    }

    private fun parseDocumentAudioFile(doc: DocumentFile, albumFallback: String): SongEntity? {
        val fileUri = doc.uri
        val rawName = doc.name?.substringBeforeLast('.') ?: "Local Track"
        var title = rawName
        var artist = "Local Artist"
        var album = albumFallback.ifBlank { "Local Music" }
        var durationMs = 0L

        val parts = rawName.split(" - ", limit = 2)
        if (parts.size == 2) {
            artist = parts[0].trim().ifBlank { "Local Artist" }
            title = parts[1].trim().ifBlank { rawName }
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, fileUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let {
                title = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let {
                artist = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let {
                album = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                durationMs = it
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val pathStr = fileUri.toString()
        val id = "local_${md5Hex(pathStr).take(16)}"
        return SongEntity(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = durationMs.coerceAtLeast(0L),
            path = pathStr,
            albumArt = pathStr,
            dateAdded = doc.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            playCount = 0,
            videoId = null
        )
    }

    private fun scanFileDirectoryDirect(
        dir: File,
        out: MutableList<SongEntity>,
        skipFileNames: MutableSet<String> = mutableSetOf(),
        depth: Int = 0,
        visitedDirs: MutableSet<String> = mutableSetOf()
    ) {
        if (depth > 8) return
        val canonicalDir = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        if (!visitedDirs.add(canonicalDir)) return
        // Recursively scan audio files inside the selected folder and its nested sub-folders.
        val files = dir.listFiles() ?: return
        for (f in files) {
            val name = f.name
            if (name.startsWith(".")) continue
            if (f.isDirectory) {
                scanFileDirectoryDirect(f, out, skipFileNames, depth + 1, visitedDirs)
                continue
            }
            if (!f.isFile) continue
            val normKey = f.absolutePath.trim().lowercase()
            if (normKey in skipFileNames) continue
            if (f.extension.lowercase() in supportedExtensions) {
                parseFilesystemAudioFile(f)?.let {
                    skipFileNames.add(normKey)
                    out.add(it)
                }
            }
        }
    }

    private fun parseFilesystemAudioFile(file: File): SongEntity? {
        if (!file.exists() || file.length() <= 0L) return null
        val rawName = file.nameWithoutExtension
        var title = rawName
        var artist = file.parentFile?.name ?: "Local Artist"
        var album = file.parentFile?.name ?: "Local Music"
        var durationMs = ((file.length() / (128 * 1024 / 8)) * 1000L).coerceAtLeast(0L)

        val parts = rawName.split(" - ", limit = 2)
        if (parts.size == 2) {
            artist = parts[0].trim().ifBlank { artist }
            title = parts[1].trim().ifBlank { rawName }
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let {
                title = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let {
                artist = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let {
                album = it.trim()
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                durationMs = it
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val keyForHash = file.absolutePath.replace('\\', '/').lowercase()
        val id = "local_${md5Hex(keyForHash).take(16)}"
        val companionArt = File(file.parentFile, "${file.nameWithoutExtension}.jpg")
            .takeIf { it.exists() }?.absolutePath

        return SongEntity(
            id = id,
            title = title,
            artist = artist,
            album = album,
            duration = durationMs,
            path = file.absolutePath,
            albumArt = companionArt,
            dateAdded = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
            playCount = 0,
            videoId = null
        )
    }

    private suspend fun scanMediaStoreAudio(
        pathFilter: String? = null,
        outList: MutableList<SongEntity>? = null,
        indexedFileNames: MutableSet<String>? = null
    ) = withContext(Dispatchers.IO) {
        val normalizedFilter = pathFilter?.trimEnd('/', '\\')?.takeIf { it.isNotBlank() }
        val collected = outList ?: mutableListOf()
        try {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DATE_ADDED
            )
            // When pathFilter is provided, include files inside that folder AND its subfolders.
            // When pathFilter is null, scan all device audio files (Download/, Music/, etc.).
            val selection: String?
            val selectionArgs: Array<String>?
            if (normalizedFilter != null) {
                selection = "${MediaStore.Audio.Media.DATA} LIKE ?"
                selectionArgs = arrayOf("$normalizedFilter/%")
            } else {
                selection = "${MediaStore.Audio.Media.DURATION} >= ?"
                selectionArgs = arrayOf("5000")
            }

            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val filePath = cursor.getString(dataCol)?.trim() ?: ""
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol)?.trim() ?: "" else ""
                    val fileObj = if (filePath.isNotBlank()) File(filePath) else null

                    if (normalizedFilter != null) {
                        if (filePath.isBlank()) continue
                        val normalizedFile = filePath.replace('\\', '/')
                        val normalizedPrefix = "${normalizedFilter.replace('\\', '/').trimEnd('/')}/"
                        if (!normalizedFile.startsWith(normalizedPrefix, ignoreCase = true)) continue
                        // Include audio files inside selected folder AND its nested sub-folders.
                    } else if (filePath.isNotBlank()) {
                        // Skip system ringtones, notifications, WhatsApp voice notes & call recordings on full scan
                        val lowerPath = filePath.replace('\\', '/').lowercase()
                        if (lowerPath.contains("/ringtones/") ||
                            lowerPath.contains("/notifications/") ||
                            lowerPath.contains("/alarms/") ||
                            lowerPath.contains("/whatsapp voice notes/") ||
                            lowerPath.contains("/phonerecord/") ||
                            lowerPath.contains("/callrecord/") ||
                            lowerPath.contains("/callrecordings/") ||
                            lowerPath.contains("/call recordings/") ||
                            lowerPath.contains("/soundrecorder/") ||
                            lowerPath.contains("/sound_recorder/") ||
                            lowerPath.contains("/recordings/") ||
                            lowerPath.contains("/voicerecorder/") ||
                            lowerPath.contains("/voice recorder/")
                        ) continue
                    }

                    val ext = (fileObj?.extension?.takeIf { it.isNotBlank() }
                        ?: displayName.substringAfterLast('.', "")).lowercase()
                    if (ext.isNotBlank() && ext !in supportedExtensions) continue

                    val mediaId = cursor.getLong(idCol)
                    val fallbackTitle = displayName.substringBeforeLast('.').ifBlank {
                        fileObj?.nameWithoutExtension ?: ""
                    }
                    val rawTitle = cursor.getString(titleCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: fallbackTitle
                    if (rawTitle.isBlank()) continue
                    val rawArtist = cursor.getString(artistCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Artist"
                    val rawAlbum = cursor.getString(albumCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Music"
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    ).toString()

                    // On Android 10+ (API 29+, Scoped Storage — including vivo Android 13),
                    // always prefer content:// MediaStore URI so ExoPlayer plays without EACCES.
                    val effectivePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentUri
                    } else if (fileObj != null && fileObj.canRead()) {
                        filePath
                    } else {
                        contentUri
                    }

                    val albumId = cursor.getLong(albumIdCol)
                    val albumArtUri = if (albumId > 0) {
                        ContentUris.withAppendedId(albumArtBaseUri, albumId).toString()
                    } else null

                    val dateAddedSec = cursor.getLong(dateCol)
                    val indexedName = (fileObj?.name?.takeIf { it.isNotBlank() } ?: displayName).trim().lowercase()
                    if (indexedName.isNotBlank()) {
                        indexedFileNames?.add(indexedName)
                    }
                    val keyForHash = filePath.ifBlank { contentUri }.replace('\\', '/').lowercase()
                    val songId = "local_${md5Hex(keyForHash).take(16)}"

                    collected.add(
                        SongEntity(
                            id = songId,
                            title = rawTitle,
                            artist = rawArtist,
                            album = rawAlbum,
                            duration = durationMs,
                            path = effectivePath,
                            albumArt = albumArtUri,
                            dateAdded = if (dateAddedSec > 0) dateAddedSec * 1000L else System.currentTimeMillis(),
                            playCount = 0,
                            videoId = null
                        )
                    )
                }
            }

            if (outList == null && collected.isNotEmpty()) {
                songDao.insertSongs(collected.distinctBy { it.id })
                Log.i("MediaScanner", "Indexed ${collected.size} local audio tracks from MediaStore")
            }
        } catch (e: SecurityException) {
            Log.w("MediaScanner", "MediaStore audio permission not granted yet: ${e.message}")
        } catch (e: Exception) {
            Log.e("MediaScanner", "MediaStore scan error", e)
        }
    }

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}