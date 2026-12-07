package com.sukisu.theme.lsposed.data

import android.content.Context
import coil.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class DeviceAccessResponse(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0L,
    val refreshExpiresAt: Long = 0L,
)

@Serializable
data class MirrorHealthResult(
    val ok: Boolean = false,
    val status: String = "",
    val version: String = "",
    val latencyMs: Long = 0L,
)

object ThemeStoreClient {
    const val INTERNATIONAL_BASE_URL = "https://themes.oddnexus.top/"
    const val MAINLAND_PRIMARY_BASE_URL = "https://themes.neko.shirkneko.top:8443/"
    const val MAINLAND_SECONDARY_BASE_URL = "https://themes.zako.shirkneko.top:20005/"
    const val MAINLAND_TERTIARY_BASE_URL = "https://themes.shirkneko.top:41112/"

    private const val TOKEN_HEADER = "X-Sukisu-Theme-Token"

    val MIRROR_URLS = listOf(
        INTERNATIONAL_BASE_URL,
        MAINLAND_PRIMARY_BASE_URL,
        MAINLAND_SECONDARY_BASE_URL,
        MAINLAND_TERTIARY_BASE_URL,
    )

    private val MAINLAND_ZONES = setOf(
        "Asia/Shanghai", "Asia/Chongqing", "Asia/Harbin", "Asia/Urumqi", "Asia/Kashgar", "PRC"
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val tokenCache = ConcurrentHashMap<String, DeviceAccessResponse>()

    private val authClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            val urlStr = original.url.toString()
            val matchedBase = MIRROR_URLS.firstOrNull { urlStr.startsWith(it) }
            if (matchedBase != null && original.header(TOKEN_HEADER) == null) {
                val token = runCatching { resolveToken(matchedBase) }.getOrNull()
                if (!token.isNullOrBlank()) {
                    val authed = original.newBuilder()
                        .header(TOKEN_HEADER, token)
                        .build()
                    return@addInterceptor chain.proceed(authed)
                }
            }
            chain.proceed(original)
        }
        .build()

    @Volatile
    private var coilLoader: ImageLoader? = null

    fun imageLoader(context: Context): ImageLoader {
        return coilLoader ?: synchronized(this) {
            coilLoader ?: ImageLoader.Builder(context.applicationContext)
                .okHttpClient(client)
                .crossfade(true)
                .build()
                .also { coilLoader = it }
        }
    }

    fun defaultBaseUrl(): String {
        val tz = TimeZone.getDefault().id
        val isChina = tz in MAINLAND_ZONES || Locale.getDefault().country.equals("CN", ignoreCase = true)
        return if (isChina) MAINLAND_PRIMARY_BASE_URL else INTERNATIONAL_BASE_URL
    }

    fun resolveAssetUrl(baseUrl: String, relativePath: String): String {
        if (relativePath.isBlank()) return ""
        if (relativePath.startsWith("http://") || relativePath.startsWith("https://")) return relativePath
        val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val rel = relativePath.trimStart('/')
        return "$base$rel"
    }

    private fun resolveToken(baseUrl: String, forceRefresh: Boolean = false): String {
        val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val nowSec = System.currentTimeMillis() / 1000
        if (!forceRefresh) {
            val cached = tokenCache[base]
            if (cached != null && cached.accessToken.isNotBlank() && cached.expiresAt > nowSec + 30) {
                return cached.accessToken
            }
        }
        val req = Request.Builder()
            .url("${base}client/access")
            .header("X-Requested-With", "SukiSUThemeAdmin")
            .header("Cache-Control", "no-store")
            .post("""{"name":"SukiSU Android"}""".toRequestBody("application/json".toMediaType()))
            .build()
        authClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                error("Token 鉴权失败: HTTP ${resp.code}")
            }
            val body = resp.body.string()
            val parsed = json.decodeFromString(DeviceAccessResponse.serializer(), body)
            if (parsed.accessToken.isBlank()) error("Empty accessToken")
            tokenCache[base] = parsed
            return parsed.accessToken
        }
    }

    suspend fun checkHealth(baseUrl: String): Result<MirrorHealthResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = resolveAssetUrl(baseUrl, "health")
            val start = System.currentTimeMillis()
            val req = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .build()
            authClient.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val raw = resp.body.string()
                val parsed = json.decodeFromString(MirrorHealthResult.serializer(), raw)
                parsed.copy(latencyMs = latency)
            }
        }
    }

    suspend fun fetchCatalog(baseUrl: String): Result<ThemeStoreCatalog> = withContext(Dispatchers.IO) {
        runCatching {
            val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
            val token = resolveToken(base)
            val url = resolveAssetUrl(base, "catalog.json")
            val req = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.Builder().noCache().build())
                .header("Accept", "application/json")
                .header(TOKEN_HEADER, token)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    val freshToken = resolveToken(base, forceRefresh = true)
                    val retryReq = req.newBuilder().header(TOKEN_HEADER, freshToken).build()
                    client.newCall(retryReq).execute().use { retryResp ->
                        if (!retryResp.isSuccessful) error("HTTP ${retryResp.code}")
                        return@runCatching json.decodeFromString(
                            ThemeStoreCatalog.serializer(),
                            retryResp.body.string()
                        )
                    }
                }
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                json.decodeFromString(ThemeStoreCatalog.serializer(), resp.body.string())
            }
        }
    }

    suspend fun downloadThemePackage(
        context: Context,
        baseUrl: String,
        entry: ThemeStoreEntry,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.cacheDir, "theme_downloads").apply { mkdirs() }
            val safeId = entry.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(cacheDir, "${safeId}_v${entry.version}.ksutheme")
            if (dest.isFile && dest.length() > 0L) {
                if (entry.sha256.isBlank() || sha256Hex(dest).equals(entry.sha256, ignoreCase = true)) {
                    return@runCatching dest
                }
                dest.delete()
            }

            val isAbsolute = entry.path.startsWith("http://") || entry.path.startsWith("https://")
            val candidateMirrors = if (isAbsolute) {
                listOf(baseUrl)
            } else {
                (listOf(baseUrl) + MIRROR_URLS).distinct()
            }

            var lastError: Throwable? = null
            for (mirror in candidateMirrors) {
                val res = runCatching {
                    val base = if (mirror.endsWith("/")) mirror else "$mirror/"
                    val token = resolveToken(base)
                    val url = resolveAssetUrl(base, entry.path)
                    val tmpDest = File(cacheDir, "${safeId}_v${entry.version}.tmp")
                    val req = Request.Builder()
                        .url(url)
                        .header(TOKEN_HEADER, token)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
                        resp.body.byteStream().use { input ->
                            tmpDest.outputStream().use { out ->
                                input.copyTo(out)
                            }
                        }
                    }
                    if (entry.sha256.isNotBlank()) {
                        val actual = sha256Hex(tmpDest)
                        if (!actual.equals(entry.sha256, ignoreCase = true)) {
                            tmpDest.delete()
                            error("SHA-256 mismatch for ${entry.name}")
                        }
                    }
                    if (dest.exists()) dest.delete()
                    if (!tmpDest.renameTo(dest)) {
                        tmpDest.copyTo(dest, overwrite = true)
                        tmpDest.delete()
                    }
                    dest
                }
                if (res.isSuccess) return@runCatching res.getOrThrow()
                lastError = res.exceptionOrNull()
            }
            throw (lastError ?: IllegalStateException("Download failed"))
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
