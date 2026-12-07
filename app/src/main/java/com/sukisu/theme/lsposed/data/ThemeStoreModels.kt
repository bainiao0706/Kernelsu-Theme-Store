package com.sukisu.theme.lsposed.data

import kotlinx.serialization.Serializable

@Serializable
data class ThemeStoreCatalog(
    val schema: Int = 1,
    val formatVersion: Int = 1,
    val minFormatVersion: Int = 1,
    val supportedFormats: List<Int> = emptyList(),
    val generatedAt: String? = null,
    val maintenance: Boolean = false,
    val themes: List<ThemeStoreEntry> = emptyList(),
)

@Serializable
data class ThemeStoreEntry(
    val id: String = "",
    val version: Int = 1,
    val name: String = "",
    val author: String = "",
    val authorHash: String = "",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val adaptive: Boolean = false,
    val r18: Boolean = false,
    val license: String = "",
    val minManagerVersion: Long = 0L,
    val formatVersion: Int = 1,
    val size: Long = 0L,
    val sha256: String = "",
    val path: String = "",
    val previewPath: String = "",
    val avatarPath: String = "",
    val screenshotPaths: List<String> = emptyList(),
    val updatedAt: String = "",
    val changelog: String = "",
    val downloads: Long = 0L,
    val heat: Long = 0L,
)

@Serializable
data class ThemePackageData(
    val version: Int = 2,
    val themeMode: Int? = null,
    val miuixMonet: Boolean? = null,
    val keyColor: Int? = null,
    val colorStyle: String? = null,
    val colorSpec: String? = null,
    val cardBackgroundAlphaPercent: Int? = null,
    val customBackgroundBlurPercent: Int? = null,
    val customBackgroundScrimPercent: Int? = null,
    val hasBackground: Boolean? = null,
    val hasCardBackground: Boolean? = null,
    val uiMode: String? = null,
    val enableFloatingBottomBar: Boolean? = null,
    val enableFloatingBottomBarBlur: Boolean? = null,
    val enableNavigationBadge: Boolean? = null,
    val enablePredictiveBack: Boolean? = null,
    val enableSwipeDismiss: Boolean? = null,
    val pagerInterceptionMode: Int? = null,
    val enableBlur: Boolean? = null,
    val pageScale: Float? = null,
    val moduleDescriptionMaxLines: Int? = null,
    val customHomeTitle: String? = null,
    val customTexts: Map<String, String>? = null,
    val adaptive: Boolean? = null,
    val light: ThemeVariantData? = null,
    val dark: ThemeVariantData? = null,
    val appearance: com.sukisu.theme.lsposed.bridge.AppearanceOverlayData? = null,
)

@Serializable
data class ThemeVariantData(
    val themeMode: Int? = null,
    val miuixMonet: Boolean? = null,
    val keyColor: Int? = null,
    val colorStyle: String? = null,
    val colorSpec: String? = null,
    val cardBackgroundAlphaPercent: Int? = null,
    val customBackgroundBlurPercent: Int? = null,
    val customBackgroundScrimPercent: Int? = null,
    val hasBackground: Boolean? = null,
    val enableFloatingBottomBar: Boolean? = null,
    val enableFloatingBottomBarBlur: Boolean? = null,
    val enableNavigationBadge: Boolean? = null,
    val enablePredictiveBack: Boolean? = null,
    val enableSwipeDismiss: Boolean? = null,
    val pagerInterceptionMode: Int? = null,
    val enableBlur: Boolean? = null,
    val pageScale: Float? = null,
    val moduleDescriptionMaxLines: Int? = null,
)
