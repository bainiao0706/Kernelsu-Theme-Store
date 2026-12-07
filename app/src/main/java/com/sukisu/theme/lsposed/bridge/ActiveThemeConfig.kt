package com.sukisu.theme.lsposed.bridge

import android.content.Context
import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AppearanceOverlayData(
    val schema: Int = 1,
    val colors: AppearanceColorsData? = null,
    val image: AppearanceImageData? = null,
)

@Serializable
data class AppearanceColorsData(
    val shared: ColorTokensData? = null,
    val light: ColorTokensData? = null,
    val dark: ColorTokensData? = null,
)

@Serializable
data class ColorTokensData(
    val accent: String? = null,
    val onAccent: String? = null,
    val textPrimary: String? = null,
    val textSecondary: String? = null,
    val textDisabled: String? = null,
    val surface: String? = null,
    val card: String? = null,
    val outline: String? = null,
    val error: String? = null,
)

@Serializable
data class AppearanceImageData(
    val background: ImageEffectsData? = null,
)

@Serializable
data class ImageEffectsData(
    val sharpen: Float? = null,
    val saturation: Float? = null,
    val contrast: Float? = null,
    val brightness: Float? = null,
)

@Serializable
data class ActiveThemeConfig(
    val enabled: Boolean = true,
    val overrideColorSettings: Boolean = true,
    val themeMode: Int = 0, // 0=System, 1=Light, 2=Dark, 3=MonetSystem, 4=MonetLight, 5=MonetDark, 6=DarkAmoled
    val miuixMonet: Boolean = false,
    val keyColor: Int = 0,
    val couiKeyColor: Int? = null, // null = native COUI preset, 0 = dynamic, else ARGB
    val colorStyle: String = "TonalSpot",
    val colorSpec: String = "SPEC_2025",
    val enableBlur: Boolean? = null,
    val enableProgressiveBlur: Boolean? = null,
    val enableFloatingBottomBar: Boolean? = null,
    val enableFloatingBottomBarBlur: Boolean? = null,
    val enableNavigationBadge: Boolean? = null,
    val enablePredictiveBack: Boolean? = null,
    val enableSwipeDismiss: Boolean? = null,
    val pagerInterceptionMode: Int? = null,
    val navigationRailExpanded: Boolean? = null,
    val pageScale: Float? = null,
    val moduleDescriptionMaxLines: Int? = null,
    val hasBackground: Boolean = false,
    val hasLightBackground: Boolean = false,
    val hasDarkBackground: Boolean = false,
    val wallpaperVariantMode: Int = 0, // 0=Auto follow dark/light, 1=Force Light, 2=Force Dark
    val hasCardBackground: Boolean = false,
    val statusCardBgAlphaPercent: Int = 85,
    val statusCardBgBlurPercent: Int = 0,
    val statusCardParticleMode: Int = 0, // 0=off, 1=sakura, 2=snow
    val statusCardParticleDensity: Int = 50,
    val statusCardParticleSpeed: Int = 100, // 25..250 (%)
    val statusCardParticleSize: Int = 100, // 50..200 (%)
    val hideHomeCardStatusText: Boolean = false,
    val hideHomeCardDecoration: Boolean = false,
    val useDeviceWallpaper: Boolean = false,
    val wallpaperScaleMode: Int = 0, // 0=CenterCrop, 1=TopAlignedCrop, 2=FitCenter
    val statusBarIconMode: Int = 0, // 0=Auto, 1=DarkIcons, 2=LightIcons
    val hasTopAtmosphere: Boolean = false,
    val topAtmosphereAlphaPercent: Int = 75,
    val hasBottomBarTrim: Boolean = false,
    val bottomBarTrimAlphaPercent: Int = 80,
    val cardStylePreset: String = "custom", // "transparent", "translucent", "frosted", "blur", "custom"
    val customCardCornerDp: Float = -1f, // <0 = host default, 0..32 = custom dp
    val cardBackgroundAlphaPercent: Int = 60,
    val customBackgroundBlurPercent: Int = 50,
    val customBackgroundScrimPercent: Int = -35,
    val bgSaturation: Float = 100f,
    val bgContrast: Float = 100f,
    val bgBrightness: Float = 0f,
    val deviceAdaptiveEnabled: Boolean = true,
    val tabletPageScale: Float = 1.0f,
    val uiMode: String? = null, // null=follow host, "miuix", "material"
    val enableCustomTexts: Boolean = true,
    val customHomeTitle: String = "",
    val customTexts: Map<String, String> = emptyMap(),
    val customManagerVersion: String = "",
    val customKernelVersion: String = "",
    val customDeviceModel: String = "",
    val customFingerprint: String = "",
    val customSelinuxStatus: String = "",
    val customSeccompStatus: String = "",
    val bottomBarIconSlots: Set<String> = emptySet(),
    val bottomBarIconScale: Float = 1.0f,
    val pageBackgroundSlots: Set<String> = emptySet(),
    val enableWallpaperParallax: Boolean = false,
    val wallpaperParallaxStrength: Int = 50,
    val navIndicatorColor: Int = 0,
    val navIndicatorAlphaPercent: Int = 100,
    val enableLsposedQuickEntry: Boolean = true,
    val enableGratingWallpaper: Boolean = false,
    val hasGratingAltBackground: Boolean = false,
    val gratingImageCount: Int = 0,
    val gratingStripeWidthDp: Float = 4f,
    val gratingAlphaPercent: Int = 35,
    val gratingAngleDeg: Float = 0f,
    val gratingTiltParallax: Boolean = true,
    val customFontScale: Float = 1.0f,
    val customFontWeight: Int = 0, // 0=default, 300..800
    val customTextColor: Int = 0,
    val customSecondaryTextColor: Int = 0,
    val hasCustomFont: Boolean = false,
    val customFontName: String = "",
    val appearanceOverlayJson: String = "",
    val appliedThemeId: String = "",
    val appliedThemeName: String = "",
    val updatedAt: Long = 0L,
)

