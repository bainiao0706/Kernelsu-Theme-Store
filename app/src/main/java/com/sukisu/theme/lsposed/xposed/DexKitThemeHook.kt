package com.sukisu.theme.lsposed.xposed

import com.sukisu.theme.lsposed.bridge.ActiveThemeConfig
import com.sukisu.theme.lsposed.bridge.AppearanceOverlayData
import com.sukisu.theme.lsposed.bridge.ColorFormatUtil
import com.sukisu.theme.lsposed.bridge.ColorTokensData
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import kotlinx.serialization.json.Json
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Field

object DexKitThemeHook {
    private const val TAG = "KsuThemeLSPosed-DexKit"
    private val json = Json { ignoreUnknownKeys = true }
    private val trackedMiuixStates = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Any, Boolean>())
    private val trackedMiuixInstances = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Class<*>>())
    private val trackedMaterialInstances = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Class<*>>())
    private val originalMaterialLongs = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, LongArray>())
    private val originalStateArgb = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Int>())
    private val hookedStateClasses = java.util.Collections.synchronizedSet(mutableSetOf<Class<*>>())

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        val classLoader = lpparam.classLoader
        hookCanvasCardBackground()

        val directMaterialScheme = XposedHelpers.findClassIfExists(
            "androidx.compose.material3.ColorScheme",
            classLoader
        )
        val directMiuixColors = XposedHelpers.findClassIfExists(
            "top.yukonga.miuix.kmp.theme.Colors",
            classLoader
        )

        if (directMaterialScheme != null) {
            hookMaterialColorScheme(directMaterialScheme)
        }
        if (directMiuixColors != null) {
            hookMiuixColors(directMiuixColors)
        }

        if (directMaterialScheme != null && directMiuixColors != null) {
            return
        }

        runCatching {
            loadDexKitNative(lpparam)
            DexKitBridge.create(lpparam.appInfo.sourceDir).use { bridge ->
                if (directMaterialScheme == null) {
                    val foundList = bridge.findClass {
                        matcher {
                            fields {
                                count(36..140)
                                add {
                                    type = "long"
                                }
                            }
                        }
                    }.filter { data ->
                        val longCnt = data.fields.count { it.typeName == "long" }
                        longCnt in 36..56
                    }
                    for (found in foundList) {
                        val cls = XposedHelpers.findClassIfExists(found.name, classLoader)
                        if (cls != null) {
                            XposedBridge.log("$TAG: Found Material ColorScheme via DexKit: ${found.name} (longs=${found.fields.count { it.typeName == "long" }}, total=${found.fields.size})")
                            hookMaterialColorScheme(cls)
                        }
                    }
                }
                if (directMiuixColors == null) {
                    val stateColorClasses = bridge.findClass {
                        matcher {
                            fields {
                                count(25..65)
                            }
                        }
                    }.filter { data ->
                        val longCnt = data.fields.count { it.typeName == "long" }
                        val maxSameObjCnt = data.fields
                            .filter { it.typeName != "long" && it.typeName != "int" && it.typeName != "boolean" }
                            .groupingBy { it.typeName }
                            .eachCount()
                            .values
                            .maxOrNull() ?: 0
                        longCnt >= 25 || maxSameObjCnt >= 25
                    }
                    for (c in stateColorClasses) {
                        val longCnt = c.fields.count { it.typeName == "long" }
                        val maxSameObj = c.fields
                            .filter { it.typeName != "long" && it.typeName != "int" && it.typeName != "boolean" }
                            .groupingBy { it.typeName }
                            .eachCount()
                            .maxByOrNull { it.value }
                        XposedBridge.log("$TAG: ColorCandidate: ${c.name} total=${c.fields.size} long=$longCnt maxObj=${maxSameObj?.key}:${maxSameObj?.value}")
                        val cls = XposedHelpers.findClassIfExists(c.name, classLoader)
                        if (cls != null && c.name != "gp3") {
                            hookMiuixColors(cls)
                        }
                    }
                }
                hookDpCornerSize(bridge, classLoader)
                hookStatusCardSize(bridge, classLoader)
                hookPagerState(bridge, classLoader)
                hookVectorPainters(bridge, classLoader)
            }
        }.onFailure {
            XposedBridge.log("$TAG: DexKit scan failed: ${it.message}")
        }
    }

    private fun loadDexKitNative(lpparam: XC_LoadPackage.LoadPackageParam) {
        val loadedDirectly = runCatching { System.loadLibrary("dexkit") }.isSuccess
        if (loadedDirectly) return

        val apkPath = ThemeModuleEntry.moduleApkPath
        if (apkPath.isBlank()) {
            error("moduleApkPath is blank, cannot load libdexkit.so")
        }
        val cacheDir = java.io.File(lpparam.appInfo.dataDir, "cache").apply { mkdirs() }
        val outSo = java.io.File(cacheDir, "libdexkit_${android.os.Build.VERSION.SDK_INT}.so")
        if (!outSo.isFile || outSo.length() == 0L) {
            java.util.zip.ZipFile(apkPath).use { zip ->
                var entry: java.util.zip.ZipEntry? = null
                for (abi in android.os.Build.SUPPORTED_ABIS) {
                    entry = zip.getEntry("lib/$abi/libdexkit.so")
                    if (entry != null) break
                }
                if (entry == null) error("libdexkit.so not found in $apkPath")
                zip.getInputStream(entry).use { input ->
                    outSo.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        System.load(outSo.absolutePath)
        XposedBridge.log("$TAG: Loaded libdexkit.so from ${outSo.absolutePath}")
    }

    private fun hookMaterialColorScheme(colorSchemeClass: Class<*>) {
        XposedBridge.hookAllConstructors(colorSchemeClass, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val cfg = ThemeModuleEntry.cachedConfig?.takeIf { it.enabled } ?: return
                val instance = param.thisObject ?: return
                applyToMaterialColorScheme(instance, colorSchemeClass, cfg)
            }
        })
        XposedBridge.log("$TAG: Hooked Material ColorScheme (${colorSchemeClass.name})")
    }

    private fun hookMiuixColors(colorsClass: Class<*>) {
        val hook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val cfg = ThemeModuleEntry.cachedConfig?.takeIf { it.enabled } ?: return
                val instance = param.thisObject ?: return
                applyToMiuixColors(instance, colorsClass, cfg)
            }
        }
        XposedBridge.hookAllConstructors(colorsClass, hook)
        // MiuixTheme mutates Colors via a void update method after initial remember {} construction
        for (m in colorsClass.declaredMethods) {
            if (m.returnType == Void.TYPE && !java.lang.reflect.Modifier.isStatic(m.modifiers) && m.parameterCount > 0) {
                runCatching { XposedBridge.hookMethod(m, hook) }
            }
        }
        XposedBridge.log("$TAG: Hooked Miuix Colors (${colorsClass.name})")
    }

    private val bottomBarBitmaps = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    private val painterSlotCache = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, String>())
    private val iconPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

    @Volatile
    private var lastLoadedIconsAt: Long = -1L

    @Volatile
    private var cardBackgroundBitmap: android.graphics.Bitmap? = null

    @Volatile
    private var lastLoadedCardBgKey: String = ""

    fun ensureCardBackgroundLoaded(cfg: ActiveThemeConfig) {
        if (!cfg.enabled || !cfg.hasCardBackground) {
            cardBackgroundBitmap = null
            lastLoadedCardBgKey = ""
            return
        }
        val isDark = resolveIsDark(cfg)
        val key = "${cfg.updatedAt}_${cfg.statusCardBgBlurPercent}_${cfg.wallpaperVariantMode}_$isDark"
        if (lastLoadedCardBgKey == key && cardBackgroundBitmap != null) return
        lastLoadedCardBgKey = key
        runCatching {
            val (prefName, prefKey) = when (cfg.wallpaperVariantMode) {
                1 -> com.sukisu.theme.lsposed.bridge.ThemeConfigStore.CARD_BG_LIGHT_PREFS_NAME to
                    com.sukisu.theme.lsposed.bridge.ThemeConfigStore.KEY_CARD_BG_LIGHT_BASE64
                2 -> com.sukisu.theme.lsposed.bridge.ThemeConfigStore.CARD_BG_DARK_PREFS_NAME to
                    com.sukisu.theme.lsposed.bridge.ThemeConfigStore.KEY_CARD_BG_DARK_BASE64
                else -> if (isDark) {
                    com.sukisu.theme.lsposed.bridge.ThemeConfigStore.CARD_BG_DARK_PREFS_NAME to
                        com.sukisu.theme.lsposed.bridge.ThemeConfigStore.KEY_CARD_BG_DARK_BASE64
                } else {
                    com.sukisu.theme.lsposed.bridge.ThemeConfigStore.CARD_BG_LIGHT_PREFS_NAME to
                        com.sukisu.theme.lsposed.bridge.ThemeConfigStore.KEY_CARD_BG_LIGHT_BASE64
                }
            }
            val variantPrefs = de.robv.android.xposed.XSharedPreferences("com.ksu.bainiao", prefName)
            variantPrefs.reload()
            val b64 = variantPrefs.getString(prefKey, null)?.takeIf { it.isNotBlank() }
                ?: run {
                    val prefs = de.robv.android.xposed.XSharedPreferences(
                        "com.ksu.bainiao",
                        com.sukisu.theme.lsposed.bridge.ThemeConfigStore.CARD_BG_PREFS_NAME
                    )
                    prefs.reload()
                    prefs.getString(com.sukisu.theme.lsposed.bridge.ThemeConfigStore.KEY_CARD_BG_BASE64, null)
                }
            val rawBmp = if (!b64.isNullOrBlank()) {
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                null
            }
            cardBackgroundBitmap = if (rawBmp != null && cfg.statusCardBgBlurPercent > 0) {
                fastBlurBitmap(rawBmp, cfg.statusCardBgBlurPercent)
            } else {
                rawBmp
            }
            XposedBridge.log("$TAG: Loaded card_background bitmap: ${cardBackgroundBitmap != null} (isDark=$isDark, variant=${cfg.wallpaperVariantMode}, blur=${cfg.statusCardBgBlurPercent})")
        }
    }

    private fun fastBlurBitmap(src: android.graphics.Bitmap, blurPercent: Int): android.graphics.Bitmap {
        val pct = blurPercent.coerceIn(0, 100)
        if (pct <= 0) return src
        // Downscale by 2x for speed while keeping smooth edges, then run 3-pass separable box blur (Gaussian approx)
        val scale = if (src.width > 900 || src.height > 900) 0.35f else 0.5f
        val w = (src.width * scale).toInt().coerceAtLeast(16)
        val h = (src.height * scale).toInt().coerceAtLeast(16)
        val working = android.graphics.Bitmap.createScaledBitmap(src, w, h, true)
            .copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val radius = ((pct / 100f) * 26f).toInt().coerceIn(1, 26)
        val pixels = IntArray(w * h)
        val tmp = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        repeat(3) {
            // Horizontal pass
            for (y in 0 until h) {
                var rSum = 0; var gSum = 0; var bSum = 0; var aSum = 0
                val rowOff = y * w
                for (i in -radius..radius) {
                    val px = pixels[rowOff + i.coerceIn(0, w - 1)]
                    aSum += (px ushr 24) and 0xFF
                    rSum += (px ushr 16) and 0xFF
                    gSum += (px ushr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (x in 0 until w) {
                    tmp[rowOff + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outPx = pixels[rowOff + (x - radius).coerceIn(0, w - 1)]
                    val inPx = pixels[rowOff + (x + radius + 1).coerceIn(0, w - 1)]
                    aSum += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                    rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                    gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0; var aSum = 0
                for (i in -radius..radius) {
                    val px = tmp[i.coerceIn(0, h - 1) * w + x]
                    aSum += (px ushr 24) and 0xFF
                    rSum += (px ushr 16) and 0xFF
                    gSum += (px ushr 8) and 0xFF
                    bSum += px and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outPx = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                    val inPx = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                    aSum += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                    rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                    gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                    bSum += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
        }
        working.setPixels(pixels, 0, w, 0, 0, w, h)
        return working
    }

    private fun hookStatusCardSize(bridge: DexKitBridge, classLoader: ClassLoader) {
        val candidates = bridge.findClass {
            matcher {
                fields {
                    count(4..7)
                    add { type = "float" }
                }
            }
        }.filter { data ->
            val floatCnt = data.fields.count { it.typeName == "float" }
            val boolCnt = data.fields.count { it.typeName == "boolean" }
            floatCnt == 4 && boolCnt in 1..2 && data.methods.any { it.paramCount in 2..3 && !it.returnTypeName.startsWith("void") }
        }
        XposedBridge.log("$TAG: StatusCard SizeNode candidates=${candidates.size}: ${candidates.joinToString { it.name }}")
        for (c in candidates) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            val floatFields = cls.declaredFields
                .filter { it.type == Float::class.javaPrimitiveType && !java.lang.reflect.Modifier.isStatic(it.modifiers) }
                .onEach { it.isAccessible = true }
            if (floatFields.size != 4) continue
            runCatching {
                var loggedHit = false
                val adjustSize: (Any) -> Unit = { inst ->
                    val cfg = ThemeModuleEntry.cachedConfig
                    if (cfg != null && cfg.enabled) {
                        val f0 = floatFields[0].getFloat(inst)
                        val f2 = floatFields[2].getFloat(inst)
                        if (f0 in 95f..135f && f2 in 95f..135f && kotlin.math.abs(f0 - f2) < 0.2f) {
                            val f1 = floatFields[1].getFloat(inst)
                            val f3 = floatFields[3].getFloat(inst)
                            if (!loggedHit) {
                                loggedHit = true
                                XposedBridge.log("$TAG: SizeNode hit on ${cls.name}: [$f0,$f1,$f2,$f3] hasCardBg=${cfg.hasCardBackground}")
                            }
                            if (cfg.hasCardBackground) {
                                ensureCardBackgroundLoaded(cfg)
                                val bmp = cardBackgroundBitmap
                                val dm = android.content.res.Resources.getSystem().displayMetrics
                                val screenW = dm.widthPixels / dm.density
                                val screenH = dm.heightPixels / dm.density
                                val isLandscape = screenW > screenH
                                val approxCardW = if (isLandscape && screenW >= 600f) screenW - 260f else screenW - 32f
                                val ratio = if (bmp != null && bmp.width > 0) {
                                    (bmp.height.toFloat() / bmp.width.toFloat()).coerceIn(0.35f, 1.45f)
                                } else {
                                    0.72f
                                }
                                val targetH = (approxCardW * ratio).coerceIn(f0, screenH * 0.50f)
                                if (kotlin.math.abs(f1 - f0) < 0.5f || kotlin.math.abs(f1 - targetH) > 0.5f) {
                                    floatFields[1].setFloat(inst, targetH)
                                    floatFields[3].setFloat(inst, targetH)
                                }
                            } else if (f1 > f0 + 0.5f && f3 == f1) {
                                floatFields[1].setFloat(inst, f0)
                                floatFields[3].setFloat(inst, f2)
                            }
                        }
                    }
                }
                XposedBridge.hookAllConstructors(cls, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        param.thisObject?.let(adjustSize)
                    }
                })
                for (m in cls.declaredMethods) {
                    if (m.parameterCount in 2..3 && m.returnType != Void.TYPE && !java.lang.reflect.Modifier.isStatic(m.modifiers)) {
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                param.thisObject?.let(adjustSize)
                            }
                        })
                    }
                }
            }
        }
    }

    private fun hookPagerState(bridge: DexKitBridge, classLoader: ClassLoader) {
        val candidates = bridge.findClass {
            matcher {
                usingStrings("currentPageOffsetFraction")
            }
        }.ifEmpty {
            bridge.findClass {
                matcher {
                    usingStrings("initialPageOffsetFraction")
                }
            }
        }
        XposedBridge.log("$TAG: PagerState candidates=${candidates.size}: ${candidates.take(6).joinToString { it.name }}")
        for (c in candidates.take(4)) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            val targetClasses = generateSequence<Class<*>>(cls) { it.superclass }
                .takeWhile { it != Any::class.java }
                .toList()
            val allMethods = targetClasses.flatMap { it.declaredMethods.toList() }
                .filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) && !java.lang.reflect.Modifier.isAbstract(it.modifiers) }
            val intMethods = allMethods.filter { it.returnType == Int::class.javaPrimitiveType && it.parameterCount == 0 }
            val floatMethods = allMethods.filter { it.returnType == Float::class.javaPrimitiveType && it.parameterCount == 0 }
            val pageGetter = intMethods.firstOrNull { it.name.contains("CurrentPage", true) }
            val fracGetter = floatMethods.firstOrNull { it.name.contains("OffsetFraction", true) }
                ?: floatMethods.firstOrNull()
            if (pageGetter != null && fracGetter != null) {
                pageGetter.isAccessible = true
                fracGetter.isAccessible = true
                runCatching {
                    XposedBridge.hookMethod(fracGetter, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val cfg = ThemeModuleEntry.cachedConfig ?: return
                            if (!cfg.enabled) return
                            val frac = param.result as? Float ?: return
                            if (frac !in -0.6f..0.6f) return
                            val page = runCatching { pageGetter.invoke(param.thisObject) as? Int }.getOrNull() ?: return
                            if (page in 0..3) {
                                ThemeModuleEntry.onPagerScrolled(page, frac)
                            }
                        }
                    })
                    XposedBridge.log("$TAG: Hooked PagerState (${cls.name}.${fracGetter.name}, page=${pageGetter.name})")
                }
            }
            // Hook all (Int, ...) scroll/animate methods on PagerState so tab clicks & programmatic jumps update immediately
            for (m in allMethods) {
                if (m.parameterCount >= 1 && m.parameterTypes[0] == Int::class.javaPrimitiveType) {
                    runCatching {
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val cfg = ThemeModuleEntry.cachedConfig ?: return
                                if (!cfg.enabled) return
                                val target = param.args.firstOrNull() as? Int ?: return
                                if (target in 0..3) {
                                    ThemeModuleEntry.onPagerScrolled(target, 0f)
                                }
                            }
                        })
                    }
                }
            }
            // Hook static $default suspend helpers on PagerState hierarchy: (PagerState, Int, ...)
            for (tc in targetClasses) {
                for (m in tc.declaredMethods) {
                    if (java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                        m.parameterCount >= 2 &&
                        m.parameterTypes[0].isAssignableFrom(cls) &&
                        m.parameterTypes[1] == Int::class.javaPrimitiveType
                    ) {
                        runCatching {
                            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                                override fun beforeHookedMethod(param: MethodHookParam) {
                                    val cfg = ThemeModuleEntry.cachedConfig ?: return
                                    if (!cfg.enabled) return
                                    val target = param.args[1] as? Int ?: return
                                    if (target in 0..3) {
                                        ThemeModuleEntry.onPagerScrolled(target, 0f)
                                    }
                                }
                            })
                        }
                    }
                }
            }
            // Hook all 0-arg Int methods on PagerState; lock onto whichever method dynamically changes within 0..3
            val seenValues = java.util.concurrent.ConcurrentHashMap<String, Int>()
            val invalidGetters = java.util.Collections.synchronizedSet(mutableSetOf<String>())
            val verifiedGetterName = java.util.concurrent.atomic.AtomicReference<String?>(pageGetter?.name)
            for (m in intMethods) {
                m.isAccessible = true
                runCatching {
                    XposedBridge.hookMethod(m, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val cfg = ThemeModuleEntry.cachedConfig ?: return
                            if (!cfg.enabled) return
                            val v = param.result as? Int ?: return
                            val mName = m.name
                            if (mName in invalidGetters) return
                            if (v !in 0..3) {
                                invalidGetters.add(mName)
                                return
                            }
                            val locked = verifiedGetterName.get()
                            if (locked != null) {
                                if (mName == locked) {
                                    ThemeModuleEntry.onPagerScrolled(v, 0f)
                                }
                                return
                            }
                            val prev = seenValues.put(mName, v)
                            if (prev != null && prev != v) {
                                verifiedGetterName.set(mName)
                                XposedBridge.log("$TAG: Verified PagerState dynamic getter: ${cls.name}.$mName ($prev -> $v)")
                                ThemeModuleEntry.onPagerScrolled(v, 0f)
                            }
                        }
                    })
                }
            }
            XposedBridge.log("$TAG: Hooked PagerState (${cls.name}) intGetters=${intMethods.size} scrollHooks")
        }

        // DexKit-scan MainPagerState: any class holding a PagerState field (or CoroutineScope) + (Int)->void
        val pagerTypeNames = candidates.flatMap { c ->
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader)
            generateSequence<Class<*>>(cls) { it.superclass }
                .takeWhile { it != Any::class.java }
                .map { it.name }
                .toList()
        }.distinct()
        val basePagerType = pagerTypeNames.getOrNull(1) ?: pagerTypeNames.firstOrNull() ?: "androidx.compose.foundation.pager.PagerState"
        val mainPagerCandidates = bridge.findClass {
            searchPackages("me.weishu.kernelsu")
            matcher {
                fields {
                    add {
                        type = basePagerType
                    }
                }
            }
        }.ifEmpty {
            bridge.findClass {
                matcher {
                    usingStrings("LocalMainPagerState not provided")
                }
            }
        }
        XposedBridge.log("$TAG: MainPagerState DexKit candidates=${mainPagerCandidates.size}: ${mainPagerCandidates.joinToString { it.name }}")
        for (c in mainPagerCandidates) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            XposedBridge.log("$TAG: MainPagerState (${cls.name}) methods=${cls.declaredMethods.joinToString { "${it.name}(${it.parameterTypes.joinToString(",") { p -> p.simpleName }}):${it.returnType.simpleName}" }}")
            for (m in cls.declaredMethods) {
                if (java.lang.reflect.Modifier.isStatic(m.modifiers) || java.lang.reflect.Modifier.isAbstract(m.modifiers)) continue
                if (m.parameterCount == 1 && m.parameterTypes[0] == Int::class.javaPrimitiveType) {
                    runCatching {
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val cfg = ThemeModuleEntry.cachedConfig ?: return
                                if (!cfg.enabled) return
                                val target = param.args[0] as? Int ?: return
                                if (target in 0..3) {
                                    ThemeModuleEntry.onPagerScrolled(target, 0f)
                                }
                            }
                        })
                        XposedBridge.log("$TAG: Hooked MainPagerState.animateToPage (${cls.name}.${m.name})")
                    }
                }
            }
            // Hook 0-arg Int getter (selectedPage) & syncPage
            val intGetter = cls.declaredMethods.firstOrNull {
                !java.lang.reflect.Modifier.isStatic(it.modifiers) &&
                    it.parameterCount == 0 &&
                    it.returnType == Int::class.javaPrimitiveType
            }
            if (intGetter != null) {
                intGetter.isAccessible = true
                for (m in cls.declaredMethods) {
                    if (m.parameterCount == 0 && m.returnType == Void.TYPE) {
                        runCatching {
                            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                                override fun afterHookedMethod(param: MethodHookParam) {
                                    val cfg = ThemeModuleEntry.cachedConfig ?: return
                                    if (!cfg.enabled) return
                                    val page = runCatching { intGetter.invoke(param.thisObject) as? Int }.getOrNull() ?: return
                                    if (page in 0..3) {
                                        ThemeModuleEntry.onPagerScrolled(page, 0f)
                                    }
                                }
                            })
                        }
                    }
                }
            }
        }

        // Hook MainActivityViewModel.setSelectedMainPage(int) via ViewModel subclass in me.weishu.kernelsu
        val vmCandidates = bridge.findClass {
            searchPackages("me.weishu.kernelsu")
            matcher {
                superClass("androidx.lifecycle.ViewModel")
            }
        }
        for (c in vmCandidates) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            for (m in cls.declaredMethods) {
                if (!java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                    m.parameterCount == 1 &&
                    m.parameterTypes[0] == Int::class.javaPrimitiveType &&
                    m.returnType == Void.TYPE
                ) {
                    runCatching {
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val cfg = ThemeModuleEntry.cachedConfig ?: return
                                if (!cfg.enabled) return
                                val page = param.args[0] as? Int ?: return
                                if (page in 0..3) {
                                    ThemeModuleEntry.onPagerScrolled(page, 0f)
                                }
                            }
                        })
                        XposedBridge.log("$TAG: Hooked ViewModel page setter (${cls.name}.${m.name})")
                    }
                }
            }
        }

        // Also hook MainPagerState if unobfuscated
        val mainPagerCls = XposedHelpers.findClassIfExists("me.weishu.kernelsu.ui.component.bottombar.MainPagerState", classLoader)
        if (mainPagerCls != null) {
            for (m in mainPagerCls.declaredMethods) {
                if (m.name == "syncPage" || m.name == "animateToPage") {
                    runCatching {
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                val cfg = ThemeModuleEntry.cachedConfig ?: return
                                if (!cfg.enabled || (!cfg.enableWallpaperParallax && cfg.pageBackgroundSlots.isEmpty())) return
                                val page = runCatching {
                                    XposedHelpers.callMethod(param.thisObject, "getSelectedPage") as? Int
                                }.getOrNull() ?: return
                                if (page in 0..3) {
                                    ThemeModuleEntry.onPagerScrolled(page, 0f)
                                }
                            }
                        })
                    }
                }
            }
            XposedBridge.log("$TAG: Hooked MainPagerState")
        }
    }

    private fun hookCanvasCardBackground() {
        val clipPath = android.graphics.Path()
        val rectF = android.graphics.RectF()
        val matrix = android.graphics.Matrix()
        val mValues = FloatArray(9)
        val cardPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val srcRect = android.graphics.Rect()
        val dstRect = android.graphics.RectF()

        val handleNavBefore: (XC_MethodHook.MethodHookParam, android.graphics.Canvas, Float, Float, Float, Float, android.graphics.Paint) -> Unit = { param, canvas, left, top, right, bottom, paint ->
            val cfg = ThemeModuleEntry.cachedConfig
            if (cfg != null && cfg.enabled && (cfg.navIndicatorAlphaPercent < 100 || cfg.navIndicatorColor != 0)) {
                if (paint.alpha > 0 && paint.style == android.graphics.Paint.Style.FILL) {
                    val dm = android.content.res.Resources.getSystem().displayMetrics
                    val density = dm.density
                    val screenW = dm.widthPixels.toFloat()
                    val screenH = dm.heightPixels.toFloat()
                    val isLandscape = screenW > screenH
                    val w = right - left
                    val h = bottom - top
                    val isPillSize = if (isLandscape) {
                        w in (40f * density)..(320f * density) && h in (24f * density)..(76f * density)
                    } else {
                        w in (40f * density)..(220f * density) && h in (24f * density)..(72f * density)
                    }
                    if (isPillSize) {
                        @Suppress("DEPRECATION")
                        canvas.getMatrix(matrix)
                        matrix.getValues(mValues)
                        val sx = mValues[android.graphics.Matrix.MTRANS_X] + left
                        val sy = mValues[android.graphics.Matrix.MTRANS_Y] + top
                        val inNavRegion = if (isLandscape) {
                            (sx < 260f * density && sy > 80f * density) || sy > screenH - 150f * density
                        } else {
                            sy > screenH - 160f * density
                        }
                        if (inNavRegion) {
                            param.setObjectExtra("orig_nav_paint", intArrayOf(paint.color, paint.alpha))
                            if (cfg.navIndicatorAlphaPercent <= 0) {
                                param.result = null
                            } else {
                                if (cfg.navIndicatorColor != 0) {
                                    paint.color = cfg.navIndicatorColor
                                }
                                paint.alpha = (paint.alpha * cfg.navIndicatorAlphaPercent.coerceIn(0, 100) / 100)
                            }
                        }
                    }
                }
            }
        }

        val handleNavAfter: (XC_MethodHook.MethodHookParam, android.graphics.Paint) -> Unit = { param, paint ->
            val orig = param.getObjectExtra("orig_nav_paint") as? IntArray
            if (orig != null) {
                paint.color = orig[0]
                paint.alpha = orig[1]
            }
        }

        val attenuateStatusCardBefore: (XC_MethodHook.MethodHookParam, android.graphics.Canvas, Float, Float, Float, Float, android.graphics.Paint) -> Unit = { param, canvas, left, top, right, bottom, paint ->
            val cfg = ThemeModuleEntry.cachedConfig
            if (cfg != null && cfg.enabled && cfg.hasCardBackground && paint.alpha > 0 && paint.style == android.graphics.Paint.Style.FILL) {
                val dm = android.content.res.Resources.getSystem().displayMetrics
                val density = dm.density
                val w = right - left
                val h = bottom - top
                if (w >= 200f * density && h in (52f * density)..(700f * density)) {
                    @Suppress("DEPRECATION")
                    canvas.getMatrix(matrix)
                    matrix.getValues(mValues)
                    val screenY = mValues[android.graphics.Matrix.MTRANS_Y] + top
                    val maxY = if (h < 78f * density) dm.heightPixels * 0.38f else dm.heightPixels * 0.56f
                    if (screenY <= maxY) {
                        param.setObjectExtra("orig_card_alpha", paint.alpha)
                        val cardAlphaRatio = cfg.statusCardBgAlphaPercent.coerceIn(0, 100) / 100f
                        paint.alpha = (paint.alpha * (1f - cardAlphaRatio * 0.85f)).toInt().coerceIn(0, 255)
                    }
                }
            }
        }

        val restoreStatusCardAfter: (XC_MethodHook.MethodHookParam, android.graphics.Paint) -> Unit = { param, paint ->
            val origAlpha = param.getObjectExtra("orig_card_alpha") as? Int
            if (origAlpha != null) {
                paint.alpha = origAlpha
            }
        }

        val hook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val left = param.args[0] as? Float ?: return
                val top = param.args[1] as? Float ?: return
                val right = param.args[2] as? Float ?: return
                val bottom = param.args[3] as? Float ?: return
                val paint = param.args[6] as? android.graphics.Paint ?: return
                handleNavBefore(param, canvas, left, top, right, bottom, paint)
                if (param.result == null && param.getObjectExtra("orig_nav_paint") == null) {
                    attenuateStatusCardBefore(param, canvas, left, top, right, bottom, paint)
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                val navPaint = param.args[6] as? android.graphics.Paint ?: return
                handleNavAfter(param, navPaint)
                restoreStatusCardAfter(param, navPaint)
                val cfg = ThemeModuleEntry.cachedConfig ?: return
                if (!cfg.enabled) return
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val left = param.args[0] as? Float ?: return
                val top = param.args[1] as? Float ?: return
                val right = param.args[2] as? Float ?: return
                val bottom = param.args[3] as? Float ?: return
                val rx = param.args[4] as? Float ?: return
                val ry = param.args[5] as? Float ?: return
                val paint = param.args[6] as? android.graphics.Paint ?: return
                if (paint.alpha == 0 || paint.style == android.graphics.Paint.Style.STROKE) return

                val dm = android.content.res.Resources.getSystem().displayMetrics
                val density = dm.density
                val w = right - left
                val h = bottom - top

                // COUI-Kit ColorOS 17 outline rim glow for rounded cards
                if (cfg.uiMode == "coui" && w >= 180f * density && h >= 54f * density && rx >= 12f * density) {
                    val rimPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 1.2f * density
                        val isDark = resolveIsDark(cfg)
                        val topRim = if (isDark) android.graphics.Color.argb(68, 255, 255, 255) else android.graphics.Color.argb(145, 255, 255, 255)
                        val botRim = if (isDark) android.graphics.Color.argb(18, 255, 255, 255) else android.graphics.Color.argb(35, 0, 102, 255)
                        shader = android.graphics.LinearGradient(0f, top, 0f, bottom, topRim, botRim, android.graphics.Shader.TileMode.CLAMP)
                    }
                    canvas.drawRoundRect(left, top, right, bottom, rx, ry, rimPaint)
                }

                if (!cfg.hasCardBackground) return
                ensureCardBackgroundLoaded(cfg)
                val bmp = cardBackgroundBitmap ?: return
                if (w < 200f * density || h < 52f * density || h > 700f * density || rx < 10f) return

                @Suppress("DEPRECATION")
                canvas.getMatrix(matrix)
                matrix.getValues(mValues)
                val screenY = mValues[android.graphics.Matrix.MTRANS_Y] + top
                val maxScreenY = if (h < 78f * density) dm.heightPixels * 0.38f else dm.heightPixels * 0.56f
                if (screenY > maxScreenY) return

                rectF.set(left, top, right, bottom)
                clipPath.reset()
                clipPath.addRoundRect(rectF, rx, ry, android.graphics.Path.Direction.CW)

                val scale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = left + (w - drawW) * 0.5f
                val dy = top + (h - drawH) * 0.15f
                srcRect.set(0, 0, bmp.width, bmp.height)
                dstRect.set(dx, dy, dx + drawW, dy + drawH)
                val cardAlpha = (cfg.statusCardBgAlphaPercent.coerceIn(0, 100) * 255 / 100)
                if (cardAlpha == 0) return
                cardPaint.alpha = cardAlpha

                val saveCount = canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawBitmap(bmp, srcRect, dstRect, cardPaint)
                canvas.restoreToCount(saveCount)
                ThemeModuleEntry.updateStatusCardBounds(
                    mValues[android.graphics.Matrix.MTRANS_X] + left,
                    screenY,
                    mValues[android.graphics.Matrix.MTRANS_X] + right,
                    mValues[android.graphics.Matrix.MTRANS_Y] + bottom,
                )
            }
        }

        val pathHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val path = param.args[0] as? android.graphics.Path ?: return
                val paint = param.args[1] as? android.graphics.Paint ?: return
                path.computeBounds(rectF, true)
                handleNavBefore(param, canvas, rectF.left, rectF.top, rectF.right, rectF.bottom, paint)
                if (param.result == null && param.getObjectExtra("orig_nav_paint") == null) {
                    attenuateStatusCardBefore(param, canvas, rectF.left, rectF.top, rectF.right, rectF.bottom, paint)
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                val navPaint = param.args[1] as? android.graphics.Paint ?: return
                handleNavAfter(param, navPaint)
                restoreStatusCardAfter(param, navPaint)
                val cfg = ThemeModuleEntry.cachedConfig ?: return
                if (!cfg.enabled) return
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val path = param.args[0] as? android.graphics.Path ?: return
                val paint = param.args[1] as? android.graphics.Paint ?: return
                if (paint.alpha == 0 || paint.style == android.graphics.Paint.Style.STROKE) return

                val dm = android.content.res.Resources.getSystem().displayMetrics
                val density = dm.density
                path.computeBounds(rectF, true)
                val w = rectF.width()
                val h = rectF.height()

                // COUI-Kit ColorOS 17 outline rim glow for path-rendered rounded cards
                if (cfg.uiMode == "coui" && w >= 180f * density && h >= 54f * density) {
                    val rimPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 1.4f * density
                        val isDark = resolveIsDark(cfg)
                        val topRim = if (isDark) android.graphics.Color.argb(78, 255, 255, 255) else android.graphics.Color.argb(165, 255, 255, 255)
                        val botRim = if (isDark) android.graphics.Color.argb(24, 255, 255, 255) else android.graphics.Color.argb(45, 0, 102, 255)
                        shader = android.graphics.LinearGradient(0f, rectF.top, 0f, rectF.bottom, topRim, botRim, android.graphics.Shader.TileMode.CLAMP)
                    }
                    canvas.drawPath(path, rimPaint)
                }

                if (!cfg.hasCardBackground) return
                ensureCardBackgroundLoaded(cfg)
                val bmp = cardBackgroundBitmap ?: return
                if (w < 200f * density || h < 52f * density || h > 700f * density) return

                @Suppress("DEPRECATION")
                canvas.getMatrix(matrix)
                matrix.getValues(mValues)
                val screenY = mValues[android.graphics.Matrix.MTRANS_Y] + rectF.top
                val maxScreenY = if (h < 78f * density) dm.heightPixels * 0.38f else dm.heightPixels * 0.56f
                if (screenY > maxScreenY) return

                val scale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = rectF.left + (w - drawW) * 0.5f
                val dy = rectF.top + (h - drawH) * 0.5f
                srcRect.set(0, 0, bmp.width, bmp.height)
                dstRect.set(dx, dy, dx + drawW, dy + drawH)
                val cardAlpha = (cfg.statusCardBgAlphaPercent.coerceIn(0, 100) * 255 / 100)
                if (cardAlpha == 0) return
                cardPaint.alpha = cardAlpha

                val saveCount = canvas.save()
                canvas.clipPath(path)
                canvas.drawBitmap(bmp, srcRect, dstRect, cardPaint)
                canvas.restoreToCount(saveCount)
                ThemeModuleEntry.updateStatusCardBounds(
                    mValues[android.graphics.Matrix.MTRANS_X] + rectF.left,
                    screenY,
                    mValues[android.graphics.Matrix.MTRANS_X] + rectF.right,
                    mValues[android.graphics.Matrix.MTRANS_Y] + rectF.bottom,
                )
            }
        }

        val rectHook = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val left = param.args[0] as? Float ?: return
                val top = param.args[1] as? Float ?: return
                val right = param.args[2] as? Float ?: return
                val bottom = param.args[3] as? Float ?: return
                val paint = param.args[4] as? android.graphics.Paint ?: return
                handleNavBefore(param, canvas, left, top, right, bottom, paint)
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                val navPaint = param.args[4] as? android.graphics.Paint ?: return
                handleNavAfter(param, navPaint)
                val cfg = ThemeModuleEntry.cachedConfig ?: return
                if (!cfg.enabled || !cfg.hasCardBackground) return
                ensureCardBackgroundLoaded(cfg)
                val bmp = cardBackgroundBitmap ?: return
                val canvas = param.thisObject as? android.graphics.Canvas ?: return
                val left = param.args[0] as? Float ?: return
                val top = param.args[1] as? Float ?: return
                val right = param.args[2] as? Float ?: return
                val bottom = param.args[3] as? Float ?: return
                val paint = param.args[4] as? android.graphics.Paint ?: return
                if (paint.alpha == 0 || paint.style == android.graphics.Paint.Style.STROKE) return

                val dm = android.content.res.Resources.getSystem().displayMetrics
                val density = dm.density
                val w = right - left
                val h = bottom - top
                if (w < 200f * density || h < 78f * density || h > 700f * density) return

                @Suppress("DEPRECATION")
                canvas.getMatrix(matrix)
                matrix.getValues(mValues)
                val screenY = mValues[android.graphics.Matrix.MTRANS_Y] + top
                val maxScreenY = dm.heightPixels * 0.56f
                if (screenY > maxScreenY) return

                val c = paint.color
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                if (maxOf(r, g, b) - minOf(r, g, b) < 12) return

                val scale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val dx = left + (w - drawW) * 0.5f
                val dy = top + (h - drawH) * 0.15f
                srcRect.set(0, 0, bmp.width, bmp.height)
                dstRect.set(dx, dy, dx + drawW, dy + drawH)
                val cardAlpha = (cfg.statusCardBgAlphaPercent.coerceIn(0, 100) * 255 / 100)
                if (cardAlpha == 0) return
                cardPaint.alpha = cardAlpha

                val saveCount = canvas.save()
                canvas.clipRect(left, top, right, bottom)
                canvas.drawBitmap(bmp, srcRect, dstRect, cardPaint)
                canvas.restoreToCount(saveCount)
                ThemeModuleEntry.updateStatusCardBounds(
                    mValues[android.graphics.Matrix.MTRANS_X] + left,
                    screenY,
                    mValues[android.graphics.Matrix.MTRANS_X] + right,
                    mValues[android.graphics.Matrix.MTRANS_Y] + bottom,
                )
            }
        }

        val targetClasses = listOfNotNull(
            runCatching { Class.forName("android.graphics.BaseRecordingCanvas") }.getOrNull(),
            android.graphics.Canvas::class.java,
        )
        for (cls in targetClasses) {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    cls,
                    "drawRect",
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    android.graphics.Paint::class.java,
                    rectHook,
                )
            }
            runCatching {
                XposedHelpers.findAndHookMethod(
                    cls,
                    "drawRoundRect",
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    Float::class.javaPrimitiveType,
                    android.graphics.Paint::class.java,
                    hook,
                )
            }
            runCatching {
                XposedHelpers.findAndHookMethod(
                    cls,
                    "drawPath",
                    android.graphics.Path::class.java,
                    android.graphics.Paint::class.java,
                    pathHook,
                )
            }
        }
    }

    fun ensureBottomBarIconsLoaded(cfg: ActiveThemeConfig) {
        if (!cfg.enabled || cfg.bottomBarIconSlots.isEmpty()) {
            bottomBarBitmaps.clear()
            lastLoadedIconsAt = -1L
            return
        }
        if (lastLoadedIconsAt == cfg.updatedAt && bottomBarBitmaps.isNotEmpty()) return
        lastLoadedIconsAt = cfg.updatedAt
        runCatching {
            val prefs = de.robv.android.xposed.XSharedPreferences(
                "com.ksu.bainiao",
                com.sukisu.theme.lsposed.bridge.ThemeConfigStore.BOTTOM_ICON_PREFS_NAME
            )
            prefs.reload()
            for (slot in listOf("home", "superuser", "modules", "settings")) {
                val b64 = prefs.getString("icon_$slot", null)
                if (!b64.isNullOrBlank()) {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) bottomBarBitmaps[slot] = prepareBlendedIconBitmap(bmp)
                } else {
                    bottomBarBitmaps.remove(slot)
                }
            }
            XposedBridge.log("$TAG: Loaded custom bottom bar icons: ${bottomBarBitmaps.keys}")
        }
    }

    private fun prepareBlendedIconBitmap(src: android.graphics.Bitmap): android.graphics.Bitmap {
        // 1. Trim transparent outer padding so artwork matches the exact original 24dp icon size
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = (pixels[row + x] ushr 24) and 0xFF
                if (a > 16) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val cropped = if (maxX >= minX && maxY >= minY && (minX > 0 || minY > 0 || maxX < w - 1 || maxY < h - 1)) {
            android.graphics.Bitmap.createBitmap(src, minX, minY, maxX - minX + 1, maxY - minY + 1)
        } else {
            src
        }

        // 2. If corners are opaque (square background icon), clip to a smooth squircle so it blends in cleanly
        val cw = cropped.width
        val ch = cropped.height
        if (cw >= 4 && ch >= 4) {
            val cornersOpaque = listOf(
                cropped.getPixel(0, 0),
                cropped.getPixel(cw - 1, 0),
                cropped.getPixel(0, ch - 1),
                cropped.getPixel(cw - 1, ch - 1),
            ).all { ((it ushr 24) and 0xFF) > 200 }
            if (cornersOpaque) {
                val out = android.graphics.Bitmap.createBitmap(cw, ch, android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(out)
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                val r = minOf(cw, ch) * 0.30f
                canvas.drawRoundRect(android.graphics.RectF(0f, 0f, cw.toFloat(), ch.toFloat()), r, r, p)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(cropped, 0f, 0f, p)
                if (cropped !== src) cropped.recycle()
                return out
            }
        }
        return cropped
    }

    private fun resolveSlotForVectorName(name: String?): String? = when (name) {
        "Rounded.Cottage", "Filled.Home", "Outlined.Home" -> "home"
        "Rounded.Security", "Filled.Shield", "Outlined.Shield" -> "superuser"
        "Rounded.Extension", "Filled.Extension", "Outlined.Extension" -> "modules"
        "Rounded.Settings", "Filled.Settings", "Outlined.Settings" -> "settings"
        "Rounded.CheckCircle", "Filled.CheckCircle", "Outlined.CheckCircle",
        "Rounded.CheckCircleOutline", "Filled.CheckCircleOutline", "Outlined.CheckCircleOutline",
        "Rounded.Check", "Filled.Check", "Outlined.Check" -> "card_decoration"
        // Home info & common KernelSU icons -> COUI equivalents
        "Filled.Tag", "Rounded.Tag", "Outlined.Tag" -> "coui_manager"
        "Filled.DeveloperBoard", "Rounded.DeveloperBoard", "Outlined.DeveloperBoard",
        "Filled.Memory", "Rounded.Memory" -> "coui_kernel"
        "Filled.Smartphone", "Rounded.Smartphone", "Outlined.Smartphone",
        "Filled.PhoneAndroid", "Rounded.PhoneAndroid" -> "coui_device"
        "Filled.Fingerprint", "Rounded.Fingerprint", "Outlined.Fingerprint" -> "coui_fingerprint"
        "Filled.Security", "Outlined.Security" -> "coui_selinux"
        "Filled.FilterList", "Rounded.FilterList", "Outlined.FilterList" -> "coui_seccomp"
        "Filled.VolunteerActivism", "Rounded.VolunteerActivism",
        "Filled.Favorite", "Rounded.Favorite" -> "coui_support"
        "Filled.MenuBook", "Rounded.MenuBook", "AutoMirrored.Filled.MenuBook",
        "AutoMirrored.Rounded.MenuBook" -> "coui_learn"
        "Filled.KeyboardArrowRight", "Rounded.KeyboardArrowRight",
        "AutoMirrored.Filled.KeyboardArrowRight", "AutoMirrored.Rounded.KeyboardArrowRight" -> "coui_next"
        "Filled.ArrowBack", "Rounded.ArrowBack",
        "AutoMirrored.Filled.ArrowBack", "AutoMirrored.Rounded.ArrowBack" -> "coui_back"
        "Filled.Add", "Rounded.Add" -> "coui_add"
        "Filled.MoreVert", "Rounded.MoreVert" -> "coui_more"
        "Filled.Delete", "Rounded.Delete", "Outlined.Delete" -> "coui_trash"
        "Filled.Download", "Rounded.Download", "Filled.GetApp" -> "coui_download"
        "Filled.PlayArrow", "Rounded.PlayArrow" -> "coui_play"
        "Filled.Update", "Rounded.Update", "Filled.SystemUpdate" -> "coui_update"
        "Filled.Palette", "Rounded.Palette", "Filled.DarkMode", "Rounded.DarkMode" -> "coui_theme"
        "Filled.Info", "Rounded.Info", "Outlined.Info" -> "coui_about"
        "Filled.BugReport", "Rounded.BugReport", "Filled.Share", "Rounded.Share" -> "coui_send_log"
        else -> null
    }

    private fun findPainterSlot(painter: Any): String {
        painterSlotCache[painter]?.let { return it }
        var found: String? = null
        val visited = mutableSetOf<Any>()
        fun scan(obj: Any, depth: Int) {
            if (found != null || depth > 2 || !visited.add(obj)) return
            for (f in obj.javaClass.declaredFields) {
                if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                f.isAccessible = true
                val v = runCatching { f.get(obj) }.getOrNull() ?: continue
                if (v is String) {
                    val slot = resolveSlotForVectorName(v)
                    if (slot != null) {
                        found = slot
                        return
                    }
                } else if (!v.javaClass.isPrimitive && depth < 2 && !v.javaClass.name.startsWith("java.")) {
                    scan(v, depth + 1)
                }
            }
        }
        scan(painter, 0)
        val res = found ?: ""
        painterSlotCache[painter] = res
        return res
    }

    private fun hookVectorPainters(bridge: DexKitBridge, classLoader: ClassLoader) {
        val candidates = bridge.findClass {
            matcher {
                fields {
                    count(2..12)
                }
                methods {
                    add { returnType = "long"; paramCount = 0 }
                    add { returnType = "void"; paramCount = 1 }
                }
            }
        }.filter { data ->
            data.methods.any { m ->
                m.returnTypeName == "void" && m.paramCount == 1 && !m.paramTypeNames[0].startsWith("android.") && m.paramTypeNames[0] != "java.lang.Object"
            } && data.fields.any { f -> !f.typeName.startsWith("java.") && f.typeName != "long" && f.typeName != "int" && f.typeName != "float" && f.typeName != "boolean" }
        }
        XposedBridge.log("$TAG: VectorPainter candidates=${candidates.size}: ${candidates.take(12).joinToString { it.name }}")
        for (c in candidates) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            for (m in cls.declaredMethods) {
                if (m.returnType != Void.TYPE || m.parameterCount != 1 || java.lang.reflect.Modifier.isStatic(m.modifiers)) continue
                val pType = m.parameterTypes[0]
                if (pType.isPrimitive || pType == String::class.java || pType == Any::class.java) continue
                runCatching {
                    XposedBridge.hookMethod(m, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            val cfg = ThemeModuleEntry.cachedConfig ?: return
                            if (!cfg.enabled) return
                            val slot = findPainterSlot(param.thisObject)
                            if (slot.isEmpty()) return
                            if (slot == "card_decoration") {
                                val (dw, _) = findDrawScopeSize(param.args[0]) ?: (0f to 0f)
                                val density = android.content.res.Resources.getSystem().displayMetrics.density
                                if (cfg.hideHomeCardDecoration && dw >= 32f * density) {
                                    param.result = null
                                } else if (cfg.uiMode == "coui" && dw >= 32f * density) {
                                    val bmp = getCouiVectorBitmap("coui_working", resolveIsDark(cfg), cfg.couiKeyColor)
                                    val drawScope = param.args[0]
                                    if (bmp != null && drawScope != null && drawBitmapToScope(drawScope, bmp, applyBottomBarScale = false)) {
                                        param.result = null
                                    }
                                }
                                return
                            }
                            if (slot in cfg.bottomBarIconSlots) {
                                ensureBottomBarIconsLoaded(cfg)
                                val bmp = bottomBarBitmaps[slot] ?: return
                                val drawScope = param.args[0] ?: return
                                if (drawBitmapToScope(drawScope, bmp, applyBottomBarScale = true)) {
                                    param.result = null
                                }
                            } else if (cfg.uiMode == "coui") {
                                val bmp = getCouiVectorBitmap(slot, resolveIsDark(cfg), cfg.couiKeyColor) ?: return
                                val drawScope = param.args[0] ?: return
                                val isBottomSlot = slot in setOf("home", "superuser", "modules", "settings")
                                if (drawBitmapToScope(drawScope, bmp, applyBottomBarScale = isBottomSlot)) {
                                    param.result = null
                                }
                            }
                        }
                    })
                }
            }
        }
    }

    private val couiIconBitmaps = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()

    private fun getCouiVectorBitmap(slot: String, isDark: Boolean, couiKeyColor: Int?): android.graphics.Bitmap? {
        val tint = when {
            slot == "coui_working" && couiKeyColor != null && couiKeyColor != 0 -> couiKeyColor
            slot in setOf("home", "superuser", "modules", "settings") && couiKeyColor != null && couiKeyColor != 0 -> couiKeyColor
            else -> if (isDark) android.graphics.Color.parseColor("#E6EEFF") else android.graphics.Color.parseColor("#111622")
        }
        val key = "${slot}_$tint"
        couiIconBitmaps[key]?.let { return it }
        val resName = when (slot) {
            "home" -> "manager_coui_home"
            "superuser" -> "manager_coui_superuser"
            "modules" -> "manager_coui_module"
            "settings" -> "manager_coui_settings"
            "coui_working" -> "manager_coui_working"
            "coui_manager" -> "manager_coui_manager_version"
            "coui_kernel" -> "manager_coui_kernel_version"
            "coui_device" -> "manager_coui_device_model"
            "coui_fingerprint" -> "manager_coui_fingerprint"
            "coui_selinux" -> "manager_coui_selinux"
            "coui_seccomp" -> "manager_coui_seccomp"
            "coui_support" -> "manager_coui_support"
            "coui_learn" -> "manager_coui_learn"
            "coui_next" -> "manager_coui_next"
            "coui_back" -> "manager_coui_back"
            "coui_add" -> "manager_coui_add"
            "coui_more" -> "manager_coui_more"
            "coui_trash" -> "manager_coui_module_trash"
            "coui_download" -> "manager_coui_module_download"
            "coui_play" -> "manager_coui_module_play"
            "coui_update" -> "manager_coui_check_update"
            "coui_theme" -> "manager_coui_theme_moon"
            "coui_about" -> "manager_coui_settings_about"
            "coui_send_log" -> "manager_coui_settings_send_log"
            else -> return null
        }
        val apkPath = ThemeModuleEntry.moduleApkPath
        if (apkPath.isBlank()) return null
        return runCatching {
            val modRes = android.content.res.XModuleResources.createInstance(apkPath, null)
            val id = modRes.getIdentifier(resName, "drawable", "com.ksu.bainiao")
            if (id == 0) return null
            val drawable = modRes.getDrawable(id, null)?.mutate() ?: return null
            drawable.setTint(tint)
            val size = 96
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            couiIconBitmaps[key] = bmp
            bmp
        }.getOrNull()
    }

    private fun findNativeCanvas(obj: Any, depth: Int = 0, visited: MutableSet<Any> = mutableSetOf()): android.graphics.Canvas? {
        if (depth > 3 || !visited.add(obj)) return null
        if (obj is android.graphics.Canvas) return obj
        for (f in obj.javaClass.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            val v = runCatching { f.get(obj) }.getOrNull() ?: continue
            if (v is android.graphics.Canvas) return v
            if (!v.javaClass.isPrimitive && !v.javaClass.name.startsWith("java.") && !v.javaClass.name.startsWith("android.")) {
                findNativeCanvas(v, depth + 1, visited)?.let { return it }
            }
        }
        for (m in obj.javaClass.methods) {
            if (m.parameterCount != 0 || m.returnType.isPrimitive || java.lang.reflect.Modifier.isStatic(m.modifiers)) continue
            val rType = m.returnType.name
            if (rType.startsWith("java.") || rType.startsWith("android.")) continue
            val v = runCatching { m.invoke(obj) }.getOrNull() ?: continue
            if (v is android.graphics.Canvas) return v
            findNativeCanvas(v, depth + 1, visited)?.let { return it }
        }
        return null
    }

    private fun findDrawScopeSize(drawScope: Any): Pair<Float, Float>? {
        var best: Pair<Float, Float>? = null
        var bestSum = -1f
        for (m in drawScope.javaClass.methods) {
            if (m.parameterCount == 0 && m.returnType == Long::class.javaPrimitiveType && !java.lang.reflect.Modifier.isStatic(m.modifiers)) {
                val packed = runCatching { m.invoke(drawScope) as? Long }.getOrNull() ?: continue
                val w = java.lang.Float.intBitsToFloat((packed ushr 32).toInt())
                val h = java.lang.Float.intBitsToFloat((packed and 0xFFFFFFFFL).toInt())
                if (w in 12f..512f && h in 12f..512f && !w.isNaN() && !h.isNaN()) {
                    val sum = w + h
                    if (sum > bestSum) {
                        bestSum = sum
                        best = w to h
                    }
                }
            }
        }
        return best
    }

    private fun drawBitmapToScope(drawScope: Any, bmp: android.graphics.Bitmap, applyBottomBarScale: Boolean = true): Boolean {
        return runCatching {
            val nativeCanvas = findNativeCanvas(drawScope) ?: return false
            val (w, h) = findDrawScopeSize(drawScope) ?: return false
            val userScale = if (applyBottomBarScale) {
                (ThemeModuleEntry.cachedConfig?.bottomBarIconScale ?: 1.0f).coerceIn(0.5f, 1.25f)
            } else 1.0f
            val bw = bmp.width.toFloat().coerceAtLeast(1f)
            val bh = bmp.height.toFloat().coerceAtLeast(1f)
            val scale = minOf(w / bw, h / bh) * userScale
            val dw = bw * scale
            val dh = bh * scale
            val left = (w - dw) / 2f
            val top = (h - dh) / 2f
            nativeCanvas.drawBitmap(bmp, null, android.graphics.RectF(left, top, left + dw, top + dh), iconPaint)
            true
        }.getOrDefault(false)
    }

    private fun hookDpCornerSize(bridge: DexKitBridge, classLoader: ClassLoader) {
        val direct = XposedHelpers.findClassIfExists(
            "androidx.compose.foundation.shape.DpCornerSize",
            classLoader
        )
        if (direct != null) {
            installDpCornerHook(direct)
            return
        }
        val candidates = bridge.findClass {
            matcher {
                fields {
                    count(1)
                    add {
                        type = "float"
                    }
                }
                methods {
                    add {
                        returnType = "float"
                        paramCount = 2
                    }
                }
            }
        }.filter { data ->
            data.methods.any { m ->
                m.returnTypeName == "float" && m.paramTypeNames.size == 2 && m.paramTypeNames[0] == "long"
            } && data.methods.any { it.name == "toString" }
        }
        for (c in candidates) {
            val cls = XposedHelpers.findClassIfExists(c.name, classLoader) ?: continue
            XposedBridge.log("$TAG: Found DpCornerSize candidate via DexKit: ${c.name}")
            installDpCornerHook(cls)
        }
    }

    private fun installDpCornerHook(cornerClass: Class<*>) {
        XposedBridge.hookAllConstructors(cornerClass, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val cfg = ThemeModuleEntry.cachedConfig?.takeIf { it.enabled } ?: return
                val targetCorner = when {
                    cfg.customCardCornerDp >= 0f -> cfg.customCardCornerDp.coerceIn(0f, 36f)
                    cfg.uiMode == "coui" -> 18f
                    else -> return
                }
                val orig = param.args.firstOrNull() as? Float ?: return
                if (orig in 10f..24f) {
                    param.args[0] = targetCorner
                }
            }
        })
        XposedBridge.log("$TAG: Hooked DpCornerSize (${cornerClass.name})")
    }

    private fun effectiveCardAlpha(cfg: ActiveThemeConfig): Float =
        cfg.cardBackgroundAlphaPercent.coerceIn(0, 100) / 100f

    fun refreshActiveColors(cfg: ActiveThemeConfig) {
        if (!cfg.enabled) return
        val miuixSnapshot = synchronized(trackedMiuixInstances) { trackedMiuixInstances.entries.toList() }
        for ((instance, cls) in miuixSnapshot) {
            runCatching { applyToMutableStateColorFields(instance, cls, cfg) }
        }
        val materialSnapshot = synchronized(trackedMaterialInstances) { trackedMaterialInstances.entries.toList() }
        for ((instance, cls) in materialSnapshot) {
            runCatching { applyToMaterialColorScheme(instance, cls, cfg) }
        }
    }

    fun restoreAll() {
        val matSnapshot = synchronized(trackedMaterialInstances) { trackedMaterialInstances.entries.toList() }
        for ((instance, cls) in matSnapshot) {
            val orig = originalMaterialLongs[instance] ?: continue
            val longFields = cls.declaredFields
                .filter { it.type == Long::class.javaPrimitiveType }
                .onEach { it.isAccessible = true }
            for (i in longFields.indices) {
                if (i < orig.size) {
                    runCatching { longFields[i].setLong(instance, orig[i]) }
                }
            }
        }
        val stateSnapshot = synchronized(trackedMiuixStates) { trackedMiuixStates.toList() }
        for (stateObj in stateSnapshot) {
            val origArgb = originalStateArgb[stateObj] ?: continue
            val setValueMethod = stateObj.javaClass.methods.firstOrNull {
                it.name == "setValue" && it.parameterCount == 1
            } ?: continue
            val getValueMethod = stateObj.javaClass.methods.firstOrNull {
                it.name == "getValue" && it.parameterCount == 0
            } ?: continue
            val boxed = runCatching { getValueMethod.invoke(stateObj) }.getOrNull() ?: continue
            val ctor = runCatching {
                boxed.javaClass.getDeclaredConstructor(Long::class.javaPrimitiveType).apply { isAccessible = true }
            }.getOrNull() ?: continue
            val packed = (origArgb.toLong() and 0xFFFFFFFFL) shl 32
            runCatching { ctor.newInstance(packed) }.getOrNull()?.let { restored ->
                runCatching { setValueMethod.invoke(stateObj, restored) }
            }
        }
    }

    private fun applyToMaterialColorScheme(instance: Any, cls: Class<*>, cfg: ActiveThemeConfig) {
        trackedMaterialInstances[instance] = cls
        val hasNamedFields = findField(cls, "background") != null
        val longFields = cls.declaredFields
            .filter { it.type == Long::class.javaPrimitiveType }
            .onEach { it.isAccessible = true }

        val origLongs = originalMaterialLongs.getOrPut(instance) {
            LongArray(longFields.size) { i -> runCatching { longFields[i].getLong(instance) }.getOrDefault(0L) }
        }
        // Restore original colors before re-applying so live refresh works cleanly
        for (i in longFields.indices) {
            if (i < origLongs.size) {
                runCatching { longFields[i].setLong(instance, origLongs[i]) }
            }
        }

        val isDark = if (hasNamedFields) {
            isDarkBackground(readComposeColor(instance, cls, "background"))
        } else {
            val lightSurfaces = longFields.count { f ->
                val v = runCatching { f.getLong(instance) }.getOrNull() ?: return@count false
                isSurfaceForCurrentMode((v ushr 32).toInt(), isDark = false)
            }
            val darkSurfaces = longFields.count { f ->
                val v = runCatching { f.getLong(instance) }.getOrNull() ?: return@count false
                isSurfaceForCurrentMode((v ushr 32).toInt(), isDark = true)
            }
            if (lightSurfaces != darkSurfaces) darkSurfaces > lightSurfaces else resolveIsDark(cfg)
        }
        val baseOverlay = parseOverlayTokens(cfg, isDark)
        val overlay = if (cfg.uiMode == "coui") {
            // Match ItosEO/KernelSU CouiTheme.kt (withCouiSurfaces + CouiPresets)
            val couiSurface = if (isDark) "#0E1116" else "#F7F8FA"
            val couiCard = if (isDark) "#1C1E24" else "#FFFFFF"
            val couiOutline = if (isDark) "#2D313B" else "#E5E7EB"
            val couiSeed = cfg.couiKeyColor
            val couiAccentHex = when {
                couiSeed != null && couiSeed != 0 -> String.format("#%08X", couiSeed)
                else -> baseOverlay?.accent ?: (if (isDark) "#3B82F6" else "#0A59F7")
            }
            ColorTokensData(
                accent = couiAccentHex,
                onAccent = baseOverlay?.onAccent ?: "#FFFFFF",
                textPrimary = baseOverlay?.textPrimary ?: (if (isDark) "#F2F5FA" else "#111622"),
                textSecondary = baseOverlay?.textSecondary ?: (if (isDark) "#9AA5B8" else "#5E697C"),
                surface = couiSurface,
                card = couiCard,
                outline = couiOutline,
                error = baseOverlay?.error,
            )
        } else baseOverlay

        val showWallpaper = cfg.hasBackground || cfg.useDeviceWallpaper
        if (hasNamedFields) {
            overlay?.let { t ->
                t.accent?.let { setHexColor(instance, cls, "primary", it) }
                t.onAccent?.let { setHexColor(instance, cls, "onPrimary", it) }
                t.textPrimary?.let {
                    setHexColor(instance, cls, "onBackground", it)
                    setHexColor(instance, cls, "onSurface", it)
                }
                t.textSecondary?.let { setHexColor(instance, cls, "onSurfaceVariant", it) }
                t.surface?.let {
                    setHexColor(instance, cls, "background", it)
                    setHexColor(instance, cls, "surface", it)
                }
                t.card?.let {
                    setHexColor(instance, cls, "surfaceContainer", it)
                    setHexColor(instance, cls, "surfaceContainerLow", it)
                    setHexColor(instance, cls, "surfaceContainerHigh", it)
                    setHexColor(instance, cls, "surfaceContainerHighest", it)
                }
                t.outline?.let {
                    setHexColor(instance, cls, "outline", it)
                    setHexColor(instance, cls, "outlineVariant", it)
                }
                t.error?.let { setHexColor(instance, cls, "error", it) }
            }
            if (cfg.customTextColor != 0) {
                setFieldArgb(instance, findField(cls, "onBackground"), cfg.customTextColor)
                setFieldArgb(instance, findField(cls, "onSurface"), cfg.customTextColor)
            }
            if (cfg.customSecondaryTextColor != 0) {
                setFieldArgb(instance, findField(cls, "onSurfaceVariant"), cfg.customSecondaryTextColor)
            }

            if (showWallpaper) {
                setComposeColorAlpha(instance, cls, "background", 0f)
                setComposeColorAlpha(instance, cls, "surface", 0f)
                setComposeColorAlpha(instance, cls, "surfaceDim", 0f)

                val cardAlpha = effectiveCardAlpha(cfg)
                setComposeColorAlpha(instance, cls, "surfaceBright", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainer", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainerLowest", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainerLow", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainerHigh", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainerHighest", cardAlpha)
            }
        } else if (longFields.size >= 36) {
            // R8-obfuscated Material3 ColorScheme: apply overlay by standard indices + luminance-based surface/text detection
            overlay?.let { t ->
                t.accent?.let { setFieldHex(instance, longFields[0], it) }
                t.onAccent?.let { setFieldHex(instance, longFields[1], it) }
                t.surface?.let {
                    setFieldHex(instance, longFields[13], it)
                    setFieldHex(instance, longFields[15], it)
                }
                t.textPrimary?.let {
                    setFieldHex(instance, longFields[14], it)
                    setFieldHex(instance, longFields[16], it)
                }
                t.textSecondary?.let { setFieldHex(instance, longFields[18], it) }
                t.error?.let { setFieldHex(instance, longFields[22], it) }
                t.outline?.let {
                    setFieldHex(instance, longFields[26], it)
                    setFieldHex(instance, longFields[27], it)
                }
                t.card?.let {
                    for (idx in 31..34) setFieldHex(instance, longFields[idx], it)
                }
            }
            if (cfg.customTextColor != 0) {
                for (f in longFields) {
                    val v = runCatching { f.getLong(instance) }.getOrNull() ?: continue
                    val argb = (v ushr 32).toInt()
                    if (isPrimaryTextForCurrentMode(argb, isDark)) {
                        setFieldArgb(instance, f, cfg.customTextColor)
                    }
                }
            }
            if (cfg.customSecondaryTextColor != 0) {
                for (f in longFields) {
                    val v = runCatching { f.getLong(instance) }.getOrNull() ?: continue
                    val argb = (v ushr 32).toInt()
                    if (isSecondaryTextForCurrentMode(argb, isDark)) {
                        setFieldArgb(instance, f, cfg.customSecondaryTextColor)
                    }
                }
            }
            if (showWallpaper) {
                val cardAlpha = effectiveCardAlpha(cfg)
                val surfaceFields = longFields.mapNotNull { f ->
                    val v = runCatching { f.getLong(instance) }.getOrNull() ?: return@mapNotNull null
                    val argb = (v ushr 32).toInt()
                    if (!isSurfaceForCurrentMode(argb, isDark)) return@mapNotNull null
                    Triple(f, argb, argbLuminance(argb))
                }
                if (surfaceFields.isNotEmpty()) {
                    val nonZeroMin = surfaceFields.filter { (it.second and 0x00FFFFFF) != 0 }.minOfOrNull { it.third }
                    val baseLum = if (isDark) (nonZeroMin ?: 0.0) else surfaceFields.maxOf { it.third }
                    var cleared = 0
                    for ((f, argb, lum) in surfaceFields) {
                        // Avoid treating pure black scrim (#000000) as base background when surface is non-black
                        if (isDark && (argb and 0x00FFFFFF) == 0 && nonZeroMin != null && nonZeroMin > 0.01) {
                            continue
                        }
                        val isBaseBg = kotlin.math.abs(lum - baseLum) <= 0.030
                        if (isBaseBg) {
                            setFieldAlpha(instance, f, 0f)
                            cleared++
                        } else {
                            setFieldAlpha(instance, f, cardAlpha)
                        }
                    }
                    XposedBridge.log("$TAG: applyToMaterialColorScheme(${cls.name}) cleared=$cleared totalNeutral=${surfaceFields.size} cardAlpha=$cardAlpha isDark=$isDark")
                }
            }
        }
    }

    @Volatile
    private var loggedMiuixApply = false

    private fun applyToMiuixColors(instance: Any, cls: Class<*>, cfg: ActiveThemeConfig) {
        val hasNamedFields = findField(cls, "background") != null
        val longFields = cls.declaredFields
            .filter { it.type == Long::class.javaPrimitiveType }
            .onEach { it.isAccessible = true }

        if (!loggedMiuixApply) {
            loggedMiuixApply = true
            XposedBridge.log("$TAG: applyToMiuixColors(${cls.name}) named=$hasNamedFields longFields=${longFields.size} hasBg=${cfg.hasBackground}")
        }

        val bgColor = if (hasNamedFields) {
            readComposeColor(instance, cls, "background")
        } else {
            longFields.firstOrNull { f ->
                val v = runCatching { f.getLong(instance) }.getOrNull() ?: 0L
                val argb = (v ushr 32).toInt()
                isNeutralSurfaceArgb(argb)
            }?.let { runCatching { it.getLong(instance) }.getOrNull() }
        }
        val isDark = isDarkBackground(bgColor)
        val baseOverlay = parseOverlayTokens(cfg, isDark)
        val overlay = if (cfg.uiMode == "coui") {
            // Match ItosEO/KernelSU CouiTheme.kt (withCouiSurfaces + CouiPresets)
            val couiSurface = if (isDark) "#0E1116" else "#F7F8FA"
            val couiCard = if (isDark) "#1C1E24" else "#FFFFFF"
            val couiOutline = if (isDark) "#2D313B" else "#E5E7EB"
            val couiSeed = cfg.couiKeyColor
            val couiAccentHex = when {
                couiSeed != null && couiSeed != 0 -> String.format("#%08X", couiSeed)
                else -> baseOverlay?.accent ?: (if (isDark) "#3B82F6" else "#0A59F7")
            }
            ColorTokensData(
                accent = couiAccentHex,
                onAccent = baseOverlay?.onAccent ?: "#FFFFFF",
                textPrimary = baseOverlay?.textPrimary ?: (if (isDark) "#F2F5FA" else "#111622"),
                textSecondary = baseOverlay?.textSecondary ?: (if (isDark) "#9AA5B8" else "#5E697C"),
                surface = couiSurface,
                card = couiCard,
                outline = couiOutline,
                error = baseOverlay?.error,
            )
        } else baseOverlay

        val showWallpaper = cfg.hasBackground || cfg.useDeviceWallpaper
        if (hasNamedFields) {
            overlay?.let { t ->
                t.accent?.let { setHexColor(instance, cls, "primary", it) }
                t.onAccent?.let { setHexColor(instance, cls, "onPrimary", it) }
                t.textPrimary?.let {
                    setHexColor(instance, cls, "onBackground", it)
                    setHexColor(instance, cls, "onSurface", it)
                }
                t.textSecondary?.let { setHexColor(instance, cls, "onSurfaceSecondary", it) }
                t.surface?.let {
                    setHexColor(instance, cls, "background", it)
                    setHexColor(instance, cls, "surface", it)
                }
                t.card?.let {
                    setHexColor(instance, cls, "surfaceContainer", it)
                    setHexColor(instance, cls, "surfaceContainerHigh", it)
                }
                t.outline?.let { setHexColor(instance, cls, "outline", it) }
            }

            if (showWallpaper) {
                setComposeColorAlpha(instance, cls, "background", 0f)
                val cardAlpha = effectiveCardAlpha(cfg)
                setComposeColorAlpha(instance, cls, "surface", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainer", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceContainerHigh", cardAlpha)
                setComposeColorAlpha(instance, cls, "surfaceVariant", cardAlpha)
            }
        } else if (showWallpaper && longFields.isNotEmpty()) {
            // R8-obfuscated Miuix Colors fallback (long fields)
            val cardAlpha = effectiveCardAlpha(cfg)
            var clearedCount = 0
            for (f in longFields) {
                val v = runCatching { f.getLong(instance) }.getOrNull() ?: continue
                val argb = (v ushr 32).toInt()
                if (isNeutralSurfaceArgb(argb)) {
                    val isPureBg = (argb and 0x00FFFFFF) == 0x000000 ||
                        (argb and 0x00FFFFFF) == 0xFFFFFF ||
                        (argb and 0x00FFFFFF) == 0xF7F7F7 ||
                        (argb and 0x00FFFFFF) == 0x111111 ||
                        (argb and 0x00FFFFFF) == 0x121212
                    if (isPureBg || clearedCount == 0) {
                        setFieldAlpha(instance, f, 0f)
                        clearedCount++
                    } else {
                        setFieldAlpha(instance, f, cardAlpha)
                    }
                }
            }
        } else if (showWallpaper || cfg.customTextColor != 0 || cfg.customSecondaryTextColor != 0) {
            // Miuix Colors backed by MutableState<Color> fields
            applyToMutableStateColorFields(instance, cls, cfg)
        }
    }

    fun resolveIsDark(cfg: ActiveThemeConfig): Boolean = when (cfg.themeMode) {
        1, 4 -> false
        2, 5, 6 -> true
        else -> ThemeModuleEntry.isHostSystemDark
    }

    private fun isPrimaryTextForCurrentMode(argb: Int, isDark: Boolean): Boolean {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha < 220) return false
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        if (spread > 36) return false
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (isDark) lum > 0.78 else lum < 0.25
    }

    private fun isSecondaryTextForCurrentMode(argb: Int, isDark: Boolean): Boolean {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha == 0) return false
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        if (spread > 42) return false
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (isDark) lum in 0.40..0.78 else lum in 0.25..0.55
    }

    private fun isSurfaceForCurrentMode(argb: Int, isDark: Boolean): Boolean {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha == 0) return false
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val spread = maxOf(r, g, b) - minOf(r, g, b)
        if (spread > 48) return false
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (isDark) lum < 0.25 else lum > 0.78
    }

    private fun applyToMutableStateColorFields(instance: Any, cls: Class<*>, cfg: ActiveThemeConfig) {
        trackedMiuixInstances[instance] = cls
        val cardAlpha = effectiveCardAlpha(cfg)
        val isDark = resolveIsDark(cfg)
        val objFields = cls.declaredFields
            .filter { !it.type.isPrimitive }
            .onEach { it.isAccessible = true }

        data class NeutralEntry(
            val stateObj: Any,
            val setValueMethod: java.lang.reflect.Method,
            val argb: Int,
            val lum: Double,
            val ctor: java.lang.reflect.Constructor<*>,
        )

        val entries = mutableListOf<NeutralEntry>()
        for (f in objFields) {
            val stateObj = runCatching { f.get(instance) }.getOrNull() ?: continue
            trackedMiuixStates.add(stateObj)
            ensureStateSetterHooked(stateObj.javaClass)

            val getValueMethod = stateObj.javaClass.methods.firstOrNull {
                it.name == "getValue" && it.parameterCount == 0
            } ?: continue
            val setValueMethod = stateObj.javaClass.methods.firstOrNull {
                it.name == "setValue" && it.parameterCount == 1
            } ?: continue

            val boxedColor = runCatching { getValueMethod.invoke(stateObj) }.getOrNull() ?: continue
            val colorValueField = boxedColor.javaClass.declaredFields.firstOrNull {
                it.type == Long::class.javaPrimitiveType
            }?.apply { isAccessible = true } ?: continue
            val packedColor = runCatching { colorValueField.getLong(boxedColor) }.getOrNull() ?: continue
            val currentArgb = (packedColor ushr 32).toInt()
            val argb = originalStateArgb[stateObj] ?: (currentArgb or (0xFF shl 24)).also {
                if (((currentArgb ushr 24) and 0xFF) >= 250) {
                    originalStateArgb[stateObj] = currentArgb
                }
            }
            val ctor = runCatching {
                boxedColor.javaClass.getDeclaredConstructor(Long::class.javaPrimitiveType).apply {
                    isAccessible = true
                }
            }.getOrNull() ?: continue

            if (cfg.customTextColor != 0 && isPrimaryTextForCurrentMode(argb, isDark)) {
                val packed = (cfg.customTextColor.toLong() and 0xFFFFFFFFL) shl 32
                runCatching { ctor.newInstance(packed) }.getOrNull()?.let { newBoxed ->
                    runCatching { setValueMethod.invoke(stateObj, newBoxed) }
                }
                continue
            }
            if (cfg.customSecondaryTextColor != 0 && isSecondaryTextForCurrentMode(argb, isDark)) {
                val packed = (cfg.customSecondaryTextColor.toLong() and 0xFFFFFFFFL) shl 32
                runCatching { ctor.newInstance(packed) }.getOrNull()?.let { newBoxed ->
                    runCatching { setValueMethod.invoke(stateObj, newBoxed) }
                }
                continue
            }
            if (!(cfg.hasBackground || cfg.useDeviceWallpaper)) continue
            if (!isSurfaceForCurrentMode(argb, isDark)) continue

            entries += NeutralEntry(stateObj, setValueMethod, argb, argbLuminance(argb), ctor)
        }

        if (entries.isEmpty()) return
        val baseLum = if (isDark) entries.minOf { it.lum } else entries.maxOf { it.lum }
        val hasOffWhiteBg = !isDark && entries.any { it.lum in 0.94..0.988 }

        var clearedCount = 0
        for (e in entries) {
            val isBaseBg = if (isDark) {
                kotlin.math.abs(e.lum - baseLum) <= 0.012
            } else if (hasOffWhiteBg) {
                e.lum in 0.94..0.988
            } else {
                kotlin.math.abs(e.lum - baseLum) <= 0.012
            }
            val targetAlpha = if (isBaseBg) {
                clearedCount++
                0f
            } else {
                cardAlpha
            }
            val newAlpha = (targetAlpha.coerceIn(0f, 1f) * 255f).toInt() and 0xFF
            val updatedArgb = (e.argb and 0x00FFFFFF) or (newAlpha shl 24)
            val updatedPacked = (updatedArgb.toLong() and 0xFFFFFFFFL) shl 32
            val newBoxed = runCatching { e.ctor.newInstance(updatedPacked) }.getOrNull() ?: continue
            runCatching { e.setValueMethod.invoke(e.stateObj, newBoxed) }
        }
        if (clearedCount > 0) {
            XposedBridge.log("$TAG: applyToMutableStateColorFields(${cls.name}) cleared=$clearedCount totalNeutral=${entries.size} cardAlpha=$cardAlpha isDark=$isDark")
        }
    }

    private fun ensureStateSetterHooked(stateClass: Class<*>) {
        if (!hookedStateClasses.add(stateClass)) return
        val setValueMethod = stateClass.methods.firstOrNull {
            it.name == "setValue" && it.parameterCount == 1
        } ?: return

        XposedBridge.hookMethod(setValueMethod, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (param.thisObject !in trackedMiuixStates) return
                val cfg = ThemeModuleEntry.cachedConfig?.takeIf {
                    it.enabled && (it.hasBackground || it.useDeviceWallpaper || it.customTextColor != 0 || it.customSecondaryTextColor != 0)
                } ?: return
                val isDark = resolveIsDark(cfg)
                val boxedColor = param.args[0] ?: return
                val colorValueField = boxedColor.javaClass.declaredFields.firstOrNull {
                    it.type == Long::class.javaPrimitiveType
                }?.apply { isAccessible = true } ?: return
                val packedColor = runCatching { colorValueField.getLong(boxedColor) }.getOrNull() ?: return
                val argb = (packedColor ushr 32).toInt()
                if (((argb ushr 24) and 0xFF) >= 250) {
                    originalStateArgb[param.thisObject] = argb
                }
                val ctor = runCatching {
                    boxedColor.javaClass.getDeclaredConstructor(Long::class.javaPrimitiveType).apply {
                        isAccessible = true
                    }
                }.getOrNull() ?: return

                if (cfg.customTextColor != 0 && isPrimaryTextForCurrentMode(argb, isDark)) {
                    val packed = (cfg.customTextColor.toLong() and 0xFFFFFFFFL) shl 32
                    param.args[0] = runCatching { ctor.newInstance(packed) }.getOrNull() ?: return
                    return
                }
                if (cfg.customSecondaryTextColor != 0 && isSecondaryTextForCurrentMode(argb, isDark)) {
                    val packed = (cfg.customSecondaryTextColor.toLong() and 0xFFFFFFFFL) shl 32
                    param.args[0] = runCatching { ctor.newInstance(packed) }.getOrNull() ?: return
                    return
                }
                if (!(cfg.hasBackground || cfg.useDeviceWallpaper)) return
                if (!isSurfaceForCurrentMode(argb, isDark)) return

                val lum = argbLuminance(argb)
                val isBaseBg = if (isDark) lum <= 0.04 else (lum in 0.94..0.988)
                val targetAlpha = if (isBaseBg) 0f else effectiveCardAlpha(cfg)
                val newAlpha = (targetAlpha.coerceIn(0f, 1f) * 255f).toInt() and 0xFF
                val updatedArgb = (argb and 0x00FFFFFF) or (newAlpha shl 24)
                val updatedPacked = (updatedArgb.toLong() and 0xFFFFFFFFL) shl 32
                val newBoxed = runCatching { ctor.newInstance(updatedPacked) }.getOrNull() ?: return
                param.args[0] = newBoxed
            }
        })
        XposedBridge.log("$TAG: Hooked Miuix MutableState.setValue on ${stateClass.name}")
    }

    private fun argbLuminance(argb: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    }

    private fun isNeutralSurfaceArgb(argb: Int): Boolean {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha == 0) return false
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val spread = max - min
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return spread <= 48 && (lum > 0.78 || lum < 0.25)
    }

    private fun parseOverlayTokens(cfg: ActiveThemeConfig, isDark: Boolean): ColorTokensData? {
        if (cfg.appearanceOverlayJson.isBlank()) return null
        val data = runCatching {
            json.decodeFromString(AppearanceOverlayData.serializer(), cfg.appearanceOverlayJson)
        }.getOrNull() ?: return null
        val colors = data.colors ?: return null
        val shared = colors.shared
        val mode = if (isDark) colors.dark else colors.light
        if (shared == null && mode == null) return null
        return ColorTokensData(
            accent = mode?.accent ?: shared?.accent,
            onAccent = mode?.onAccent ?: shared?.onAccent,
            textPrimary = mode?.textPrimary ?: shared?.textPrimary,
            textSecondary = mode?.textSecondary ?: shared?.textSecondary,
            textDisabled = mode?.textDisabled ?: shared?.textDisabled,
            surface = mode?.surface ?: shared?.surface,
            card = mode?.card ?: shared?.card,
            outline = mode?.outline ?: shared?.outline,
            error = mode?.error ?: shared?.error,
        )
    }

    private fun findField(cls: Class<*>, name: String): Field? {
        return runCatching {
            cls.getDeclaredField(name).apply { isAccessible = true }
        }.getOrNull()
    }

    private fun readComposeColor(instance: Any, cls: Class<*>, fieldName: String): Long? {
        val f = findField(cls, fieldName) ?: return null
        if (f.type != Long::class.javaPrimitiveType) return null
        return runCatching { f.getLong(instance) }.getOrNull()
    }

    private fun isDarkBackground(composeColor: Long?): Boolean {
        if (composeColor == null) return false
        val argb = (composeColor ushr 32).toInt()
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return lum < 0.5
    }

    private fun setHexColor(instance: Any, cls: Class<*>, fieldName: String, hex: String) {
        val f = findField(cls, fieldName) ?: return
        setFieldHex(instance, f, hex)
    }

    private fun setFieldHex(instance: Any, f: Field, hex: String) {
        val argb = ColorFormatUtil.parseFlexibleColor(hex) ?: return
        setFieldArgb(instance, f, argb)
    }

    private fun setFieldArgb(instance: Any, f: Field?, argb: Int) {
        if (f == null || f.type != Long::class.javaPrimitiveType) return
        val packed = (argb.toLong() and 0xFFFFFFFFL) shl 32
        runCatching { f.setLong(instance, packed) }
    }

    private fun setComposeColorAlpha(instance: Any, cls: Class<*>, fieldName: String, alpha: Float) {
        val f = findField(cls, fieldName) ?: return
        setFieldAlpha(instance, f, alpha)
    }

    private fun setFieldAlpha(instance: Any, f: Field, alpha: Float) {
        if (f.type != Long::class.javaPrimitiveType) return
        val current = runCatching { f.getLong(instance) }.getOrNull() ?: return
        val argb = (current ushr 32).toInt()
        val newAlpha = (alpha.coerceIn(0f, 1f) * 255f).toInt() and 0xFF
        val updatedArgb = (argb and 0x00FFFFFF) or (newAlpha shl 24)
        val packed = (updatedArgb.toLong() and 0xFFFFFFFFL) shl 32
        runCatching { f.setLong(instance, packed) }
    }
}
