package com.videoshrink.pro.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.videoshrink.pro.model.OutputLocationMode
import com.videoshrink.pro.model.VideoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedVideoResult(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val savedToGallery: Boolean,
    val folderLabel: String,
    val replacedOriginal: Boolean,
    val replaceNote: String? = null
)

object GalleryStorageHelper {

    fun buildOutputFileName(
        originalName: String,
        presetLabel: String,
        extension: String = "mp4",
        keepOriginalName: Boolean = false
    ): String {
        val base = originalName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(48)
            .ifBlank { "video" }
        if (keepOriginalName) {
            return "$base.$extension"
        }
        val tag = presetLabel.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${base}_${tag}_${stamp}.$extension"
    }

    fun createTempWorkFile(context: Context, fileName: String): File {
        val dir = File(context.cacheDir, "compressed").apply { mkdirs() }
        return File(dir, fileName)
    }

    fun createPersistentPrivateFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "compressed").apply { mkdirs() }
        return File(dir, fileName)
    }

    suspend fun finalizeOutputFile(
        context: Context,
        tempFile: File,
        desiredName: String,
        originalVideo: VideoMetadata,
        outputMode: OutputLocationMode,
        isAudioOnly: Boolean = false,
        preserveMetadata: Boolean = true
    ): SavedVideoResult = withContext(Dispatchers.IO) {
        val fileSize = tempFile.length()
        val mimeType = if (isAudioOnly) "audio/mp4" else "video/mp4"
        val dateTakenMs = if (preserveMetadata) originalVideo.dateTakenMs else 0L
        val dateModifiedSec = if (preserveMetadata) originalVideo.dateModifiedSec else 0L
        var pendingReplaceNote: String? = null

        // 1. Compress & Replace Original
        if (outputMode == OutputLocationMode.REPLACE_ORIGINAL && !isAudioOnly) {
            val replaced = tryReplaceOriginalInPlace(
                context = context,
                tempFile = tempFile,
                originalVideo = originalVideo,
                preserveMetadata = preserveMetadata
            )
            if (replaced != null) {
                return@withContext replaced
            }
            pendingReplaceNote = "Could not overwrite original file in-place (permission denied or read-only source); saved compressed copy instead."
        }

        // 2. App Private Storage
        if (outputMode == OutputLocationMode.APP_PRIVATE) {
            val privateFile = createPersistentPrivateFile(context, desiredName)
            if (tempFile.absolutePath != privateFile.absolutePath) {
                tempFile.copyTo(privateFile, overwrite = true)
                tempFile.delete()
            }
            if (preserveMetadata && dateModifiedSec > 0L) {
                runCatching { privateFile.setLastModified(dateModifiedSec * 1000L) }
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                privateFile
            )
            return@withContext SavedVideoResult(
                uri = uri,
                displayName = desiredName,
                sizeBytes = privateFile.length(),
                savedToGallery = false,
                folderLabel = "App Storage",
                replacedOriginal = false
            )
        }

        // 3. Same Folder as Original OR Movies/VideoShrink
        val useOriginalRel = !isAudioOnly &&
            (outputMode == OutputLocationMode.SAME_AS_ORIGINAL || outputMode == OutputLocationMode.REPLACE_ORIGINAL) &&
            originalVideo.relativePath.isNotBlank()

        val defaultRel = if (isAudioOnly) {
            "${Environment.DIRECTORY_MUSIC}/VideoShrink"
        } else {
            "${Environment.DIRECTORY_MOVIES}/VideoShrink"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val candidates = if (useOriginalRel) {
                listOf(originalVideo.relativePath.trimEnd('/'), defaultRel)
            } else {
                listOf(defaultRel)
            }
            val collection = if (isAudioOnly) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }

            for (relPath in candidates) {
                val values = ContentValues().apply {
                    if (isAudioOnly) {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, desiredName)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                        if (dateTakenMs > 0L) put(MediaStore.Audio.Media.DATE_TAKEN, dateTakenMs)
                    } else {
                        put(MediaStore.Video.Media.DISPLAY_NAME, desiredName)
                        put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                        if (dateTakenMs > 0L) put(MediaStore.Video.Media.DATE_TAKEN, dateTakenMs)
                    }
                }
                val insertedUri = runCatching { resolver.insert(collection, values) }.getOrNull()
                if (insertedUri != null) {
                    try {
                        resolver.openOutputStream(insertedUri)?.use { out ->
                            tempFile.inputStream().use { input ->
                                input.copyTo(out, bufferSize = 64 * 1024)
                            }
                        }
                        values.clear()
                        if (isAudioOnly) {
                            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                        } else {
                            values.put(MediaStore.Video.Media.IS_PENDING, 0)
                        }
                        if (dateModifiedSec > 0L) {
                            values.put(MediaStore.MediaColumns.DATE_MODIFIED, dateModifiedSec)
                        }
                        resolver.update(insertedUri, values, null, null)
                        tempFile.delete()
                        return@withContext SavedVideoResult(
                            uri = insertedUri,
                            displayName = desiredName,
                            sizeBytes = fileSize,
                            savedToGallery = true,
                            folderLabel = relPath,
                            replacedOriginal = false,
                            replaceNote = pendingReplaceNote
                        )
                    } catch (_: Exception) {
                        runCatching { resolver.delete(insertedUri, null, null) }
                    }
                }
            }
        } else {
            val destDir: File? = if (useOriginalRel && originalVideo.filePath.isNotBlank()) {
                File(originalVideo.filePath).parentFile
            } else {
                val baseDirType = if (isAudioOnly) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
                @Suppress("DEPRECATION")
                File(Environment.getExternalStoragePublicDirectory(baseDirType), "VideoShrink")
            }

            if (destDir != null && (destDir.exists() || destDir.mkdirs())) {
                val destFile = File(destDir, desiredName)
                try {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                    if (preserveMetadata && dateModifiedSec > 0L) {
                        runCatching { destFile.setLastModified(dateModifiedSec * 1000L) }
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(destFile.absolutePath),
                        arrayOf(mimeType),
                        null
                    )
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        destFile
                    )
                    return@withContext SavedVideoResult(
                        uri = uri,
                        displayName = desiredName,
                        sizeBytes = destFile.length(),
                        savedToGallery = true,
                        folderLabel = originalVideo.folderSummary,
                        replacedOriginal = false,
                        replaceNote = pendingReplaceNote
                    )
                } catch (_: Exception) {
                }
            }
        }

        val fallbackFile = createPersistentPrivateFile(context, desiredName)
        tempFile.copyTo(fallbackFile, overwrite = true)
        tempFile.delete()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            fallbackFile
        )
        SavedVideoResult(
            uri = uri,
            displayName = desiredName,
            sizeBytes = fallbackFile.length(),
            savedToGallery = false,
            folderLabel = "App Storage",
            replacedOriginal = false,
            replaceNote = pendingReplaceNote
        )
    }

    private fun tryReplaceOriginalInPlace(
        context: Context,
        tempFile: File,
        originalVideo: VideoMetadata,
        preserveMetadata: Boolean
    ): SavedVideoResult? {
        val resolver = context.contentResolver
        val newSize = tempFile.length()

        // Try direct file overwrite on API < 29 if writable
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && originalVideo.filePath.isNotBlank()) {
            val targetFile = File(originalVideo.filePath)
            if (targetFile.exists() && targetFile.canWrite()) {
                val legacyRes = runCatching {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    if (preserveMetadata && originalVideo.dateModifiedSec > 0L) {
                        targetFile.setLastModified(originalVideo.dateModifiedSec * 1000L)
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )
                    SavedVideoResult(
                        uri = Uri.parse(originalVideo.mediaStoreUriString.ifBlank { originalVideo.uriString }),
                        displayName = originalVideo.displayName,
                        sizeBytes = targetFile.length(),
                        savedToGallery = true,
                        folderLabel = originalVideo.folderSummary,
                        replacedOriginal = true
                    )
                }.getOrNull()
                if (legacyRes != null) return legacyRes
            }
        }

        val candidateUris = listOf(originalVideo.mediaStoreUriString, originalVideo.uriString)
            .filter { it.isNotBlank() }
            .distinct()
            .map { Uri.parse(it) }

        // Method A: Overwrite via ParcelFileDescriptor ("rw" + truncate(0)) or "wt"
        for (targetUri in candidateUris) {
            val overwritten = overwriteUriWithTruncate(resolver, targetUri, tempFile)
            if (overwritten) {
                tempFile.delete()
                val updateValues = ContentValues().apply {
                    if (preserveMetadata && originalVideo.dateTakenMs > 0L) {
                        put(MediaStore.Video.Media.DATE_TAKEN, originalVideo.dateTakenMs)
                    }
                    if (preserveMetadata && originalVideo.dateModifiedSec > 0L) {
                        put(MediaStore.MediaColumns.DATE_MODIFIED, originalVideo.dateModifiedSec)
                    }
                }
                if (updateValues.size() > 0) {
                    runCatching { resolver.update(targetUri, updateValues, null, null) }
                }
                if (originalVideo.filePath.isNotBlank()) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(originalVideo.filePath),
                        arrayOf("video/mp4"),
                        null
                    )
                }
                return SavedVideoResult(
                    uri = targetUri,
                    displayName = originalVideo.displayName,
                    sizeBytes = newSize,
                    savedToGallery = true,
                    folderLabel = originalVideo.folderSummary,
                    replacedOriginal = true
                )
            }
        }

        // Method B (API 29+): Atomic same-folder insert -> delete original MediaStore item -> rename to exact original name
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mediaTargetUri = candidateUris.firstOrNull { it.authority == MediaStore.AUTHORITY }
            if (mediaTargetUri != null) {
                val relPath = originalVideo.relativePath.trimEnd('/').ifBlank { "${Environment.DIRECTORY_MOVIES}/VideoShrink" }
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val tempName = ".vs_replace_${System.currentTimeMillis()}_${originalVideo.displayName}"
                val insertValues = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, tempName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, relPath)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                    if (preserveMetadata && originalVideo.dateTakenMs > 0L) {
                        put(MediaStore.Video.Media.DATE_TAKEN, originalVideo.dateTakenMs)
                    }
                }
                val newUri = runCatching { resolver.insert(collection, insertValues) }.getOrNull()
                if (newUri != null) {
                    val copied = runCatching {
                        resolver.openOutputStream(newUri)?.use { out ->
                            tempFile.inputStream().use { it.copyTo(out, bufferSize = 64 * 1024) }
                        } ?: return@runCatching false
                        true
                    }.getOrDefault(false)

                    if (copied) {
                        val deletedOriginal = runCatching {
                            resolver.delete(mediaTargetUri, null, null) > 0
                        }.getOrDefault(false)

                        if (deletedOriginal) {
                            val renameName = originalVideo.displayName.substringBeforeLast('.') + ".mp4"
                            val finalValues = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, renameName)
                                put(MediaStore.Video.Media.IS_PENDING, 0)
                                if (preserveMetadata && originalVideo.dateModifiedSec > 0L) {
                                    put(MediaStore.MediaColumns.DATE_MODIFIED, originalVideo.dateModifiedSec)
                                }
                            }
                            runCatching { resolver.update(newUri, finalValues, null, null) }
                            tempFile.delete()
                            return SavedVideoResult(
                                uri = newUri,
                                displayName = renameName,
                                sizeBytes = newSize,
                                savedToGallery = true,
                                folderLabel = relPath,
                                replacedOriginal = true
                            )
                        } else {
                            // Original could not be deleted — clean up temp MediaStore entry so we fall back cleanly
                            runCatching { resolver.delete(newUri, null, null) }
                        }
                    } else {
                        runCatching { resolver.delete(newUri, null, null) }
                    }
                }
            }
        }

        return null
    }

    private fun overwriteUriWithTruncate(
        resolver: android.content.ContentResolver,
        targetUri: Uri,
        sourceFile: File
    ): Boolean {
        // Attempt 1: ParcelFileDescriptor "rw" + FileChannel.truncate(0)
        val pfdOk = runCatching {
            val pfd = resolver.openFileDescriptor(targetUri, "rw") ?: return@runCatching false
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { fos ->
                    fos.channel.truncate(0L)
                    fos.channel.position(0L)
                    sourceFile.inputStream().use { input ->
                        input.copyTo(fos, bufferSize = 64 * 1024)
                    }
                    fos.flush()
                    descriptor.fileDescriptor.sync()
                }
            }
            true
        }.getOrDefault(false)
        if (pfdOk) return true

        // Attempt 2: ParcelFileDescriptor "wt"
        val wtOk = runCatching {
            val pfd = resolver.openFileDescriptor(targetUri, "wt") ?: return@runCatching false
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { fos ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(fos, bufferSize = 64 * 1024)
                    }
                    fos.flush()
                    descriptor.fileDescriptor.sync()
                }
            }
            true
        }.getOrDefault(false)
        if (wtOk) return true

        // Attempt 3: openOutputStream("wt")
        return runCatching {
            val out = resolver.openOutputStream(targetUri, "wt") ?: return@runCatching false
            out.use { stream ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(stream, bufferSize = 64 * 1024)
                }
                stream.flush()
            }
            true
        }.getOrDefault(false)
    }
}
