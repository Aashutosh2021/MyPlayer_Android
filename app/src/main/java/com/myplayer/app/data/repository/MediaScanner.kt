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
import com.myplayer.app.data.preferences.StudioRuntimeBridge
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

    private fun normalizeFolderPrefix(raw: String): String {
        val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
        val withoutScheme = if (decoded.startsWith("file://", ignoreCase = true)) {
            decoded.removePrefix("file://")
        } else {
            decoded
        }
        return withoutScheme.replace('\\', '/').trim().trimEnd('/').lowercase()
    }

    private fun matchesConfiguredFolders(pathOrUri: String, configuredFolders: Set<String>): Boolean {
        if (configuredFolders.isEmpty()) return true
        val normalizedTarget = normalizeFolderPrefix(pathOrUri)
        if (normalizedTarget.isBlank()) return false
        return configuredFolders.any { rawFolder ->
            val folder = normalizeFolderPrefix(rawFolder)
            folder.isNotBlank() && (
                normalizedTarget == folder ||
                    normalizedTarget.startsWith("$folder/") ||
                    normalizedTarget.contains(":$folder/") ||
                    normalizedTarget.endsWith(":$folder")
                )
        }
    }

    private fun passesLocalMediaFilters(durationMs: Long, sizeBytes: Long): Boolean {
        val snap = StudioRuntimeBridge.snapshot
        val minDurationMs = snap.localMusicMinDurationSec.coerceAtLeast(0) * 1000L
        if (minDurationMs > 0L && durationMs < minDurationMs) return false
        val minSizeBytes = snap.localMusicMinSizeKb.coerceAtLeast(0) * 1024L
        if (minSizeBytes > 0L && sizeBytes >= 0L && sizeBytes < minSizeBytes) return false
        return true
    }

    private data class ScannedTrack(
        val song: SongEntity,
        val fileName: String
    )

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

    private fun splitTitleAndArtistFromFileName(rawName: String, defaultArtist: String): Pair<String, String> {
        val sepIdx = rawName.lastIndexOf(" - ")
        if (sepIdx > 0 && sepIdx + 3 < rawName.length) {
            val parsedTitle = rawName.substring(0, sepIdx).trim().ifBlank { rawName }
            val parsedArtist = rawName.substring(sepIdx + 3).trim().ifBlank { defaultArtist }
            return parsedTitle to parsedArtist
        }
        return rawName to defaultArtist
    }

    private fun deduplicateSongs(tracks: List<ScannedTrack>): List<SongEntity> {
        // Prioritize entries that have real artist metadata & valid duration so clean tagged
        // records win over fallback "Local Artist" or duration-less duplicates.
        val prioritized = tracks.sortedByDescending { track ->
            val hasRealArtist = track.song.artist.isNotBlank() &&
                !track.song.artist.equals("Local Artist", ignoreCase = true) &&
                !track.song.artist.equals("<unknown>", ignoreCase = true)
            val hasDuration = track.song.duration > 0L
            (if (hasRealArtist) 2 else 0) + (if (hasDuration) 1 else 0)
        }

        val seenIds = HashSet<String>(prioritized.size)
        val seenMeta = HashSet<Triple<String, String, Long>>(prioritized.size)
        val seenSwappedMeta = HashSet<Triple<String, String, Long>>(prioritized.size)
        val seenCombinedDur = HashSet<String>(prioritized.size)
        val seenFiles = HashSet<String>(prioritized.size)
        val result = ArrayList<SongEntity>(prioritized.size)

        for (track in prioritized) {
            val song = track.song
            if (!seenIds.add(song.id)) continue

            val normFile = track.fileName.trim().lowercase().ifBlank {
                extractNormalizedFileName(song.path)
            }
            val normTitle = song.title.trim().lowercase()
            val normArtist = song.artist.trim().lowercase()
            val isGenericArtist = normArtist.isBlank() || normArtist == "local artist" || normArtist == "<unknown>"
            val durBucket = song.duration / 2000L

            // Include duration bucket with filename so distinct tracks sharing a generic filename
            // across different sub-folders (e.g. Track01.mp3 in Album A vs Album B) aren't dropped,
            // while MediaStore (content:// URI) + SAF/File duplicates of the exact same file collapse cleanly.
            val fileKey = if (song.duration > 0L) "$normFile#$durBucket" else "$normFile#${song.album.trim().lowercase()}"
            if (normFile.contains('.') && !seenFiles.add(fileKey)) continue

            val metaKey = Triple(normTitle, normArtist, durBucket)
            if (!seenMeta.add(metaKey)) continue

            // Collapse swapped (Title, Artist) vs (Artist, Title) copies in the same duration bucket.
            if (normTitle.isNotBlank() && !isGenericArtist && song.duration > 0L) {
                val swappedKey = Triple(minOf(normTitle, normArtist), maxOf(normTitle, normArtist), durBucket)
                if (!seenSwappedMeta.add(swappedKey)) continue
            }

            // Collapse untagged "Title - Artist" / "Local Artist" copy if the tagged copy was already accepted.
            if (isGenericArtist && normTitle.isNotBlank() && song.duration > 0L) {
                if ("$normTitle#$durBucket" in seenCombinedDur) continue
            }

            if (normTitle.isNotBlank() && !isGenericArtist && song.duration > 0L) {
                seenCombinedDur.add("$normTitle - $normArtist#$durBucket")
                seenCombinedDur.add("$normArtist - $normTitle#$durBucket")
            }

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

            val discovered = mutableListOf<ScannedTrack>()
            if (folders.isNotEmpty()) {
                // Selected folder mode: scan audio files inside selected folders AND their nested sub-folders
                // (while still excluding unrelated device recordings outside selected folders).
                for (folder in folders) {
                    scanFolderInternal(folder, discovered)
                }
            } else if (hasPermission) {
                // Fallback only when NO folder is selected: scan device audio (excluding call recordings)
                val indexedFileNames = HashSet<String>()
                scanMediaStoreAudio(
                    pathFilter = null,
                    outList = discovered,
                    indexedFileNames = indexedFileNames
                )
                val defaultDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "myplayer")
                if (defaultDir.exists() && defaultDir.isDirectory) {
                    scanFileDirectoryDirect(defaultDir, discovered, indexedFileNames)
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
        val discovered = mutableListOf<ScannedTrack>()
        scanFolderInternal(folder, discovered)
        val deduplicated = deduplicateSongs(discovered)
        if (deduplicated.isNotEmpty()) {
            songDao.insertSongs(deduplicated)
            Log.i("MediaScanner", "Scanned ${deduplicated.size} local songs from folder '${folder.name}' (${folder.uri})")
        }
    }

    private suspend fun scanFolderInternal(folder: FolderEntity, outList: MutableList<ScannedTrack>) {
        val uriStr = folder.uri.trim()
        if (uriStr.isBlank()) return

        val folderDiscovered = mutableListOf<ScannedTrack>()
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
        out: MutableList<ScannedTrack>,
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
            val bareName = name.trim().lowercase()
            val uriKey = "${doc.uri.toString().lowercase()}|$bareName"
            if (bareName in skipFileNames || uriKey in skipFileNames) continue
            val ext = name.substringAfterLast('.', "").lowercase()
            val mime = doc.type ?: ""
            if (ext in supportedExtensions || mime.startsWith("audio/")) {
                parseDocumentAudioFile(doc, albumFallback)?.let { song ->
                    skipFileNames.add(bareName)
                    skipFileNames.add(uriKey)
                    out.add(ScannedTrack(song = song, fileName = bareName))
                }
            }
        }
    }

    private fun parseDocumentAudioFile(doc: DocumentFile, albumFallback: String): SongEntity? {
        val fileUri = doc.uri
        val rawName = doc.name?.substringBeforeLast('.') ?: "Local Track"
        val (parsedTitle, parsedArtist) = splitTitleAndArtistFromFileName(rawName, "Local Artist")
        var title = parsedTitle
        var artist = parsedArtist
        var album = albumFallback.ifBlank { "Local Music" }
        var durationMs = 0L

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
        val configuredFolders = StudioRuntimeBridge.snapshot.localMusicFolders
        if (!matchesConfiguredFolders(pathStr, configuredFolders)) return null
        if (!passesLocalMediaFilters(durationMs.coerceAtLeast(0L), doc.length())) return null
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
        out: MutableList<ScannedTrack>,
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
            val bareName = name.trim().lowercase()
            val pathKey = f.absolutePath.replace('\\', '/').trim().lowercase()
            if (bareName in skipFileNames || pathKey in skipFileNames) continue
            if (f.extension.lowercase() in supportedExtensions) {
                parseFilesystemAudioFile(f)?.let { song ->
                    skipFileNames.add(bareName)
                    skipFileNames.add(pathKey)
                    out.add(ScannedTrack(song = song, fileName = bareName))
                }
            }
        }
    }

    private fun parseFilesystemAudioFile(file: File): SongEntity? {
        if (!file.exists() || file.length() <= 0L) return null
        val rawName = file.nameWithoutExtension
        val defaultArtist = file.parentFile?.name ?: "Local Artist"
        val (parsedTitle, parsedArtist) = splitTitleAndArtistFromFileName(rawName, defaultArtist)
        var title = parsedTitle
        var artist = parsedArtist
        var album = file.parentFile?.name ?: "Local Music"
        var durationMs = ((file.length() / (128 * 1024 / 8)) * 1000L).coerceAtLeast(0L)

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

        if (!matchesConfiguredFolders(file.absolutePath, StudioRuntimeBridge.snapshot.localMusicFolders)) return null
        if (!passesLocalMediaFilters(durationMs.coerceAtLeast(0L), file.length())) return null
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
        outList: MutableList<ScannedTrack>? = null,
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
                MediaStore.Audio.Media.SIZE,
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
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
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
                    var rawTitle = cursor.getString(titleCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: fallbackTitle
                    if (rawTitle.isBlank()) continue
                    var rawArtist = cursor.getString(artistCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Artist"
                    if (rawArtist == "Local Artist" && rawTitle.contains(" - ")) {
                        val (splitTitle, splitArtist) = splitTitleAndArtistFromFileName(rawTitle, "Local Artist")
                        rawTitle = splitTitle
                        rawArtist = splitArtist
                    }
                    val rawAlbum = cursor.getString(albumCol)?.trim()
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Local Music"
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else -1L
                    if (!passesLocalMediaFilters(durationMs, sizeBytes)) continue
                    val configuredFolders = StudioRuntimeBridge.snapshot.localMusicFolders
                    if (configuredFolders.isNotEmpty() && !matchesConfiguredFolders(filePath.ifBlank { displayName }, configuredFolders)) continue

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
                    if (filePath.isNotBlank()) {
                        indexedFileNames?.add(filePath.replace('\\', '/').trim().lowercase())
                    }
                    val keyForHash = filePath.ifBlank { contentUri }.replace('\\', '/').lowercase()
                    val songId = "local_${md5Hex(keyForHash).take(16)}"

                    collected.add(
                        ScannedTrack(
                            song = SongEntity(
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
                            ),
                            fileName = indexedName
                        )
                    )
                }
            }

            if (outList == null && collected.isNotEmpty()) {
                songDao.insertSongs(deduplicateSongs(collected))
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