object ColorFormatUtil {
    fun formatRgb(argb: Int): String {
        if (argb == 0) return ""
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return "$r, $g, $b"
    }

    fun parseFlexibleColor(raw: String): Int? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        // 1. RGB / ARGB numeric formats: "255, 107, 129" / "255 107 129" / "rgb(255,107,129)"
        val cleaned = text
            .removePrefix("rgba(")
            .removePrefix("rgb(")
            .removeSuffix(")")
            .replace('，', ',')
            .replace('、', ',')
            .trim()
        val parts = cleaned.split(Regex("[,\\s/]+")).filter { it.isNotBlank() }
        if (parts.size == 3 && parts.all { it.toIntOrNull() in 0..255 }) {
            val r = parts[0].toInt()
            val g = parts[1].toInt()
            val b = parts[2].toInt()
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val r = parts[1].toInt()
            val g = parts[2].toInt()
            val b = parts[3].toInt()
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        // 2. Hex fallback: "#RRGGBB", "RRGGBB", "#AARRGGBB", "AARRGGBB"
        val hexCandidate = if (text.startsWith("#")) text else "#$text"
        if (hexCandidate.length == 7 || hexCandidate.length == 9) {
            return runCatching { android.graphics.Color.parseColor(hexCandidate) }.getOrNull()
        }
        return null
    }
}

object ThemeConfigStore {
    const val AUTHORITY = "com.ksu.bainiao.provider"
    val CONFIG_URI: Uri = Uri.parse("content://$AUTHORITY/config")
    val BACKGROUND_URI: Uri = Uri.parse("content://$AUTHORITY/background")
    val FONT_URI: Uri = Uri.parse("content://$AUTHORITY/font")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private fun bridgeDir(context: Context): File =
        File(context.filesDir, "theme_bridge").apply { mkdirs() }

    fun configFile(context: Context): File =
        File(bridgeDir(context), "active_theme.json")

    fun backgroundFile(context: Context): File =
        File(bridgeDir(context), "background.img")

