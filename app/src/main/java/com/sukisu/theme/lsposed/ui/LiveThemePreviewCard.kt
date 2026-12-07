package com.sukisu.theme.lsposed.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sukisu.theme.lsposed.R
import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.ThemeConfigStore
import java.io.File

@Composable
fun LiveThemePreviewCard(
    config: ActiveThemeConfig,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var previewTab by remember { mutableStateOf("home") }
    val systemDark = isSystemInDarkTheme()
    val isDarkPreview = when (config.themeMode) {
        1, 4 -> false
        2, 5, 6 -> true
        else -> systemDark
    }
    val isAmoled = config.themeMode == 6

    val pageBgFile = remember(previewTab, config.pageBackgroundSlots, config.updatedAt) {
        if (previewTab in config.pageBackgroundSlots) {
            ThemeConfigStore.pageBackgroundFile(context, previewTab).takeIf { it.isFile }
        } else null
    }
    val gratingPreviewFile = remember(config.enableGratingWallpaper, config.gratingImageCount, config.updatedAt) {
        if (config.enableGratingWallpaper && config.gratingImageCount > 0) {
            ThemeConfigStore.gratingImageFile(context, 0).takeIf { it.isFile }
        } else null
    }
    val mainBgFile = remember(config.hasBackground, config.wallpaperVariantMode, isDarkPreview, config.updatedAt) {
        when (config.wallpaperVariantMode) {
            1 -> ThemeConfigStore.lightBackgroundFile(context).takeIf { it.isFile }
            2 -> ThemeConfigStore.darkBackgroundFile(context).takeIf { it.isFile }
            else -> if (isDarkPreview) {
                ThemeConfigStore.darkBackgroundFile(context).takeIf { it.isFile }
                    ?: ThemeConfigStore.lightBackgroundFile(context).takeIf { it.isFile }
            } else {
                ThemeConfigStore.lightBackgroundFile(context).takeIf { it.isFile }
                    ?: ThemeConfigStore.darkBackgroundFile(context).takeIf { it.isFile }
            }
        } ?: ThemeConfigStore.backgroundFile(context).takeIf { it.isFile }
    }
    val activeBgFile = pageBgFile ?: gratingPreviewFile ?: if (config.hasBackground) mainBgFile else null

    val topAtmoFile = remember(config.hasTopAtmosphere, config.updatedAt) {
        if (config.hasTopAtmosphere) ThemeConfigStore.topAtmosphereFile(context).takeIf { it.isFile } else null
    }
    val bottomTrimFile = remember(config.hasBottomBarTrim, config.updatedAt) {
        if (config.hasBottomBarTrim) ThemeConfigStore.bottomBarTrimFile(context).takeIf { it.isFile } else null
    }
    val cardBgFile = remember(config.hasCardBackground, config.wallpaperVariantMode, isDarkPreview, config.updatedAt) {
        if (!config.hasCardBackground) null
        else {
            when (config.wallpaperVariantMode) {
                1 -> ThemeConfigStore.lightCardBackgroundFile(context).takeIf { it.isFile }
                2 -> ThemeConfigStore.darkCardBackgroundFile(context).takeIf { it.isFile }
                else -> if (isDarkPreview) {
                    ThemeConfigStore.darkCardBackgroundFile(context).takeIf { it.isFile }
                        ?: ThemeConfigStore.lightCardBackgroundFile(context).takeIf { it.isFile }
                } else {
                    ThemeConfigStore.lightCardBackgroundFile(context).takeIf { it.isFile }
                        ?: ThemeConfigStore.darkCardBackgroundFile(context).takeIf { it.isFile }
                }
            } ?: ThemeConfigStore.cardBackgroundFile(context).takeIf { it.isFile }
        }
    }

    val isCoui = config.uiMode == "coui"
    val primaryTint = when {
        isCoui && config.couiKeyColor != null && config.couiKeyColor != 0 -> Color(config.couiKeyColor)
        config.keyColor != 0 -> Color(config.keyColor)
        isCoui -> if (isDarkPreview) Color(0xFF3B82F6) else Color(0xFF0A59F7)
        else -> MaterialTheme.colorScheme.primary
    }
    val textColor = if (config.customTextColor != 0) Color(config.customTextColor)
    else if (isDarkPreview) Color.White else Color(0xFF18181B)
    val secTextColor = if (config.customSecondaryTextColor != 0) Color(config.customSecondaryTextColor)
    else textColor.copy(alpha = 0.7f)
    val cardAlpha = (config.cardBackgroundAlphaPercent.coerceIn(0, 100) / 100f)
    val cardSurface = (if (isAmoled) Color.Black else if (isDarkPreview) (if (isCoui) Color(0xFF1C1E24) else Color(0xFF1C1C22)) else Color.White).copy(alpha = cardAlpha)
    val cardCorner = RoundedCornerShape(
        when {
            config.customCardCornerDp >= 0f -> config.customCardCornerDp.dp
            isCoui -> 18.dp
            else -> 16.dp
        }
    )
    val blurDp = ((config.customBackgroundBlurPercent.coerceIn(0, 100) / 100f) * 16f).dp

    val scrimVal = config.customBackgroundScrimPercent
    val scrimAlpha = (kotlin.math.abs(scrimVal).coerceIn(0, 100) / 100f)
    val scrimColor = (if (scrimVal >= 0) Color.White else Color.Black).copy(alpha = scrimAlpha)

    val bgScale = when (config.wallpaperScaleMode) {
        2 -> ContentScale.Fit
        else -> ContentScale.Crop
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .background(if (isAmoled) Color.Black else if (isDarkPreview) Color(0xFF111216) else Color(0xFFF3F4F6)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
        ) {
            if (activeBgFile != null) {
                AsyncImage(
                    model = activeBgFile,
                    contentDescription = "实时壁纸预览",
                    contentScale = bgScale,
                    alignment = if (config.wallpaperScaleMode == 1) Alignment.TopCenter else Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier),
                )
            }
            if (config.enableGratingWallpaper) {
                val gratingAlpha = (config.gratingAlphaPercent.coerceIn(0, 90) / 100f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val period = (config.gratingStripeWidthDp * density * 2f).coerceAtLeast(6f)
                    rotate(config.gratingAngleDeg, pivot = center) {
                        var x = -size.maxDimension
                        while (x < size.maxDimension * 2f) {
                            drawLine(
                                color = Color.Black.copy(alpha = gratingAlpha),
                                start = Offset(x, -size.maxDimension),
                                end = Offset(x, size.maxDimension * 2f),
                                strokeWidth = period * 0.25f,
                            )
                            drawLine(
                                color = Color.White.copy(alpha = gratingAlpha * 0.45f),
                                start = Offset(x + period * 0.5f, -size.maxDimension),
                                end = Offset(x + period * 0.5f, size.maxDimension * 2f),
                                strokeWidth = period * 0.18f,
                            )
                            x += period
                        }
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize().background(scrimColor))

            if (topAtmoFile != null) {
                AsyncImage(
                    model = topAtmoFile,
                    contentDescription = "顶部氛围图",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.TopCenter)
                        .alpha(config.topAtmosphereAlphaPercent / 100f),
                )
            }

            if (bottomTrimFile != null) {
                AsyncImage(
                    model = bottomTrimFile,
                    contentDescription = "底栏背景条",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .align(Alignment.BottomCenter)
                        .alpha(config.bottomBarTrimAlphaPercent / 100f),
                )
            }

            if (config.statusCardParticleMode > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = (10 + config.statusCardParticleDensity / 5).coerceIn(10, 30)
                    val isSakura = config.statusCardParticleMode == 1
                    val sizeMul = config.statusCardParticleSize.coerceIn(50, 200) / 100f
                    for (i in 0 until count) {
                        val px = size.width * ((i * 37 + 13) % 97) / 97f
                        val py = size.height * ((i * 53 + 19) % 89) / 89f
                        val r = (2.8f + (i % 3) * 1.2f).dp.toPx() * sizeMul
                        if (isSakura) {
                            drawOval(
                                color = Color(0xFFFFB7C5).copy(alpha = 0.85f),
                                topLeft = Offset(px - r, py - r * 0.6f),
                                size = androidx.compose.ui.geometry.Size(r * 2f, r * 1.2f),
                            )
                        } else {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.88f),
                                radius = r * 0.55f,
                                center = Offset(px, py),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val titleText = if (previewTab == "home") {
                        config.customHomeTitle.ifBlank { "KernelSU" }
                    } else {
                        when (previewTab) {
                            "superuser" -> config.customTexts["page.superuser"].orEmpty().ifBlank { "超级用户" }
                            "modules" -> config.customTexts["page.modules"].orEmpty().ifBlank { "模块" }
                            else -> config.customTexts["page.settings"].orEmpty().ifBlank { "设置" }
                        }
                    }
                    Text(titleText, color = textColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = primaryTint.copy(alpha = 0.2f),
                    ) {
                        Text(
                            text = if (pageBgFile != null) "独立壁纸" else "实时预览",
                            color = primaryTint,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                // Body cards
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (previewTab == "home") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (cardBgFile != null) 74.dp else 54.dp)
                                .clip(cardCorner)
                                .background(
                                    if (isDarkPreview) Color(0xFF1A3825).copy(alpha = 0.85f)
                                    else Color(0xFFDFFAE4).copy(alpha = 0.9f)
                                ),
                        ) {
                            if (cardBgFile != null) {
                                val cBlur = ((config.statusCardBgBlurPercent.coerceIn(0, 100) / 100f) * 12f).dp
                                AsyncImage(
                                    model = cardBgFile,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(config.statusCardBgAlphaPercent / 100f)
                                        .then(if (cBlur > 0.dp) Modifier.blur(cBlur) else Modifier),
                                )
                            }
                            if (!config.hideHomeCardDecoration) {
                                Icon(
                                    Icons.Rounded.CheckCircleOutline,
                                    contentDescription = null,
                                    tint = primaryTint.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .size(44.dp)
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp),
                                )
                            }
                            Column(modifier = Modifier.padding(10.dp)) {
                                val workingText = config.customTexts["home.status_working"]
                                    ?.takeIf { it.isNotBlank() } ?: "工作中"
                                Text(
                                    if (config.hideHomeCardStatusText) "[越狱模式]" else "$workingText [越狱模式]",
                                    color = textColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                )
                                Text(
                                    "版本: ${config.customManagerVersion.ifBlank { "32715-6" }}",
                                    color = secTextColor,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardCorner)
                            .background(cardSurface)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("管理器版本", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Text(
                                config.customManagerVersion.ifBlank { "v3.3.1 (32715)" },
                                color = secTextColor,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }

                // Bottom bar preview (clickable tabs!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tabs = listOf(
                        Triple("home", "主页", Icons.Rounded.Home),
                        Triple("superuser", "授权", Icons.Rounded.Security),
                        Triple("modules", "模块", Icons.Rounded.Extension),
                        Triple("settings", "设置", Icons.Rounded.Settings),
                    )
                    tabs.forEach { (slot, defLabel, fallbackIcon) ->
                        val selected = previewTab == slot
                        val customLabel = config.customTexts["page.$slot"]?.takeIf { it.isNotBlank() } ?: defLabel
                        val iconFile = remember(slot, config.bottomBarIconSlots, config.updatedAt) {
                            ThemeConfigStore.bottomBarIconFile(context, slot).takeIf { it.isFile }
                        }
                        val pillColor = when {
                            !selected || config.navIndicatorAlphaPercent <= 0 -> Color.Transparent
                            config.navIndicatorColor != 0 -> Color(config.navIndicatorColor).copy(
                                alpha = config.navIndicatorAlphaPercent / 100f
                            )
                            else -> primaryTint.copy(alpha = (0.22f * config.navIndicatorAlphaPercent / 100f))
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(pillColor)
                                .clickable { previewTab = slot }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            if (iconFile != null) {
                                AsyncImage(
                                    model = iconFile,
                                    contentDescription = customLabel,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size((18f * config.bottomBarIconScale).coerceIn(12f, 24f).dp),
                                )
                            } else if (isCoui) {
                                val couiRes = when (slot) {
                                    "home" -> if (selected) R.drawable.manager_coui_home else R.drawable.manager_coui_home_outline
                                    "superuser" -> if (selected) R.drawable.manager_coui_superuser else R.drawable.manager_coui_superuser_outline
                                    "modules" -> if (selected) R.drawable.manager_coui_module else R.drawable.manager_coui_module_outline
                                    else -> if (selected) R.drawable.manager_coui_settings else R.drawable.manager_coui_settings_outline
                                }
                                Icon(
                                    painter = painterResource(couiRes),
                                    contentDescription = customLabel,
                                    tint = if (selected) primaryTint else secTextColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    fallbackIcon,
                                    contentDescription = customLabel,
                                    tint = if (selected) primaryTint else secTextColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                customLabel,
                                color = if (selected) primaryTint else secTextColor,
                                fontSize = 9.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
