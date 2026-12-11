package com.myplayer.app.data.ringtone

import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class RingtoneTargetType(
    val label: String,
    val managerType: Int,
    val directoryName: String
) {
    RINGTONE("Phone Ringtone", RingtoneManager.TYPE_RINGTONE, Environment.DIRECTORY_RINGTONES),
    ALARM("Alarm Sound", RingtoneManager.TYPE_ALARM, Environment.DIRECTORY_ALARMS),
    NOTIFICATION("Notification Tone", RingtoneManager.TYPE_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS)
}

object MyPlayerRingtoneHelper {

    private val UNSAFE_CHARS_REGEX = Regex("[^a-zA-Z0-9._ -]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun canWriteSystemSettings(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }

    fun sanitizeRingtoneTitle(rawTitle: String?): String {
        val cleaned = rawTitle
            ?.replace(UNSAFE_CHARS_REGEX, " ")
            ?.replace(MULTI_SPACE_REGEX, " ")
            ?.trim()
            ?.take(64)
            ?.trim()
        return if (cleaned.isNullOrBlank()) "MyPlayer Audio" else cleaned
    }

    suspend fun setAsRingtone(
        context: Context,
        sourcePathOrUri: String,
        title: String?,
        artist: String?,
        targetType: RingtoneTargetType
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext
            if (!canWriteSystemSettings(app)) {
                throw SecurityException("Allow 'Modify system settings' permission first.")
            }

            val ext = resolveExtension(sourcePathOrUri)
            val safeTitle = sanitizeRingtoneTitle(title)
            val stamp = System.currentTimeMillis() % 10000
            val fileName = "${safeTitle.replace(' ', '_')}_$stamp.$ext"
            val mimeType = resolveMimeType(ext)

            val publishedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.TITLE, safeTitle)
                    put(MediaStore.Audio.Media.ARTIST, artist?.takeIf { it.isNotBlank() } ?: "MyPlayer")
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_MUSIC, false)
                    put(MediaStore.Audio.Media.IS_RINGTONE, targetType == RingtoneTargetType.RINGTONE)
                    put(MediaStore.Audio.Media.IS_ALARM, targetType == RingtoneTargetType.ALARM)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, targetType == RingtoneTargetType.NOTIFICATION)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${targetType.directoryName}/MyPlayer")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val resolver = app.contentResolver
                val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Failed to create MediaStore entry for ringtone")

                try {
                    resolver.openOutputStream(itemUri)?.use { output ->
                        openSourceStream(app, sourcePathOrUri).use { input ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("Failed to open output stream for ringtone")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    itemUri
                } catch (t: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw t
                }
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(targetType.directoryName),
                    "MyPlayer"
                )
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                outFile.outputStream().use { output ->
                    openSourceStream(app, sourcePathOrUri).use { input ->
                        input.copyTo(output)
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DATA, outFile.absolutePath)
                    put(MediaStore.MediaColumns.TITLE, safeTitle)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_MUSIC, false)
                    put(MediaStore.Audio.Media.IS_RINGTONE, targetType == RingtoneTargetType.RINGTONE)
                    put(MediaStore.Audio.Media.IS_ALARM, targetType == RingtoneTargetType.ALARM)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, targetType == RingtoneTargetType.NOTIFICATION)
                }
                val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                app.contentResolver.insert(collection, values) ?: Uri.fromFile(outFile)
            }

            RingtoneManager.setActualDefaultRingtoneUri(app, targetType.managerType, publishedUri)
            "$safeTitle set as ${targetType.label}"
        }
    }

    private fun openSourceStream(context: Context, sourcePathOrUri: String): InputStream {
        return when {
            sourcePathOrUri.startsWith("/") -> FileInputStream(File(sourcePathOrUri))
            sourcePathOrUri.startsWith("file://") -> {
                val path = Uri.parse(sourcePathOrUri).path
                    ?: throw IllegalArgumentException("Invalid file URI")
                FileInputStream(File(path))
            }
            else -> context.contentResolver.openInputStream(Uri.parse(sourcePathOrUri))
                ?: throw IllegalStateException("Cannot open audio file stream")
        }
    }

    private fun resolveExtension(source: String): String {
        val raw = source.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (raw) {
            "mp3", "m4a", "aac", "ogg", "opus", "wav", "flac" -> raw
            else -> "m4a"
        }
    }

    private fun resolveMimeType(ext: String): String {
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "ogg", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            else -> "audio/mp4"
        }
    }
}