    const val PREFS_NAME = "active_theme_prefs"
    const val BG_PREFS_NAME = "active_bg_prefs"
    const val BG_LIGHT_PREFS_NAME = "active_bg_light_prefs"
    const val BG_DARK_PREFS_NAME = "active_bg_dark_prefs"
    const val CARD_BG_PREFS_NAME = "active_card_bg_prefs"
    const val CARD_BG_LIGHT_PREFS_NAME = "active_card_bg_light_prefs"
    const val CARD_BG_DARK_PREFS_NAME = "active_card_bg_dark_prefs"
    const val BOTTOM_ICON_PREFS_NAME = "active_bottom_icons_prefs"
    const val TOP_ATMOSPHERE_PREFS_NAME = "active_top_atmosphere_prefs"
    const val BOTTOM_TRIM_PREFS_NAME = "active_bottom_trim_prefs"
    const val PAGE_BG_PREFS_PREFIX = "active_page_bg_"
    const val GRATING_ALT_PREFS_NAME = "active_grating_alt_prefs"
    const val KEY_GRATING_ALT_BASE64 = "grating_alt_base64"
    const val GRATING_IMG_PREFS_NAME = "active_grating_imgs_prefs"
    const val FONT_PREFS_PREFIX = "active_font_chunk_"
    const val KEY_CONFIG_JSON = "active_theme_json"
    const val KEY_BG_BASE64 = "background_base64"
    const val KEY_BG_LIGHT_BASE64 = "background_light_base64"
    const val KEY_BG_DARK_BASE64 = "background_dark_base64"
    const val KEY_CARD_BG_BASE64 = "card_background_base64"
    const val KEY_CARD_BG_LIGHT_BASE64 = "card_background_light_base64"
    const val KEY_CARD_BG_DARK_BASE64 = "card_background_dark_base64"
    const val KEY_FONT_CHUNK_COUNT = "font_chunk_count"
    const val KEY_FONT_CHUNK_DATA = "font_chunk_data"

    private fun worldPrefs(context: Context, name: String = PREFS_NAME): android.content.SharedPreferences =
        runCatching {
            @Suppress("DEPRECATION")
            context.getSharedPreferences(name, Context.MODE_WORLD_READABLE)
        }.getOrElse {
            context.getSharedPreferences(name, Context.MODE_PRIVATE)
        }

    fun load(context: Context): ActiveThemeConfig {
        val file = configFile(context)
        if (!file.isFile) return ActiveThemeConfig()
        return runCatching {
            json.decodeFromString(ActiveThemeConfig.serializer(), file.readText())
        }.getOrDefault(ActiveThemeConfig())
    }

    fun save(context: Context, config: ActiveThemeConfig): ActiveThemeConfig {
        val updated = config.copy(updatedAt = System.currentTimeMillis())
        val text = json.encodeToString(updated)
        configFile(context).writeText(text)
        runCatching {
            worldPrefs(context).edit().putString(KEY_CONFIG_JSON, text).commit()
        }
        return updated
    }

    fun cardBackgroundFile(context: Context): File =
        File(bridgeDir(context), "card_background.img")

    fun lightCardBackgroundFile(context: Context): File =
        File(bridgeDir(context), "card_background_light.img")

    fun darkCardBackgroundFile(context: Context): File =
        File(bridgeDir(context), "card_background_dark.img")

    fun defaultCardBackgroundFile(context: Context): File =
        File(bridgeDir(context), "card_background_default.img")

    fun lightBackgroundFile(context: Context): File =
        File(bridgeDir(context), "background_light.img")

    fun darkBackgroundFile(context: Context): File =
        File(bridgeDir(context), "background_dark.img")

    fun defaultBackgroundFile(context: Context): File =
        File(bridgeDir(context), "background_default.img")

    fun customFontFile(context: Context): File =
        File(bridgeDir(context), "custom_font.ttf")

    fun topAtmosphereFile(context: Context): File =
        File(bridgeDir(context), "top_atmosphere.img")

    fun bottomBarTrimFile(context: Context): File =
        File(bridgeDir(context), "bottom_bar_trim.img")

    fun saveTopAtmosphereBytes(context: Context, rawBytes: ByteArray) {
        runCatching {
            val f = topAtmosphereFile(context)
            if (f.exists()) f.delete()
            f.writeBytes(rawBytes)
        }
        runCatching {
            val encoded = compressIconPreserveAlpha(rawBytes, targetDim = 1280, maxBytes = 320 * 1024)
            val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
            worldPrefs(context, TOP_ATMOSPHERE_PREFS_NAME).edit().putString("top_atmosphere", b64).commit()
        }
    }

    fun clearTopAtmosphere(context: Context) {
        topAtmosphereFile(context).delete()
        runCatching {
            worldPrefs(context, TOP_ATMOSPHERE_PREFS_NAME).edit().remove("top_atmosphere").commit()
        }
    }

