package com.sukisu.theme.lsposed.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

@Serializable
data class BiliSkinCatalog(
    val catalogVersion: Int = 1,
    val themes: List<BiliSkinEntry> = emptyList(),
)

@Serializable
data class BiliSkinEntry(
    val id: String = "",
    val name: String = "",
    val previewUrl: String = "",
    val packageZipUrl: String? = null,
    val packageUrlCdn: String? = null,
    val colorMode: String? = null,
    val color: String? = null,
    val colorSecondPage: String? = null,
    val tailColor: String? = null,
    val capabilities: BiliSkinCapabilities = BiliSkinCapabilities(),
) {
    val displayName: String
        get() = name.takeUnless { it.contains('\uFFFD') }?.ifBlank { id } ?: id

    fun preferredPackageUrl(): String? =
        (packageZipUrl?.takeIf { it.isNotBlank() } ?: packageUrlCdn?.takeIf { it.isNotBlank() })
            ?.let { normalizeUrl(it) }

    private fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("https://", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("http://", ignoreCase = true) && trimmed.contains("hdslb.com", ignoreCase = true)) {
            return "https://" + trimmed.removePrefix("http://")
        }
        return null
    }
}

@Serializable
data class BiliSkinCapabilities(
    val bottomBarIcons: Boolean = false,
    val topAtmosphere: Boolean = false,
    val bottomBarTrim: Boolean = false,
    val sideBackground: Boolean = false,
    val profileBackground: Boolean = false,
)

data class ExtractedBottomIcon(
    val entryPath: String,
    val label: String,
    val bytes: ByteArray,
)

data class ExtractedSkinAssets(
    val icons: List<ExtractedBottomIcon>,
    val topAtmosphereBytes: ByteArray? = null,
    val bottomTrimBytes: ByteArray? = null,
    val cardBackgroundBytes: ByteArray? = null,
)

@Serializable
data class SavedPackIconMeta(
    val fileName: String,
    val entryPath: String,
    val label: String,
)

@Serializable
data class SavedIconPack(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val icons: List<SavedPackIconMeta> = emptyList(),
    val hasTopAtmosphere: Boolean = false,
    val hasBottomBarTrim: Boolean = false,
    val hasCardBackground: Boolean = false,
)

object BiliPaiSkinRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    suspend fun loadCatalog(context: Context): List<BiliSkinEntry> = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open("rovniced-skin-catalog.json").bufferedReader().use { reader ->
                val catalog = json.decodeFromString(BiliSkinCatalog.serializer(), reader.readText())
                catalog.themes.filter {
                    (it.capabilities.bottomBarIcons || it.capabilities.topAtmosphere || it.capabilities.bottomBarTrim) &&
                        it.preferredPackageUrl() != null
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadAndExtractBottomIcons(entry: BiliSkinEntry): Result<List<ExtractedBottomIcon>> =
        downloadAndExtractSkinAssets(entry).map { it.icons }

    suspend fun downloadAndExtractSkinAssets(entry: BiliSkinEntry): Result<ExtractedSkinAssets> =
        withContext(Dispatchers.IO) {
            runCatching {
                val urls = listOfNotNull(
                    entry.packageZipUrl?.takeIf { it.isNotBlank() },
                    entry.packageUrlCdn?.takeIf { it.isNotBlank() },
                ).mapNotNull { raw ->
                    val t = raw.trim()
                    when {
                        t.startsWith("https://", true) -> t
                        t.startsWith("http://", true) && t.contains("hdslb.com", true) ->
                            "https://" + t.removePrefix("http://")
                        else -> null
                    }
                }.distinct()

                if (urls.isEmpty()) error("该装扮没有可用的 HTTPS 下载链接")

                var lastError: Throwable? = null
                for (url in urls) {
                    val res = runCatching {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "BiliPai")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) error("HTTP ${resp.code}")
                            val body = resp.body
                            extractSkinAssetsFromZip(body.byteStream())
                        }
                    }
                    if (res.isSuccess) {
                        val assets = res.getOrThrow()
                        if (assets.icons.isNotEmpty() || assets.topAtmosphereBytes != null || assets.bottomTrimBytes != null) {
                            return@runCatching assets
                        }
                    } else {
                        lastError = res.exceptionOrNull()
                    }
                }
                throw (lastError ?: IllegalStateException("未在装扮包中找到可用资源"))
            }
        }

    fun extractBottomIconsFromZip(input: InputStream): List<ExtractedBottomIcon> =
        extractSkinAssetsFromZip(input).icons

    fun extractSkinAssetsFromZip(input: InputStream): ExtractedSkinAssets {
        val result = mutableListOf<ExtractedBottomIcon>()
        val seen = mutableSetOf<String>()
        var topAtmo: ByteArray? = null
        var topAtmoIsHeadBg = false
        var bottomTrim: ByteArray? = null
        var bottomTrimIsTailBg = false
        var cardBg: ByteArray? = null
        var cardBgPriority = 0
        ZipInputStream(input).use { zis ->
            var totalBytes = 0L
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.substringAfterLast('/')
                    val lower = name.lowercase(Locale.ROOT)
                    val isImage = lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".jpg")
                    val isTailIcon = lower.startsWith("tail_icon_") && !lower.contains("pub_btn")
                    val isBpSkinIcon = entry.name.startsWith("assets/") &&
                        (lower.contains("tail_icon_") || entry.name.contains("bottom_bar") || lower.startsWith("icon_"))
                    val base = lower.substringBeforeLast('.')
                    val isTopAtmo = base == "head_bg" || base == "head_tab_bg" || base == "top_atmosphere"
                    val isBottomTrim = base == "tail_bg" || base == "side_bg_bottom" || base == "bottom_trim"
                    val cardPriority = when (base) {
                        "fan_card" -> 3
                        "comment_card_bg" -> 2
                        "cover_image" -> 1
                        else -> 0
                    }

                    if (isImage && ((isTailIcon || isBpSkinIcon) && seen.add(name) || isTopAtmo || isBottomTrim || cardPriority > 0)) {
                        val buf = ByteArrayOutputStream()
                        val tmp = ByteArray(16 * 1024)
                        while (true) {
                            val n = zis.read(tmp)
                            if (n <= 0) break
                            totalBytes += n
                            if (totalBytes > 64L * 1024L * 1024L) break
                            buf.write(tmp, 0, n)
                        }
                        val bytes = buf.toByteArray()
                        if (bytes.isNotEmpty()) {
                            if (isTailIcon || isBpSkinIcon) {
                                result += ExtractedBottomIcon(
                                    entryPath = entry.name,
                                    label = friendlyIconLabel(lower),
                                    bytes = bytes,
                                )
                            }
                            if (isTopAtmo && (!topAtmoIsHeadBg || base == "head_bg" || base == "top_atmosphere")) {
                                topAtmo = bytes
                                if (base == "head_bg" || base == "top_atmosphere") topAtmoIsHeadBg = true
                            }
                            if (isBottomTrim && (!bottomTrimIsTailBg || base == "tail_bg" || base == "bottom_trim")) {
                                bottomTrim = bytes
                                if (base == "tail_bg" || base == "bottom_trim") bottomTrimIsTailBg = true
                            }
                            if (cardPriority > cardBgPriority) {
                                cardBg = bytes
                                cardBgPriority = cardPriority
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return ExtractedSkinAssets(
            icons = result.sortedBy { it.entryPath },
            topAtmosphereBytes = topAtmo,
            bottomTrimBytes = bottomTrim,
            cardBackgroundBytes = cardBg,
        )
    }

    private fun friendlyIconLabel(lowerFileName: String): String {
        val base = lowerFileName.substringBeforeLast('.')
        return when {
            base.contains("selected_main") -> "首页 (选中态) · $base"
            base.contains("main") -> "首页 · $base"
            base.contains("selected_dynamic") -> "动态 (选中态) · $base"
            base.contains("dynamic") -> "动态 · $base"
            base.contains("selected_shop") || base.contains("selected_vip") || base.contains("selected_mall") ->
                "会员购 (选中态) · $base"
            base.contains("shop") || base.contains("vip") || base.contains("mall") -> "会员购 · $base"
            base.contains("selected_channel") -> "频道 (选中态) · $base"
            base.contains("channel") -> "频道 · $base"
            base.contains("selected_myself") -> "我的 (选中态) · $base"
            base.contains("myself") -> "我的 · $base"
            else -> base
        }
    }

    private fun iconPacksDir(context: Context): java.io.File =
        java.io.File(context.filesDir, "icon_packs").apply { mkdirs() }

    private fun sanitizePackId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]+"), "_").take(48).ifBlank { "pack" }

    suspend fun saveIconPack(
        context: Context,
        id: String,
        name: String,
        icons: List<ExtractedBottomIcon>,
        topAtmosphereBytes: ByteArray? = null,
        bottomTrimBytes: ByteArray? = null,
        cardBackgroundBytes: ByteArray? = null,
    ): SavedIconPack = withContext(Dispatchers.IO) {
        val safeId = sanitizePackId(id)
        val dir = java.io.File(iconPacksDir(context), safeId).apply { mkdirs() }
        val metas = icons.mapIndexed { idx, icon ->
            val ext = icon.entryPath.substringAfterLast('.', "png").lowercase(Locale.ROOT)
            val fileName = "icon_${idx}.$ext"
            java.io.File(dir, fileName).writeBytes(icon.bytes)
            SavedPackIconMeta(fileName = fileName, entryPath = icon.entryPath, label = icon.label)
        }
        val topFile = java.io.File(dir, "top_atmosphere.img")
        if (topAtmosphereBytes != null && topAtmosphereBytes.isNotEmpty()) {
            topFile.writeBytes(topAtmosphereBytes)
        } else {
            topFile.delete()
        }
        val bottomFile = java.io.File(dir, "bottom_trim.img")
        if (bottomTrimBytes != null && bottomTrimBytes.isNotEmpty()) {
            bottomFile.writeBytes(bottomTrimBytes)
        } else {
            bottomFile.delete()
        }
        val cardFile = java.io.File(dir, "card_background.img")
        if (cardBackgroundBytes != null && cardBackgroundBytes.isNotEmpty()) {
            cardFile.writeBytes(cardBackgroundBytes)
        } else {
            cardFile.delete()
        }
        val pack = SavedIconPack(
            id = safeId,
            name = name.ifBlank { safeId },
            createdAt = System.currentTimeMillis(),
            icons = metas,
            hasTopAtmosphere = topFile.isFile && topFile.length() > 0L,
            hasBottomBarTrim = bottomFile.isFile && bottomFile.length() > 0L,
            hasCardBackground = cardFile.isFile && cardFile.length() > 0L,
        )
        java.io.File(dir, "meta.json").writeText(json.encodeToString(SavedIconPack.serializer(), pack))
        pack
    }

    suspend fun loadSavedPackExtraBytes(context: Context, packId: String, fileName: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val f = java.io.File(java.io.File(iconPacksDir(context), packId), fileName)
            if (!f.isFile || f.length() == 0L) null else runCatching { f.readBytes() }.getOrNull()
        }

    suspend fun listSavedIconPacks(context: Context): List<SavedIconPack> = withContext(Dispatchers.IO) {
        val root = iconPacksDir(context)
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val metaFile = java.io.File(dir, "meta.json")
            if (!metaFile.isFile) return@mapNotNull null
            runCatching { json.decodeFromString(SavedIconPack.serializer(), metaFile.readText()) }.getOrNull()
        }.sortedByDescending { it.createdAt }
    }

    suspend fun loadSavedIconPackIcons(context: Context, pack: SavedIconPack): List<ExtractedBottomIcon> =
        withContext(Dispatchers.IO) {
            val dir = java.io.File(iconPacksDir(context), pack.id)
            pack.icons.mapNotNull { meta ->
                val f = java.io.File(dir, meta.fileName)
                if (!f.isFile || f.length() == 0L) return@mapNotNull null
                val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@mapNotNull null
                ExtractedBottomIcon(entryPath = meta.entryPath, label = meta.label, bytes = bytes)
            }
        }

    suspend fun deleteSavedIconPack(context: Context, packId: String) = withContext(Dispatchers.IO) {
        java.io.File(iconPacksDir(context), packId).deleteRecursively()
    }

    fun pickDefaultSlotIcon(icons: List<ExtractedBottomIcon>, slot: String): ExtractedBottomIcon? {
        val patterns = when (slot) {
            "home" -> listOf("selected_main", "main")
            "superuser" -> listOf("selected_dynamic", "dynamic")
            "modules" -> listOf("selected_shop", "shop", "selected_vip", "vip", "selected_channel", "channel")
            else -> listOf("selected_myself", "myself")
        }
        for (p in patterns) {
            icons.firstOrNull { it.entryPath.lowercase(Locale.ROOT).contains(p) }?.let { return it }
        }
        val idx = when (slot) {
            "home" -> 0
            "superuser" -> 1
            "modules" -> 2
            else -> 3
        }
        return icons.getOrNull(idx) ?: icons.firstOrNull()
    }
}
