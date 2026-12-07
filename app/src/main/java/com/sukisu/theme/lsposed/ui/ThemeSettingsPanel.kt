package com.sukisu.theme.lsposed.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.ColorFormatUtil
import com.sukisu.theme.lsposed.bridge.ThemeConfigStore
import coil.compose.AsyncImage
import com.sukisu.theme.lsposed.data.BiliPaiSkinRepository
import com.sukisu.theme.lsposed.data.BiliSkinEntry
import com.sukisu.theme.lsposed.data.ExtractedBottomIcon
import com.sukisu.theme.lsposed.data.ExtractedSkinAssets
import com.sukisu.theme.lsposed.data.SavedIconPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@Composable
fun FullThemeSettingsTab(
    config: ActiveThemeConfig,
    onUpdateConfig: (ActiveThemeConfig) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sysCfg = LocalConfiguration.current
    val isTablet = sysCfg.smallestScreenWidthDp >= 600 || sysCfg.screenWidthDp >= 840
    val isSystemDark = (sysCfg.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    var showThemeWallpapersDialog by remember { mutableStateOf(false) }
    var showBiliSkinDialog by remember { mutableStateOf(false) }
    var showSavedIconPacksDialog by remember { mutableStateOf(false) }
    var savedIconPacks by remember { mutableStateOf<List<SavedIconPack>>(emptyList()) }
    var extractedIconsTitle by remember { mutableStateOf("") }
    var extractedIcons by remember { mutableStateOf<List<ExtractedBottomIcon>>(emptyList()) }
    var pendingIconSlot by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(config.updatedAt) {
        savedIconPacks = BiliPaiSkinRepository.listSavedIconPacks(context)
    }

    val biliLocalZipPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val packName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "本地装扮包"
            val assets = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        BiliPaiSkinRepository.extractSkinAssetsFromZip(it)
                    }
                }.getOrNull()
            }
            if (assets == null || (assets.icons.isEmpty() && assets.topAtmosphereBytes == null && assets.bottomTrimBytes == null && assets.cardBackgroundBytes == null)) {
                Toast.makeText(context, "该装扮包内未找到可用资源", Toast.LENGTH_SHORT).show()
            } else {
                var hasTop = config.hasTopAtmosphere
                var hasBottom = config.hasBottomBarTrim
                var hasCardBg = config.hasCardBackground
                withContext(Dispatchers.IO) {
                    assets.topAtmosphereBytes?.let {
                        ThemeConfigStore.saveTopAtmosphereBytes(context, it)
                        hasTop = true
                    }
                    assets.bottomTrimBytes?.let {
                        ThemeConfigStore.saveBottomBarTrimBytes(context, it)
                        hasBottom = true
                    }
                    assets.cardBackgroundBytes?.let {
                        ThemeConfigStore.saveCardBackgroundBytes(context, it)
                        hasCardBg = true
                    }
                }
                if (hasTop != config.hasTopAtmosphere || hasBottom != config.hasBottomBarTrim || hasCardBg != config.hasCardBackground) {
                    onUpdateConfig(config.copy(hasTopAtmosphere = hasTop, hasBottomBarTrim = hasBottom, hasCardBackground = hasCardBg))
                }
                if (assets.icons.isNotEmpty() || assets.topAtmosphereBytes != null || assets.bottomTrimBytes != null) {
                    BiliPaiSkinRepository.saveIconPack(
                        context = context,
                        id = "local_${System.currentTimeMillis()}",
                        name = packName,
                        icons = assets.icons,
                        topAtmosphereBytes = assets.topAtmosphereBytes,
                        bottomTrimBytes = assets.bottomTrimBytes,
                        cardBackgroundBytes = assets.cardBackgroundBytes,
                    )
                    savedIconPacks = BiliPaiSkinRepository.listSavedIconPacks(context)
                }
                if (assets.icons.isNotEmpty()) {
                    extractedIconsTitle = packName
                    extractedIcons = assets.icons
                } else {
                    Toast.makeText(context, "已应用该装扮包的氛围图/装饰资源", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val bottomIconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val slot = pendingIconSlot ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图标")
                    ThemeConfigStore.saveBottomBarIconBytes(context, slot, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(bottomBarIconSlots = config.bottomBarIconSlots + slot))
                Toast.makeText(context, "已设置「$slot」底栏图标", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置底栏图标失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val queriedName = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null,
                        )?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull()
                    val displayName = (queriedName ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':'))
                        ?.trim()
                        ?: ""
                    val lower = displayName.lowercase(Locale.ROOT)
                    if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) {
                        error("仅支持 .ttf 或 .otf 后缀的字体文件")
                    }
                    val fontBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取字体文件")
                    if (fontBytes.isEmpty()) error("字体文件为空")
                    ThemeConfigStore.saveCustomFontBytes(context, fontBytes)
                    displayName
                }
            }
            result.onSuccess { name ->
                onUpdateConfig(config.copy(hasCustomFont = true, customFontName = name))
                Toast.makeText(context, "已设置自定义字体：$name，重启 KernelSU 生效", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "设置字体失败：${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    ThemeConfigStore.saveBackgroundBytes(context, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(hasBackground = true))
                Toast.makeText(context, "已设置自定义背景，请重启 KernelSU 生效", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置背景失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val topAtmoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    ThemeConfigStore.saveTopAtmosphereBytes(context, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(hasTopAtmosphere = true))
                Toast.makeText(context, "已设置顶部氛围图", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置顶部氛围图失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val bottomTrimPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    ThemeConfigStore.saveBottomBarTrimBytes(context, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(hasBottomBarTrim = true))
                Toast.makeText(context, "已设置底栏背景条", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置底栏背景条失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var pendingPageBgSlot by remember { mutableStateOf<String?>(null) }
    val pageBgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val slot = pendingPageBgSlot ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    ThemeConfigStore.savePageBackgroundBytes(context, slot, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(pageBackgroundSlots = config.pageBackgroundSlots + slot))
                Toast.makeText(context, "已设置「$slot」独立壁纸", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置独立壁纸失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val gratingMultiPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val savedCount = withContext(Dispatchers.IO) {
                val list = uris.take(12).mapNotNull { uri ->
                    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                }.filter { it.isNotEmpty() }
                if (list.isEmpty()) 0 else ThemeConfigStore.saveGratingImages(context, list)
            }
            if (savedCount > 0) {
                onUpdateConfig(config.copy(enableGratingWallpaper = true, gratingImageCount = savedCount))
                val step = (130f / savedCount).roundToInt()
                Toast.makeText(context, "已导入 $savedCount 张光栅壁纸（每 ${step}° 切换，130° 循环）", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "未读取到有效图片", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val gratingAltPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取图片")
                    ThemeConfigStore.saveGratingAltBytes(context, bytes)
                }.isSuccess
            }
            if (ok) {
                onUpdateConfig(config.copy(enableGratingWallpaper = true, hasGratingAltBackground = true))
                Toast.makeText(context, "已设置光栅切换副图", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "设置光栅副图失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val colorPresets = remember {
        listOf(
            0 to "动态",
            Color(0xFF4F6BFF).toArgb() to "海蓝",
            Color(0xFFE91E63).toArgb() to "樱粉",
            Color(0xFF9C27B0).toArgb() to "紫罗兰",
            Color(0xFF009688).toArgb() to "青翠",
            Color(0xFFFF9800).toArgb() to "琥珀",
            Color(0xFF3F51B5).toArgb() to "靛青",
        )
    }
    val colorModes = remember {
        listOf(
            0 to "跟随系统",
            1 to "浅色",
            2 to "深色",
            3 to "Monet 系统",
            4 to "Monet 浅色",
            5 to "Monet 深色",
            6 to "AMOLED 纯黑",
        )
    }
    val paletteStyles = remember { PaletteStyle.entries }

    var rgbInput by remember(config.keyColor) {
        mutableStateOf(ColorFormatUtil.formatRgb(config.keyColor))
    }
    var activeCategory by remember { mutableStateOf<String?>(null) }
    var showLivePreview by remember { mutableStateOf(true) }
    var settingsQuery by remember { mutableStateOf("") }

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
    }

    @OptIn(ExperimentalLayoutApi::class)
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(minSize = 360.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (activeCategory == null) {
            item(span = StaggeredGridItemSpan.FullLine) {
                LsposedStatusCard()
            }

            item(span = StaggeredGridItemSpan.FullLine) {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("开启主题美化", style = MaterialTheme.typography.titleMedium)
                                Text("为 KernelSU 注入壁纸、透明卡片与自定义外观", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = config.enabled,
                                onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
                            )
                        }
                        SwitchRow("接管宿主色彩与深浅色模式", config.overrideColorSettings) {
                            onUpdateConfig(config.copy(overrideColorSettings = it))
                        }
                    }
                }
            }

            item(span = StaggeredGridItemSpan.FullLine) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = settingsQuery,
                        onValueChange = { settingsQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (settingsQuery.isNotEmpty()) {
                                IconButton(onClick = { settingsQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空")
                                }
                            }
                        },
                        placeholder = { Text("搜索设置项，如：粒子、光栅、字重、COUI、胶囊、右滑") },
                    )
                    val q = settingsQuery.trim()
                    if (q.isNotEmpty()) {
                        val searchIndex = listOf(
                            Triple("深浅色 / Monet / 调色板 / 文字颜色", "colors", "色彩与文字"),
                            Triple("渲染模式 (Miuix / Material 3 / COUI)", "texts", "渲染模式与界面文案"),
                            Triple("主页标题 / 底栏文案 / 设备信息伪装", "texts", "渲染模式与界面文案"),
                            Triple("主壁纸 / 分页面独立壁纸 / 陀螺仪视差", "wallpaper", "壁纸与特效"),
                            Triple("光栅壁纸 (图库多图 130°)", "wallpaper", "壁纸与特效"),
                            Triple("全屏粒子特效 (樱花 / 雪花 / 速度 / 大小)", "wallpaper", "壁纸与特效"),
                            Triple("状态卡片背景 / 透明 / 模糊 / 卡片圆角", "wallpaper", "壁纸与特效"),
                            Triple("胶囊底栏 / 滑块指示器 / 顶部底部氛围图", "decor", "装扮与底栏"),
                            Triple("底栏图标包 / 在线装扮库 / 已下载装扮", "decor", "装扮与底栏"),
                            Triple("字体导入 / 字体粗细 (Font Weight) / 缩放", "system", "字体、交互与还原"),
                            Triple("设置页右滑进入 LSPosed / 分项还原", "system", "字体、交互与还原"),
                            Triple("关于作者 (GitHub / 酷安主页)", "about", "关于"),
                        ).filter { (title, _, catName) ->
                            title.contains(q, ignoreCase = true) || catName.contains(q, ignoreCase = true)
                        }
                        if (searchIndex.isEmpty()) {
                            Text("没有找到与「$q」相关的设置", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            searchIndex.forEach { (title, catId, catName) ->
                                ElevatedCard(
                                    onClick = {
                                        settingsQuery = ""
                                        activeCategory = catId
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        Text(catName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(span = StaggeredGridItemSpan.FullLine) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("效果预览", style = MaterialTheme.typography.titleSmall)
                        }
                        FilterChip(
                            selected = showLivePreview,
                            onClick = { showLivePreview = !showLivePreview },
                            label = { Text(if (showLivePreview) "收起" else "展开") },
                        )
                    }
                    if (showLivePreview) {
                        LiveThemePreviewCard(config = config)
                    }
                }
            }

            item {
                CategoryMenuCard(
                    title = "色彩与文字",
                    subtitle = "深浅色模式 · Monet 取色 · PaletteStyle · 全局/次要文字颜色",
                    icon = Icons.Rounded.Palette,
                    onClick = { activeCategory = "colors" },
                )
            }
            item {
                CategoryMenuCard(
                    title = "渲染模式与界面文案",
                    subtitle = "Miuix / Material 3 / COUI 专属渲染 · 文案与信息伪装",
                    icon = Icons.Rounded.Edit,
                    onClick = { activeCategory = "texts" },
                )
            }
            item {
                CategoryMenuCard(
                    title = "壁纸与视觉特效",
                    subtitle = "主壁纸 · 分页壁纸 (${config.pageBackgroundSlots.size}/4) · 视差 · 光栅 · 全屏粒子",
                    icon = Icons.Rounded.Image,
                    onClick = { activeCategory = "wallpaper" },
                )
            }
            item {
                CategoryMenuCard(
                    title = "底栏、胶囊与装扮",
                    subtitle = "在线装扮库 · 已下载 (${savedIconPacks.size}) · 底栏图标 · 氛围图 · 胶囊滑块",
                    icon = Icons.Rounded.CallToAction,
                    onClick = { activeCategory = "decor" },
                )
            }
            item {
                CategoryMenuCard(
                    title = "字体、交互与还原",
                    subtitle = "自定义字体与字重 · 平板适配 · 手势交互 · 分项还原",
                    icon = Icons.Rounded.Tune,
                    onClick = { activeCategory = "system" },
                )
            }
            item {
                CategoryMenuCard(
                    title = "关于作者与开源主页",
                    subtitle = "GitHub (bainiao0706) · 酷安个人主页 · 点击直达",
                    icon = Icons.Rounded.Description,
                    onClick = { activeCategory = "about" },
                )
            }
        } else {
            val catTitle = when (activeCategory) {
                "colors" -> "色彩与文字"
                "texts" -> "渲染模式与界面文案"
                "wallpaper" -> "壁纸、分页面壁纸、视差与光栅"
                "decor" -> "在线装扮、底栏图标与胶囊滑块"
                "about" -> "关于作者与开源主页"
                else -> "字体、平板、交互与分项还原"
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = { activeCategory = null }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("返回分类")
                        }
                        Text(catTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                        if (activeCategory != "about") {
                            FilterChip(
                                selected = showLivePreview,
                                onClick = { showLivePreview = !showLivePreview },
                                label = { Text("实时预览") },
                            )
                        }
                    }
                    if (showLivePreview && activeCategory != "about") {
                        LiveThemePreviewCard(config = config)
                    }
                }
            }
        }

        // 1. Colors & Palette
        if (activeCategory == "colors") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "色彩与调色板", icon = Icons.Rounded.Palette) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    colorModes.forEach { (mode, label) ->
                        FilterChip(
                            selected = config.themeMode == mode,
                            onClick = { onUpdateConfig(config.copy(themeMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                SwitchRow("Miuix Monet 动态取色", config.miuixMonet) {
                    onUpdateConfig(config.copy(miuixMonet = it))
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    colorPresets.forEach { (argb, label) ->
                        val selected = config.keyColor == argb
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onUpdateConfig(config.copy(keyColor = argb)) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (argb == 0) MaterialTheme.colorScheme.primary else Color(argb))
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val previewKey = ColorFormatUtil.parseFlexibleColor(rgbInput) ?: config.keyColor
                    if (previewKey != 0) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(previewKey))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                    OutlinedTextField(
                        value = rgbInput,
                        onValueChange = { rgbInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("自定义 RGB 色号 (如 255, 107, 129)") },
                    )
                    Button(onClick = {
                        val cleaned = rgbInput.trim()
                        if (cleaned.isEmpty()) {
                            onUpdateConfig(config.copy(keyColor = 0))
                        } else {
                            val parsed = ColorFormatUtil.parseFlexibleColor(cleaned)
                            if (parsed != null) {
                                rgbInput = ColorFormatUtil.formatRgb(parsed)
                                onUpdateConfig(config.copy(keyColor = parsed))
                            } else {
                                Toast.makeText(context, "RGB 格式无效，例如 255, 107, 129", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Text("应用")
                    }
                }
                Text("调色板风格 (PaletteStyle)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    paletteStyles.forEach { style ->
                        FilterChip(
                            selected = config.colorStyle == style.name,
                            onClick = { onUpdateConfig(config.copy(colorStyle = style.name)) },
                            label = { Text(style.name) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ColorSpec.SpecVersion.SPEC_2025.name to "Spec 2025",
                        ColorSpec.SpecVersion.SPEC_2021.name to "Spec 2021",
                    ).forEach { (spec, label) ->
                        FilterChip(
                            selected = config.colorSpec == spec,
                            onClick = { onUpdateConfig(config.copy(colorSpec = spec)) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }
        }

        // 1b. UI Mode & Custom Texts
        if (activeCategory == "texts") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "渲染模式与自定义文案", icon = Icons.Rounded.Edit) {
                Text("界面渲染模式 (UI Mode)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        null to "跟随宿主",
                        "miuix" to "Miuix",
                        "material" to "Material 3",
                        "coui" to "COUI (ColorOS 17)",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = config.uiMode == mode,
                            onClick = { onUpdateConfig(config.copy(uiMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                if (false) {
                    Text(text = "")
                }
                SwitchRow("启用主题自定义文案 (标题/底栏)", config.enableCustomTexts) {
                    onUpdateConfig(config.copy(enableCustomTexts = it))
                }
                SwitchRow("隐藏状态卡片工作状态文字", config.hideHomeCardStatusText) {
                    onUpdateConfig(config.copy(hideHomeCardStatusText = it))
                }
                SwitchRow("隐藏状态卡片右侧对勾图标", config.hideHomeCardDecoration) {
                    onUpdateConfig(config.copy(hideHomeCardDecoration = it))
                }
                if (config.enableCustomTexts) {
                    OutlinedTextField(
                        value = config.customHomeTitle,
                        onValueChange = { onUpdateConfig(config.copy(customHomeTitle = it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("主页标题 (如 Artifact / SukiSU)") },
                    )
                    OutlinedTextField(
                        value = config.customTexts["home.status_working"].orEmpty(),
                        onValueChange = { v ->
                            val next = config.customTexts.toMutableMap().apply {
                                if (v.isEmpty()) remove("home.status_working") else put("home.status_working", v)
                            }
                            onUpdateConfig(config.copy(customTexts = next))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("状态卡片工作状态文字 (如 工作中 / 已激活)") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.customTexts["page.home"].orEmpty(),
                            onValueChange = { v ->
                                val next = config.customTexts.toMutableMap().apply {
                                    if (v.isEmpty()) remove("page.home") else put("page.home", v)
                                }
                                onUpdateConfig(config.copy(customTexts = next))
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("首页") },
                        )
                        OutlinedTextField(
                            value = config.customTexts["page.superuser"].orEmpty(),
                            onValueChange = { v ->
                                val next = config.customTexts.toMutableMap().apply {
                                    if (v.isEmpty()) remove("page.superuser") else put("page.superuser", v)
                                }
                                onUpdateConfig(config.copy(customTexts = next))
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("授权") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.customTexts["page.modules"].orEmpty(),
                            onValueChange = { v ->
                                val next = config.customTexts.toMutableMap().apply {
                                    if (v.isEmpty()) remove("page.modules") else put("page.modules", v)
                                }
                                onUpdateConfig(config.copy(customTexts = next))
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("模块") },
                        )
                        OutlinedTextField(
                            value = config.customTexts["page.settings"].orEmpty(),
                            onValueChange = { v ->
                                val next = config.customTexts.toMutableMap().apply {
                                    if (v.isEmpty()) remove("page.settings") else put("page.settings", v)
                                }
                                onUpdateConfig(config.copy(customTexts = next))
                            },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("设置") },
                        )
                    }
                    Text(
                        text = "主页信息展示自定义 (仅界面视觉显示，不改动系统真实属性)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.customManagerVersion,
                            onValueChange = { onUpdateConfig(config.copy(customManagerVersion = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("管理器版本 (如 v9.9.9)") },
                        )
                        OutlinedTextField(
                            value = config.customKernelVersion,
                            onValueChange = { onUpdateConfig(config.copy(customKernelVersion = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("内核版本 (如 7.12.0)") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.customDeviceModel,
                            onValueChange = { onUpdateConfig(config.copy(customDeviceModel = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("设备型号 (如 Pixel 10)") },
                        )
                        OutlinedTextField(
                            value = config.customFingerprint,
                            onValueChange = { onUpdateConfig(config.copy(customFingerprint = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("系统指纹") },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.customSelinuxStatus,
                            onValueChange = { onUpdateConfig(config.copy(customSelinuxStatus = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("SELinux 状态") },
                        )
                        OutlinedTextField(
                            value = config.customSeccompStatus,
                            onValueChange = { onUpdateConfig(config.copy(customSeccompStatus = it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Seccomp 状态") },
                        )
                    }
                }
            }
        }
        if (config.uiMode != null) {
            item(span = StaggeredGridItemSpan.FullLine) {
                val (uiTitle, uiSubtitle) = when (config.uiMode) {
                    "miuix" -> "Miuix 渲染设置" to "仅在 Miuix 模式下生效"
                    "material" -> "Material 3 渲染设置" to "仅在 Material 3 模式下生效"
                    else -> "COUI 渲染设置" to "仅在 COUI 模式下生效"
                }
                SettingsCard(title = uiTitle, icon = Icons.Rounded.Tune) {
                    Text(
                        text = uiSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    when (config.uiMode) {
                        "miuix" -> {
                            Text("Miuix 主题模式", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    0 to "跟随系统",
                                    1 to "浅色",
                                    2 to "深色",
                                    3 to "Monet 系统",
                                    4 to "Monet 浅色",
                                    5 to "Monet 深色",
                                ).forEach { (m, label) ->
                                    FilterChip(
                                        selected = config.themeMode == m,
                                        onClick = { onUpdateConfig(config.copy(themeMode = m)) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            SwitchRow("Miuix Monet 动态取色", config.miuixMonet) {
                                onUpdateConfig(config.copy(miuixMonet = it))
                            }
                            if (config.miuixMonet) {
                                Text("Miuix 关键色 (KeyColor)", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        0 to "动态",
                                        0xFF3482FF.toInt() to "海蓝",
                                        0xFFFF6B81.toInt() to "樱粉",
                                        0xFF8B5CF6.toInt() to "紫罗兰",
                                        0xFF10B981.toInt() to "青翠",
                                        0xFFF59E0B.toInt() to "琥珀",
                                    ).forEach { (argb, label) ->
                                        FilterChip(
                                            selected = config.keyColor == argb,
                                            onClick = { onUpdateConfig(config.copy(keyColor = argb)) },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                            }
                            SwitchRow("实时模糊 (Blur，作用于 Miuix 顶栏/底栏)", config.enableBlur ?: false) {
                                onUpdateConfig(config.copy(enableBlur = it))
                            }
                            SwitchRow("悬浮底栏 (Floating BottomBar)", config.enableFloatingBottomBar ?: false) {
                                onUpdateConfig(config.copy(enableFloatingBottomBar = it))
                            }
                            SwitchRow("悬浮底栏液态模糊", config.enableFloatingBottomBarBlur ?: false) {
                                onUpdateConfig(config.copy(enableFloatingBottomBarBlur = it))
                            }
                            SwitchRow("平板侧边栏默认展开", config.navigationRailExpanded ?: false) {
                                onUpdateConfig(config.copy(navigationRailExpanded = it))
                            }
                        }

                        "material" -> {
                            Text("Material 3 色彩模式", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    0 to "跟随系统",
                                    1 to "浅色",
                                    2 to "深色",
                                    6 to "AMOLED 纯黑",
                                ).forEach { (m, label) ->
                                    FilterChip(
                                        selected = config.themeMode == m,
                                        onClick = { onUpdateConfig(config.copy(themeMode = m)) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            Text("Material 3 关键色 (KeyColor)", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    0 to "动态取色",
                                    0xFF3482FF.toInt() to "海蓝",
                                    0xFFFF6B81.toInt() to "樱粉",
                                    0xFF8B5CF6.toInt() to "紫罗兰",
                                    0xFF10B981.toInt() to "青翠",
                                    0xFFF59E0B.toInt() to "琥珀",
                                ).forEach { (argb, label) ->
                                    FilterChip(
                                        selected = config.keyColor == argb,
                                        onClick = { onUpdateConfig(config.copy(keyColor = argb)) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            val m3CornerText = if (config.customCardCornerDp < 0f) "默认" else "${config.customCardCornerDp.roundToInt()} dp"
                            SliderRow(
                                "Material 3 卡片圆角 (R 角)",
                                m3CornerText,
                                if (config.customCardCornerDp < 0f) 16f else config.customCardCornerDp,
                                0f..32f,
                            ) {
                                onUpdateConfig(config.copy(customCardCornerDp = it.roundToInt().toFloat()))
                            }
                        }

                        else -> { // "coui"
                            Text("COUI 色彩模式", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    0 to "跟随系统",
                                    1 to "浅色",
                                    2 to "深色",
                                    6 to "AMOLED 纯黑",
                                ).forEach { (m, label) ->
                                    FilterChip(
                                        selected = config.themeMode == m,
                                        onClick = { onUpdateConfig(config.copy(themeMode = m)) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            Text("COUI 独立关键色 (couiKeyColor)", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    null to "原生凝光蓝",
                                    0 to "系统动态色",
                                    0xFF0A59F7.toInt() to "ColorOS 蓝",
                                    0xFFFF6B81.toInt() to "樱粉",
                                    0xFF8B5CF6.toInt() to "紫罗兰",
                                    0xFF10B981.toInt() to "青翠",
                                    0xFFF59E0B.toInt() to "琥珀",
                                ).forEach { (argb, label) ->
                                    FilterChip(
                                        selected = config.couiKeyColor == argb,
                                        onClick = { onUpdateConfig(config.copy(couiKeyColor = argb)) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            val couiCornerText = if (config.customCardCornerDp < 0f) "CouiShape 18dp" else "${config.customCardCornerDp.roundToInt()} dp"
                            SliderRow(
                                "COUI 卡片圆角 (R 角)",
                                couiCornerText,
                                if (config.customCardCornerDp < 0f) 18f else config.customCardCornerDp,
                                0f..32f,
                            ) {
                                onUpdateConfig(config.copy(customCardCornerDp = it.roundToInt().toFloat()))
                            }
                        }
                    }

                    // Common ItosEO/KernelSU ColorPalette & UX parameters exposed cleanly inside each UI mode
                    Text("调色板风格 (PaletteStyle)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("TonalSpot", "Neutral", "Vibrant", "Expressive", "Rainbow", "FruitSalad", "Monochrome", "Fidelity", "Content").forEach { style ->
                            FilterChip(
                                selected = config.colorStyle == style,
                                onClick = { onUpdateConfig(config.copy(colorStyle = style)) },
                                label = { Text(style) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SPEC_2025" to "Spec 2025", "SPEC_2021" to "Spec 2021").forEach { (spec, label) ->
                            FilterChip(
                                selected = config.colorSpec == spec,
                                onClick = { onUpdateConfig(config.copy(colorSpec = spec)) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }
        }

        // 2. Background & Image Effects
        if (activeCategory == "wallpaper") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "背景与图像效果", icon = Icons.Rounded.Image) {
                SwitchRow("跟随设备动态壁纸 (Wallpaper Engine / 系统壁纸)", config.useDeviceWallpaper) {
                    onUpdateConfig(config.copy(useDeviceWallpaper = it))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { bgPicker.launch(arrayOf("image/*")) }) {
                        Text(if (config.hasBackground) "更换静态壁纸" else "选择静态壁纸")
                    }
                    if (config.hasBackground) {
                        OutlinedButton(onClick = {
                            ThemeConfigStore.clearBackground(context)
                            onUpdateConfig(config.copy(hasBackground = false))
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("清除")
                        }
                    }
                }
                val hasAnyBundledWallpaper = remember(config.appliedThemeId, config.updatedAt) {
                    ThemeConfigStore.lightBackgroundFile(context).isFile ||
                        ThemeConfigStore.darkBackgroundFile(context).isFile ||
                        ThemeConfigStore.defaultBackgroundFile(context).isFile ||
                        ThemeConfigStore.cardBackgroundFile(context).isFile
                }
                if (config.hasLightBackground || config.hasDarkBackground || hasAnyBundledWallpaper) {
                    Text("主题深浅色壁纸切换", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val variants = buildList {
                            add(0 to "跟随深浅色")
                            if (config.hasLightBackground || ThemeConfigStore.lightBackgroundFile(context).isFile) {
                                add(1 to "浅色壁纸")
                            }
                            if (config.hasDarkBackground || ThemeConfigStore.darkBackgroundFile(context).isFile) {
                                add(2 to "深色壁纸")
                            }
                        }
                        variants.forEach { (mode, label) ->
                            FilterChip(
                                selected = config.wallpaperVariantMode == mode,
                                onClick = {
                                    scope.launch {
                                        val applied = withContext(Dispatchers.IO) {
                                            ThemeConfigStore.applyWallpaperVariant(context, mode, isSystemDark)
                                        }
                                        onUpdateConfig(
                                            config.copy(
                                                wallpaperVariantMode = mode,
                                                hasBackground = applied || config.hasBackground,
                                            )
                                        )
                                    }
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    OutlinedButton(onClick = { showThemeWallpapersDialog = true }) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("读取主题内包含的壁纸")
                    }
                }
                if (config.hasCardBackground) {
                    Text(
                        text = "已解析主题状态卡片背景图 (card_background)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    SliderRow(
                        "状态卡片背景图不透明度",
                        "${config.statusCardBgAlphaPercent}%",
                        config.statusCardBgAlphaPercent.toFloat(),
                        0f..100f,
                    ) {
                        onUpdateConfig(config.copy(statusCardBgAlphaPercent = it.roundToInt()))
                    }
                    SliderRow(
                        "状态卡片背景图模糊度",
                        "${config.statusCardBgBlurPercent}%",
                        config.statusCardBgBlurPercent.toFloat(),
                        0f..100f,
                    ) {
                        onUpdateConfig(config.copy(statusCardBgBlurPercent = it.roundToInt()))
                    }
                    OutlinedButton(onClick = {
                        ThemeConfigStore.clearCardBackground(context)
                        onUpdateConfig(config.copy(hasCardBackground = false))
                    }) {
                        Text("清除状态卡片背景图")
                    }
                }
                Text("全屏粒子特效", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "关闭",
                        1 to "樱花飘落",
                        2 to "雪花飘落",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = config.statusCardParticleMode == mode,
                            onClick = { onUpdateConfig(config.copy(statusCardParticleMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                if (config.statusCardParticleMode > 0) {
                    SliderRow(
                        "粒子数量",
                        "${config.statusCardParticleDensity}%",
                        config.statusCardParticleDensity.toFloat(),
                        10f..100f,
                    ) {
                        onUpdateConfig(config.copy(statusCardParticleDensity = it.roundToInt()))
                    }
                    SliderRow(
                        "飘落速度",
                        "${config.statusCardParticleSpeed}%",
                        config.statusCardParticleSpeed.toFloat(),
                        25f..250f,
                    ) {
                        onUpdateConfig(config.copy(statusCardParticleSpeed = it.roundToInt()))
                    }
                    SliderRow(
                        "粒子大小",
                        "${config.statusCardParticleSize}%",
                        config.statusCardParticleSize.toFloat(),
                        50f..200f,
                    ) {
                        onUpdateConfig(config.copy(statusCardParticleSize = it.roundToInt()))
                    }
                }
                Text("状态栏图标颜色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "自动", 1 to "深色图标", 2 to "浅色图标").forEach { (mode, label) ->
                        FilterChip(
                            selected = config.statusBarIconMode == mode,
                            onClick = { onUpdateConfig(config.copy(statusBarIconMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                Text("壁纸裁剪方式", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "铺满裁剪", 1 to "顶部对齐", 2 to "完整居中").forEach { (mode, label) ->
                        FilterChip(
                            selected = config.wallpaperScaleMode == mode,
                            onClick = { onUpdateConfig(config.copy(wallpaperScaleMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                Text("分页面独立壁纸 (未设置则使用主壁纸)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("home" to "主页", "superuser" to "授权", "modules" to "模块", "settings" to "设置").forEach { (slot, label) ->
                        val hasPageBg = slot in config.pageBackgroundSlots || ThemeConfigStore.pageBackgroundFile(context, slot).isFile
                        OutlinedButton(onClick = {
                            pendingPageBgSlot = slot
                            pageBgPicker.launch(arrayOf("image/*"))
                        }) {
                            Text(if (hasPageBg) "$label ✓" else label)
                        }
                    }
                }
                if (config.pageBackgroundSlots.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearPageBackground(context, it)
                        }
                        onUpdateConfig(config.copy(pageBackgroundSlots = emptySet()))
                    }) {
                        Text("清除全部独立页面壁纸")
                    }
                }
                SwitchRow("壁纸视差滚动效果 (随页面左右滑动)", config.enableWallpaperParallax) {
                    onUpdateConfig(config.copy(enableWallpaperParallax = it))
                }
                if (config.enableWallpaperParallax) {
                    SliderRow(
                        "视差移动幅度",
                        "${config.wallpaperParallaxStrength}%",
                        config.wallpaperParallaxStrength.toFloat(),
                        10f..100f,
                    ) {
                        onUpdateConfig(config.copy(wallpaperParallaxStrength = it.roundToInt()))
                    }
                }
                SwitchRow("启用光栅壁纸 (条纹光栅 / 倾斜3D切换)", config.enableGratingWallpaper) {
                    onUpdateConfig(config.copy(enableGratingWallpaper = it))
                }
                if (config.enableGratingWallpaper) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { gratingMultiPicker.launch(arrayOf("image/*")) }) {
                            Text(if (config.gratingImageCount > 0) "重选图库光栅壁纸 (${config.gratingImageCount}张)" else "从图库多选光栅壁纸")
                        }
                        if (config.gratingImageCount > 0) {
                            OutlinedButton(onClick = {
                                ThemeConfigStore.clearGratingImages(context)
                                onUpdateConfig(config.copy(gratingImageCount = 0))
                            }) {
                                Text("清除光栅图库")
                            }
                        }
                    }
                    if (config.gratingImageCount > 0) {
                        val stepDeg = String.format(Locale.US, "%.1f", 130f / config.gratingImageCount)
                        Text(
                            text = "已选 ${config.gratingImageCount} 张壁纸 · 总跨度 130° · 每倾斜 $stepDeg° 切换一张并循环",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (i in 0 until config.gratingImageCount) {
                                val f = ThemeConfigStore.gratingImageFile(context, i)
                                if (f.isFile) {
                                    AsyncImage(
                                        model = f,
                                        contentDescription = "光栅壁纸 $i",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                    )
                                }
                            }
                        }
                    }
                    SliderRow(
                        "光栅条纹宽度",
                        String.format(Locale.US, "%.1f dp", config.gratingStripeWidthDp),
                        config.gratingStripeWidthDp,
                        2f..16f,
                    ) {
                        onUpdateConfig(config.copy(gratingStripeWidthDp = it))
                    }
                    SliderRow(
                        "光栅条纹浓度",
                        "${config.gratingAlphaPercent}%",
                        config.gratingAlphaPercent.toFloat(),
                        0f..90f,
                    ) {
                        onUpdateConfig(config.copy(gratingAlphaPercent = it.roundToInt()))
                    }
                    Text("光栅倾斜角度", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0f to "竖向 0°", 15f to "右斜 15°", -15f to "左斜 -15°", 90f to "横向 90°").forEach { (deg, label) ->
                            FilterChip(
                                selected = kotlin.math.abs(config.gratingAngleDeg - deg) < 1f,
                                onClick = { onUpdateConfig(config.copy(gratingAngleDeg = deg)) },
                                label = { Text(label) },
                            )
                        }
                    }
                    SwitchRow("陀螺仪倾斜 3D 视差切换", config.gratingTiltParallax) {
                        onUpdateConfig(config.copy(gratingTiltParallax = it))
                    }
                }
                Text("卡片样式预设", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "transparent" to "透明",
                        "translucent" to "半透明",
                        "frosted" to "毛玻璃",
                        "blur" to "模糊",
                        "custom" to "自定义",
                    ).forEach { (preset, label) ->
                        FilterChip(
                            selected = config.cardStylePreset == preset,
                            onClick = {
                                val updated = when (preset) {
                                    "transparent" -> config.copy(
                                        cardStylePreset = preset,
                                        cardBackgroundAlphaPercent = 0,
                                        customBackgroundBlurPercent = 0,
                                    )
                                    "translucent" -> config.copy(
                                        cardStylePreset = preset,
                                        cardBackgroundAlphaPercent = 42,
                                        customBackgroundBlurPercent = 12,
                                    )
                                    "frosted" -> config.copy(
                                        cardStylePreset = preset,
                                        cardBackgroundAlphaPercent = 35,
                                        customBackgroundBlurPercent = 48,
                                    )
                                    "blur" -> config.copy(
                                        cardStylePreset = preset,
                                        cardBackgroundAlphaPercent = 25,
                                        customBackgroundBlurPercent = 78,
                                    )
                                    else -> config.copy(cardStylePreset = "custom")
                                }
                                onUpdateConfig(updated)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                SliderRow("卡片不透明度", "${config.cardBackgroundAlphaPercent}%", config.cardBackgroundAlphaPercent.toFloat(), 0f..100f) {
                    onUpdateConfig(config.copy(cardStylePreset = "custom", cardBackgroundAlphaPercent = it.roundToInt()))
                }
                SliderRow("背景模糊强度", "${config.customBackgroundBlurPercent}%", config.customBackgroundBlurPercent.toFloat(), 0f..100f) {
                    onUpdateConfig(config.copy(cardStylePreset = "custom", customBackgroundBlurPercent = it.roundToInt()))
                }
                SliderRow("背景遮罩明暗", "${config.customBackgroundScrimPercent}%", config.customBackgroundScrimPercent.toFloat(), -80f..80f) {
                    onUpdateConfig(config.copy(customBackgroundScrimPercent = it.roundToInt()))
                }
                SliderRow("饱和度", "${config.bgSaturation.roundToInt()}%", config.bgSaturation, 20f..200f) {
                    onUpdateConfig(config.copy(bgSaturation = it))
                }
                SliderRow("对比度", "${config.bgContrast.roundToInt()}%", config.bgContrast, 20f..200f) {
                    onUpdateConfig(config.copy(bgContrast = it))
                }
                SliderRow("亮度偏移", "${config.bgBrightness.roundToInt()}%", config.bgBrightness, -100f..100f) {
                    onUpdateConfig(config.copy(bgBrightness = it))
                }
            }
        }
        }

        // 3. Tablet / Phone Adaptive
        if (activeCategory == "system") {
        item {
            SettingsCard(title = "平板 / 手机自适应", icon = Icons.Rounded.Devices) {
                val formLabel = if (isTablet) "平板 / 大屏设备 (sw${sysCfg.smallestScreenWidthDp}dp)" else "手机设备 (${sysCfg.screenWidthDp}dp)"
                Text(
                    text = "当前识别设备：$formLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
                SwitchRow("启用平板/手机自适应主题", config.deviceAdaptiveEnabled) {
                    onUpdateConfig(config.copy(deviceAdaptiveEnabled = it))
                }
                SliderRow(
                    "平板页面缩放",
                    String.format(Locale.US, "%.2fx", config.tabletPageScale),
                    config.tabletPageScale,
                    0.75f..1.25f,
                ) {
                    onUpdateConfig(config.copy(tabletPageScale = it))
                }
            }
        }
        }

        // 4. Bottom Bar & Chrome
        if (activeCategory == "decor") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "底栏与导航", icon = Icons.Rounded.CallToAction) {
                SwitchRow("导航角标提示", config.enableNavigationBadge ?: true) {
                    onUpdateConfig(config.copy(enableNavigationBadge = it))
                }
                SwitchRow("设置页向左滑动进入 LSPosed", config.enableLsposedQuickEntry) {
                    onUpdateConfig(config.copy(enableLsposedQuickEntry = it))
                }
                Text("自定义底栏图标 (支持 PNG / 图片)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "home" to "主页",
                        "superuser" to "授权",
                        "modules" to "模块",
                        "settings" to "设置",
                    ).forEach { (slot, label) ->
                        val hasIcon = slot in config.bottomBarIconSlots || ThemeConfigStore.bottomBarIconFile(context, slot).isFile
                        OutlinedButton(
                            onClick = {
                                pendingIconSlot = slot
                                bottomIconPicker.launch(arrayOf("image/*"))
                            },
                        ) {
                            Text(if (hasIcon) "$label ✓" else label)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showBiliSkinDialog = true },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("在线装扮库", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            biliLocalZipPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("本地装扮包", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            savedIconPacks = BiliPaiSkinRepository.listSavedIconPacks(context)
                            showSavedIconPacksDialog = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("已下载的装扮包管理 (${savedIconPacks.size})")
                }
                Text("顶部氛围图与底栏背景条 (可随在线装扮自动提取)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { topAtmoPicker.launch(arrayOf("image/*")) }) {
                        Text(if (config.hasTopAtmosphere) "更换顶部氛围图" else "选择顶部氛围图")
                    }
                    if (config.hasTopAtmosphere) {
                        OutlinedButton(onClick = {
                            ThemeConfigStore.clearTopAtmosphere(context)
                            onUpdateConfig(config.copy(hasTopAtmosphere = false))
                        }) {
                            Text("清除")
                        }
                    }
                }
                if (config.hasTopAtmosphere) {
                    SliderRow("顶部氛围图透明度", "${config.topAtmosphereAlphaPercent}%", config.topAtmosphereAlphaPercent.toFloat(), 0f..100f) {
                        onUpdateConfig(config.copy(topAtmosphereAlphaPercent = it.roundToInt()))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { bottomTrimPicker.launch(arrayOf("image/*")) }) {
                        Text(if (config.hasBottomBarTrim) "更换底栏背景条" else "选择底栏背景条")
                    }
                    if (config.hasBottomBarTrim) {
                        OutlinedButton(onClick = {
                            ThemeConfigStore.clearBottomBarTrim(context)
                            onUpdateConfig(config.copy(hasBottomBarTrim = false))
                        }) {
                            Text("清除")
                        }
                    }
                }
                if (config.hasBottomBarTrim) {
                    SliderRow("底栏背景条透明度", "${config.bottomBarTrimAlphaPercent}%", config.bottomBarTrimAlphaPercent.toFloat(), 0f..100f) {
                        onUpdateConfig(config.copy(bottomBarTrimAlphaPercent = it.roundToInt()))
                    }
                }
                if (config.bottomBarIconSlots.isNotEmpty()) {
                    SliderRow(
                        "底栏图标大小缩放",
                        String.format(Locale.US, "%.2fx", config.bottomBarIconScale),
                        config.bottomBarIconScale,
                        0.50f..1.25f,
                    ) {
                        onUpdateConfig(config.copy(bottomBarIconScale = it))
                    }
                    OutlinedButton(onClick = {
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearBottomBarIcon(context, it)
                        }
                        onUpdateConfig(config.copy(bottomBarIconSlots = emptySet()))
                    }) {
                        Text("清除全部自定义底栏图标")
                    }
                }
                Text("导航栏指示器 (胶囊滑块) 颜色与透明度", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val navPresets = listOf(
                        0 to "跟随主题",
                        Color(0xFF4F6BFF).toArgb() to "海蓝",
                        Color(0xFFE91E63).toArgb() to "樱粉",
                        Color(0xFF9C27B0).toArgb() to "紫罗兰",
                        Color(0xFF009688).toArgb() to "青翠",
                        Color.White.toArgb() to "纯白",
                    )
                    navPresets.forEach { (argb, label) ->
                        FilterChip(
                            selected = config.navIndicatorColor == argb,
                            onClick = { onUpdateConfig(config.copy(navIndicatorColor = argb)) },
                            label = { Text(label) },
                        )
                    }
                }
                SliderRow(
                    "胶囊滑块不透明度 (0% 隐藏)",
                    "${config.navIndicatorAlphaPercent}%",
                    config.navIndicatorAlphaPercent.toFloat(),
                    0f..100f,
                ) {
                    onUpdateConfig(config.copy(navIndicatorAlphaPercent = it.roundToInt()))
                }
            }
        }
        }

        // 5. Interaction & Gestures
        if (activeCategory == "system") {
        item {
            SettingsCard(title = "交互与手势", icon = Icons.Rounded.Swipe) {
                SwitchRow("预测性返回动画", config.enablePredictiveBack ?: false) {
                    onUpdateConfig(config.copy(enablePredictiveBack = it))
                }
                SwitchRow("页面侧滑返回", config.enableSwipeDismiss ?: true) {
                    onUpdateConfig(config.copy(enableSwipeDismiss = it))
                }
                Text("主页左右滑动拦截模式", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "不拦截", 1 to "交叉轴", 2 to "全拦截").forEach { (mode, label) ->
                        FilterChip(
                            selected = (config.pagerInterceptionMode ?: 1) == mode,
                            onClick = { onUpdateConfig(config.copy(pagerInterceptionMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                val currentScale = config.pageScale ?: 1.0f
                SliderRow("手机页面缩放", String.format(Locale.US, "%.2fx", currentScale), currentScale, 0.75f..1.25f) {
                    onUpdateConfig(config.copy(pageScale = it))
                }
            }
        }

        // 5b. Font Color, Size & Custom Font
        item {
            SettingsCard(title = "字体与排版", icon = Icons.Rounded.FontDownload) {
                SliderRow(
                    "字体大小缩放",
                    String.format(Locale.US, "%.2fx", config.customFontScale),
                    config.customFontScale,
                    0.75f..1.50f,
                ) {
                    onUpdateConfig(config.copy(customFontScale = it))
                }
                if (kotlin.math.abs(config.customFontScale - 1.0f) > 0.01f) {
                    OutlinedButton(onClick = { onUpdateConfig(config.copy(customFontScale = 1.0f)) }) {
                        Text("重置字体大小为 1.00x")
                    }
                }

                Text("字体粗细 (Font Weight)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "默认",
                        300 to "细体 300",
                        400 to "常规 400",
                        500 to "中等 500",
                        600 to "半粗 600",
                        700 to "粗体 700",
                        800 to "特粗 800",
                    ).forEach { (w, label) ->
                        FilterChip(
                            selected = config.customFontWeight == w,
                            onClick = { onUpdateConfig(config.copy(customFontWeight = w)) },
                            label = { Text(label) },
                        )
                    }
                }
                if (config.customFontWeight > 0) {
                    SliderRow(
                        "自定义字重",
                        "${config.customFontWeight}",
                        config.customFontWeight.toFloat(),
                        200f..900f,
                    ) {
                        onUpdateConfig(config.copy(customFontWeight = (it.roundToInt() / 50) * 50))
                    }
                }

                Text("主文字颜色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "跟随主题",
                        0xFFFFFFFF.toInt() to "纯白",
                        0xFF111111.toInt() to "纯黑",
                        0xFFEAEAEA.toInt() to "柔和白",
                        0xFF2B2B2B.toInt() to "深灰",
                    ).forEach { (argb, label) ->
                        FilterChip(
                            selected = config.customTextColor == argb,
                            onClick = { onUpdateConfig(config.copy(customTextColor = argb)) },
                            label = { Text(label) },
                        )
                    }
                }
                var textRgbInput by remember(config.customTextColor) {
                    mutableStateOf(ColorFormatUtil.formatRgb(config.customTextColor))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val previewTxt = ColorFormatUtil.parseFlexibleColor(textRgbInput) ?: config.customTextColor
                    if (previewTxt != 0) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(previewTxt))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                    OutlinedTextField(
                        value = textRgbInput,
                        onValueChange = { textRgbInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("自定义主文字 RGB (如 255, 255, 255)") },
                    )
                    Button(onClick = {
                        val cleaned = textRgbInput.trim()
                        if (cleaned.isEmpty()) {
                            onUpdateConfig(config.copy(customTextColor = 0))
                        } else {
                            val parsed = ColorFormatUtil.parseFlexibleColor(cleaned)
                            if (parsed != null) {
                                textRgbInput = ColorFormatUtil.formatRgb(parsed)
                                onUpdateConfig(config.copy(customTextColor = parsed))
                            } else {
                                Toast.makeText(context, "RGB 格式无效，例如 255, 255, 255", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Text("应用")
                    }
                }

                Text("次要文字颜色", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "跟随主题",
                        0xFFCCCCCC.toInt() to "浅灰",
                        0xFF555555.toInt() to "深灰",
                        0xFFFFD1DC.toInt() to "浅粉",
                        0xFFB3E5FC.toInt() to "浅蓝",
                    ).forEach { (argb, label) ->
                        FilterChip(
                            selected = config.customSecondaryTextColor == argb,
                            onClick = { onUpdateConfig(config.copy(customSecondaryTextColor = argb)) },
                            label = { Text(label) },
                        )
                    }
                }
                var secRgbInput by remember(config.customSecondaryTextColor) {
                    mutableStateOf(ColorFormatUtil.formatRgb(config.customSecondaryTextColor))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val previewSec = ColorFormatUtil.parseFlexibleColor(secRgbInput) ?: config.customSecondaryTextColor
                    if (previewSec != 0) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(previewSec))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                    OutlinedTextField(
                        value = secRgbInput,
                        onValueChange = { secRgbInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("自定义次要文字 RGB (如 200, 200, 200)") },
                    )
                    Button(onClick = {
                        val cleaned = secRgbInput.trim()
                        if (cleaned.isEmpty()) {
                            onUpdateConfig(config.copy(customSecondaryTextColor = 0))
                        } else {
                            val parsed = ColorFormatUtil.parseFlexibleColor(cleaned)
                            if (parsed != null) {
                                secRgbInput = ColorFormatUtil.formatRgb(parsed)
                                onUpdateConfig(config.copy(customSecondaryTextColor = parsed))
                            } else {
                                Toast.makeText(context, "RGB 格式无效，例如 200, 200, 200", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Text("应用")
                    }
                }

                Text("自定义字体 (.ttf / .otf)", style = MaterialTheme.typography.labelMedium)
                if (config.hasCustomFont) {
                    Text(
                        text = "当前字体：${config.customFontName.ifBlank { "custom_font.ttf" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
                    }) {
                        Text(if (config.hasCustomFont) "更换字体文件" else "选择字体文件")
                    }
                    if (config.hasCustomFont) {
                        OutlinedButton(onClick = {
                            ThemeConfigStore.clearCustomFont(context)
                            onUpdateConfig(config.copy(hasCustomFont = false, customFontName = ""))
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("清除")
                        }
                    }
                }
                val previewTypeface = remember(config.hasCustomFont, config.updatedAt) {
                    val f = ThemeConfigStore.customFontFile(context)
                    if (config.hasCustomFont && f.isFile && f.length() > 0L) {
                        runCatching { android.graphics.Typeface.createFromFile(f) }.getOrNull()
                    } else null
                }
                val previewFamily = remember(previewTypeface) {
                    previewTypeface?.let { FontFamily(it) } ?: FontFamily.Default
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "效果预览：KernelSU / Artifact",
                        fontFamily = previewFamily,
                        fontSize = (16f * config.customFontScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (config.customTextColor != 0) Color(config.customTextColor) else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "次要说明文字：缩放 ${String.format(Locale.US, "%.2fx", config.customFontScale)}",
                        fontFamily = previewFamily,
                        fontSize = (12f * config.customFontScale).sp,
                        color = if (config.customSecondaryTextColor != 0) Color(config.customSecondaryTextColor) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val proc = Runtime.getRuntime().exec(
                                        arrayOf(
                                            "su",
                                            "-c",
                                            "am force-stop me.weishu.kernelsu && am start -n me.weishu.kernelsu/.ui.MainActivity",
                                        )
                                    )
                                    proc.waitFor() == 0
                                }.getOrDefault(false)
                            }
                            Toast.makeText(
                                context,
                                if (ok) "已重启 KernelSU 应用最新配置" else "未能获取 Root 权限，请手动重启 KernelSU",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("一键重启 KernelSU 使设置生效")
                }
            }
        }
        }

        // 6. Details & Reset
        if (activeCategory == "system") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "细节与重置", icon = Icons.Rounded.Description) {
                val maxLines = config.moduleDescriptionMaxLines ?: 4
                SliderRow("模块描述最大行数", "$maxLines 行", maxLines.toFloat(), 1f..10f) {
                    onUpdateConfig(config.copy(moduleDescriptionMaxLines = it.roundToInt()))
                }
                Text("分项独立还原 (仅还原指定部位)", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = {
                        onUpdateConfig(
                            config.copy(
                                themeMode = 0,
                                miuixMonet = false,
                                keyColor = 0,
                                colorStyle = "TonalSpot",
                                colorSpec = "SPEC_2025",
                                customTextColor = 0,
                                customSecondaryTextColor = 0,
                            )
                        )
                        Toast.makeText(context, "已还原色彩与调色板", Toast.LENGTH_SHORT).show()
                    }) { Text("还原色彩") }
                    OutlinedButton(onClick = {
                        onUpdateConfig(
                            config.copy(
                                uiMode = null,
                                enableCustomTexts = true,
                                hideHomeCardStatusText = false,
                                hideHomeCardDecoration = false,
                                customHomeTitle = "",
                                customTexts = emptyMap(),
                                customManagerVersion = "",
                                customKernelVersion = "",
                                customDeviceModel = "",
                                customFingerprint = "",
                                customSelinuxStatus = "",
                                customSeccompStatus = "",
                            )
                        )
                        Toast.makeText(context, "已还原渲染模式与文案", Toast.LENGTH_SHORT).show()
                    }) { Text("还原文案/渲染") }
                    OutlinedButton(onClick = {
                        ThemeConfigStore.clearBackground(context)
                        ThemeConfigStore.clearThemeWallpapers(context)
                        ThemeConfigStore.clearGratingAlt(context)
                        ThemeConfigStore.clearGratingImages(context)
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearPageBackground(context, it)
                        }
                        onUpdateConfig(
                            config.copy(
                                hasBackground = false,
                                hasLightBackground = false,
                                hasDarkBackground = false,
                                wallpaperVariantMode = 0,
                                useDeviceWallpaper = false,
                                wallpaperScaleMode = 0,
                                statusBarIconMode = 0,
                                pageBackgroundSlots = emptySet(),
                                enableWallpaperParallax = false,
                                wallpaperParallaxStrength = 50,
                                enableGratingWallpaper = false,
                                hasGratingAltBackground = false,
                                gratingImageCount = 0,
                                gratingStripeWidthDp = 4f,
                                gratingAlphaPercent = 35,
                                gratingAngleDeg = 0f,
                                gratingTiltParallax = true,
                                customBackgroundBlurPercent = 50,
                                customBackgroundScrimPercent = -35,
                                bgSaturation = 100f,
                                bgContrast = 100f,
                                bgBrightness = 0f,
                            )
                        )
                        Toast.makeText(context, "已还原壁纸、视差与光栅设置", Toast.LENGTH_SHORT).show()
                    }) { Text("还原壁纸") }
                    OutlinedButton(onClick = {
                        ThemeConfigStore.clearCardBackground(context)
                        onUpdateConfig(
                            config.copy(
                                hasCardBackground = false,
                                statusCardBgAlphaPercent = 85,
                                statusCardBgBlurPercent = 0,
                                cardStylePreset = "custom",
                                cardBackgroundAlphaPercent = 60,
                                customCardCornerDp = -1f,
                            )
                        )
                        Toast.makeText(context, "已还原状态卡片与圆角", Toast.LENGTH_SHORT).show()
                    }) { Text("还原卡片") }
                    OutlinedButton(onClick = {
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearBottomBarIcon(context, it)
                        }
                        ThemeConfigStore.clearTopAtmosphere(context)
                        ThemeConfigStore.clearBottomBarTrim(context)
                        onUpdateConfig(
                            config.copy(
                                bottomBarIconSlots = emptySet(),
                                bottomBarIconScale = 1.0f,
                                navIndicatorColor = 0,
                                navIndicatorAlphaPercent = 100,
                                hasTopAtmosphere = false,
                                topAtmosphereAlphaPercent = 75,
                                hasBottomBarTrim = false,
                                bottomBarTrimAlphaPercent = 80,
                            )
                        )
                        Toast.makeText(context, "已还原底栏图标与氛围装饰", Toast.LENGTH_SHORT).show()
                    }) { Text("还原底栏/氛围") }
                    OutlinedButton(onClick = {
                        ThemeConfigStore.clearCustomFont(context)
                        onUpdateConfig(config.copy(hasCustomFont = false, customFontName = ""))
                        Toast.makeText(context, "已还原默认字体", Toast.LENGTH_SHORT).show()
                    }) { Text("还原字体") }
                    OutlinedButton(onClick = {
                        onUpdateConfig(
                            config.copy(
                                deviceAdaptiveEnabled = true,
                                tabletPageScale = 1.0f,
                                pageScale = null,
                                navigationRailExpanded = null,
                                enablePredictiveBack = null,
                                enableSwipeDismiss = null,
                                pagerInterceptionMode = null,
                                moduleDescriptionMaxLines = null,
                            )
                        )
                        Toast.makeText(context, "已还原交互与平板适配", Toast.LENGTH_SHORT).show()
                    }) { Text("还原交互/平板") }
                }
                OutlinedButton(
                    onClick = {
                        ThemeConfigStore.clearBackground(context)
                        ThemeConfigStore.clearThemeWallpapers(context)
                        ThemeConfigStore.clearCardBackground(context)
                        ThemeConfigStore.clearTopAtmosphere(context)
                        ThemeConfigStore.clearBottomBarTrim(context)
                        ThemeConfigStore.clearGratingAlt(context)
                        ThemeConfigStore.clearGratingImages(context)
                        ThemeConfigStore.clearCustomFont(context)
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearBottomBarIcon(context, it)
                            ThemeConfigStore.clearPageBackground(context, it)
                        }
                        onUpdateConfig(ActiveThemeConfig(enabled = config.enabled))
                        Toast.makeText(context, "已重置为默认外观", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("重置为默认外观")
                }
                Button(
                    onClick = {
                        ThemeConfigStore.clearBackground(context)
                        ThemeConfigStore.clearThemeWallpapers(context)
                        ThemeConfigStore.clearCardBackground(context)
                        ThemeConfigStore.clearTopAtmosphere(context)
                        ThemeConfigStore.clearBottomBarTrim(context)
                        ThemeConfigStore.clearGratingAlt(context)
                        ThemeConfigStore.clearGratingImages(context)
                        ThemeConfigStore.clearCustomFont(context)
                        listOf("home", "superuser", "modules", "settings").forEach {
                            ThemeConfigStore.clearBottomBarIcon(context, it)
                            ThemeConfigStore.clearPageBackground(context, it)
                        }
                        onUpdateConfig(ActiveThemeConfig(enabled = false))
                        Toast.makeText(context, "已恢复为原始状态，重启 KernelSU 即可还原", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("恢复为原始状态 (清除全部修改并关闭接管)")
                }
            }
        }
        }

        // 7. About
        if (activeCategory == "about") {
        item(span = StaggeredGridItemSpan.FullLine) {
            SettingsCard(title = "关于作者与开源项目", icon = Icons.Rounded.Description) {
                Text(
                    "感谢使用 KernelSU 主题外观模块。欢迎前往 GitHub 查看源码或反馈建议，也可以在酷安关注作者动态。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth().clickable {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/bainiao0706"),
                                )
                            )
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GitHub 主页", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "https://github.com/bainiao0706",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                    }
                }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth().clickable {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    Uri.parse("https://www.coolapk.com/u/34045139"),
                                )
                            )
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("酷安个人主页", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "https://www.coolapk.com/u/34045139",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            ContributorsShowcaseCard()
        }
        }
    }

    if (showBiliSkinDialog) {
        BiliPaiSkinCatalogDialog(
            onDismiss = { showBiliSkinDialog = false },
            onAssetsExtracted = { entry, assets ->
                showBiliSkinDialog = false
                scope.launch {
                    var hasTop = config.hasTopAtmosphere
                    var hasBottom = config.hasBottomBarTrim
                    var hasCardBg = config.hasCardBackground
                    withContext(Dispatchers.IO) {
                        assets.topAtmosphereBytes?.let {
                            ThemeConfigStore.saveTopAtmosphereBytes(context, it)
                            hasTop = true
                        }
                        assets.bottomTrimBytes?.let {
                            ThemeConfigStore.saveBottomBarTrimBytes(context, it)
                            hasBottom = true
                        }
                        assets.cardBackgroundBytes?.let {
                            ThemeConfigStore.saveCardBackgroundBytes(context, it)
                            hasCardBg = true
                        }
                    }
                    if (hasTop != config.hasTopAtmosphere || hasBottom != config.hasBottomBarTrim || hasCardBg != config.hasCardBackground) {
                        onUpdateConfig(config.copy(hasTopAtmosphere = hasTop, hasBottomBarTrim = hasBottom, hasCardBackground = hasCardBg))
                    }
                    BiliPaiSkinRepository.saveIconPack(
                        context = context,
                        id = entry.id,
                        name = entry.displayName,
                        icons = assets.icons,
                        topAtmosphereBytes = assets.topAtmosphereBytes,
                        bottomTrimBytes = assets.bottomTrimBytes,
                        cardBackgroundBytes = assets.cardBackgroundBytes,
                    )
                    savedIconPacks = BiliPaiSkinRepository.listSavedIconPacks(context)
                    if (assets.icons.isNotEmpty()) {
                        extractedIconsTitle = entry.displayName
                        extractedIcons = assets.icons
                    } else {
                        Toast.makeText(context, "已应用该装扮的顶部氛围/底栏装饰图，重启 KernelSU 生效", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (showSavedIconPacksDialog) {
        SavedIconPacksDialog(
            packs = savedIconPacks,
            onDismiss = { showSavedIconPacksDialog = false },
            onAutoApply = { pack ->
                scope.launch {
                    val icons = BiliPaiSkinRepository.loadSavedIconPackIcons(context, pack)
                    val topBytes = BiliPaiSkinRepository.loadSavedPackExtraBytes(context, pack.id, "top_atmosphere.img")
                    val bottomBytes = BiliPaiSkinRepository.loadSavedPackExtraBytes(context, pack.id, "bottom_trim.img")
                    val cardBgBytes = BiliPaiSkinRepository.loadSavedPackExtraBytes(context, pack.id, "card_background.img")
                    if (icons.isEmpty() && topBytes == null && bottomBytes == null) {
                        Toast.makeText(context, "图标包文件已损坏或为空", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val slots = listOf("home", "superuser", "modules", "settings")
                    var hasTop = config.hasTopAtmosphere
                    var hasBottom = config.hasBottomBarTrim
                    var hasCardBg = config.hasCardBackground
                    withContext(Dispatchers.IO) {
                        if (icons.isNotEmpty()) {
                            for (slot in slots) {
                                BiliPaiSkinRepository.pickDefaultSlotIcon(icons, slot)?.let { picked ->
                                    ThemeConfigStore.saveBottomBarIconBytes(context, slot, picked.bytes)
                                }
                            }
                        }
                        topBytes?.let {
                            ThemeConfigStore.saveTopAtmosphereBytes(context, it)
                            hasTop = true
                        }
                        bottomBytes?.let {
                            ThemeConfigStore.saveBottomBarTrimBytes(context, it)
                            hasBottom = true
                        }
                        cardBgBytes?.let {
                            ThemeConfigStore.saveCardBackgroundBytes(context, it)
                            hasCardBg = true
                        }
                    }
                    onUpdateConfig(
                        config.copy(
                            bottomBarIconSlots = if (icons.isNotEmpty()) slots.toSet() else config.bottomBarIconSlots,
                            hasTopAtmosphere = hasTop,
                            hasBottomBarTrim = hasBottom,
                            hasCardBackground = hasCardBg,
                        )
                    )
                    showSavedIconPacksDialog = false
                    Toast.makeText(context, "已一键应用「${pack.name}」装扮资源，重启 KernelSU 生效", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenMapper = { pack ->
                scope.launch {
                    val icons = BiliPaiSkinRepository.loadSavedIconPackIcons(context, pack)
                    if (icons.isEmpty()) {
                        Toast.makeText(context, "未读取到图标", Toast.LENGTH_SHORT).show()
                    } else {
                        showSavedIconPacksDialog = false
                        extractedIconsTitle = pack.name
                        extractedIcons = icons
                    }
                }
            },
            onDelete = { pack ->
                scope.launch {
                    BiliPaiSkinRepository.deleteSavedIconPack(context, pack.id)
                    savedIconPacks = BiliPaiSkinRepository.listSavedIconPacks(context)
                }
            },
        )
    }

    if (extractedIcons.isNotEmpty()) {
        BottomBarIconMapperDialog(
            title = extractedIconsTitle,
            icons = extractedIcons,
            onDismiss = { extractedIcons = emptyList() },
            onAssignSlot = { slot, icon ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        ThemeConfigStore.saveBottomBarIconBytes(context, slot, icon.bytes)
                    }
                    onUpdateConfig(config.copy(bottomBarIconSlots = config.bottomBarIconSlots + slot))
                    val slotLabel = when (slot) {
                        "home" -> "主页"
                        "superuser" -> "超级用户"
                        "modules" -> "模块"
                        else -> "设置"
                    }
                    Toast.makeText(context, "已将「${icon.label}」设为「$slotLabel」图标", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    if (showThemeWallpapersDialog) {
        ThemeBundledWallpapersDialog(
            onDismiss = { showThemeWallpapersDialog = false },
            onSelectWallpaper = { label, bytes ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        ThemeConfigStore.saveBackgroundBytes(context, bytes)
                    }
                    onUpdateConfig(config.copy(hasBackground = true, useDeviceWallpaper = false))
                    showThemeWallpapersDialog = false
                    Toast.makeText(context, "已应用「$label」为当前壁纸", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

@Composable
private fun ThemeBundledWallpapersDialog(
    onDismiss: () -> Unit,
    onSelectWallpaper: (String, ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val entries = remember {
        listOf(
            "浅色壁纸 (background_light)" to ThemeConfigStore.lightBackgroundFile(context),
            "深色壁纸 (background_dark)" to ThemeConfigStore.darkBackgroundFile(context),
            "默认壁纸 (background)" to ThemeConfigStore.defaultBackgroundFile(context),
            "状态卡片背景 (card_background)" to ThemeConfigStore.cardBackgroundFile(context),
        ).mapNotNull { (label, file) ->
            if (!file.isFile || file.length() == 0L) return@mapNotNull null
            val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@mapNotNull null
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) }.getOrNull()
                ?: return@mapNotNull null
            Triple(label, bytes, bmp)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("主题内包含的壁纸") },
        text = {
            if (entries.isEmpty()) {
                Text("当前主题未包含可读取的内置壁纸文件。")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    entries.forEach { (label, bytes, bmp) ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${bytes.size / 1024} KB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(onClick = { onSelectWallpaper(label, bytes) }) {
                                        Text("设为当前壁纸")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
    )
}

@Composable
private fun CategoryMenuCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun BiliPaiSkinCatalogDialog(
    onDismiss: () -> Unit,
    onAssetsExtracted: (BiliSkinEntry, ExtractedSkinAssets) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(0) } // 0=all, 1=topAtmo, 2=bottomTrim, 3=light, 4=dark
    var skins by remember { mutableStateOf<List<BiliSkinEntry>>(emptyList()) }
    var loadingId by remember { mutableStateOf<String?>(null) }
    var previewEntry by remember { mutableStateOf<BiliSkinEntry?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        skins = BiliPaiSkinRepository.loadCatalog(context)
    }

    val filtered = remember(skins, query, filterMode) {
        val q = query.trim().lowercase(Locale.ROOT)
        skins.asSequence()
            .filter { entry ->
                when (filterMode) {
                    1 -> entry.capabilities.topAtmosphere
                    2 -> entry.capabilities.bottomBarTrim || entry.capabilities.sideBackground
                    3 -> entry.colorMode != "dark"
                    4 -> entry.colorMode == "dark"
                    else -> true
                }
            }
            .filter { entry -> q.isEmpty() || entry.displayName.lowercase(Locale.ROOT).contains(q) }
            .take(60)
            .toList()
    }

    fun extractEntry(entry: BiliSkinEntry) {
        loadingId = entry.id
        scope.launch {
            val res = BiliPaiSkinRepository.downloadAndExtractSkinAssets(entry)
            loadingId = null
            res.onSuccess { assets ->
                onAssetsExtracted(entry, assets)
            }.onFailure { err ->
                Toast.makeText(context, "提取失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("在线装扮库 (预览与提取)") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("搜索装扮名称 (共 ${skins.size} 款)") },
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0 to "全部", 1 to "含氛围图", 2 to "含底栏条", 3 to "浅色", 4 to "深色").forEach { (mode, label) ->
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.forEach { entry ->
                        val isBusy = loadingId == entry.id
                        val caps = buildList {
                            add(if (entry.colorMode == "dark") "深色" else "浅色")
                            if (entry.capabilities.bottomBarIcons) add("底栏图标")
                            if (entry.capabilities.topAtmosphere) add("氛围图")
                            if (entry.capabilities.bottomBarTrim || entry.capabilities.sideBackground) add("底栏条")
                        }.joinToString(" · ")
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (entry.previewUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = entry.previewUrl,
                                        contentDescription = entry.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 76.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { previewEntry = entry },
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f).clickable { previewEntry = entry },
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        caps,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (entry.previewUrl.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { previewEntry = entry },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(30.dp),
                                        ) {
                                            Text("预览", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Button(
                                        enabled = loadingId == null,
                                        onClick = { extractEntry(entry) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Text(
                                            if (isBusy) "解析中..." else "提取",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("关闭") }
        },
    )

    previewEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { previewEntry = null },
            title = { Text(entry.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entry.previewUrl.isNotBlank()) {
                        AsyncImage(
                            model = entry.previewUrl,
                            contentDescription = entry.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                    val detail = buildList {
                        add(if (entry.colorMode == "dark") "深色装扮" else "浅色装扮")
                        if (entry.capabilities.bottomBarIcons) add("含底栏图标")
                        if (entry.capabilities.topAtmosphere) add("含顶部氛围图")
                        if (entry.capabilities.bottomBarTrim || entry.capabilities.sideBackground) add("含底栏背景条")
                    }.joinToString(" · ")
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    enabled = loadingId == null,
                    onClick = {
                        previewEntry = null
                        extractEntry(entry)
                    },
                ) {
                    Text("下载并提取应用")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { previewEntry = null }) { Text("返回") }
            },
        )
    }
}

@Composable
private fun BottomBarIconMapperDialog(
    title: String,
    icons: List<ExtractedBottomIcon>,
    onDismiss: () -> Unit,
    onAssignSlot: (String, ExtractedBottomIcon) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分配底栏图标：$title") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                icons.forEach { icon ->
                    val bmp = remember(icon.entryPath) {
                        runCatching { BitmapFactory.decodeByteArray(icon.bytes, 0, icon.bytes.size) }.getOrNull()
                    }
                    if (bmp != null) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = icon.label,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Text(icon.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "home" to "设为主页",
                                        "superuser" to "设为超级用户",
                                        "modules" to "设为模块",
                                        "settings" to "设为设置",
                                    ).forEach { (slot, btnLabel) ->
                                        OutlinedButton(onClick = { onAssignSlot(slot, icon) }) {
                                            Text(btnLabel)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
private fun SavedIconPacksDialog(
    packs: List<SavedIconPack>,
    onDismiss: () -> Unit,
    onAutoApply: (SavedIconPack) -> Unit,
    onOpenMapper: (SavedIconPack) -> Unit,
    onDelete: (SavedIconPack) -> Unit,
) {
    val context = LocalContext.current
    val packsDir = remember { java.io.File(context.filesDir, "icon_packs") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("已下载的装扮包 (${packs.size})") },
        text = {
            if (packs.isEmpty()) {
                Text("暂无已保存的装扮包，请先从「在线装扮库」或「本地装扮包」提取。")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    packs.forEach { pack ->
                        val packDir = java.io.File(packsDir, pack.id)
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(pack.name, style = MaterialTheme.typography.titleSmall)
                                val packDesc = buildList {
                                    add("${pack.icons.size} 个底栏图标")
                                    if (pack.hasTopAtmosphere) add("顶部氛围图")
                                    if (pack.hasBottomBarTrim) add("底栏背景条")
                                    if (pack.hasCardBackground) add("状态卡片背景")
                                }.joinToString(" · ")
                                Text(
                                    packDesc,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (pack.hasTopAtmosphere) {
                                    val f = java.io.File(packDir, "top_atmosphere.img")
                                    if (f.isFile) {
                                        Text("顶部氛围图：", style = MaterialTheme.typography.labelSmall)
                                        AsyncImage(
                                            model = f,
                                            contentDescription = "顶部氛围图",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                }
                                if (pack.hasBottomBarTrim) {
                                    val f = java.io.File(packDir, "bottom_trim.img")
                                    if (f.isFile) {
                                        Text("底栏背景条：", style = MaterialTheme.typography.labelSmall)
                                        AsyncImage(
                                            model = f,
                                            contentDescription = "底栏背景条",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                }
                                if (pack.hasCardBackground) {
                                    val f = java.io.File(packDir, "card_background.img")
                                    if (f.isFile) {
                                        Text("状态卡片背景：", style = MaterialTheme.typography.labelSmall)
                                        AsyncImage(
                                            model = f,
                                            contentDescription = "状态卡片背景",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(56.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                }
                                if (pack.icons.isNotEmpty()) {
                                    Text("底栏图标：", style = MaterialTheme.typography.labelSmall)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        pack.icons.forEach { meta ->
                                            val iconFile = java.io.File(packDir, meta.fileName)
                                            if (iconFile.isFile) {
                                                AsyncImage(
                                                    model = iconFile,
                                                    contentDescription = meta.label,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(MaterialTheme.colorScheme.surface),
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { onAutoApply(pack) }) {
                                        Text("一键应用全部")
                                    }
                                    if (pack.icons.isNotEmpty()) {
                                        OutlinedButton(onClick = { onOpenMapper(pack) }) {
                                            Text("分配图标")
                                        }
                                    }
                                    OutlinedButton(onClick = { onDelete(pack) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}


private data class ContributorEntry(
    val login: String,
    val url: String,
    val roleLabel: String,
    val fallbackBio: String,
    val accentStart: Color,
    val accentEnd: Color,
    val isLead: Boolean = false,
)

private data class ContributorProfile(
    val displayName: String,
    val avatarUrl: String,
    val bio: String,
)

private val contributorEntries = listOf(
    ContributorEntry(
        login = "bainiao0706",
        url = "https://github.com/bainiao0706",
        roleLabel = "作者 / 主导开发",
        fallbackBio = "KernelSU 主题商店发起者与核心维护者",
        accentStart = Color(0xFFFFA726),
        accentEnd = Color(0xFFEC407A),
        isLead = true,
    ),
    ContributorEntry(
        login = "SukiSU-Nova",
        url = "https://github.com/SukiSU-Nova",
        roleLabel = "核心贡献 / 主题生态",
        fallbackBio = "SukiSU-Nova 项目与多套原生主题设计支持",
        accentStart = Color(0xFF42A5F5),
        accentEnd = Color(0xFF7E57C2),
    ),
    ContributorEntry(
        login = "ItosEO",
        url = "https://github.com/ItosEO",
        roleLabel = "核心贡献 / COUI 与交互",
        fallbackBio = "COUI 视觉风格与组件细节贡献者",
        accentStart = Color(0xFF26A69A),
        accentEnd = Color(0xFF29B6F6),
    ),
)

@Composable
private fun ContributorsShowcaseCard() {
    val context = LocalContext.current
    var profiles by remember {
        mutableStateOf(
            contributorEntries.associate { entry ->
                entry.login to ContributorProfile(
                    displayName = entry.login,
                    avatarUrl = "https://avatars.githubusercontent.com/${entry.login}?size=160",
                    bio = entry.fallbackBio,
                )
            }
        )
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            val updated = profiles.toMutableMap()
            contributorEntries.forEach { entry ->
                runCatching {
                    val req = Request.Builder()
                        .url("https://api.github.com/users/${entry.login}")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "KernelSU-Theme-Store")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            if (body.isNotBlank()) {
                                val json = JSONObject(body)
                                val name = json.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: entry.login
                                val avatar = json.optString("avatar_url").takeIf { it.isNotBlank() && it != "null" }
                                    ?: "https://avatars.githubusercontent.com/${entry.login}?size=160"
                                val bio = json.optString("bio").takeIf { it.isNotBlank() && it != "null" } ?: entry.fallbackBio
                                updated[entry.login] = ContributorProfile(
                                    displayName = name,
                                    avatarUrl = avatar,
                                    bio = bio,
                                )
                            }
                        }
                    }
                }
            }
            profiles = updated
        }
    }

    SettingsCard(title = "贡献者名单", icon = Icons.Rounded.Group) {
        Text(
            "感谢以下开发者与开源项目对主题商店及内核管理界面生态的贡献（点击卡片可跳转 GitHub 主页）：",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            contributorEntries.forEachIndexed { index, entry ->
                val profile = profiles[entry.login] ?: ContributorProfile(
                    displayName = entry.login,
                    avatarUrl = "https://avatars.githubusercontent.com/${entry.login}?size=160",
                    bio = entry.fallbackBio,
                )
                val borderBrush = Brush.linearGradient(listOf(entry.accentStart, entry.accentEnd))
                val cardBgBrush = Brush.horizontalGradient(
                    listOf(
                        entry.accentStart.copy(alpha = if (entry.isLead) 0.16f else 0.08f),
                        entry.accentEnd.copy(alpha = if (entry.isLead) 0.12f else 0.05f),
                    )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .background(cardBgBrush)
                        .border(
                            width = if (entry.isLead) 1.5.dp else 1.dp,
                            brush = borderBrush,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        Uri.parse(entry.url),
                                    )
                                )
                            }
                        }
                        .padding(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (entry.isLead) 58.dp else 50.dp)
                                .clip(CircleShape)
                                .border(2.dp, borderBrush, CircleShape)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = profile.avatarUrl,
                                contentDescription = profile.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(borderBrush)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "#0${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "@${entry.login}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = entry.accentStart,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "· ${entry.roleLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = entry.accentEnd,
                        )
                    }
                }
            }
        }
    }
}
