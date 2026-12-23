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
import com.videoshrink.pro.model.PhotoFormatOption
import com.videoshrink.pro.model.PhotoMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PhotoStorageHelper {

    fun buildOutputFileName(
        originalName: String,
        presetLabel: String,
        extension: String
    ): String {
        val base = originalName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(48)
            .ifBlank { "photo" }
        val tag = presetLabel.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${base}_${tag}_${stamp}.$extension"
    }

    suspend fun finalizePhotoOutput(
        context: Context,
        tempFile: File,
        desiredName: String,
        originalPhoto: PhotoMetadata,
        format: PhotoFormatOption,
        outputMode: OutputLocationMode,
        preserveMetadata: Boolean
    ): SavedVideoResult = withContext(Dispatchers.IO) {
        val fileSize = tempFile.length()
        val dateTakenMs = if (preserveMetadata) originalPhoto.dateTakenMs else 0L
        val dateModifiedSec = if (preserveMetadata) originalPhoto.dateModifiedSec else 0L
        var pendingReplaceNote: String? = null

        if (outputMode == OutputLocationMode.REPLACE_ORIGINAL) {
            val replaced = tryReplaceOriginalPhoto(
                context = context,
                tempFile = tempFile,
                originalPhoto = originalPhoto,
                format = format,
                preserveMetadata = preserveMetadata
            )
            if (replaced != null) {
                return@withContext replaced
            }
            pendingReplaceNote = "Could not overwrite original photo in-place (permission denied or read-only source); saved compressed copy instead."
        }

        if (outputMode == OutputLocationMode.APP_PRIVATE) {
            val privateFile = GalleryStorageHelper.createPersistentPrivateFile(context, desiredName)
            tempFile.copyTo(privateFile, overwrite = true)
            tempFile.delete()
            if (preserveMetadata && dateModifiedSec > 0L) {
                runCatching { privateFile.setLastModified(dateModifiedSec * 1000L) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", privateFile)
            return@withContext SavedVideoResult(
                uri = uri,
                displayName = desiredName,
                sizeBytes = privateFile.length(),
                savedToGallery = false,
                folderLabel = "App Storage",
                replacedOriginal = false
            )
        }

        val useOriginalRel = (outputMode == OutputLocationMode.SAME_AS_ORIGINAL || outputMode == OutputLocationMode.REPLACE_ORIGINAL) &&
            originalPhoto.relativePath.isNotBlank()
        val defaultRel = "${Environment.DIRECTORY_PICTURES}/VideoShrink"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val candidates = if (useOriginalRel) {
                listOf(originalPhoto.relativePath.trimEnd('/'), defaultRel)
            } else {
                listOf(defaultRel)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

            for (relPath in candidates) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, desiredName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, relPath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                    if (dateTakenMs > 0L) put(MediaStore.Images.Media.DATE_TAKEN, dateTakenMs)
                }
                val insertedUri = runCatching { resolver.insert(collection, values) }.getOrNull()
                if (insertedUri != null) {
                    try {
                        resolver.openOutputStream(insertedUri)?.use { out ->
                            tempFile.inputStream().use { it.copyTo(out, bufferSize = 64 * 1024) }
                        }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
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
            val destDir: File? = if (useOriginalRel && originalPhoto.filePath.isNotBlank()) {
                File(originalPhoto.filePath).parentFile
            } else {
                @Suppress("DEPRECATION")
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "VideoShrink")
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
                        arrayOf(format.mimeType),
                        null
                    )
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
                    return@withContext SavedVideoResult(
                        uri = uri,
                        displayName = desiredName,
                        sizeBytes = destFile.length(),
                        savedToGallery = true,
                        folderLabel = originalPhoto.folderSummary,
                        replacedOriginal = false,
                        replaceNote = pendingReplaceNote
                    )
                } catch (_: Exception) {
                }
            }
        }

        val fallback = GalleryStorageHelper.createPersistentPrivateFile(context, desiredName)
        tempFile.copyTo(fallback, overwrite = true)
        tempFile.delete()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", fallback)
        SavedVideoResult(
            uri = uri,
            displayName = desiredName,
            sizeBytes = fallback.length(),
            savedToGallery = false,
            folderLabel = "App Storage",
            replacedOriginal = false,
            replaceNote = pendingReplaceNote
        )
    }

    private fun tryReplaceOriginalPhoto(
        context: Context,
        tempFile: File,
        originalPhoto: PhotoMetadata,
        format: PhotoFormatOption,
        preserveMetadata: Boolean
    ): SavedVideoResult? {
        val resolver = context.contentResolver
        val newSize = tempFile.length()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && originalPhoto.filePath.isNotBlank()) {
            val targetFile = File(originalPhoto.filePath)
            if (targetFile.exists() && targetFile.canWrite()) {
                val legacyRes = runCatching {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    if (preserveMetadata && originalPhoto.dateModifiedSec > 0L) {
                        targetFile.setLastModified(originalPhoto.dateModifiedSec * 1000L)
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        arrayOf(format.mimeType),
                        null
                    )
                    SavedVideoResult(
                        uri = Uri.parse(originalPhoto.mediaStoreUriString.ifBlank { originalPhoto.uriString }),
                        displayName = originalPhoto.displayName,
                        sizeBytes = targetFile.length(),
                        savedToGallery = true,
                        folderLabel = originalPhoto.folderSummary,
                        replacedOriginal = true
                    )
                }.getOrNull()
                if (legacyRes != null) return legacyRes
            }
        }

        val candidateUris = listOf(originalPhoto.mediaStoreUriString, originalPhoto.uriString)
            .filter { it.isNotBlank() }
            .distinct()
            .map { Uri.parse(it) }

        for (targetUri in candidateUris) {
            val overwritten = overwriteUriWithTruncate(resolver, targetUri, tempFile)
            if (overwritten) {
                tempFile.delete()
                val updateValues = ContentValues().apply {
                    if (preserveMetadata && originalPhoto.dateTakenMs > 0L) {
                        put(MediaStore.Images.Media.DATE_TAKEN, originalPhoto.dateTakenMs)
                    }
                    if (preserveMetadata && originalPhoto.dateModifiedSec > 0L) {
                        put(MediaStore.MediaColumns.DATE_MODIFIED, originalPhoto.dateModifiedSec)
                    }
                }
                if (updateValues.size() > 0) {
                    runCatching { resolver.update(targetUri, updateValues, null, null) }
                }
                if (originalPhoto.filePath.isNotBlank()) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(originalPhoto.filePath),
                        arrayOf(format.mimeType),
                        null
                    )
                }
                return SavedVideoResult(
                    uri = targetUri,
                    displayName = originalPhoto.displayName,
                    sizeBytes = newSize,
                    savedToGallery = true,
                    folderLabel = originalPhoto.folderSummary,
                    replacedOriginal = true
                )
            }
        }

        // Atomic fallback on API 29+: same-folder insert -> delete original -> rename
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mediaTargetUri = candidateUris.firstOrNull { it.authority == MediaStore.AUTHORITY }
            if (mediaTargetUri != null) {
                val relPath = originalPhoto.relativePath.trimEnd('/').ifBlank { "${Environment.DIRECTORY_PICTURES}/VideoShrink" }
                val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val tempName = ".vs_replace_${System.currentTimeMillis()}_${originalPhoto.displayName}"
                val insertValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, tempName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, relPath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                    if (preserveMetadata && originalPhoto.dateTakenMs > 0L) {
                        put(MediaStore.Images.Media.DATE_TAKEN, originalPhoto.dateTakenMs)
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
                            val renameName = originalPhoto.displayName.substringBeforeLast('.') + ".${format.extension}"
                            val finalValues = ContentValues().apply {
                                put(MediaStore.Images.Media.DISPLAY_NAME, renameName)
                                put(MediaStore.Images.Media.IS_PENDING, 0)
                                if (preserveMetadata && originalPhoto.dateModifiedSec > 0L) {
                                    put(MediaStore.MediaColumns.DATE_MODIFIED, originalPhoto.dateModifiedSec)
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