    fun saveBottomBarTrimBytes(context: Context, rawBytes: ByteArray) {
        runCatching {
            val f = bottomBarTrimFile(context)
            if (f.exists()) f.delete()
            f.writeBytes(rawBytes)
        }
        runCatching {
            val encoded = compressIconPreserveAlpha(rawBytes, targetDim = 1280, maxBytes = 250 * 1024)
            val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
            worldPrefs(context, BOTTOM_TRIM_PREFS_NAME).edit().putString("bottom_trim", b64).commit()
        }
    }

    fun clearBottomBarTrim(context: Context) {
        bottomBarTrimFile(context).delete()
        runCatching {
            worldPrefs(context, BOTTOM_TRIM_PREFS_NAME).edit().remove("bottom_trim").commit()
        }
    }

    fun pageBackgroundFile(context: Context, slot: String): File =
        File(bridgeDir(context), "page_bg_${slot}.img")

    fun savePageBackgroundBytes(context: Context, slot: String, rawBytes: ByteArray) {
        pageBackgroundFile(context, slot).writeBytes(rawBytes)
        runCatching {
            val encoded = compressForBinder(rawBytes, maxDimLimit = 2160, maxBytes = 320 * 1024)
            val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
            worldPrefs(context, "$PAGE_BG_PREFS_PREFIX$slot").edit().putString("page_bg_$slot", b64).commit()
        }
    }

    fun clearPageBackground(context: Context, slot: String) {
        pageBackgroundFile(context, slot).delete()
        runCatching {
            worldPrefs(context, "$PAGE_BG_PREFS_PREFIX$slot").edit().remove("page_bg_$slot").commit()
        }
    }

    fun gratingAltFile(context: Context): File =
        File(bridgeDir(context), "grating_alt.img")

    fun saveGratingAltBytes(context: Context, rawBytes: ByteArray) {
        gratingAltFile(context).writeBytes(rawBytes)
        runCatching {
            val encoded = compressForBinder(rawBytes, maxDimLimit = 1920, maxBytes = 320 * 1024)
            val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
            worldPrefs(context, GRATING_ALT_PREFS_NAME).edit().putString(KEY_GRATING_ALT_BASE64, b64).commit()
        }
    }

    fun clearGratingAlt(context: Context) {
        gratingAltFile(context).delete()
        runCatching {
            worldPrefs(context, GRATING_ALT_PREFS_NAME).edit().remove(KEY_GRATING_ALT_BASE64).commit()
        }
    }

    fun gratingImageFile(context: Context, index: Int): File =
        File(bridgeDir(context), "grating_img_${index}.img")

    fun saveGratingImages(context: Context, images: List<ByteArray>): Int {
        clearGratingImages(context)
        val capped = images.take(12)
        val editor = worldPrefs(context, GRATING_IMG_PREFS_NAME).edit()
        editor.putInt("grating_count", capped.size)
        capped.forEachIndexed { idx, rawBytes ->
            gratingImageFile(context, idx).writeBytes(rawBytes)
            runCatching {
                val encoded = compressForBinder(rawBytes, maxDimLimit = 1440, maxBytes = 180 * 1024)
                val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                editor.putString("grating_img_$idx", b64)
            }
        }
        editor.commit()
        return capped.size
    }

    fun clearGratingImages(context: Context) {
        for (i in 0 until 12) {
            gratingImageFile(context, i).delete()
        }
        runCatching {
            worldPrefs(context, GRATING_IMG_PREFS_NAME).edit().clear().commit()
        }
    }

    fun bottomBarIconFile(context: Context, slot: String): File =
        File(bridgeDir(context), "bottom_bar_icon_$slot.img")

    fun saveBottomBarIconBytes(context: Context, slot: String, rawBytes: ByteArray) {
        runCatching {
            val f = bottomBarIconFile(context, slot)
            if (f.exists()) f.delete()
            f.writeBytes(rawBytes)
        }
        runCatching {
            val encoded = compressIconPreserveAlpha(rawBytes, targetDim = 256, maxBytes = 180 * 1024)
            val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
            worldPrefs(context, BOTTOM_ICON_PREFS_NAME).edit().putString("icon_$slot", b64).commit()
        }
    }

