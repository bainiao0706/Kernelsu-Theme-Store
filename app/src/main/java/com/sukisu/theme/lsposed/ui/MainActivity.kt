package com.sukisu.theme.lsposed.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import com.sukisu.theme.lsposed.data.LocalThemeLibrary
import com.sukisu.theme.lsposed.data.SavedThemeItem
import java.io.File
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Tune
import com.sukisu.theme.lsposed.xposed.ModuleStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.ThemeConfigStore
import com.sukisu.theme.lsposed.data.ThemePackageApplier
import com.sukisu.theme.lsposed.data.ThemeStoreCatalog
import com.sukisu.theme.lsposed.data.ThemeStoreClient
import com.sukisu.theme.lsposed.data.ThemeStoreEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ModuleRootScreen()
        }
    }
}

@Composable
private fun ModuleRootScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(ThemeConfigStore.load(context)) }

    val systemDark = isSystemInDarkTheme()
    val isDark = when (config.themeMode) {
        1, 4 -> false
        2, 5, 6 -> true
        else -> systemDark
    }
    val seedColor = if (config.keyColor == 0) Color(0xFF4F6BFF) else Color(config.keyColor)
    val paletteStyle = runCatching { PaletteStyle.valueOf(config.colorStyle) }.getOrDefault(PaletteStyle.TonalSpot)
    val colorSpec = runCatching { ColorSpec.SpecVersion.valueOf(config.colorSpec) }.getOrDefault(ColorSpec.SpecVersion.SPEC_2025)
    val colorScheme = rememberDynamicColorScheme(
        seedColor = seedColor,
        isDark = isDark,
        isAmoled = config.themeMode == 6,
        style = paletteStyle,
        specVersion = colorSpec,
    )

    MaterialExpressiveTheme(colorScheme = colorScheme) {
        val gatePrefs = remember { context.getSharedPreferences("app_first_launch_prefs", android.content.Context.MODE_PRIVATE) }
        var isFirstLaunchVerified by remember {
            mutableStateOf(gatePrefs.getBoolean("first_launch_verified", false))
        }
        if (!isFirstLaunchVerified) {
            FirstLaunchVerificationScreen(
                onVerified = {
                    gatePrefs.edit().putBoolean("first_launch_verified", true).apply()
                    isFirstLaunchVerified = true
                },
            )
            return@MaterialExpressiveTheme
        }

        var selectedTab by remember { mutableIntStateOf(0) }
        var savedThemes by remember { mutableStateOf(LocalThemeLibrary.list(context)) }

        val importLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val tmpFile = File(context.cacheDir, "import_${System.currentTimeMillis()}.ksutheme")
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            tmpFile.outputStream().use { out -> stream.copyTo(out) }
                        } ?: error("无法打开文件")
                        val displayName = (uri.lastPathSegment ?: "本地主题包").substringAfterLast('/')
                        val savedItem = LocalThemeLibrary.saveFromFile(
                            context = context,
                            sourceFile = tmpFile,
                            id = "local_${System.currentTimeMillis()}",
                            name = displayName,
                        )
                        tmpFile.delete()
                        ThemePackageApplier.applyFromFile(
                            context = context,
                            packageFile = LocalThemeLibrary.packageFile(context, savedItem),
                            themeId = savedItem.id,
                            themeName = savedItem.name,
                        ).getOrThrow()
                    }
                }
                res.onSuccess {
                    config = it
                    savedThemes = LocalThemeLibrary.list(context)
                    Toast.makeText(context, "已导入并应用主题，请重启 KernelSU 生效", Toast.LENGTH_LONG).show()
                }.onFailure {
                    Toast.makeText(context, "导入失败: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        val sysCfg = LocalConfiguration.current
        val isTabletOrWide = sysCfg.smallestScreenWidthDp >= 600 || sysCfg.screenWidthDp >= 840

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = when (selectedTab) {
                                    0 -> "KernelSU 主题商店"
                                    1 -> "已下载主题"
                                    else -> "主题外观设置"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val active = remember { ModuleStatus.isModuleActive() }
                            val formBadge = if (isTabletOrWide) "平板模式" else "手机模式"
                            val statusText = if (active) "LSPosed 已激活 · $formBadge" else "LSPosed 未激活 · $formBadge"
                            val subtitle = if (config.appliedThemeName.isNotBlank()) {
                                "$statusText · 当前: ${config.appliedThemeName}"
                            } else {
                                statusText
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            importLauncher.launch(arrayOf("*/*"))
                        }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "导入本地主题包")
                        }
                        IconButton(onClick = {
                            launchKernelSU(context)
                        }) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "打开 KernelSU")
                        }
                    },
                )
            },
            bottomBar = {
                if (!isTabletOrWide) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                            label = { Text("主题商店") },
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = {
                                savedThemes = LocalThemeLibrary.list(context)
                                selectedTab = 1
                            },
                            icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
                            label = { Text("已下载 (${savedThemes.size})") },
                        )
                        NavigationBarItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            label = { Text("外观设置") },
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isTabletOrWide) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Rounded.Storefront, contentDescription = null) },
                            label = { Text("商店") },
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = {
                                savedThemes = LocalThemeLibrary.list(context)
                                selectedTab = 1
                            },
                            icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
                            label = { Text("已下载") },
                        )
                        NavigationRailItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                            label = { Text("设置") },
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        0 -> ThemeStoreTab(
                            config = config,
                            savedThemes = savedThemes,
                            onSavedThemesChanged = { savedThemes = it },
                            onConfigApplied = {
                                config = it
                                savedThemes = LocalThemeLibrary.list(context)
                            },
                        )
                        1 -> SavedThemesTab(
                            config = config,
                            themes = savedThemes,
                            onThemesChanged = { savedThemes = it },
                            onConfigApplied = { config = it },
                        )
                        2 -> FullThemeSettingsTab(
                            config = config,
                            onUpdateConfig = { next ->
                                config = ThemeConfigStore.save(context, next)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstLaunchVerificationScreen(
    onVerified: () -> Unit,
) {
    val context = LocalContext.current
    var passwordInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var tauntDialogText by remember { mutableStateOf<String?>(null) }
    val mesugakiTaunts = remember {
        listOf(
            "噗嗤~ 连这么简单的密码都能输错，你的小脑袋瓜里装的都是浆糊吗？",
            "哇哦，该不会有人真以为瞎蒙就能蒙对吧？不会吧不会吧，真是可怜又天真呢~",
            "杂鱼大叔手都在抖吗？输个密码都能按歪，这点小事都做不好还想用主题美化呀？",
            "哎呀呀，第几次失败了来着？我都替你觉得丢脸了呢，快捂起脸躲进被窝里哭吧~",
            "就这水平还想白嫖本小姐的许可？先把眼睛擦亮再去翻评论区好不好呀，大笨蛋~",
            "咯咯咯~ 看着你对着输入框抓耳挠腮的样子，简直比看马戏团小丑还要下饭呢♡",
            "真拿你没办法呢~ 连复制粘贴都不会的小笨蛋，平时用手机也是这么笨手笨脚的吗？",
            "哈？输错成这样也好意思点确认？你的自信到底是从哪里借来的呀，真是笑死人了~",
            "杂鱼杂鱼~ 密码明明就明晃晃摆在那里，结果某些人偏偏要在这里像无头苍蝇一样乱撞呢！",
            "咦~ 该不会连酷安都懒得打开，只想在这里碰运气吧？懒虫可是没资格进门的哦♡",
            "不行不行，完全不行呢！这种瞎猜的水平连我家楼下路过的野猫都比你聪明十倍吧？",
            "啧啧啧，手指是跟大脑失联了吗？再乱输的话，本小姐可要把你当成彻底的笨蛋来嘲笑了哦~",
            "呜哇，怎么又红了？输入框都在替你感到尴尬了啦，求求你别再折磨它了好不好呀？",
            "不会真有人觉得多点几次“验证进入”，错误密码就会自己变成对的吧？好蠢哦~",
            "欸~？这就卡关了？还没见到主题商店里面呢，就在门口被拦得死死的，太逊了吧！",
            "笨——蛋！提示都写得清清楚楚了还看不懂，需要我找个人来一字一句念给你听吗？",
            "嘻嘻，看你这么努力却还是错得离谱，真的好可怜哦……才怪呢！就是觉得你好笑啦♡",
            "连个短短的暗号都记不住，你的记忆力该不会只有三秒钟吧？小金鱼都比你靠谱一点点呢~",
            "停下停下！别再瞎按啦，再这样下去屏幕都要被你戳出笨蛋的气息了啦，离远点呀~",
            "哦豁，又是一次毫无悬念的惨败呢~ 承认自己是个找不到密码的小杂鱼有那么难吗♡"
        )
    }
    var remainingTaunts by remember { mutableStateOf(mesugakiTaunts.shuffled()) }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "首次使用声明与验证",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "免费用爱发电 · 严禁倒卖",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = "本软件完全免费、由作者用爱发电制作与维护，严禁任何形式的倒卖、付费代下、二次打包售卖或商业传播。如果您是通过付费购买获得的本软件，请立即申请退款并举报倒卖行为。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "免责声明",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "本模块仅用于个人设备界面美化与技术学习交流，不对因不当操作、系统环境差异或第三方主题资源引起的界面异常或数据问题承担任何责任，请确认知悉后再使用。",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    Text(
                        text = "验证提示：请前往酷安作者发布的预告帖评论区寻找首次开启密码。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coolapk.com/u/34045139"))
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("前往酷安作者主页查找密码")
                    }

                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMsg = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = errorMsg != null,
                        label = { Text("请输入首次验证密码") },
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                    )

                    Button(
                        onClick = {
                            if (passwordInput.trim() == "culacc1no") {
                                onVerified()
                            } else {
                                errorMsg = "密码错误，请前往酷安预告评论区寻找正确密码"
                                val pool = remainingTaunts.ifEmpty { mesugakiTaunts.shuffled() }
                                val picked = pool.first()
                                remainingTaunts = pool.drop(1)
                                tauntDialogText = "$picked\n\n还不快点去作者酷安主页获取？杂鱼杂鱼~"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("同意声明并验证进入")
                    }
                }
            }
        }
    }

    tauntDialogText?.let { msg ->
        AlertDialog(
            onDismissRequest = { tauntDialogText = null },
            title = {
                Text(
                    text = "哼~ 密码输错了呢♡",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                )
            },
            text = {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        tauntDialogText = null
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coolapk.com/u/34045139"))
                            )
                        }
                    },
                ) {
                    Text("去酷安找密码")
                }
            },
            dismissButton = {
                TextButton(onClick = { tauntDialogText = null }) {
                    Text("知道错了")
                }
            },
        )
    }
}

