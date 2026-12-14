package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.AudiobookItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class AudiobookRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val audiobooksDir = File(context.filesDir, "audiobooks").apply { mkdirs() }
    private val indexFile = File(context.filesDir, "audiobooks_index.json")

    private val _items = MutableStateFlow<List<AudiobookItem>>(emptyList())
    val items: StateFlow<List<AudiobookItem>> = _items.asStateFlow()

    init {
        loadFromDisk()
    }

    fun createTargetMp3File(id: String, safeTitle: String): File {
        val cleanName = sanitizeFileName(safeTitle).ifBlank { "livre_audio" }
        return File(audiobooksDir, "${cleanName}_$id.mp3")
    }

    fun buildExternalFileName(title: String): String {
        val clean = sanitizeFileName(title).ifBlank { "livre_audio" }
        return "$clean.mp3"
    }

    suspend fun saveAudiobook(item: AudiobookItem): AudiobookItem = withContext(Dispatchers.IO) {
        val publicPath = exportToPublicDownloads(File(item.localFilePath), item.externalPathSegment)
        val savedItem = item.copy(publicDownloadPath = publicPath)
        val updated = listOf(savedItem) + _items.value.filterNot { it.id == savedItem.id }
        _items.value = updated
        persistIndex(updated)
        savedItem
    }

    suspend fun exportExistingToDownloads(item: AudiobookItem): String = withContext(Dispatchers.IO) {
        val mp3File = File(item.localFilePath)
        if (!mp3File.exists()) return@withContext ""
        val exported = exportToPublicDownloads(mp3File, item.externalPathSegment)
        val updated = _items.value.map {
            if (it.id == item.id) it.copy(publicDownloadPath = exported) else it
        }
        _items.value = updated
        persistIndex(updated)
        exported
    }

    suspend fun deleteAudiobook(id: String) = withContext(Dispatchers.IO) {
        val target = _items.value.find { it.id == id }
        target?.let {
            runCatching { File(it.localFilePath).delete() }
        }
        val updated = _items.value.filterNot { it.id == id }
        _items.value = updated
        persistIndex(updated)
    }

    fun getShareContentUri(item: AudiobookItem): Uri? {
        val file = File(item.localFilePath)
        if (!file.exists()) return null
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun exportToPublicDownloads(sourceFile: File, displayFileName: String): String {
        if (!sourceFile.exists()) return ""
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
                    put(MediaStore.Downloads.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VoxLivre")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    return uri.toString()
                }
            }
            val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: audiobooksDir
            fallbackDir.mkdirs()
            val dest = File(fallbackDir, displayFileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            }
            dest.absolutePath
        } catch (_: Exception) {
            sourceFile.absolutePath
        }
    }

    private fun loadFromDisk() {
        if (!indexFile.exists()) return
        runCatching {
            val text = indexFile.readText()
            val decoded = json.decodeFromString<List<AudiobookItem>>(text)
                .filter { File(it.localFilePath).exists() }
            _items.value = decoded
        }
    }

    private fun persistIndex(list: List<AudiobookItem>) {
        runCatching {
            indexFile.writeText(json.encodeToString(list))
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.lowercase()
            .replace(Regex("[àâä]"), "a")
            .replace(Regex("[éèêë]"), "e")
            .replace(Regex("[îï]"), "i")
            .replace(Regex("[ôö]"), "o")
            .replace(Regex("[ùûü]"), "u")
            .replace("ç", "c")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
}
