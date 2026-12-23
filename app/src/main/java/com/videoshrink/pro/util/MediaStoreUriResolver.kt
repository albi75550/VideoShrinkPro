package com.videoshrink.pro.util

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore

object MediaStoreUriResolver {

    /**
     * Resolves a picked document URI (e.g. com.android.providers.media.documents or
     * com.android.externalstorage.documents) into its canonical MediaStore item URI
     * so MediaStore.createWriteRequest / createDeleteRequest and column queries work.
     */
    fun resolveMediaStoreUri(
        context: Context,
        uri: Uri,
        isImage: Boolean,
        displayNameHint: String? = null,
        sizeHint: Long = 0L
    ): Uri? {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT && uri.authority == MediaStore.AUTHORITY) {
            return uri
        }

        // 1. Parse media.documents directly (works even before/without MediaStore.getMediaUri)
        if (DocumentsContract.isDocumentUri(context, uri)) {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (uri.authority == "com.android.providers.media.documents" && !docId.isNullOrBlank()) {
                val parts = docId.split(":")
                if (parts.size == 2) {
                    val type = parts[0]
                    val id = parts[1].toLongOrNull()
                    if (id != null) {
                        val baseUri = when (type) {
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> if (isImage) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        }
                        return ContentUris.withAppendedId(baseUri, id)
                    }
                }
            }

            // 2. Parse externalstorage.documents (primary:DCIM/Camera/VID.mp4)
            if (uri.authority == "com.android.externalstorage.documents" && !docId.isNullOrBlank()) {
                val parts = docId.split(":", limit = 2)
                if (parts.size == 2 && parts[0].equals("primary", ignoreCase = true)) {
                    val relFull = parts[1].replace('\\', '/')
                    val fileName = relFull.substringAfterLast('/')
                    val relFolder = relFull.substringBeforeLast('/', "").let {
                        if (it.isBlank()) "" else "$it/"
                    }
                    findByFolderAndName(context, isImage, relFolder, fileName)?.let { return it }
                }
            }
        }

        // 3. Platform MediaStore.getMediaUri (API 29+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                MediaStore.getMediaUri(context, uri)
            }.getOrNull()?.let { return it }
        }

        // 4. Fallback lookup by display name + exact byte size
        if (!displayNameHint.isNullOrBlank() && sizeHint > 0L) {
            findByNameAndSize(context, isImage, displayNameHint, sizeHint)?.let { return it }
        }

        return null
    }

    private fun findByFolderAndName(
        context: Context,
        isImage: Boolean,
        relativePath: String,
        displayName: String
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val collection = if (isImage) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        }
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val args = arrayOf(displayName, relativePath)
        return querySingleIdUri(context, collection, isImage, selection, args)
    }

    private fun findByNameAndSize(
        context: Context,
        isImage: Boolean,
        displayName: String,
        sizeBytes: Long
    ): Uri? {
        val collection = if (isImage) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.SIZE} = ?"
        val args = arrayOf(displayName, sizeBytes.toString())
        return querySingleIdUri(context, collection, isImage, selection, args)
    }

    private fun querySingleIdUri(
        context: Context,
        collection: Uri,
        isImage: Boolean,
        selection: String,
        args: Array<String>
    ): Uri? {
        return runCatching {
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                args,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    val base = if (isImage) {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    }
                    ContentUris.withAppendedId(base, id)
                } else null
            }
        }.getOrNull()
    }
}