    private fun compressIconPreserveAlpha(rawBytes: ByteArray, targetDim: Int, maxBytes: Int): ByteArray {
        if (rawBytes.size <= maxBytes) return rawBytes
        val bmp = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        val maxSide = maxOf(bmp.width, bmp.height).coerceAtLeast(1)
        val scaled = if (maxSide > targetDim) {
            val scale = targetDim.toFloat() / maxSide
            android.graphics.Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt().coerceAtLeast(1),
                (bmp.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bmp
        }
        val baos = java.io.ByteArrayOutputStream()
        scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        val pngBytes = baos.toByteArray()
        return if (pngBytes.size <= maxBytes) pngBytes else rawBytes
    }

    fun clearBottomBarIcon(context: Context, slot: String) {
        bottomBarIconFile(context, slot).delete()
        runCatching {
            worldPrefs(context, BOTTOM_ICON_PREFS_NAME).edit().remove("icon_$slot").commit()
        }
    }

    fun saveCustomFontBytes(context: Context, rawBytes: ByteArray) {
        customFontFile(context).writeBytes(rawBytes)
        syncCustomFontToWorldPrefs(context, rawBytes)
    }

    private fun syncCustomFontToWorldPrefs(context: Context, rawBytes: ByteArray) {
        runCatching {
            val chunkSize = 420 * 1024 // ~560KB base64, safely under 1MB limit per XSharedPreferences file
            val totalChunks = (rawBytes.size + chunkSize - 1) / chunkSize
            for (i in 0 until totalChunks) {
                val start = i * chunkSize
                val end = minOf(rawBytes.size, start + chunkSize)
                val slice = rawBytes.copyOfRange(start, end)
                val b64 = android.util.Base64.encodeToString(slice, android.util.Base64.NO_WRAP)
                worldPrefs(context, "$FONT_PREFS_PREFIX$i").edit().putString(KEY_FONT_CHUNK_DATA, b64).commit()
            }
            worldPrefs(context).edit().putInt(KEY_FONT_CHUNK_COUNT, totalChunks).commit()
        }
    }

    fun clearCustomFont(context: Context) {
        customFontFile(context).delete()
        runCatching {
            worldPrefs(context).edit().putInt(KEY_FONT_CHUNK_COUNT, 0).commit()
        }
    }

    fun saveThemeWallpapers(
        context: Context,
        defaultBytes: ByteArray?,
        lightBytes: ByteArray?,
        darkBytes: ByteArray?,
    ) {
        if (defaultBytes != null && defaultBytes.isNotEmpty()) {
            defaultBackgroundFile(context).writeBytes(defaultBytes)
        } else {
            defaultBackgroundFile(context).delete()
        }
        if (lightBytes != null && lightBytes.isNotEmpty()) {
            lightBackgroundFile(context).writeBytes(lightBytes)
            runCatching {
                val encoded = compressForBinder(lightBytes, maxDimLimit = 1920, maxBytes = 250 * 1024)
                val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                worldPrefs(context, BG_LIGHT_PREFS_NAME).edit().putString(KEY_BG_LIGHT_BASE64, b64).commit()
            }
        } else {
            lightBackgroundFile(context).delete()
            runCatching { worldPrefs(context, BG_LIGHT_PREFS_NAME).edit().remove(KEY_BG_LIGHT_BASE64).commit() }
        }
        if (darkBytes != null && darkBytes.isNotEmpty()) {
            darkBackgroundFile(context).writeBytes(darkBytes)
            runCatching {
                val encoded = compressForBinder(darkBytes, maxDimLimit = 1920, maxBytes = 250 * 1024)
                val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                worldPrefs(context, BG_DARK_PREFS_NAME).edit().putString(KEY_BG_DARK_BASE64, b64).commit()
            }
        } else {
            darkBackgroundFile(context).delete()
            runCatching { worldPrefs(context, BG_DARK_PREFS_NAME).edit().remove(KEY_BG_DARK_BASE64).commit() }
        }
    }

    fun clearThemeWallpapers(context: Context) {
        defaultBackgroundFile(context).delete()
        lightBackgroundFile(context).delete()
        darkBackgroundFile(context).delete()
        runCatching {
            worldPrefs(context, BG_LIGHT_PREFS_NAME).edit().remove(KEY_BG_LIGHT_BASE64).commit()
            worldPrefs(context, BG_DARK_PREFS_NAME).edit().remove(KEY_BG_DARK_BASE64).commit()
        }
    }

    fun applyWallpaperVariant(context: Context, variantMode: Int, isSystemDark: Boolean): Boolean {
        val light = lightBackgroundFile(context).takeIf { it.isFile && it.length() > 0 }
        val dark = darkBackgroundFile(context).takeIf { it.isFile && it.length() > 0 }
        val def = defaultBackgroundFile(context).takeIf { it.isFile && it.length() > 0 }
        val chosen = when (variantMode) {
            1 -> light ?: def ?: dark
            2 -> dark ?: def ?: light
            else -> if (isSystemDark) (dark ?: def ?: light) else (light ?: def ?: dark)
        } ?: return false
        saveBackgroundBytes(context, chosen.readBytes())
        return true
    }

    fun saveThemeCardWallpapers(
        context: Context,
        defaultBytes: ByteArray?,
        lightBytes: ByteArray?,
        darkBytes: ByteArray?,
    ) {
        if (defaultBytes != null && defaultBytes.isNotEmpty()) {
            defaultCardBackgroundFile(context).writeBytes(defaultBytes)
        } else {
            defaultCardBackgroundFile(context).delete()
        }
        if (lightBytes != null && lightBytes.isNotEmpty()) {
            lightCardBackgroundFile(context).writeBytes(lightBytes)
            runCatching {
                val encoded = compressForBinder(lightBytes, maxDimLimit = 1280, maxBytes = 250 * 1024)
                val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                worldPrefs(context, CARD_BG_LIGHT_PREFS_NAME).edit().putString(KEY_CARD_BG_LIGHT_BASE64, b64).commit()
            }
        } else {
            lightCardBackgroundFile(context).delete()
            runCatching { worldPrefs(context, CARD_BG_LIGHT_PREFS_NAME).edit().remove(KEY_CARD_BG_LIGHT_BASE64).commit() }
        }
        if (darkBytes != null && darkBytes.isNotEmpty()) {
            darkCardBackgroundFile(context).writeBytes(darkBytes)
            runCatching {
                val encoded = compressForBinder(darkBytes, maxDimLimit = 1280, maxBytes = 250 * 1024)
                val b64 = android.util.Base64.encodeToString(encoded, android.util.Base64.NO_WRAP)
                worldPrefs(context, CARD_BG_DARK_PREFS_NAME).edit().putString(KEY_CARD_BG_DARK_BASE64, b64).commit()
            }
        } else {
            darkCardBackgroundFile(context).delete()
            runCatching { worldPrefs(context, CARD_BG_DARK_PREFS_NAME).edit().remove(KEY_CARD_BG_DARK_BASE64).commit() }
        }
    }

    fun clearThemeCardWallpapers(context: Context) {
        defaultCardBackgroundFile(context).delete()
        lightCardBackgroundFile(context).delete()
        darkCardBackgroundFile(context).delete()
        runCatching {
            worldPrefs(context, CARD_BG_LIGHT_PREFS_NAME).edit().remove(KEY_CARD_BG_LIGHT_BASE64).commit()
            worldPrefs(context, CARD_BG_DARK_PREFS_NAME).edit().remove(KEY_CARD_BG_DARK_BASE64).commit()
        }
    }

    fun saveCardBackgroundBytes(context: Context, rawBytes: ByteArray) {
        cardBackgroundFile(context).writeBytes(rawBytes)
        runCatching {
            val encodedBytes = compressForBinder(rawBytes, maxDimLimit = 1280, maxBytes = 250 * 1024)
            val b64 = android.util.Base64.encodeToString(encodedBytes, android.util.Base64.NO_WRAP)
            worldPrefs(context, CARD_BG_PREFS_NAME).edit().putString(KEY_CARD_BG_BASE64, b64).commit()
        }
    }

    fun clearCardBackground(context: Context) {
        cardBackgroundFile(context).delete()
        clearThemeCardWallpapers(context)
        runCatching {
            worldPrefs(context, CARD_BG_PREFS_NAME).edit().remove(KEY_CARD_BG_BASE64).commit()
        }
    }

    private fun compressForBinder(rawBytes: ByteArray, maxDimLimit: Int, maxBytes: Int): ByteArray {
        if (rawBytes.size <= maxBytes) return rawBytes
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        var sample = 1
        val maxDim = maxOf(opts.outWidth, opts.outHeight)
        while (maxDim / sample > maxDimLimit) {
            sample *= 2
        }
        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return rawBytes
        var outBytes = rawBytes
        for (q in intArrayOf(92, 84, 75, 65)) {
            val baos = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, baos)
            outBytes = baos.toByteArray()
            if (outBytes.size <= maxBytes) break
        }
        bmp.recycle()
        return outBytes
    }

