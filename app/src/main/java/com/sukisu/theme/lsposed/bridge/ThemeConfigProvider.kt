package com.sukisu.theme.lsposed.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.FileNotFoundException

class ThemeConfigProvider : ContentProvider() {

    companion object {
        private const val CODE_CONFIG = 1
        private const val CODE_BACKGROUND = 2
        private const val CODE_FONT = 3
    }

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(ThemeConfigStore.AUTHORITY, "config", CODE_CONFIG)
        addURI(ThemeConfigStore.AUTHORITY, "background", CODE_BACKGROUND)
        addURI(ThemeConfigStore.AUTHORITY, "font", CODE_FONT)
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        return when (uriMatcher.match(uri)) {
            CODE_CONFIG -> {
                val file = ThemeConfigStore.configFile(ctx)
                val text = if (file.isFile) file.readText() else ""
                MatrixCursor(arrayOf("config_json")).apply {
                    addRow(arrayOf(text))
                }
            }
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: throw FileNotFoundException("No context")
        if (mode != "r") throw SecurityException("Read-only provider")
        val target = when (uriMatcher.match(uri)) {
            CODE_CONFIG -> ThemeConfigStore.configFile(ctx)
            CODE_BACKGROUND -> ThemeConfigStore.backgroundFile(ctx)
            CODE_FONT -> ThemeConfigStore.customFontFile(ctx)
            else -> throw FileNotFoundException("Unknown URI: $uri")
        }
        if (!target.isFile) {
            throw FileNotFoundException("File not found: ${target.name}")
        }
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        CODE_CONFIG -> "application/json"
        CODE_BACKGROUND -> "application/octet-stream"
        CODE_FONT -> "font/ttf"
        else -> null
    }

    override fun call(method: String, arg: String?, extras: android.os.Bundle?): android.os.Bundle? {
        val ctx = context ?: return null
        when (method) {
            "report_hook" -> if (!arg.isNullOrBlank()) {
                com.sukisu.theme.lsposed.xposed.ModuleStatus.recordHostHook(ctx, arg)
                return android.os.Bundle().apply { putBoolean("ok", true) }
            }
            "mark_lsposed_entry" -> {
                val prefs = runCatching {
                    @Suppress("DEPRECATION", "WorldReadableFiles")
                    ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_WORLD_READABLE)
                }.getOrElse { ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_PRIVATE) }
                prefs.edit().putLong("lsposed_entered_at", System.currentTimeMillis()).commit()
                return android.os.Bundle().apply { putBoolean("ok", true) }
            }
            "clear_lsposed_entry" -> {
                val prefs = runCatching {
                    @Suppress("DEPRECATION", "WorldReadableFiles")
                    ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_WORLD_READABLE)
                }.getOrElse { ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_PRIVATE) }
                prefs.edit().remove("lsposed_entered_at").commit()
                return android.os.Bundle().apply { putBoolean("ok", true) }
            }
            "is_lsposed_entry" -> {
                val prefs = runCatching {
                    @Suppress("DEPRECATION", "WorldReadableFiles")
                    ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_WORLD_READABLE)
                }.getOrElse { ctx.getSharedPreferences(ThemeConfigStore.PREFS_NAME, android.content.Context.MODE_PRIVATE) }
                val ts = prefs.getLong("lsposed_entered_at", 0L)
                val valid = ts > 0L && (System.currentTimeMillis() - ts) in 0L..120_000L
                return android.os.Bundle().apply { putBoolean("valid", valid) }
            }
        }
        return null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
