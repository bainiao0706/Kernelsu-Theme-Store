package com.sukisu.theme.lsposed.data

import android.content.Context
import android.content.res.Configuration
import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.ThemeConfigStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object ThemePackageApplier {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    suspend fun applyFromFile(
        context: Context,
        packageFile: File,
        themeId: String = "",
        themeName: String = "",
    ): Result<ActiveThemeConfig> = withContext(Dispatchers.IO) {
        runCatching {
            packageFile.inputStream().use { raw ->
                applyFromStream(context, raw, themeId, themeName)
            }
        }
    }

    suspend fun applyFromStream(
        context: Context,
        rawStream: InputStream,
        themeId: String = "",
        themeName: String = "",
    ): ActiveThemeConfig = withContext(Dispatchers.IO) {
        var packageData: ThemePackageData? = null
        var bgBytes: ByteArray? = null
        var bgLightBytes: ByteArray? = null
        var bgDarkBytes: ByteArray? = null
        var cardBgBytes: ByteArray? = null
        var cardBgLightBytes: ByteArray? = null
        var cardBgDarkBytes: ByteArray? = null
        var topAtmoBytes: ByteArray? = null
        var bottomTrimBytes: ByteArray? = null
        val bottomIcons = mutableMapOf<String, ByteArray>()
        val extraPackIcons = mutableListOf<ExtractedBottomIcon>()

        ThemePackageCrypto.openPackageStream(rawStream).use { decrypted ->
            ZipInputStream(decrypted).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val rawName = entry.name
                        val fileName = rawName.substringAfterLast('/')
                        val lower = fileName.lowercase(java.util.Locale.ROOT)
                        val base = lower.substringBeforeLast('.')
                        when (rawName) {
                            "theme.json" -> {
                                val text = readBoundedBytes(zip, 512 * 1024).toString(Charsets.UTF_8)
                                packageData = json.decodeFromString(ThemePackageData.serializer(), text)
                            }
                            "background" -> bgBytes = readBoundedBytes(zip, 48 * 1024 * 1024)
                            "background_light" -> bgLightBytes = readBoundedBytes(zip, 48 * 1024 * 1024)
                            "background_dark" -> bgDarkBytes = readBoundedBytes(zip, 48 * 1024 * 1024)
                            "card_background" -> cardBgBytes = readBoundedBytes(zip, 24 * 1024 * 1024)
                            "card_background_light" -> cardBgLightBytes = readBoundedBytes(zip, 24 * 1024 * 1024)
                            "card_background_dark" -> cardBgDarkBytes = readBoundedBytes(zip, 24 * 1024 * 1024)
                            else -> when {
                                rawName.startsWith("bottom_bar_icon_") -> {
                                    val slot = rawName.removePrefix("bottom_bar_icon_").substringBeforeLast('.')
                                    if (slot.isNotBlank()) {
                                        val bytes = readBoundedBytes(zip, 4 * 1024 * 1024)
                                        if (bytes.isNotEmpty()) {
                                            bottomIcons[slot] = bytes
                                            extraPackIcons += ExtractedBottomIcon(rawName, slot, bytes)
                                        }
                                    }
                                }
                                lower.startsWith("tail_icon_") && !lower.contains("pub_btn") -> {
                                    val bytes = readBoundedBytes(zip, 4 * 1024 * 1024)
                                    if (bytes.isNotEmpty()) {
                                        extraPackIcons += ExtractedBottomIcon(rawName, base, bytes)
                                    }
                                }
                                base == "top_atmosphere" || base == "head_bg" -> {
                                    val bytes = readBoundedBytes(zip, 16 * 1024 * 1024)
                                    if (bytes.isNotEmpty()) topAtmoBytes = bytes
                                }
                                base == "bottom_trim" || base == "tail_bg" -> {
                                    val bytes = readBoundedBytes(zip, 16 * 1024 * 1024)
                                    if (bytes.isNotEmpty()) bottomTrimBytes = bytes
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        val data = packageData ?: error("Missing theme.json in package")
        val isSystemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val variant = if (data.adaptive == true) {
            if (isSystemDark) data.dark ?: data.light else data.light ?: data.dark
        } else {
            null
        }

        val chosenBg = when {
            data.adaptive == true && isSystemDark -> bgDarkBytes ?: bgLightBytes ?: bgBytes
            data.adaptive == true -> bgLightBytes ?: bgDarkBytes ?: bgBytes
            else -> bgBytes ?: bgLightBytes ?: bgDarkBytes
        }

        val chosenCardBg = when {
            data.adaptive == true && isSystemDark -> cardBgDarkBytes ?: cardBgLightBytes ?: cardBgBytes
            data.adaptive == true -> cardBgLightBytes ?: cardBgDarkBytes ?: cardBgBytes
            else -> cardBgBytes ?: cardBgLightBytes ?: cardBgDarkBytes
        }

        ThemeConfigStore.saveThemeWallpapers(context, bgBytes, bgLightBytes, bgDarkBytes)
        ThemeConfigStore.saveThemeCardWallpapers(context, cardBgBytes, cardBgLightBytes, cardBgDarkBytes)
        if (chosenBg != null && chosenBg.isNotEmpty()) {
            ThemeConfigStore.saveBackgroundBytes(context, chosenBg)
        } else {
            ThemeConfigStore.clearBackground(context)
        }
        if (chosenCardBg != null && chosenCardBg.isNotEmpty()) {
            ThemeConfigStore.saveCardBackgroundBytes(context, chosenCardBg)
        } else {
            ThemeConfigStore.clearCardBackground(context)
        }
        val slots = listOf("home", "superuser", "modules", "settings")
        if (bottomIcons.isEmpty() && extraPackIcons.isNotEmpty()) {
            slots.forEach { slot ->
                BiliPaiSkinRepository.pickDefaultSlotIcon(extraPackIcons, slot)?.let { picked ->
                    bottomIcons[slot] = picked.bytes
                }
            }
        }

        val current = ThemeConfigStore.load(context)
        if (bottomIcons.isNotEmpty()) {
            slots.forEach { slot ->
                val iconBytes = bottomIcons[slot]
                if (iconBytes != null && iconBytes.isNotEmpty()) {
                    ThemeConfigStore.saveBottomBarIconBytes(context, slot, iconBytes)
                }
            }
        }
        topAtmoBytes?.takeIf { it.isNotEmpty() }?.let {
            ThemeConfigStore.saveTopAtmosphereBytes(context, it)
        }
        bottomTrimBytes?.takeIf { it.isNotEmpty() }?.let {
            ThemeConfigStore.saveBottomBarTrimBytes(context, it)
        }
        if (extraPackIcons.isNotEmpty() || topAtmoBytes != null || bottomTrimBytes != null) {
            val packId = "store_${themeId.ifBlank { System.currentTimeMillis().toString() }}"
            val packName = themeName.ifBlank { themeId }.ifBlank { "在线主题装扮" }
            BiliPaiSkinRepository.saveIconPack(
                context = context,
                id = packId,
                name = packName,
                icons = extraPackIcons,
                topAtmosphereBytes = topAtmoBytes,
                bottomTrimBytes = bottomTrimBytes,
                cardBackgroundBytes = chosenCardBg,
            )
        }

        val appearanceJson = data.appearance?.let { json.encodeToString(it) } ?: ""

        val imgEffects = data.appearance?.image?.background
        val next = current.copy(
            enabled = true,
            overrideColorSettings = true,
            themeMode = variant?.themeMode ?: data.themeMode ?: current.themeMode,
            miuixMonet = variant?.miuixMonet ?: data.miuixMonet ?: current.miuixMonet,
            keyColor = variant?.keyColor ?: data.keyColor ?: current.keyColor,
            colorStyle = variant?.colorStyle ?: data.colorStyle ?: current.colorStyle,
            colorSpec = variant?.colorSpec ?: data.colorSpec ?: current.colorSpec,
            enableBlur = variant?.enableBlur ?: data.enableBlur ?: current.enableBlur,
            enableFloatingBottomBar = variant?.enableFloatingBottomBar ?: data.enableFloatingBottomBar ?: current.enableFloatingBottomBar,
            enableFloatingBottomBarBlur = variant?.enableFloatingBottomBarBlur ?: data.enableFloatingBottomBarBlur ?: current.enableFloatingBottomBarBlur,
            enableNavigationBadge = variant?.enableNavigationBadge ?: data.enableNavigationBadge ?: current.enableNavigationBadge,
            enablePredictiveBack = variant?.enablePredictiveBack ?: data.enablePredictiveBack ?: current.enablePredictiveBack,
            enableSwipeDismiss = variant?.enableSwipeDismiss ?: data.enableSwipeDismiss ?: current.enableSwipeDismiss,
            pagerInterceptionMode = variant?.pagerInterceptionMode ?: data.pagerInterceptionMode ?: current.pagerInterceptionMode,
            pageScale = variant?.pageScale ?: data.pageScale ?: current.pageScale,
            moduleDescriptionMaxLines = variant?.moduleDescriptionMaxLines ?: data.moduleDescriptionMaxLines ?: current.moduleDescriptionMaxLines,
            hasBackground = chosenBg != null && chosenBg.isNotEmpty(),
            hasLightBackground = bgLightBytes != null && bgLightBytes.isNotEmpty(),
            hasDarkBackground = bgDarkBytes != null && bgDarkBytes.isNotEmpty(),
            wallpaperVariantMode = 0,
            hasCardBackground = chosenCardBg != null && chosenCardBg.isNotEmpty(),
            cardBackgroundAlphaPercent = variant?.cardBackgroundAlphaPercent ?: data.cardBackgroundAlphaPercent ?: current.cardBackgroundAlphaPercent,
            customBackgroundBlurPercent = variant?.customBackgroundBlurPercent ?: data.customBackgroundBlurPercent ?: current.customBackgroundBlurPercent,
            customBackgroundScrimPercent = variant?.customBackgroundScrimPercent ?: data.customBackgroundScrimPercent ?: current.customBackgroundScrimPercent,
            bgSaturation = imgEffects?.saturation ?: 100f,
            bgContrast = imgEffects?.contrast ?: 100f,
            bgBrightness = imgEffects?.brightness ?: 0f,
            hasTopAtmosphere = if (topAtmoBytes != null) true else current.hasTopAtmosphere,
            hasBottomBarTrim = if (bottomTrimBytes != null) true else current.hasBottomBarTrim,
            customHomeTitle = data.customHomeTitle ?: "",
            customTexts = data.customTexts ?: emptyMap(),
            bottomBarIconSlots = if (bottomIcons.isNotEmpty()) bottomIcons.keys.toSet() else current.bottomBarIconSlots,
            appearanceOverlayJson = appearanceJson,
            appliedThemeId = themeId,
            appliedThemeName = themeName.ifBlank { themeId },
        )
        ThemeConfigStore.save(context, next)
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) error("Theme entry exceeds size limit")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