    fun saveBackgroundBytes(context: Context, rawBytes: ByteArray) {
        backgroundFile(context).writeBytes(rawBytes)
        runCatching {
            val encodedBytes = compressForBinder(rawBytes, maxDimLimit = 2160, maxBytes = 420 * 1024)
            val b64 = android.util.Base64.encodeToString(encodedBytes, android.util.Base64.NO_WRAP)
            worldPrefs(context, BG_PREFS_NAME).edit().putString(KEY_BG_BASE64, b64).commit()
        }
    }

    fun syncToWorldPrefs(context: Context) {
        val cfgFile = configFile(context)
        if (cfgFile.isFile) {
            runCatching {
                worldPrefs(context).edit()
                    .remove(KEY_BG_BASE64)
                    .remove(KEY_BG_LIGHT_BASE64)
                    .remove(KEY_BG_DARK_BASE64)
                    .remove(KEY_CARD_BG_BASE64)
                    .putString(KEY_CONFIG_JSON, cfgFile.readText())
                    .commit()
            }
        }
        val bgFile = backgroundFile(context)
        if (bgFile.isFile) {
            runCatching { saveBackgroundBytes(context, bgFile.readBytes()) }
        }
        val lightFile = lightBackgroundFile(context)
        val darkFile = darkBackgroundFile(context)
        val defFile = defaultBackgroundFile(context)
        if (lightFile.isFile || darkFile.isFile || defFile.isFile) {
            runCatching {
                saveThemeWallpapers(
                    context,
                    if (defFile.isFile) defFile.readBytes() else null,
                    if (lightFile.isFile) lightFile.readBytes() else null,
                    if (darkFile.isFile) darkFile.readBytes() else null,
                )
            }
        }
        val cardFile = cardBackgroundFile(context)
        if (cardFile.isFile && cardFile.length() > 0L) {
            runCatching { saveCardBackgroundBytes(context, cardFile.readBytes()) }
        }
        val lightCardFile = lightCardBackgroundFile(context)
        val darkCardFile = darkCardBackgroundFile(context)
        val defCardFile = defaultCardBackgroundFile(context)
        if (lightCardFile.isFile || darkCardFile.isFile || defCardFile.isFile) {
            runCatching {
                saveThemeCardWallpapers(
                    context,
                    if (defCardFile.isFile) defCardFile.readBytes() else null,
                    if (lightCardFile.isFile) lightCardFile.readBytes() else null,
                    if (darkCardFile.isFile) darkCardFile.readBytes() else null,
                )
            }
        }
        val fontFile = customFontFile(context)
        if (fontFile.isFile && fontFile.length() > 0L) {
            syncCustomFontToWorldPrefs(context, fontFile.readBytes())
        }
        for (slot in listOf("home", "superuser", "modules", "settings")) {
            val iconFile = bottomBarIconFile(context, slot)
            if (iconFile.isFile && iconFile.length() > 0L) {
                runCatching { saveBottomBarIconBytes(context, slot, iconFile.readBytes()) }
            }
        }
        val topFile = topAtmosphereFile(context)
        if (topFile.isFile && topFile.length() > 0L) {
            runCatching { saveTopAtmosphereBytes(context, topFile.readBytes()) }
        }
        val trimFile = bottomBarTrimFile(context)
        if (trimFile.isFile && trimFile.length() > 0L) {
            runCatching { saveBottomBarTrimBytes(context, trimFile.readBytes()) }
        }
        for (slot in listOf("home", "superuser", "modules", "settings")) {
            val pFile = pageBackgroundFile(context, slot)
            if (pFile.isFile && pFile.length() > 0L) {
                runCatching { savePageBackgroundBytes(context, slot, pFile.readBytes()) }
            }
        }
        val gratingFile = gratingAltFile(context)
        if (gratingFile.isFile && gratingFile.length() > 0L) {
            runCatching { saveGratingAltBytes(context, gratingFile.readBytes()) }
        }
        val gratingList = (0 until 12).mapNotNull { idx ->
            gratingImageFile(context, idx).takeIf { it.isFile && it.length() > 0L }?.readBytes()
        }
        if (gratingList.isNotEmpty()) {
            runCatching { saveGratingImages(context, gratingList) }
        }
    }

    fun clearBackground(context: Context) {
        backgroundFile(context).delete()
        runCatching {
            worldPrefs(context, BG_PREFS_NAME).edit().remove(KEY_BG_BASE64).commit()
        }
    }
}
