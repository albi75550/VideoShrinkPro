package com.videoshrink.pro.data

import android.content.Context
import com.videoshrink.pro.model.CompressionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CompressionHistoryRepository(context: Context) {

    private val historyFile = File(context.filesDir, "compression_history.json")

    companion object {
        private val lock = Any()
        private val _records = MutableStateFlow<List<CompressionRecord>>(emptyList())
        val recordsFlow: StateFlow<List<CompressionRecord>> = _records.asStateFlow()
        @Volatile
        private var initialized = false
    }

    init {
        if (!initialized) {
            synchronized(lock) {
                if (!initialized) {
                    _records.value = readFromDisk()
                    initialized = true
                }
            }
        }
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _records.value = readFromDisk()
        }
    }

    suspend fun addRecord(record: CompressionRecord) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = listOf(record) + _records.value.filterNot { it.id == record.id }
            _records.value = updated.take(200)
            writeToDisk(_records.value)
        }
    }

    suspend fun removeRecord(id: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val updated = _records.value.filterNot { it.id == id }
            _records.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _records.value = emptyList()
            if (historyFile.exists()) historyFile.delete()
        }
    }

    private fun readFromDisk(): List<CompressionRecord> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val text = historyFile.readText()
            val array = JSONArray(text)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        CompressionRecord(
                            id = obj.getString("id"),
                            originalName = obj.getString("originalName"),
                            originalUri = obj.optString("originalUri", ""),
                            originalSizeBytes = obj.getLong("originalSizeBytes"),
                            outputUri = obj.getString("outputUri"),
                            outputDisplayName = obj.getString("outputDisplayName"),
                            compressedSizeBytes = obj.getLong("compressedSizeBytes"),
                            presetTitle = obj.getString("presetTitle"),
                            outputResolution = obj.optString("outputResolution", ""),
                            codecLabel = obj.optString("codecLabel", "H.264"),
                            durationMs = obj.optLong("durationMs", 0L),
                            createdAtMs = obj.optLong("createdAtMs", 0L),
                            savedToGallery = obj.optBoolean("savedToGallery", true),
                            isAudioOnly = obj.optBoolean("isAudioOnly", false),
                            outputFolderLabel = obj.optString("outputFolderLabel", "Movies/VideoShrink"),
                            replacedOriginal = obj.optBoolean("replacedOriginal", false),
                            isPhoto = obj.optBoolean("isPhoto", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeToDisk(list: List<CompressionRecord>) {
        runCatching {
            val array = JSONArray()
            list.forEach { rec ->
                array.put(
                    JSONObject().apply {
                        put("id", rec.id)
                        put("originalName", rec.originalName)
                        put("originalUri", rec.originalUri)
                        put("originalSizeBytes", rec.originalSizeBytes)
                        put("outputUri", rec.outputUri)
                        put("outputDisplayName", rec.outputDisplayName)
                        put("compressedSizeBytes", rec.compressedSizeBytes)
                        put("presetTitle", rec.presetTitle)
                        put("outputResolution", rec.outputResolution)
                        put("codecLabel", rec.codecLabel)
                        put("durationMs", rec.durationMs)
                        put("createdAtMs", rec.createdAtMs)
                        put("savedToGallery", rec.savedToGallery)
                        put("isAudioOnly", rec.isAudioOnly)
                        put("outputFolderLabel", rec.outputFolderLabel)
                        put("replacedOriginal", rec.replacedOriginal)
                        put("isPhoto", rec.isPhoto)
                    }
                )
            }
            historyFile.writeText(array.toString())
        }
    }
}
