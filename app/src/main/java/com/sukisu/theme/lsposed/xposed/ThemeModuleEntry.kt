package com.sukisu.theme.lsposed.xposed

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.ThemeConfigStore
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import kotlinx.serialization.json.Json
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class ThemeModuleEntry : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        private const val TAG = "KsuThemeLSPosed"
        private val TARGET_PACKAGES = setOf("me.weishu.kernelsu", "me.weishu.kernelsu.pr")
        private val json = Json { ignoreUnknownKeys = true }
        private val ioExecutor = Executors.newSingleThreadExecutor()
        private val settingsPrefsSet = Collections.newSetFromMap(WeakHashMap<SharedPreferences, Boolean>())

        @Volatile
        var moduleApkPath: String = ""
            private set

        @Volatile
        var isHostTablet: Boolean = false
            private set

        @Volatile
        var isHostSystemDark: Boolean = false
            private set

        @Volatile
        var currentPageIndex: Int = 0
            private set

        @Volatile
        var currentPageFraction: Float = 0f
            private set

        @Volatile
        var currentTiltX: Float = 0f
            private set

        @Volatile
        var currentTiltY: Float = 0f
            private set

        @Volatile
        private var activeMainActivityRef: java.lang.ref.WeakReference<Activity>? = null

        @Volatile
        private var activeEntryRef: java.lang.ref.WeakReference<ThemeModuleEntry>? = null

        private const val ID_BG_IMAGE = 0x7F0A1001
        private const val ID_BG_GRATING = 0x7F0A1002
        private const val ID_BG_SCRIM = 0x7F0A1003
        private const val ID_BG_TOP = 0x7F0A1004
        private const val ID_BG_BOTTOM = 0x7F0A1005
        private const val ID_LSPOSED_TAB = 0x7F0A1006
        private const val ID_LSPOSED_BOOKMARK = 0x7F0A1007
        private const val ID_STATUS_PARTICLE = 0x7F0A1008
        private const val ID_SECRET_LAB = 0x7F0A1009

        fun currentActivity(): Activity? = activeMainActivityRef?.get()

        fun updateStatusCardBounds(left: Float, top: Float, right: Float, bottom: Float) = Unit

        fun onPagerScrolled(page: Int, fraction: Float) {
            if (page !in 0..3) return
            val prevPage = currentPageIndex
            val prevFrac = currentPageFraction
            if (prevPage == page && kotlin.math.abs(prevFrac - fraction) < 0.002f) return
            currentPageIndex = page
            currentPageFraction = fraction
            val activity = activeMainActivityRef?.get() ?: return
            val cfg = cachedConfig ?: return
            if (!cfg.enabled) return
            activity.runOnUiThread {
                val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return@runOnUiThread
                val container = contentRoot.findViewWithTag<FrameLayout>("ksu_theme_bg_container") ?: return@runOnUiThread
                val imageView = container.findViewById<ImageView>(ID_BG_IMAGE)
                if (imageView != null) {
                    applyWallpaperTransform(imageView, cfg)
                }
                if (prevPage != page) {
                    XposedBridge.log("$TAG: onPagerScrolled $prevPage -> $page (slots=${cfg.pageBackgroundSlots})")
                    if (cfg.pageBackgroundSlots.isNotEmpty()) {
                        activeEntryRef?.get()?.attachOrUpdateBackgroundLayer(activity, cfg)
                    }
                    activeEntryRef?.get()?.updateStatusCardParticles(activity, cfg)
                }
            }
        }

        private fun applyWallpaperTransform(imageView: ImageView, cfg: ActiveThemeConfig) {
            val parallaxOn = cfg.enableWallpaperParallax
            val tiltOn = parallaxOn || (cfg.enableGratingWallpaper && cfg.gratingTiltParallax)
            if (!tiltOn) {
                imageView.scaleX = 1f
                imageView.scaleY = 1f
                imageView.translationX = 0f
                imageView.translationY = 0f
                return
            }
            val density = imageView.resources.displayMetrics.density
            val strengthFactor = if (parallaxOn) (cfg.wallpaperParallaxStrength.coerceIn(10, 100) / 100f) else 0.5f
            val maxShiftPx = (20f + 42f * strengthFactor) * density
            val extraScale = 1f + ((maxShiftPx * 2.2f) / imageView.width.coerceAtLeast(720).toFloat()).coerceIn(0.08f, 0.28f)
            val pageShiftX = if (parallaxOn) -((currentPageIndex + currentPageFraction).coerceIn(0f, 3f) - 1.5f) * (maxShiftPx * 0.35f) else 0f
            val shiftX = (currentTiltX * maxShiftPx * 0.85f) + pageShiftX
            val shiftY = currentTiltY * maxShiftPx * 0.85f
            imageView.scaleX = extraScale
            imageView.scaleY = extraScale
            imageView.translationX = shiftX
            imageView.translationY = shiftY
        }

        fun detectTablet(context: Context): Boolean {
            val cfg = context.resources.configuration
            val tablet = cfg.smallestScreenWidthDp >= 600 || cfg.screenWidthDp >= 840
            isHostTablet = tablet
            isHostSystemDark = (cfg.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            return tablet
        }

        @Volatile
        var cachedConfig: ActiveThemeConfig? = null
            private set

        @Volatile
        var customTypeface: Typeface? = null
            private set

        @Volatile
        private var lastLoadedFontAt: Long = -1L

        @Volatile
        private var lastResumedConfigAt: Long = -1L

        private val inTypefaceHook = ThreadLocal<Boolean>()

        @Volatile
        private var lastConfigLoadMs: Long = 0L

        fun getConfig(context: Context?, forceReload: Boolean = false): ActiveThemeConfig? {
            val now = System.currentTimeMillis()
            val current = cachedConfig
            if (!forceReload && current != null && now - lastConfigLoadMs < 2_000L) {
                return current
            }

            // 1. Primary: XSharedPreferences (works across Android 11+ package visibility)
            val fromPrefs = runCatching {
                val xprefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.PREFS_NAME)
                xprefs.reload()
                val text = xprefs.getString(ThemeConfigStore.KEY_CONFIG_JSON, null)
                if (!text.isNullOrBlank()) {
                    json.decodeFromString(ActiveThemeConfig.serializer(), text)
                } else null
            }.getOrNull()

            if (fromPrefs != null) {
                cachedConfig = fromPrefs
                lastConfigLoadMs = now
                XposedBridge.log("$TAG: Loaded config via XSharedPreferences (enabled=${fromPrefs.enabled}, mode=${fromPrefs.themeMode}, keyColor=${fromPrefs.keyColor}, hasBg=${fromPrefs.hasBackground})")
                return fromPrefs
            }

            // 2. Fallback: ContentProvider
            val ctx = context ?: return current
            return runCatching {
                ctx.contentResolver.openInputStream(ThemeConfigStore.CONFIG_URI)?.use { stream ->
                    val text = stream.bufferedReader().readText()
                    json.decodeFromString(ActiveThemeConfig.serializer(), text)
                }
            }.onSuccess { loaded ->
                if (loaded != null) {
                    cachedConfig = loaded
                    lastConfigLoadMs = now
                    XposedBridge.log("$TAG: Loaded config via ContentProvider")
                }
            }.onFailure {
                XposedBridge.log("$TAG: Failed to read config: ${it.message}")
            }.getOrNull() ?: current
        }
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        moduleApkPath = startupParam.modulePath
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == "com.ksu.bainiao") {
            hookSelfStatus(lpparam.classLoader)
            return
        }
        if (lpparam.packageName == "com.android.shell" || lpparam.packageName == "org.lsposed.manager") {
            runCatching { hookLsposedSwipeBack(lpparam.packageName) }
            return
        }
        if (lpparam.packageName !in TARGET_PACKAGES) return
        XposedBridge.log("$TAG: Loaded into ${lpparam.packageName}")

        val initialCfg = getConfig(null, forceReload = true)

        runCatching { HiddenApiBypass.addHiddenApiExemptions("") }

        runCatching { hookApplication(lpparam.classLoader) }
        runCatching { hookSharedPreferences(lpparam.classLoader) }
        runCatching { hookResources(lpparam.classLoader, lpparam.packageName) }
        runCatching { hookCosmeticDeviceInfo(lpparam.classLoader, lpparam.packageName) }
        if (initialCfg?.hasCustomFont == true || (initialCfg?.customFontWeight ?: 0) > 0) {
            runCatching { hookTypeface() }
        }
        runCatching { hookMainActivity(lpparam.classLoader, lpparam.packageName) }

        runCatching {
            DexKitThemeHook.install(lpparam)
        }.onFailure {
            XposedBridge.log("$TAG: DexKitThemeHook init error: ${it.message}")
        }
    }

    private fun hookSelfStatus(classLoader: ClassLoader) {
        val statusClass = XposedHelpers.findClassIfExists(
            "com.sukisu.theme.lsposed.xposed.ModuleStatus",
            classLoader
        ) ?: return
        XposedHelpers.findAndHookMethod(statusClass, "isModuleActive", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                param.result = true
            }
        })
        XposedHelpers.findAndHookMethod(statusClass, "getXposedVersion", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                param.result = XposedBridge.getXposedVersion()
            }
        })
        XposedBridge.log("$TAG: Self-status hook active")
    }

    private fun hookApplication(classLoader: ClassLoader) {
        XposedHelpers.findAndHookMethod(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val app = param.thisObject as? Application ?: return
                    val cfg = getConfig(app)
                    if (cfg != null && cfg.enabled && cfg.hasCustomFont) {
                        ensureCustomFontLoaded(app, cfg)
                    }
                }
            }
        )
    }

    private fun hookSharedPreferences(classLoader: ClassLoader) {
        val spHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val name = param.args[0] as? String
                val prefs = param.result as? SharedPreferences ?: return
                if (name == "settings") {
                    settingsPrefsSet.add(prefs)
                }
            }
        }
        XposedHelpers.findAndHookMethod(
            ContextWrapper::class.java,
            "getSharedPreferences",
            String::class.java,
            Int::class.javaPrimitiveType,
            spHook
        )
        XposedHelpers.findClassIfExists("android.app.ContextImpl", classLoader)?.let { ctxImpl ->
            runCatching {
                XposedHelpers.findAndHookMethod(
                    ctxImpl,
                    "getSharedPreferences",
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    spHook
                )
            }
        }

        val prefsImplClass = XposedHelpers.findClassIfExists("android.app.SharedPreferencesImpl", classLoader)
            ?: return

        fun isSettingsPrefs(thisObj: Any): Boolean {
            if (thisObj in settingsPrefsSet) return true
            val file = runCatching { XposedHelpers.getObjectField(thisObj, "mFile") as? java.io.File }.getOrNull()
            return file?.name == "settings.xml"
        }

        XposedHelpers.findAndHookMethod(
            prefsImplClass,
            "getInt",
            String::class.java,
            Int::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!isSettingsPrefs(param.thisObject)) return
                    val cfg = cachedConfig?.takeIf { it.enabled } ?: return
                    when (param.args[0] as? String) {
                        "color_mode" -> if (cfg.overrideColorSettings) param.result = cfg.themeMode
                        "key_color" -> if (cfg.overrideColorSettings) param.result = cfg.keyColor
                        "coui_key_color" -> if (cfg.overrideColorSettings) cfg.couiKeyColor?.let { param.result = it }
                        "pager_interception_mode" -> cfg.pagerInterceptionMode?.let { param.result = it }
                        "module_description_max_lines" -> cfg.moduleDescriptionMaxLines?.let { param.result = it }
                    }
                }
            }
        )

        XposedHelpers.findAndHookMethod(
            prefsImplClass,
            "getBoolean",
            String::class.java,
            Boolean::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!isSettingsPrefs(param.thisObject)) return
                    val cfg = cachedConfig?.takeIf { it.enabled } ?: return
                    when (param.args[0] as? String) {
                        "miuix_monet" -> if (cfg.overrideColorSettings) param.result = cfg.miuixMonet
                        "enable_blur" -> cfg.enableBlur?.let { param.result = it }
                        "enable_progressive_blur" -> cfg.enableProgressiveBlur?.let { param.result = it }
                        "enable_floating_bottom_bar" -> (cfg.enableFloatingBottomBar ?: if (cfg.uiMode == "coui") true else null)?.let { param.result = it }
                        "enable_floating_bottom_bar_blur" -> (cfg.enableFloatingBottomBarBlur ?: if (cfg.uiMode == "coui") true else null)?.let { param.result = it }
                        "enable_navigation_badge" -> cfg.enableNavigationBadge?.let { param.result = it }
                        "enable_predictive_back" -> cfg.enablePredictiveBack?.let { param.result = it }
                        "enable_swipe_dismiss" -> cfg.enableSwipeDismiss?.let { param.result = it }
                        "nav_rail_expanded" -> cfg.navigationRailExpanded?.let { param.result = it }
                    }
                }
            }
        )

        XposedHelpers.findAndHookMethod(
            prefsImplClass,
            "getString",
            String::class.java,
            String::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!isSettingsPrefs(param.thisObject)) return
                    val cfg = cachedConfig?.takeIf { it.enabled } ?: return
                    when (param.args[0] as? String) {
                        "ui_mode" -> cfg.uiMode?.let { param.result = if (it == "coui") "material" else it }
                        "color_style" -> if (cfg.overrideColorSettings) param.result = cfg.colorStyle
                        "color_spec" -> if (cfg.overrideColorSettings) param.result = cfg.colorSpec
                    }
                }
            }
        )

        XposedHelpers.findAndHookMethod(
            prefsImplClass,
            "getFloat",
            String::class.java,
            Float::class.javaPrimitiveType,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!isSettingsPrefs(param.thisObject)) return
                    val cfg = cachedConfig?.takeIf { it.enabled } ?: return
                    if (param.args[0] == "page_scale") {
                        if (cfg.deviceAdaptiveEnabled && isHostTablet) {
                            param.result = cfg.tabletPageScale
                        } else {
                            cfg.pageScale?.let { param.result = it }
                        }
                    }
                }
            }
        )
    }

    private val resEntryNameCache = java.util.concurrent.ConcurrentHashMap<Int, String>()

    private fun hookResources(classLoader: ClassLoader, targetPackage: String) {
        val resClass = android.content.res.Resources::class.java
        val textHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val id = param.args[0] as? Int ?: return
                if ((id ushr 24) != 0x7f) return
                val cfg = cachedConfig?.takeIf { it.enabled && it.enableCustomTexts } ?: return
                val res = param.thisObject as? android.content.res.Resources ?: return

                val entryName = resEntryNameCache[id] ?: runCatching {
                    val pkg = res.getResourcePackageName(id)
                    if (pkg == targetPackage) res.getResourceEntryName(id) else ""
                }.getOrDefault("").also { resEntryNameCache[id] = it }

                if (entryName.isEmpty()) return
                val replacement = resolveCustomText(cfg, entryName)
                if (replacement != null) {
                    param.result = replacement
                }
            }
        }
        runCatching {
            XposedHelpers.findAndHookMethod(resClass, "getString", Int::class.javaPrimitiveType, textHook)
            XposedHelpers.findAndHookMethod(resClass, "getText", Int::class.javaPrimitiveType, textHook)
        }.onFailure {
            XposedBridge.log("$TAG: hookResources failed: ${it.message}")
        }
    }

    private fun resolveCustomText(cfg: ActiveThemeConfig, entryName: String): String? {
        val t = cfg.customTexts
        return when (entryName) {
            "app_name" -> cfg.customHomeTitle.ifBlank { t["home.title"] }
                ?.takeIf { it.isNotBlank() }
            "home" -> t["page.home"]
            "superuser" -> t["page.superuser"] ?: t["home.stats_superuser"]
            "module" -> t["page.modules"] ?: t["home.stats_module"]
            "settings" -> t["page.settings"]
            "home_working" -> if (cfg.hideHomeCardStatusText) "" else (
                t["home.status_working"] ?: t["home.working"] ?: t["status_working"] ?: t["home_working"]
                )
            "home_manager_version" -> t["home.info_manager_version"]
            "home_kernel" -> t["home.info_kernel"]
            "home_device_model" -> t["home.info_device_model"]
            "home_fingerprint" -> t["home.info_fingerprint"]
            "home_selinux_status" -> t["home.info_selinux"]
            "home_seccomp_status" -> t["home.info_seccomp"]
            "selinux_status_enforcing", "selinux_status_permissive", "selinux_status_disabled", "selinux_status_unknown" ->
                cfg.customSelinuxStatus.takeIf { it.isNotBlank() }
            "seccomp_status_filter", "seccomp_status_filtering", "seccomp_status_strict", "seccomp_status_disabled", "seccomp_status_not_supported", "seccomp_status_unknown" ->
                cfg.customSeccompStatus.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    private fun applyBuildCosmetics(cfg: ActiveThemeConfig) {
        if (!cfg.enabled) return
        if (cfg.customDeviceModel.isNotBlank()) {
            val trimmed = cfg.customDeviceModel.trim()
            val spaceIdx = trimmed.indexOf(' ')
            if (spaceIdx > 0) {
                runCatching {
                    XposedHelpers.setStaticObjectField(Build::class.java, "BRAND", "")
                    XposedHelpers.setStaticObjectField(Build::class.java, "MANUFACTURER", trimmed.substring(0, spaceIdx))
                    XposedHelpers.setStaticObjectField(Build::class.java, "MODEL", trimmed.substring(spaceIdx + 1).trim())
                }
            } else {
                runCatching {
                    XposedHelpers.setStaticObjectField(Build::class.java, "BRAND", "")
                    XposedHelpers.setStaticObjectField(Build::class.java, "MANUFACTURER", "")
                    XposedHelpers.setStaticObjectField(Build::class.java, "MODEL", trimmed)
                }
            }
        }
        if (cfg.customFingerprint.isNotBlank()) {
            runCatching {
                XposedHelpers.setStaticObjectField(Build::class.java, "FINGERPRINT", cfg.customFingerprint.trim())
            }
        }
    }

    private fun hookCosmeticDeviceInfo(classLoader: ClassLoader, targetPackage: String) {
        cachedConfig?.let { applyBuildCosmetics(it) }

        // Kernel version display override (Os.uname().release)
        runCatching {
            XposedHelpers.findAndHookMethod(
                android.system.Os::class.java,
                "uname",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val cfg = cachedConfig?.takeIf { it.enabled && it.customKernelVersion.isNotBlank() } ?: return
                        val u = param.result as? android.system.StructUtsname ?: return
                        param.result = android.system.StructUtsname(
                            u.sysname,
                            u.nodename,
                            cfg.customKernelVersion.trim(),
                            u.version,
                            u.machine
                        )
                    }
                }
            )
        }

        // Manager version display override (PackageManager.getPackageInfo)
        val pmHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val cfg = cachedConfig?.takeIf { it.enabled && it.customManagerVersion.isNotBlank() } ?: return
                val pkg = param.args.firstOrNull() as? String ?: return
                if (pkg != targetPackage) return
                val pi = param.result as? android.content.pm.PackageInfo ?: return
                pi.versionName = cfg.customManagerVersion.trim()
            }
        }
        runCatching {
            val apmClass = XposedHelpers.findClassIfExists("android.app.ApplicationPackageManager", classLoader)
            if (apmClass != null) {
                XposedHelpers.findAndHookMethod(apmClass, "getPackageInfo", String::class.java, Int::class.javaPrimitiveType, pmHook)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    XposedHelpers.findAndHookMethod(
                        apmClass,
                        "getPackageInfo",
                        String::class.java,
                        android.content.pm.PackageManager.PackageInfoFlags::class.java,
                        pmHook
                    )
                }
            }
        }
    }

    private fun hookTypeface() {
        val tfClass = Typeface::class.java
        fun isDefaultFamily(tf: Typeface?): Boolean =
            tf == null || tf === Typeface.DEFAULT || tf === Typeface.DEFAULT_BOLD || tf === Typeface.SANS_SERIF

        runCatching {
            XposedHelpers.findAndHookMethod(
                tfClass,
                "create",
                Typeface::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (inTypefaceHook.get() == true) return
                        val custom = customTypeface ?: return
                        val cfg = cachedConfig?.takeIf { it.enabled && it.hasCustomFont } ?: return
                        val family = param.args[0] as? Typeface
                        if (!isDefaultFamily(family)) return
                        val style = param.args[1] as? Int ?: Typeface.NORMAL
                        inTypefaceHook.set(true)
                        try {
                            param.result = Typeface.create(custom, style)
                        } finally {
                            inTypefaceHook.set(false)
                        }
                    }
                }
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    tfClass,
                    "create",
                    Typeface::class.java,
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (inTypefaceHook.get() == true) return
                            val custom = customTypeface ?: return
                            val cfg = cachedConfig?.takeIf { it.enabled && it.hasCustomFont } ?: return
                            val family = param.args[0] as? Typeface
                            if (!isDefaultFamily(family)) return
                            val weight = param.args[1] as? Int ?: 400
                            val italic = param.args[2] as? Boolean ?: false
                            inTypefaceHook.set(true)
                            try {
                                param.result = Typeface.create(custom, weight, italic)
                            } finally {
                                inTypefaceHook.set(false)
                            }
                        }
                    }
                )
            }
        }
        runCatching {
            XposedHelpers.findAndHookMethod(
                tfClass,
                "create",
                String::class.java,
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (inTypefaceHook.get() == true) return
                        val cfg = cachedConfig?.takeIf { it.enabled && (it.hasCustomFont || it.customFontWeight > 0) } ?: return
                        val name = param.args[0] as? String
                        if (name != null && !name.startsWith("sans-serif")) return
                        val style = param.args[1] as? Int ?: Typeface.NORMAL
                        val baseTf = customTypeface
                        inTypefaceHook.set(true)
                        try {
                            if (cfg.customFontWeight > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val src = baseTf ?: Typeface.DEFAULT
                                val italic = (style and Typeface.ITALIC) != 0
                                val w = if ((style and Typeface.BOLD) != 0) {
                                    (cfg.customFontWeight + 150).coerceIn(100, 900)
                                } else {
                                    cfg.customFontWeight.coerceIn(100, 900)
                                }
                                param.result = Typeface.create(src, w, italic)
                            } else if (baseTf != null) {
                                param.result = Typeface.create(baseTf, style)
                            }
                        } finally {
                            inTypefaceHook.set(false)
                        }
                    }
                }
            )
        }
        runCatching {
            XposedHelpers.findAndHookMethod(
                android.graphics.Paint::class.java,
                "setTypeface",
                Typeface::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (inTypefaceHook.get() == true) return
                        val cfg = cachedConfig?.takeIf { it.enabled && (it.hasCustomFont || it.customFontWeight > 0) } ?: return
                        val tf = param.args[0] as? Typeface
                        if (!isDefaultFamily(tf)) return
                        val baseTf = customTypeface
                        if (cfg.customFontWeight > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            inTypefaceHook.set(true)
                            try {
                                val src = baseTf ?: tf ?: Typeface.DEFAULT
                                val italic = tf?.isItalic == true
                                param.args[0] = Typeface.create(src, cfg.customFontWeight.coerceIn(100, 900), italic)
                            } finally {
                                inTypefaceHook.set(false)
                            }
                        } else if (baseTf != null) {
                            param.args[0] = baseTf
                        }
                    }
                }
            )
        }
    }

    private fun ensureCustomFontLoaded(context: Context, cfg: ActiveThemeConfig) {
        if (!cfg.enabled || !cfg.hasCustomFont) {
            customTypeface = null
            lastLoadedFontAt = -1L
            return
        }
        if (customTypeface != null && lastLoadedFontAt == cfg.updatedAt) return
        val cacheFile = java.io.File(context.cacheDir, "ksu_custom_font.ttf")
        val metaFile = java.io.File(context.cacheDir, "ksu_custom_font.ver")
        val cachedVer = if (metaFile.isFile) runCatching { metaFile.readText().trim().toLong() }.getOrDefault(-1L) else -1L
        if (cacheFile.isFile && cacheFile.length() > 0L && cachedVer == cfg.updatedAt) {
            val loaded = runCatching { Typeface.createFromFile(cacheFile) }.getOrNull()
            if (loaded != null) {
                customTypeface = loaded
                lastLoadedFontAt = cfg.updatedAt
                return
            }
        }
        val loaded = runCatching {
            val xprefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.PREFS_NAME)
            xprefs.reload()
            val chunkCount = xprefs.getInt(ThemeConfigStore.KEY_FONT_CHUNK_COUNT, 0)
            if (chunkCount > 0) {
                cacheFile.outputStream().use { out ->
                    for (i in 0 until chunkCount) {
                        val cp = XSharedPreferences("com.ksu.bainiao", "${ThemeConfigStore.FONT_PREFS_PREFIX}$i")
                        cp.reload()
                        val b64 = cp.getString(ThemeConfigStore.KEY_FONT_CHUNK_DATA, null)
                            ?: error("Missing font chunk $i")
                        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                        out.write(bytes)
                    }
                }
            } else {
                context.contentResolver.openInputStream(ThemeConfigStore.FONT_URI)?.use { input ->
                    cacheFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (cacheFile.isFile && cacheFile.length() > 0L) {
                metaFile.writeText(cfg.updatedAt.toString())
                Typeface.createFromFile(cacheFile)
            } else null
        }.getOrNull()
        if (loaded != null) {
            customTypeface = loaded
            lastLoadedFontAt = cfg.updatedAt
            XposedBridge.log("$TAG: Loaded custom font (${cacheFile.length()} bytes)")
        }
    }

    private fun hookMainActivity(classLoader: ClassLoader, packageName: String) {
        val mainActivityClass = XposedHelpers.findClassIfExists("me.weishu.kernelsu.ui.MainActivity", classLoader)
            ?: return

        runCatching {
            XposedHelpers.findAndHookMethod(
                ContextWrapper::class.java,
                "attachBaseContext",
                Context::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (param.thisObject.javaClass.name != "me.weishu.kernelsu.ui.MainActivity") return
                        val base = param.args[0] as? Context ?: return
                        val cfg = getConfig(base, forceReload = true) ?: return
                        if (!cfg.enabled) return
                        if (cfg.hasCustomFont || cfg.customFontWeight > 0) {
                            ensureCustomFontLoaded(base, cfg)
                        }
                        if (kotlin.math.abs(cfg.customFontScale - 1.0f) > 0.01f) {
                            val newCfg = android.content.res.Configuration(base.resources.configuration)
                            newCfg.fontScale = (newCfg.fontScale * cfg.customFontScale).coerceIn(0.6f, 2.0f)
                            param.args[0] = base.createConfigurationContext(newCfg)
                        }
                    }
                }
            )
        }

        XposedHelpers.findAndHookMethod(
            mainActivityClass,
            "onCreate",
            Bundle::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as Activity
                    detectTablet(activity)
                    getConfig(activity.applicationContext, forceReload = true)
                    ioExecutor.execute {
                        runCatching {
                            activity.contentResolver.call(
                                ThemeConfigStore.CONFIG_URI,
                                "report_hook",
                                packageName,
                                null
                            )
                        }
                    }
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as Activity
                    activeEntryRef = java.lang.ref.WeakReference(this@ThemeModuleEntry)
                    activeMainActivityRef = java.lang.ref.WeakReference(activity)
                    val cfg = getConfig(activity.applicationContext) ?: return
                    if (!cfg.enabled) return
                    applyStatusBarIconMode(activity, cfg)
                    if (cfg.hasBackground || cfg.useDeviceWallpaper || cfg.hasTopAtmosphere || cfg.hasBottomBarTrim || cfg.pageBackgroundSlots.isNotEmpty() || cfg.enableGratingWallpaper) {
                        attachOrUpdateBackgroundLayer(activity, cfg)
                    }
                    updateStatusCardParticles(activity, cfg)
                    hookMainActivitySwipeToLsposed(activity)
                }
            }
        )

        XposedHelpers.findAndHookMethod(
            Activity::class.java,
            "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (activity.javaClass.name != "me.weishu.kernelsu.ui.MainActivity") return
                    activeEntryRef = java.lang.ref.WeakReference(this@ThemeModuleEntry)
                    activeMainActivityRef = java.lang.ref.WeakReference(activity)
                    detectTablet(activity)
                    val cfg = getConfig(activity.applicationContext, forceReload = true) ?: return
                    if (lastResumedConfigAt != -1L && lastResumedConfigAt != cfg.updatedAt && (cfg.uiMode == "material" || cfg.uiMode == "coui")) {
                        lastResumedConfigAt = cfg.updatedAt
                        activity.recreate()
                        return
                    }
                    lastResumedConfigAt = cfg.updatedAt
                    if (cfg.enabled) {
                        applyBuildCosmetics(cfg)
                        applyStatusBarIconMode(activity, cfg)
                        ensureCustomFontLoaded(activity.applicationContext, cfg)
                        DexKitThemeHook.ensureBottomBarIconsLoaded(cfg)
                        DexKitThemeHook.ensureCardBackgroundLoaded(cfg)
                        DexKitThemeHook.refreshActiveColors(cfg)
                    }
                    if (cfg.enabled && (cfg.hasBackground || cfg.useDeviceWallpaper || cfg.hasTopAtmosphere || cfg.hasBottomBarTrim || cfg.pageBackgroundSlots.isNotEmpty() || cfg.enableGratingWallpaper || cfg.enableWallpaperParallax)) {
                        attachOrUpdateBackgroundLayer(activity, cfg)
                    } else {
                        removeBackgroundLayer(activity)
                    }
                    removeLsposedQuickEntry(activity)
                    updateStatusCardParticles(activity, cfg)
                    if (cfg.enabled && cfg.enableLsposedQuickEntry) {
                        hookMainActivitySwipeToLsposed(activity)
                    }
                }
            }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    "android.view.InsetsController",
                    classLoader,
                    "setSystemBarsAppearance",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            val cfg = cachedConfig ?: return
                            if (!cfg.enabled || cfg.statusBarIconMode == 0) return
                            val lightMask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                            val mask = param.args[1] as? Int ?: return
                            if ((mask and lightMask) == 0) return
                            val appearance = param.args[0] as? Int ?: return
                            val target = if (cfg.statusBarIconMode == 1) lightMask else 0
                            param.args[0] = (appearance and lightMask.inv()) or (target and mask)
                        }
                    }
                )
            }
        }
    }

    private fun applyStatusBarIconMode(activity: Activity, cfg: ActiveThemeConfig) {
        val useDarkIcons = when (cfg.statusBarIconMode) {
            1 -> true
            2 -> false
            else -> !DexKitThemeHook.resolveIsDark(cfg)
        }
        val window = activity.window ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            val appearance = if (useDarkIcons) mask else 0
            window.insetsController?.setSystemBarsAppearance(appearance, mask)
        } else {
            @Suppress("DEPRECATION")
            val flags = window.decorView.systemUiVisibility
            @Suppress("DEPRECATION")
            val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (useDarkIcons) (flags or mask) else (flags and mask.inv())
        }
    }

    private fun applyTopAlignedCropMatrix(iv: ImageView) {
        val d = iv.drawable ?: return
        val vw = iv.width - iv.paddingLeft - iv.paddingRight
        val vh = iv.height - iv.paddingTop - iv.paddingBottom
        val dw = d.intrinsicWidth
        val dh = d.intrinsicHeight
        if (vw <= 0 || vh <= 0 || dw <= 0 || dh <= 0) return
        val scale = maxOf(vw.toFloat() / dw.toFloat(), vh.toFloat() / dh.toFloat())
        val dx = (vw - dw * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, 0f)
        }
        iv.imageMatrix = matrix
    }

    private fun removeBackgroundLayer(activity: Activity) {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = contentRoot.findViewWithTag<View>("ksu_theme_bg_container") ?: return
        contentRoot.removeView(existing)
    }

    private fun attachOrUpdateBackgroundLayer(activity: Activity, cfg: ActiveThemeConfig) {
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        activity.window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        if (cfg.useDeviceWallpaper) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        }

        val existingTag = "ksu_theme_bg_container"
        val existingContainer = contentRoot.findViewWithTag<FrameLayout>(existingTag)
        val isNew = existingContainer == null

        val container = existingContainer ?: FrameLayout(activity).apply {
            tag = existingTag
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val imageView = container.findViewById<ImageView>(ID_BG_IMAGE)
            ?: ImageView(activity).apply {
                id = ID_BG_IMAGE
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val iv = v as? ImageView ?: return@addOnLayoutChangeListener
                    if (iv.scaleType == ImageView.ScaleType.MATRIX) {
                        applyTopAlignedCropMatrix(iv)
                    }
                    cachedConfig?.let { applyWallpaperTransform(iv, it) }
                }
            }
        val targetScaleType = when (cfg.wallpaperScaleMode) {
            1 -> ImageView.ScaleType.MATRIX
            2 -> ImageView.ScaleType.FIT_CENTER
            else -> ImageView.ScaleType.CENTER_CROP
        }
        if (imageView.scaleType != targetScaleType) {
            imageView.scaleType = targetScaleType
            if (targetScaleType == ImageView.ScaleType.MATRIX) {
                imageView.post { applyTopAlignedCropMatrix(imageView) }
            }
        }
        val gratingView = container.findViewById<GratingWallpaperView>(ID_BG_GRATING)
            ?: GratingWallpaperView(activity).apply {
                id = ID_BG_GRATING
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
                setOnTiltChangedListener { tiltX, tiltY ->
                    currentTiltX = tiltX
                    currentTiltY = tiltY
                    cachedConfig?.let { c ->
                        if (c.enabled && (c.enableWallpaperParallax || (c.enableGratingWallpaper && c.gratingTiltParallax))) {
                            applyWallpaperTransform(imageView, c)
                        }
                    }
                }
            }
        val scrimView = container.findViewById<View>(ID_BG_SCRIM)
            ?: View(activity).apply {
                id = ID_BG_SCRIM
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                )
            }
        val density = activity.resources.displayMetrics.density
        val isLandscape = activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val isMaterialOrCoui = cfg.uiMode == "material" || cfg.uiMode == "coui"
        val isFloating = cfg.enableFloatingBottomBar == true || cfg.uiMode == "coui"
        val statusBarPx = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it > 0 }?.let { activity.resources.getDimensionPixelSize(it) } ?: (28f * density).roundToInt()
        val navBarPx = activity.resources.getIdentifier("navigation_bar_height", "dimen", "android")
            .takeIf { it > 0 }?.let { activity.resources.getDimensionPixelSize(it) } ?: (24f * density).roundToInt()
        val topAtmoHeight = statusBarPx + ((if (isLandscape) (if (isMaterialOrCoui) 64f else 76f) else (if (isMaterialOrCoui) 88f else 118f)) * density).roundToInt()
        val bottomTrimHeight = navBarPx + ((if (isFloating) 86f else if (isMaterialOrCoui) 80f else 68f) * density).roundToInt()

        val topAtmosphereView = container.findViewById<ImageView>(ID_BG_TOP)
            ?: AtmosphereFadeImageView(activity, isTop = true).apply {
                id = ID_BG_TOP
                scaleType = ImageView.ScaleType.MATRIX
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    topAtmoHeight,
                    Gravity.TOP,
                )
                addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val iv = v as? ImageView ?: return@addOnLayoutChangeListener
                    if (iv.scaleType == ImageView.ScaleType.MATRIX) {
                        applyTopAlignedCropMatrix(iv)
                    }
                }
            }
        (topAtmosphereView.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            if (lp.height != topAtmoHeight) {
                lp.height = topAtmoHeight
                topAtmosphereView.layoutParams = lp
            }
        }
        val bottomTrimView = container.findViewById<ImageView>(ID_BG_BOTTOM)
            ?: AtmosphereFadeImageView(activity, isTop = false).apply {
                id = ID_BG_BOTTOM
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    bottomTrimHeight,
                    Gravity.BOTTOM,
                )
            }
        (bottomTrimView.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            if (lp.height != bottomTrimHeight) {
                lp.height = bottomTrimHeight
                bottomTrimView.layoutParams = lp
            }
        }

        val blurPercent = cfg.customBackgroundBlurPercent
        val blurRadius = (blurPercent / 100f) * 60f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (blurRadius > 1f) {
                imageView.setRenderEffect(
                    RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
                )
            } else {
                imageView.setRenderEffect(null)
            }
        }
        val sat = (cfg.bgSaturation / 100f).coerceIn(0.2f, 2f)
        val contrast = (cfg.bgContrast / 100f).coerceIn(0.2f, 2f)
        val brightness = (cfg.bgBrightness / 100f * 255f).coerceIn(-255f, 255f)
        if (sat != 1f || contrast != 1f || brightness != 0f) {
            val cm = ColorMatrix()
            if (sat != 1f) cm.setSaturation(sat)
            if (contrast != 1f || brightness != 0f) {
                val t = (1f - contrast) * 128f + brightness
                val cb = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, t,
                        0f, contrast, 0f, 0f, t,
                        0f, 0f, contrast, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(cb)
            }
            imageView.colorFilter = ColorMatrixColorFilter(cm)
        } else {
            imageView.colorFilter = null
        }

        val scrim = cfg.customBackgroundScrimPercent
        val alpha = (kotlin.math.abs(scrim).coerceIn(0, 100) / 100f * 255).roundToInt()
        val scrimColor = if (scrim >= 0) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)
        scrimView.setBackgroundColor(scrimColor)

        if (isNew) {
            container.addView(imageView)
            container.addView(gratingView)
            container.addView(scrimView)
            container.addView(topAtmosphereView)
            container.addView(bottomTrimView)
            contentRoot.addView(container, 0)
            XposedBridge.log("$TAG: Attached background layer to MainActivity")
        } else {
            if (imageView.parent == null) container.addView(imageView, 0)
            if (gratingView.parent == null) container.addView(gratingView, 1)
            if (scrimView.parent == null) container.addView(scrimView)
            if (topAtmosphereView.parent == null) container.addView(topAtmosphereView)
            if (bottomTrimView.parent == null) container.addView(bottomTrimView)
        }

        val pageSlot = when (currentPageIndex) {
            0 -> "home"
            1 -> "superuser"
            2 -> "modules"
            3 -> "settings"
            else -> "home"
        }
        val hasActivePageBg = pageSlot in cfg.pageBackgroundSlots

        if (cfg.useDeviceWallpaper || (!cfg.hasBackground && !hasActivePageBg)) {
            imageView.visibility = View.GONE
            imageView.setImageDrawable(null)
            scrimView.visibility = if (cfg.useDeviceWallpaper) View.VISIBLE else View.GONE
        } else {
            scrimView.visibility = View.VISIBLE
            imageView.visibility = View.VISIBLE
            applyWallpaperTransform(imageView, cfg)
            val isDark = DexKitThemeHook.resolveIsDark(cfg)
            val activeSlotKey = if (hasActivePageBg) pageSlot else "global"
            val loadKey = "${cfg.updatedAt}_${cfg.wallpaperVariantMode}_${isDark}_$activeSlotKey"
            val lastLoadKey = imageView.tag as? String
            if (lastLoadKey != loadKey) {
                imageView.tag = loadKey
                ioExecutor.execute {
                    val bmp: Bitmap? = (if (hasActivePageBg) {
                        runCatching {
                            val pagePrefs = XSharedPreferences(
                                "com.ksu.bainiao",
                                "${ThemeConfigStore.PAGE_BG_PREFS_PREFIX}$pageSlot",
                            )
                            pagePrefs.reload()
                            val pB64 = pagePrefs.getString("page_bg_$pageSlot", null)?.takeIf { it.isNotBlank() }
                            if (pB64 != null) {
                                val bytes = android.util.Base64.decode(pB64, android.util.Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            } else null
                        }.getOrNull()
                    } else null) ?: runCatching {
                        val (prefName, prefKey) = when (cfg.wallpaperVariantMode) {
                            1 -> ThemeConfigStore.BG_LIGHT_PREFS_NAME to ThemeConfigStore.KEY_BG_LIGHT_BASE64
                            2 -> ThemeConfigStore.BG_DARK_PREFS_NAME to ThemeConfigStore.KEY_BG_DARK_BASE64
                            else -> if (isDark) {
                                ThemeConfigStore.BG_DARK_PREFS_NAME to ThemeConfigStore.KEY_BG_DARK_BASE64
                            } else {
                                ThemeConfigStore.BG_LIGHT_PREFS_NAME to ThemeConfigStore.KEY_BG_LIGHT_BASE64
                            }
                        }
                        val variantPrefs = XSharedPreferences("com.ksu.bainiao", prefName)
                        variantPrefs.reload()
                        val b64 = variantPrefs.getString(prefKey, null)?.takeIf { it.isNotBlank() }
                            ?: run {
                                val bgPrefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.BG_PREFS_NAME)
                                bgPrefs.reload()
                                bgPrefs.getString(ThemeConfigStore.KEY_BG_BASE64, null)
                            }
                        if (!b64.isNullOrBlank()) {
                            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        } else null
                    }.getOrNull() ?: runCatching {
                        activity.contentResolver.openInputStream(ThemeConfigStore.BACKGROUND_URI)?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                    }.getOrNull()
                    if (bmp != null) {
                        activity.runOnUiThread {
                            imageView.setImageBitmap(bmp)
                            if (imageView.scaleType == ImageView.ScaleType.MATRIX) {
                                applyTopAlignedCropMatrix(imageView)
                            }
                            applyWallpaperTransform(imageView, cfg)
                        }
                        XposedBridge.log("$TAG: Background bitmap applied (${bmp.width}x${bmp.height}, key=$loadKey)")
                    }
                }
            }
        }

        val needTiltSensor = cfg.enableWallpaperParallax || (cfg.enableGratingWallpaper && cfg.gratingTiltParallax)
        if (!cfg.enableGratingWallpaper && !needTiltSensor) {
            gratingView.visibility = View.GONE
            gratingView.setAltBitmap(null)
            gratingView.setGratingBitmaps(emptyList())
            gratingView.tag = null
        } else {
            gratingView.visibility = View.VISIBLE
            gratingView.configure(
                drawGrating = cfg.enableGratingWallpaper,
                stripeWidthDp = cfg.gratingStripeWidthDp,
                alphaPercent = cfg.gratingAlphaPercent,
                angleDeg = cfg.gratingAngleDeg,
                tiltParallax = needTiltSensor,
            )
            if (!cfg.enableGratingWallpaper) {
                gratingView.setAltBitmap(null)
                gratingView.setGratingBitmaps(emptyList())
                gratingView.tag = null
            } else if (cfg.gratingImageCount > 0) {
                gratingView.setAltBitmap(null)
                val multiKey = "multi_${cfg.updatedAt}_${cfg.gratingImageCount}"
                if (gratingView.tag != multiKey) {
                    gratingView.tag = multiKey
                    ioExecutor.execute {
                        val bmps = runCatching {
                            val prefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.GRATING_IMG_PREFS_NAME)
                            prefs.reload()
                            val count = prefs.getInt("grating_count", cfg.gratingImageCount).coerceIn(0, 12)
                            (0 until count).mapNotNull { idx ->
                                val b64 = prefs.getString("grating_img_$idx", null)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }
                        }.getOrDefault(emptyList())
                        activity.runOnUiThread {
                            gratingView.setGratingBitmaps(bmps)
                        }
                    }
                }
            } else if (!cfg.hasGratingAltBackground) {
                gratingView.setGratingBitmaps(emptyList())
                gratingView.setAltBitmap(null)
                gratingView.tag = null
            } else {
                gratingView.setGratingBitmaps(emptyList())
                val altKey = "alt_${cfg.updatedAt}"
                if (gratingView.tag != altKey) {
                    gratingView.tag = altKey
                    ioExecutor.execute {
                        val altBmp = runCatching {
                            val prefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.GRATING_ALT_PREFS_NAME)
                            prefs.reload()
                            val b64 = prefs.getString(ThemeConfigStore.KEY_GRATING_ALT_BASE64, null)?.takeIf { it.isNotBlank() }
                                ?: return@runCatching null
                            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                        activity.runOnUiThread {
                            gratingView.setAltBitmap(altBmp)
                        }
                    }
                }
            }
        }

        updateAtmosphereLayer(
            activity = activity,
            imageView = topAtmosphereView,
            enabled = cfg.hasTopAtmosphere,
            alphaPercent = cfg.topAtmosphereAlphaPercent,
            prefsName = ThemeConfigStore.TOP_ATMOSPHERE_PREFS_NAME,
            prefsKey = "top_atmosphere",
            loadKey = "top_${cfg.updatedAt}_$isLandscape",
        )
        updateAtmosphereLayer(
            activity = activity,
            imageView = bottomTrimView,
            enabled = cfg.hasBottomBarTrim && !isLandscape,
            alphaPercent = cfg.bottomBarTrimAlphaPercent,
            prefsName = ThemeConfigStore.BOTTOM_TRIM_PREFS_NAME,
            prefsKey = "bottom_trim",
            loadKey = "bottom_${cfg.updatedAt}_$isLandscape",
        )
    }

    private fun updateAtmosphereLayer(
        activity: Activity,
        imageView: ImageView,
        enabled: Boolean,
        alphaPercent: Int,
        prefsName: String,
        prefsKey: String,
        loadKey: String,
    ) {
        if (!enabled) {
            imageView.visibility = View.GONE
            imageView.setImageDrawable(null)
            imageView.tag = null
            return
        }
        imageView.visibility = View.VISIBLE
        imageView.alpha = (alphaPercent.coerceIn(0, 100) / 100f)
        if (imageView.tag == loadKey) {
            if (imageView.scaleType == ImageView.ScaleType.MATRIX) {
                imageView.post { applyTopAlignedCropMatrix(imageView) }
            }
            return
        }
        imageView.tag = loadKey
        ioExecutor.execute {
            val bmp = runCatching {
                val prefs = XSharedPreferences("com.ksu.bainiao", prefsName)
                prefs.reload()
                val b64 = prefs.getString(prefsKey, null)?.takeIf { it.isNotBlank() } ?: return@runCatching null
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
            activity.runOnUiThread {
                if (bmp != null) {
                    imageView.setImageBitmap(bmp)
                    if (imageView.scaleType == ImageView.ScaleType.MATRIX) {
                        applyTopAlignedCropMatrix(imageView)
                    }
                } else {
                    imageView.setImageDrawable(null)
                }
            }
        }
    }

    private class AtmosphereFadeImageView(
        context: Context,
        private val isTop: Boolean,
    ) : ImageView(context) {
        private val maskPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        }
        private var lastHeight = -1

        init {
            setLayerType(LAYER_TYPE_HARDWARE, null)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val h = height
            val w = width
            if (h <= 0 || w <= 0) return
            if (lastHeight != h) {
                lastHeight = h
                maskPaint.shader = if (isTop) {
                    android.graphics.LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(Color.BLACK, Color.argb(220, 0, 0, 0), Color.argb(105, 0, 0, 0), Color.TRANSPARENT),
                        floatArrayOf(0f, 0.45f, 0.78f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                } else {
                    android.graphics.LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(Color.TRANSPARENT, Color.argb(105, 0, 0, 0), Color.argb(220, 0, 0, 0), Color.BLACK),
                        floatArrayOf(0f, 0.22f, 0.55f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                }
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), maskPaint)
        }
    }

    private var swipeHookInstalled = false

    private fun hookMainActivitySwipeToLsposed(activity: Activity) {
        if (swipeHookInstalled) return
        swipeHookInstalled = true

        val density = activity.resources.displayMetrics.density
        var downX = 0f
        var downY = 0f
        var tracking = false
        var lastSettingsTapMs = 0L
        var lastTapX = -1f
        var lastTapY = -1f
        var settingsTapCount = 0

        XposedHelpers.findAndHookMethod(
            Activity::class.java,
            "dispatchTouchEvent",
            android.view.MotionEvent::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    if (act.javaClass.name != "me.weishu.kernelsu.ui.MainActivity") return
                    val ev = param.args[0] as? android.view.MotionEvent ?: return
                    val contentRoot = act.findViewById<ViewGroup>(android.R.id.content) ?: return
                    val cfg = cachedConfig
                    if (cfg == null || !cfg.enabled) {
                        if (tracking) {
                            tracking = false
                            contentRoot.animate().translationX(0f).setDuration(150).start()
                        }
                        return
                    }

                    // 10-tap Settings button Easter Egg detection
                    if (ev.actionMasked == android.view.MotionEvent.ACTION_UP && !tracking) {
                        val dm = act.resources.displayMetrics
                        val isLand = dm.widthPixels > dm.heightPixels
                        val inSettingsTabRegion = if (isLand && dm.widthPixels >= 600 * density) {
                            ev.rawX < 240f * density && ev.rawY in (240f * density)..(420f * density)
                        } else {
                            ev.rawY > dm.heightPixels - 135f * density && ev.rawX > dm.widthPixels * 0.72f
                        }
                        val now = System.currentTimeMillis()
                        val nearPrev = lastTapX >= 0f &&
                            kotlin.math.abs(ev.rawX - lastTapX) < 72f * density &&
                            kotlin.math.abs(ev.rawY - lastTapY) < 72f * density
                        if (inSettingsTabRegion || (currentPageIndex == 3 && nearPrev)) {
                            if (now - lastSettingsTapMs < 3_500L) {
                                settingsTapCount++
                            } else {
                                settingsTapCount = 1
                            }
                            lastSettingsTapMs = now
                            lastTapX = ev.rawX
                            lastTapY = ev.rawY
                            if (settingsTapCount >= 10) {
                                settingsTapCount = 0
                                showSecretVisualLab(act, cfg)
                            }
                        } else {
                            settingsTapCount = 0
                        }
                    }

                    if (!cfg.enableLsposedQuickEntry || currentPageIndex != 3) {
                        if (tracking) {
                            tracking = false
                            contentRoot.animate().translationX(0f).setDuration(150).start()
                        }
                        return
                    }
                    when (ev.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            downX = ev.rawX
                            downY = ev.rawY
                            tracking = false
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            val dx = ev.rawX - downX
                            val dy = kotlin.math.abs(ev.rawY - downY)
                            // Normal page-switching swipe past Settings (right-to-left)
                            if (!tracking && dx < -32f * density && kotlin.math.abs(dx) > dy * 1.6f) {
                                tracking = true
                            }
                            if (tracking) {
                                contentRoot.translationX = (dx * 0.55f).coerceIn(-240f * density, 0f)
                                param.result = true
                            }
                        }
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                            if (tracking) {
                                val dx = ev.rawX - downX
                                tracking = false
                                contentRoot.animate().translationX(0f).setDuration(180).start()
                                if (dx < -88f * density) {
                                    contentRoot.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                    launchLsposedFromKsu(act, withSlide = true)
                                }
                                param.result = true
                            }
                        }
                    }
                }
            }
        )
    }

    private fun showSecretVisualLab(activity: Activity, cfg: ActiveThemeConfig) {
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (contentRoot.findViewById<View>(ID_SECRET_LAB) != null) return
        val lab = SecretVisualLabView(activity, cfg.appliedThemeName) {
            val v = contentRoot.findViewById<View>(ID_SECRET_LAB) ?: return@SecretVisualLabView
            v.animate().alpha(0f).setDuration(220).withEndAction {
                contentRoot.removeView(v)
            }.start()
        }.apply {
            id = ID_SECRET_LAB
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
        contentRoot.addView(lab)
        lab.animate().alpha(1f).setDuration(260).start()
    }

    private fun updateStatusCardParticles(activity: Activity, cfg: ActiveThemeConfig) {
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = contentRoot.findViewById<StatusCardParticleView>(ID_STATUS_PARTICLE)
        if (!cfg.enabled || cfg.statusCardParticleMode <= 0) {
            existing?.configure(0, cfg.statusCardParticleDensity, cfg.statusCardParticleSpeed, cfg.statusCardParticleSize)
            return
        }
        val pv = existing ?: StatusCardParticleView(activity).apply {
            id = ID_STATUS_PARTICLE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            contentRoot.addView(this)
        }
        pv.configure(
            mode = cfg.statusCardParticleMode,
            densityPercent = cfg.statusCardParticleDensity,
            speedPercent = cfg.statusCardParticleSpeed,
            sizePercent = cfg.statusCardParticleSize,
        )
    }

    private fun removeLsposedQuickEntry(activity: Activity) {
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        contentRoot.findViewById<View>(ID_LSPOSED_TAB)?.let { contentRoot.removeView(it) }
        contentRoot.findViewById<View>(ID_LSPOSED_BOOKMARK)?.let { contentRoot.removeView(it) }
    }

    private fun launchLsposedFromKsu(activity: Activity, withSlide: Boolean) {
        runCatching {
            activity.contentResolver.call(
                ThemeConfigStore.CONFIG_URI,
                "mark_lsposed_entry",
                null,
                null,
            )
        }
        ioExecutor.execute {
            val startedStandalone = runCatching {
                val intent = android.content.Intent("android.intent.action.MAIN").apply {
                    addCategory("org.lsposed.manager.LAUNCH_MANAGER")
                    setPackage("org.lsposed.manager")
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (activity.packageManager.resolveActivity(intent, 0) != null) {
                    activity.runOnUiThread {
                        activity.startActivity(intent)
                        if (withSlide) {
                            @Suppress("DEPRECATION")
                            activity.overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
                        }
                    }
                    true
                } else false
            }.getOrDefault(false)

            if (!startedStandalone) {
                runCatching {
                    val cmd = "am broadcast -a android.telephony.action.SECRET_CODE -d android_secret_code://5776733 android"
                    Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
                }
            }
        }
    }

    private fun hookLsposedSwipeBack(pkgName: String) {
        XposedHelpers.findAndHookMethod(
            Activity::class.java,
            "onResume",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    val actName = activity.javaClass.name
                    val isLspEntry = (pkgName == "com.android.shell" && actName.contains("BugreportWarningActivity")) ||
                        (pkgName == "org.lsposed.manager" && actName.contains("MainActivity"))
                    if (!isLspEntry) return

                    val valid = runCatching {
                        activity.contentResolver.call(ThemeConfigStore.CONFIG_URI, "is_lsposed_entry", null, null)
                            ?.getBoolean("valid", false) == true
                    }.getOrDefault(false) || runCatching {
                        val prefs = XSharedPreferences("com.ksu.bainiao", ThemeConfigStore.PREFS_NAME)
                        prefs.reload()
                        val ts = prefs.getLong("lsposed_entered_at", 0L)
                        ts > 0L && (System.currentTimeMillis() - ts) in 0L..120_000L
                    }.getOrDefault(false)

                    if (!valid) return

                    val decor = activity.window?.decorView ?: return
                    if (decor.getTag(0x7F0A1008) == true) return
                    decor.setTag(0x7F0A1008, true)

                    val density = activity.resources.displayMetrics.density
                    var downX = 0f
                    var downY = 0f
                    var dragging = false
                    decor.setOnTouchListener { v, ev ->
                        when (ev.actionMasked) {
                            android.view.MotionEvent.ACTION_DOWN -> {
                                downX = ev.rawX
                                downY = ev.rawY
                                dragging = false
                                false
                            }
                            android.view.MotionEvent.ACTION_MOVE -> {
                                val dx = ev.rawX - downX
                                val dy = kotlin.math.abs(ev.rawY - downY)
                                if (!dragging && downX < 90f * density && dx > 22f * density && dx > dy * 1.6f) {
                                    dragging = true
                                }
                                if (dragging) {
                                    v.translationX = dx.coerceAtLeast(0f)
                                    true
                                } else false
                            }
                            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                                if (dragging) {
                                    val dx = ev.rawX - downX
                                    if (dx > 100f * density) {
                                        runCatching {
                                            activity.contentResolver.call(ThemeConfigStore.CONFIG_URI, "clear_lsposed_entry", null, null)
                                        }
                                        val screenW = activity.resources.displayMetrics.widthPixels.toFloat()
                                        v.animate().translationX(screenW).setDuration(180).withEndAction {
                                            activity.finish()
                                            @Suppress("DEPRECATION")
                                            activity.overridePendingTransition(0, 0)
                                            runCatching {
                                                val ksuIntent = activity.packageManager.getLaunchIntentForPackage("me.weishu.kernelsu")
                                                if (ksuIntent != null) {
                                                    ksuIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    activity.startActivity(ksuIntent)
                                                }
                                            }
                                        }.start()
                                    } else {
                                        v.animate().translationX(0f).setDuration(160).start()
                                    }
                                    dragging = false
                                    true
                                } else false
                            }
                            else -> false
                        }
                    }
                }
            }
        )
    }
}
