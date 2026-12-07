package com.sukisu.theme.lsposed.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SavedThemeItem(
    val id: String,
    val name: String,
    val author: String = "",
    val version: Int = 1,
    val fileName: String,
    val previewUrl: String = "",
    val adaptive: Boolean = false,
    val sizeBytes: Long = 0L,
    val savedAt: Long = System.currentTimeMillis(),
)

object LocalThemeLibrary {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private fun libraryDir(context: Context): File =
        File(context.filesDir, "saved_themes").apply { mkdirs() }

    private fun indexFile(context: Context): File =
        File(libraryDir(context), "library.json")

    fun list(context: Context): List<SavedThemeItem> {
        val file = indexFile(context)
        if (!file.isFile) return emptyList()
        val items = runCatching {
            json.decodeFromString<List<SavedThemeItem>>(file.readText())
        }.getOrDefault(emptyList())
        return items.filter { File(libraryDir(context), it.fileName).isFile }
            .sortedByDescending { it.savedAt }
    }

    private fun saveIndex(context: Context, items: List<SavedThemeItem>) {
        indexFile(context).writeText(json.encodeToString(items))
    }

    fun packageFile(context: Context, item: SavedThemeItem): File =
        File(libraryDir(context), item.fileName)

    fun saveFromFile(
        context: Context,
        sourceFile: File,
        id: String,
        name: String,
        author: String = "",
        version: Int = 1,
        previewUrl: String = "",
        adaptive: Boolean = false,
    ): SavedThemeItem {
        val safeId = id.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "theme_${System.currentTimeMillis()}" }
        val fileName = "${safeId}_v${version}.ksutheme"
        val dest = File(libraryDir(context), fileName)
        if (sourceFile.canonicalPath != dest.canonicalPath) {
            sourceFile.copyTo(dest, overwrite = true)
        }
        val item = SavedThemeItem(
            id = safeId,
            name = name.ifBlank { safeId },
            author = author,
            version = version,
            fileName = fileName,
            previewUrl = previewUrl,
            adaptive = adaptive,
            sizeBytes = dest.length(),
            savedAt = System.currentTimeMillis(),
        )
        val existing = list(context).filterNot { it.id == item.id && it.version == item.version }
        saveIndex(context, listOf(item) + existing)
        return item
    }

    fun delete(context: Context, item: SavedThemeItem): List<SavedThemeItem> {
        File(libraryDir(context), item.fileName).delete()
        val remaining = list(context).filterNot { it.fileName == item.fileName }
        saveIndex(context, remaining)
        return remaining
    }
}