@Composable
private fun ThemeStoreTab(
    config: ActiveThemeConfig,
    savedThemes: List<SavedThemeItem>,
    onSavedThemesChanged: (List<SavedThemeItem>) -> Unit,
    onConfigApplied: (ActiveThemeConfig) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedThemeIds = remember(savedThemes) { savedThemes.map { it.id }.toSet() }

    var baseUrl by remember { mutableStateOf(ThemeStoreClient.defaultBaseUrl()) }
    var catalog by remember { mutableStateOf<ThemeStoreCatalog?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var filterAdaptive by remember { mutableStateOf(false) }
    var filterUndownloaded by remember { mutableStateOf(false) }
    var sortRecentUpdated by remember { mutableStateOf(false) }
    var showMirrorMenu by remember { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<ThemeStoreEntry?>(null) }
    var applyingId by remember { mutableStateOf<String?>(null) }
    var downloadingOnlyId by remember { mutableStateOf<String?>(null) }
    var batchMode by remember { mutableStateOf(false) }
    var selectedBatchIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var batchDownloading by remember { mutableStateOf(false) }
    var batchDoneCount by remember { mutableIntStateOf(0) }
    var batchTotalCount by remember { mutableIntStateOf(0) }
    var batchCurrentName by remember { mutableStateOf("") }
    var batchCancelRequested by remember { mutableStateOf(false) }

    fun reloadCatalog(allowFallback: Boolean = false) {
        scope.launch {
            loading = true
            errorMsg = null
            val primaryRes = ThemeStoreClient.fetchCatalog(baseUrl)
            if (primaryRes.isSuccess) {
                catalog = primaryRes.getOrNull()
            } else if (allowFallback) {
                var recovered = false
                for (mirror in ThemeStoreClient.MIRROR_URLS) {
                    if (mirror == baseUrl) continue
                    val res = ThemeStoreClient.fetchCatalog(mirror)
                    if (res.isSuccess) {
                        baseUrl = mirror
                        catalog = res.getOrNull()
                        recovered = true
                        break
                    }
                }
                if (!recovered) {
                    errorMsg = primaryRes.exceptionOrNull()?.message ?: "加载失败"
                }
            } else {
                errorMsg = primaryRes.exceptionOrNull()?.message ?: "加载失败"
            }
            loading = false
        }
    }

    LaunchedEffect(baseUrl) {
        reloadCatalog(allowFallback = catalog == null)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("搜索主题名称 / 作者 / 标签") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
            )
            Box {
                FilledTonalButton(onClick = { showMirrorMenu = true }) {
                    Text("镜像源")
                }
                DropdownMenu(
                    expanded = showMirrorMenu,
                    onDismissRequest = { showMirrorMenu = false },
                ) {
                    ThemeStoreClient.MIRROR_URLS.forEachIndexed { index, url ->
                        val label = when (index) {
                            0 -> "国际主站 (oddnexus)"
                            1 -> "大陆主站 (neko)"
                            2 -> "大陆备站 (zako)"
                            else -> "大陆三线 (shirkneko)"
                        }
                        DropdownMenuItem(
                            text = { Text(label) },
                            trailingIcon = {
                                if (baseUrl == url) Icon(Icons.Rounded.Check, contentDescription = null)
                            },
                            onClick = {
                                baseUrl = url
                                showMirrorMenu = false
                            },
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = !filterAdaptive && !filterUndownloaded,
                onClick = {
                    filterAdaptive = false
                    filterUndownloaded = false
                },
                label = { Text("全部主题 (${catalog?.themes?.size ?: 0})") },
            )
            FilterChip(
                selected = filterUndownloaded,
                onClick = { filterUndownloaded = !filterUndownloaded },
                label = { Text("未下载") },
            )
            FilterChip(
                selected = sortRecentUpdated,
                onClick = { sortRecentUpdated = !sortRecentUpdated },
                label = { Text("最近更新") },
            )
            FilterChip(
                selected = filterAdaptive,
                onClick = { filterAdaptive = !filterAdaptive },
                label = { Text("明暗自适应") },
                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = { reloadCatalog() },
                label = { Text("刷新") },
                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            FilterChip(
                selected = batchMode,
                onClick = {
                    if (!batchDownloading) {
                        batchMode = !batchMode
                        if (!batchMode) selectedBatchIds = emptySet()
                    }
                },
                label = { Text(if (batchMode) "退出批量" else "批量下载") },
                leadingIcon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
        }

        if (batchMode) {
            val currentFiltered = (catalog?.themes ?: emptyList()).filter { entry ->
                val matchesAdaptive = !filterAdaptive || entry.adaptive
                val matchesUndownloaded = !filterUndownloaded || entry.id !in savedThemeIds
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    entry.name.contains(q, ignoreCase = true) ||
                    entry.author.contains(q, ignoreCase = true) ||
                    entry.tags.any { it.contains(q, ignoreCase = true) }
                matchesAdaptive && matchesUndownloaded && matchesQuery
            }.let { list ->
                if (sortRecentUpdated) list.sortedByDescending { it.updatedAt } else list
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (batchDownloading) {
                                "正在下载 ($batchDoneCount/$batchTotalCount): $batchCurrentName"
                            } else {
                                "批量下载（仅保存不应用）· 已选 ${selectedBatchIds.size} 个"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (batchDownloading && batchTotalCount > 0) {
                        LinearProgressIndicator(
                            progress = { batchDoneCount.toFloat() / batchTotalCount.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            enabled = !batchDownloading,
                            onClick = {
                                selectedBatchIds = currentFiltered
                                    .filter { it.id !in savedThemeIds }
                                    .map { it.id }
                                    .toSet()
                            },
                        ) {
                            Text("全选未下载")
                        }
                        OutlinedButton(
                            enabled = !batchDownloading && selectedBatchIds.isNotEmpty(),
                            onClick = { selectedBatchIds = emptySet() },
                        ) {
                            Text("清空")
                        }
                        if (batchDownloading) {
                            OutlinedButton(
                                onClick = { batchCancelRequested = true },
                            ) {
                                Text("停止")
                            }
                        } else {
                            Button(
                                enabled = selectedBatchIds.isNotEmpty(),
                                onClick = {
                                    val targets = (catalog?.themes ?: emptyList()).filter { it.id in selectedBatchIds }
                                    if (targets.isEmpty()) return@Button
                                    scope.launch {
                                        batchDownloading = true
                                        batchCancelRequested = false
                                        batchDoneCount = 0
                                        batchTotalCount = targets.size
                                        var successCount = 0
                                        var failCount = 0
                                        for (item in targets) {
                                            if (batchCancelRequested) break
                                            batchCurrentName = item.name
                                            val downloaded = ThemeStoreClient.downloadThemePackage(context, baseUrl, item)
                                            if (downloaded.isSuccess) {
                                                val file = downloaded.getOrNull()!!
                                                val latest = withContext(Dispatchers.IO) {
                                                    LocalThemeLibrary.saveFromFile(
                                                        context = context,
                                                        sourceFile = file,
                                                        id = item.id,
                                                        name = item.name,
                                                        author = item.author,
                                                        version = item.version,
                                                        previewUrl = ThemeStoreClient.resolveAssetUrl(baseUrl, item.previewPath),
                                                        adaptive = item.adaptive,
                                                    )
                                                    LocalThemeLibrary.list(context)
                                                }
                                                onSavedThemesChanged(latest)
                                                successCount++
                                            } else {
                                                failCount++
                                            }
                                            batchDoneCount++
                                        }
                                        batchDownloading = false
                                        val wasCancelled = batchCancelRequested
                                        batchCancelRequested = false
                                        batchCurrentName = ""
                                        selectedBatchIds = emptySet()
                                        if (!wasCancelled) batchMode = false
                                        val msg = buildString {
                                            append(if (wasCancelled) "已停止批量下载：" else "批量下载完成：")
                                            append("成功 $successCount 个")
                                            if (failCount > 0) append("，失败 $failCount 个")
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                            ) {
                                Text("下载选中 (${selectedBatchIds.size})")
                            }
                        }
                    }
                }
            }
        }

        when {
            loading && catalog == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            errorMsg != null && catalog == null -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("无法连接主题镜像: $errorMsg", color = MaterialTheme.colorScheme.error)
                        Button(onClick = { reloadCatalog() }) {
                            Text("重试")
                        }
                    }
                }
            }
            else -> {
                val filtered = (catalog?.themes ?: emptyList()).filter { entry ->
                    val matchesAdaptive = !filterAdaptive || entry.adaptive
                    val matchesUndownloaded = !filterUndownloaded || entry.id !in savedThemeIds
                    val q = searchQuery.trim()
                    val matchesQuery = q.isEmpty() ||
                        entry.name.contains(q, ignoreCase = true) ||
                        entry.author.contains(q, ignoreCase = true) ||
                        entry.tags.any { it.contains(q, ignoreCase = true) }
                    matchesAdaptive && matchesUndownloaded && matchesQuery
                }.let { list ->
                    if (sortRecentUpdated) list.sortedByDescending { it.updatedAt } else list
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        val isSelected = entry.id in selectedBatchIds
                        ThemeCard(
                            entry = entry,
                            previewUrl = ThemeStoreClient.resolveAssetUrl(baseUrl, entry.previewPath),
                            isApplied = config.appliedThemeId == entry.id,
                            isDownloaded = entry.id in savedThemeIds,
                            batchMode = batchMode,
                            isSelected = isSelected,
                            onClick = {
                                if (batchMode) {
                                    if (!batchDownloading) {
                                        selectedBatchIds = if (isSelected) {
                                            selectedBatchIds - entry.id
                                        } else {
                                            selectedBatchIds + entry.id
                                        }
                                    }
                                } else {
                                    selectedEntry = entry
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        val localSavedItem = savedThemes.firstOrNull { it.id == entry.id }
        AlertDialog(
            onDismissRequest = { if (applyingId == null && downloadingOnlyId == null) selectedEntry = null },
            title = { Text(entry.name) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val previewUrl = ThemeStoreClient.resolveAssetUrl(baseUrl, entry.previewPath)
                    if (previewUrl.isNotBlank()) {
                        AsyncImage(
                            model = previewUrl,
                            imageLoader = ThemeStoreClient.imageLoader(context),
                            contentDescription = entry.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Text("作者: ${entry.author} · v${entry.version} · 下载 ${entry.downloads}", style = MaterialTheme.typography.labelMedium)
                    if (entry.description.isNotBlank()) {
                        Text(entry.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (entry.changelog.isNotBlank()) {
                        Text("更新日志:\n${entry.changelog}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = applyingId == null && downloadingOnlyId == null,
                    onClick = {
                        scope.launch {
                            applyingId = entry.id
                            val downloaded = ThemeStoreClient.downloadThemePackage(context, baseUrl, entry)
                            downloaded.onSuccess { file ->
                                val savedItem = withContext(Dispatchers.IO) {
                                    LocalThemeLibrary.saveFromFile(
                                        context = context,
                                        sourceFile = file,
                                        id = entry.id,
                                        name = entry.name,
                                        author = entry.author,
                                        version = entry.version,
                                        previewUrl = ThemeStoreClient.resolveAssetUrl(baseUrl, entry.previewPath),
                                        adaptive = entry.adaptive,
                                    )
                                }
                                onSavedThemesChanged(withContext(Dispatchers.IO) { LocalThemeLibrary.list(context) })
                                ThemePackageApplier.applyFromFile(
                                    context = context,
                                    packageFile = LocalThemeLibrary.packageFile(context, savedItem),
                                    themeId = entry.id,
                                    themeName = entry.name,
                                )
                                    .onSuccess { updated ->
                                        onConfigApplied(updated)
                                        Toast.makeText(context, "已保存并应用「${entry.name}」，请强行停止并重启 KernelSU 生效", Toast.LENGTH_LONG).show()
                                        selectedEntry = null
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "解析主题包失败: ${it.message}", Toast.LENGTH_LONG).show()
                                    }
                            }.onFailure {
                                Toast.makeText(context, "下载失败: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                            applyingId = null
                        }
                    },
                ) {
                    if (applyingId == entry.id) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("应用中...")
                    } else {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("下载并应用")
                    }
                }
            },
            dismissButton = {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        enabled = applyingId == null && downloadingOnlyId == null,
                        onClick = { selectedEntry = null },
                    ) {
                        Text("关闭")
                    }
                    if (localSavedItem != null) {
                        FilledTonalButton(
                            enabled = applyingId == null && downloadingOnlyId == null,
                            onClick = {
                                scope.launch {
                                    applyingId = entry.id
                                    val file = LocalThemeLibrary.packageFile(context, localSavedItem)
                                    ThemePackageApplier.applyFromFile(
                                        context = context,
                                        packageFile = file,
                                        themeId = localSavedItem.id,
                                        themeName = localSavedItem.name,
                                    )
                                        .onSuccess { updated ->
                                            onConfigApplied(updated)
                                            Toast.makeText(context, "已直接应用「${localSavedItem.name}」，请重启 KernelSU 生效", Toast.LENGTH_LONG).show()
                                            selectedEntry = null
                                        }
                                        .onFailure {
                                            Toast.makeText(context, "应用失败: ${it.message}", Toast.LENGTH_LONG).show()
                                        }
                                    applyingId = null
                                }
                            },
                        ) {
                            Text("应用")
                        }
                    } else {
                        OutlinedButton(
                            enabled = applyingId == null && downloadingOnlyId == null,
                            onClick = {
                                scope.launch {
                                    downloadingOnlyId = entry.id
                                    val downloaded = ThemeStoreClient.downloadThemePackage(context, baseUrl, entry)
                                    downloaded.onSuccess { file ->
                                        val latest = withContext(Dispatchers.IO) {
                                            LocalThemeLibrary.saveFromFile(
                                                context = context,
                                                sourceFile = file,
                                                id = entry.id,
                                                name = entry.name,
                                                author = entry.author,
                                                version = entry.version,
                                                previewUrl = ThemeStoreClient.resolveAssetUrl(baseUrl, entry.previewPath),
                                                adaptive = entry.adaptive,
                                            )
                                            LocalThemeLibrary.list(context)
                                        }
                                        onSavedThemesChanged(latest)
                                        Toast.makeText(context, "已下载「${entry.name}」到已下载列表", Toast.LENGTH_SHORT).show()
                                        selectedEntry = null
                                    }.onFailure {
                                        Toast.makeText(context, "下载失败: ${it.message}", Toast.LENGTH_LONG).show()
                                    }
                                    downloadingOnlyId = null
                                }
                            },
                        ) {
                            if (downloadingOnlyId == entry.id) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("下载中...")
                            } else {
                                Text("仅下载")
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ThemeCard(
    entry: ThemeStoreEntry,
    previewUrl: String,
    isApplied: Boolean,
    isDownloaded: Boolean,
    batchMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        modifier = if (batchMode && isSelected) {
            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
        } else {
            Modifier
        },
        colors = CardDefaults.cardColors(
            containerColor = when {
                batchMode && isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                isApplied -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (previewUrl.isNotBlank()) {
                    AsyncImage(
                        model = previewUrl,
                        imageLoader = ThemeStoreClient.imageLoader(LocalContext.current),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (isApplied) {
                    Text(
                        text = "使用中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                } else if (isDownloaded) {
                    Text(
                        text = "已下载",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .background(Color(0xFF2E7D32).copy(alpha = 0.88f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (entry.adaptive) {
                    Text(
                        text = "自适应",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (batchMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else Color.Black.copy(alpha = 0.45f)
                            )
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.author} · ↓${entry.downloads}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ThemeSettingsTab(
    config: ActiveThemeConfig,
    onUpdateConfig: (ActiveThemeConfig) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    val colorPresets = remember {
        listOf(
            0 to "动态",
            Color(0xFF4F6BFF).toArgb() to "海蓝",
            Color(0xFFE91E63).toArgb() to "樱粉",
            Color(0xFF9C27B0).toArgb() to "紫罗兰",
            Color(0xFF009688).toArgb() to "青翠",
            Color(0xFFFF9800).toArgb() to "琥珀",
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

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            LsposedStatusCard()
        }
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("启用 LSPosed 主题接管", style = MaterialTheme.typography.titleMedium)
                        Text("在 KernelSU 进程中注入主题色彩、背景与覆盖配置", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null)
                        Text("色彩模式与主题色", style = MaterialTheme.typography.titleMedium)
                    }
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
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        colorPresets.forEach { (argb, label) ->
                            val selected = config.keyColor == argb
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { onUpdateConfig(config.copy(keyColor = argb)) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (argb == 0) MaterialTheme.colorScheme.primary else Color(argb))
                                        .then(
                                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Text("自定义背景与卡片透明度", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { bgPicker.launch(arrayOf("image/*")) }) {
                            Text(if (config.hasBackground) "更换背景图" else "选择背景图")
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
                    Text("卡片不透明度: ${config.cardBackgroundAlphaPercent}%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.cardBackgroundAlphaPercent.toFloat(),
                        onValueChange = { onUpdateConfig(config.copy(cardBackgroundAlphaPercent = it.roundToInt())) },
                        valueRange = 15f..100f,
                    )
                    Text("背景模糊强度: ${config.customBackgroundBlurPercent}%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.customBackgroundBlurPercent.toFloat(),
                        onValueChange = { onUpdateConfig(config.copy(customBackgroundBlurPercent = it.roundToInt())) },
                        valueRange = 0f..100f,
                    )
                    Text("背景遮罩明暗: ${config.customBackgroundScrimPercent}%", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = config.customBackgroundScrimPercent.toFloat(),
                        onValueChange = { onUpdateConfig(config.copy(customBackgroundScrimPercent = it.roundToInt())) },
                        valueRange = -80f..80f,
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("界面效果覆写", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("启用实时模糊 (Blur)")
                        Switch(
                            checked = config.enableBlur ?: false,
                            onCheckedChange = { onUpdateConfig(config.copy(enableBlur = it)) },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("悬浮底栏 (Floating BottomBar)")
                        Switch(
                            checked = config.enableFloatingBottomBar ?: false,
                            onCheckedChange = { onUpdateConfig(config.copy(enableFloatingBottomBar = it)) },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ThemeConfigStore.clearBackground(context)
                            onUpdateConfig(ActiveThemeConfig(enabled = config.enabled))
                            Toast.makeText(context, "已重置所有主题配置", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("重置为默认外观")
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedThemesTab(
    config: ActiveThemeConfig,
    themes: List<SavedThemeItem>,
    onThemesChanged: (List<SavedThemeItem>) -> Unit,
    onConfigApplied: (ActiveThemeConfig) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (themes.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("暂无已下载的主题", style = MaterialTheme.typography.titleMedium)
                Text(
                    "从“主题商店”下载或通过右上角导入 .ksutheme / .zip 主题包后，会自动保存在这里方便切换与删除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredThemes = remember(themes, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) themes
        else themes.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.author.contains(q, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            placeholder = { Text("搜索已下载主题名称 / 作者 (${themes.size})") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = null)
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
        )
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(filteredThemes.size, key = { filteredThemes[it].fileName }) { index ->
                val item = filteredThemes[index]
            val isActive = config.appliedThemeId == item.id
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 84.dp, height = 56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.previewUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.previewUrl,
                                imageLoader = ThemeStoreClient.imageLoader(context),
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Rounded.Palette, contentDescription = null)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sizeMb = item.sizeBytes / (1024f * 1024f)
                        val sizeText = if (sizeMb >= 1f) String.format(Locale.US, "%.1f MB", sizeMb)
                        else "${(item.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                        val authorText = item.author.ifBlank { "本地导入" }
                        Text(
                            text = "$authorText · v${item.version} · $sizeText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isActive) {
                            Text(
                                text = "当前正在使用",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val file = LocalThemeLibrary.packageFile(context, item)
                                    ThemePackageApplier.applyFromFile(context, file, item.id, item.name)
                                        .onSuccess { updated ->
                                            onConfigApplied(updated)
                                            Toast.makeText(context, "已切换为「${item.name}」，请重启 KernelSU 生效", Toast.LENGTH_LONG).show()
                                        }
                                        .onFailure {
                                            Toast.makeText(context, "切换失败: ${it.message}", Toast.LENGTH_LONG).show()
                                        }
                                }
                            },
                        ) {
                            Text(if (isActive) "重应用" else "应用")
                        }
                        IconButton(
                            onClick = {
                                val remaining = LocalThemeLibrary.delete(context, item)
                                onThemesChanged(remaining)
                                Toast.makeText(context, "已删除「${item.name}」", Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "删除")
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
internal fun LsposedStatusCard() {
    val active = remember { ModuleStatus.isModuleActive() }
    val xposedVersion = remember { ModuleStatus.getXposedVersion() }

    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (active) "LSPosed 模块已激活" else "LSPosed 模块未激活",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val sub = if (active) {
                    "Xposed API $xposedVersion · 主题接管已就绪"
                } else {
                    "请在 LSPosed 管理器中启用本模块并勾选 KernelSU 作用域"
                }
                Text(text = sub, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun launchKernelSU(context: android.content.Context) {
    val pm = context.packageManager
    val intent = pm.getLaunchIntentForPackage("me.weishu.kernelsu")
        ?: pm.getLaunchIntentForPackage("me.weishu.kernelsu.pr")
    if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        context.startActivity(intent)
    } else {
        Toast.makeText(context, "未找到已安装的 KernelSU", Toast.LENGTH_SHORT).show()
    }
}
