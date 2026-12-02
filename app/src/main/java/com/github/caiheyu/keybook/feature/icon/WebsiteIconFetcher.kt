package com.github.caiheyu.keybook.feature.icon

import com.github.caiheyu.keybook.core.network.PublicOnlyDns
import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.model.IconDraft
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.UnknownHostException
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

data class WebsiteIconCandidate(
    val source: String,
    val icon: IconDraft,
)

@Singleton
class WebsiteIconFetcher internal constructor(
    private val normalizeIcon: (ByteArray) -> IconDraft,
    private val client: OkHttpClient,
) {
    @Inject
    constructor(normalizer: IconNormalizer) : this(
        normalizeIcon = normalizer::normalize,
        client = defaultClient(),
    )

    suspend fun fetch(websiteUrl: String, allowHttp: Boolean): List<WebsiteIconCandidate> =
        withTimeout(TOTAL_TIMEOUT_MILLIS) {
            withContext(Dispatchers.IO) {
                val normalized = InputValidation.validateWebsite(websiteUrl)
                require(normalized.isNotEmpty()) { "请先填写有效的官网地址" }
                val start = normalized.toHttpUrlOrNull()
                    ?: throw IllegalArgumentException("官网地址格式无效")
                require(start.username.isEmpty() && start.password.isEmpty()) { "官网地址不能包含用户名或密码" }
                val startScheme = start.scheme.lowercase()
                require(startScheme == "https" || startScheme == "http" && allowHttp) {
                    if (startScheme == "http") "本次 HTTP 获取尚未确认" else "官网地址协议无效"
                }

                val target = start.newBuilder().fragment(null).build()
                val policy = RequestPolicy(allowHttp = startScheme == "http" && allowHttp)
                val budget = FetchBudget()

                if (target.looksLikeDirectImage()) {
                    val direct = tryFetchIcon(target, policy, budget)
                    if (direct != null) {
                        return@withContext listOf(WebsiteIconCandidate("官网图片", direct.icon))
                    }
                }

                val candidates = mutableListOf<WebsiteIconCandidate>()
                val attemptedUrls = hashSetOf<String>()
                var firstPolicyError: Throwable? = null
                var firstNetworkError: Throwable? = null

                fun recordError(error: Throwable) {
                    when {
                        error.isPolicyError() -> if (firstPolicyError == null) firstPolicyError = error
                        error is IOException -> if (firstNetworkError == null) firstNetworkError = error
                    }
                }

                // 1. 优先尝试站点根路径 /favicon.ico，拿到足够清晰的图标直接返回，避免不必要的首页抓取
                val rootFavicon = target.rootFaviconUrl()
                attemptedUrls += rootFavicon.toString()
                val faviconOutcome = runCatchingCancellable {
                    request(rootFavicon, policy, budget, IconNormalizer.MAX_INPUT_BYTES, ACCEPT_IMAGE, truncate = false)
                }
                faviconOutcome.onFailure(::recordError)
                faviconOutcome.getOrNull()?.let { response ->
                    attemptedUrls += response.url.toString()
                    val icon = runCatching { normalizeIcon(response.bytes) }.getOrNull()
                    if (icon != null) {
                        candidates += WebsiteIconCandidate(response.url.toString().displaySource(), icon)
                        if (minOf(icon.width, icon.height) >= PREFERRED_MIN_DIMENSION) {
                            return@withContext candidates
                        }
                    }
                }

                // 2. /favicon.ico 未找到或清晰度偏低时，仅读取首页前 128 KiB 轻量扫描 <head> 中的 <link>
                val pageOutcome = runCatchingCancellable {
                    request(target, policy, budget, MAX_HTML_SCAN_BYTES, ACCEPT_HTML, truncate = true)
                }
                pageOutcome.onFailure(::recordError)
                pageOutcome.getOrNull()?.let { page ->
                    if (!page.truncated && candidates.isEmpty()) {
                        val direct = runCatching { normalizeIcon(page.bytes) }.getOrNull()
                        if (direct != null) {
                            return@withContext listOf(WebsiteIconCandidate("官网图片", direct))
                        }
                    }
                    val sources = WebsiteIconParsing.extractHeadIconSources(page.bytes, page.url).toMutableList()
                    val redirectedFavicon = page.url.rootFaviconUrl().toString()
                    if (redirectedFavicon !in attemptedUrls && redirectedFavicon !in sources) {
                        sources += redirectedFavicon
                    }
                    for (source in sources) {
                        currentCoroutineContext().ensureActive()
                        if (candidates.size >= MAX_CANDIDATES || budget.requests >= MAX_REQUESTS) break
                        if (!attemptedUrls.add(source)) continue
                        val fetched = tryFetchSource(source, policy, budget, ::recordError) ?: continue
                        attemptedUrls += fetched.finalUrl
                        candidates += WebsiteIconCandidate(fetched.finalUrl.displaySource(), fetched.icon)
                    }
                }

                if (candidates.isEmpty()) {
                    firstPolicyError?.let { throw it }
                    firstNetworkError?.let { throw it }
                    throw IllegalArgumentException("未找到可用图标")
                }
                WebsiteIconParsing.sortCandidates(candidates)
            }
        }

    private suspend fun tryFetchSource(
        source: String,
        policy: RequestPolicy,
        budget: FetchBudget,
        onError: (Throwable) -> Unit,
    ): ResolvedIcon? {
        if (source.startsWith("data:", true)) {
            val icon = runCatching {
                normalizeIcon(WebsiteIconParsing.decodeDataUrl(source))
            }.getOrNull() ?: return null
            return ResolvedIcon(source, icon)
        }
        val url = source.toHttpUrlOrNull() ?: return null
        return tryFetchIcon(url, policy, budget, onError)
    }

    private suspend fun tryFetchIcon(
        url: HttpUrl,
        policy: RequestPolicy,
        budget: FetchBudget,
        onError: (Throwable) -> Unit = {},
    ): ResolvedIcon? {
        val response = runCatchingCancellable {
            request(url, policy, budget, IconNormalizer.MAX_INPUT_BYTES, ACCEPT_IMAGE, truncate = false)
        }.onFailure(onError).getOrNull() ?: return null
        val icon = runCatching { normalizeIcon(response.bytes) }.getOrNull() ?: return null
        return ResolvedIcon(response.url.toString(), icon)
    }

    private suspend fun request(
        initialUrl: HttpUrl,
        policy: RequestPolicy,
        budget: FetchBudget,
        responseLimit: Int,
        acceptHeader: String,
        truncate: Boolean,
    ): FetchedResponse {
        var url = initialUrl
        repeat(MAX_REDIRECTS + 1) { redirectIndex ->
            policy.validate(url)
            budget.beforeRequest()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", acceptHeader)
                .header("Cache-Control", "no-store")
                .build()
            val result = execute(client.newCall(request)) {
                if (it.code in REDIRECT_CODES) {
                    require(redirectIndex < MAX_REDIRECTS) { "网站重定向次数过多" }
                    val location = it.header("Location")
                        ?: throw IllegalArgumentException("网站重定向缺少目标")
                    NetworkResult.Redirect(
                        url.resolve(location) ?: throw IllegalArgumentException("网站重定向地址无效"),
                    )
                } else {
                    require(it.isSuccessful) { "网站请求失败（HTTP ${it.code}）" }
                    val body = it.body ?: throw IllegalArgumentException("网站返回空内容")
                    val read = body.readBounded(responseLimit, budget, truncate)
                    NetworkResult.Success(FetchedResponse(url, read.bytes, read.truncated))
                }
            }
            when (result) {
                is NetworkResult.Redirect -> url = result.url
                is NetworkResult.Success -> return result.value
            }
        }
        throw IllegalArgumentException("网站重定向次数过多")
    }

    private suspend fun <T> execute(
        call: Call,
        consume: (Response) -> NetworkResult<T>,
    ): NetworkResult<T> = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                runCatching { response.use(consume) }.fold(
                    onSuccess = { value ->
                        if (continuation.isActive) continuation.resumeWith(Result.success(value))
                    },
                    onFailure = { error ->
                        if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                    },
                )
            }
        })
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }

    private fun Throwable.isPolicyError(): Boolean =
        this is PolicyViolationException || (this is UnknownHostException && cause is IllegalArgumentException)

    private fun ResponseBody.readBounded(
        limit: Int,
        budget: FetchBudget,
        truncate: Boolean,
    ): BoundedBytes {
        val declared = contentLength()
        if (!truncate) {
            require(declared < 0 || declared <= limit) { "网站返回内容过大" }
        }
        val output = ByteArrayOutputStream()
        var truncated = false
        byteStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                val remaining = limit - total
                if (read > remaining) {
                    if (truncate) {
                        if (remaining > 0) {
                            budget.addBytes(remaining)
                            output.write(buffer, 0, remaining)
                        }
                        truncated = true
                        break
                    } else {
                        throw IllegalArgumentException("网站返回内容过大")
                    }
                }
                total += read
                budget.addBytes(read)
                output.write(buffer, 0, read)
            }
        }
        return BoundedBytes(output.toByteArray(), truncated)
    }

    private fun HttpUrl.rootFaviconUrl(): HttpUrl = newBuilder()
        .encodedPath("/favicon.ico")
        .query(null)
        .fragment(null)
        .build()

    private fun HttpUrl.looksLikeDirectImage(): Boolean {
        val last = pathSegments.lastOrNull()?.lowercase().orEmpty()
        return DIRECT_IMAGE_EXTENSIONS.any(last::endsWith)
    }

    private fun String.displaySource(): String = if (startsWith("data:", true)) {
        "网页内嵌图标"
    } else {
        runCatching { URI(this).host }.getOrNull()?.let { "来自 $it" } ?: "网页图标"
    }

    private sealed interface NetworkResult<out T> {
        data class Redirect(val url: HttpUrl) : NetworkResult<Nothing>
        data class Success<T>(val value: T) : NetworkResult<T>
    }

    private data class BoundedBytes(val bytes: ByteArray, val truncated: Boolean)

    private data class FetchedResponse(val url: HttpUrl, val bytes: ByteArray, val truncated: Boolean)

    private data class ResolvedIcon(val finalUrl: String, val icon: IconDraft)

    private class PolicyViolationException(message: String) : IllegalArgumentException(message)

    private data class RequestPolicy(val allowHttp: Boolean) {
        fun validate(url: HttpUrl) {
            if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
                throw PolicyViolationException("请求地址不能包含用户名或密码")
            }
            val scheme = url.scheme.lowercase()
            if (!(scheme == "https" || allowHttp && scheme == "http")) {
                throw PolicyViolationException("HTTPS 官网不能降级到 HTTP")
            }
            if (url.port !in 1..65535) {
                throw PolicyViolationException("请求端口无效")
            }
        }
    }

    private class FetchBudget {
        var requests: Int = 0
            private set
        private var bytes: Long = 0

        fun beforeRequest() {
            requests++
            require(requests <= MAX_REQUESTS) { "官网图标请求次数超过限制" }
        }

        fun addBytes(count: Int) {
            bytes += count
            require(bytes <= MAX_TOTAL_BYTES) { "官网图标响应总量超过限制" }
        }
    }

    companion object {
        private const val MAX_REQUESTS = 10
        private const val MAX_REDIRECTS = 3
        private const val MAX_CANDIDATES = 6
        private const val PREFERRED_MIN_DIMENSION = 64
        private const val MAX_HTML_SCAN_BYTES = 128 * 1024
        private const val MAX_TOTAL_BYTES = 10L * 1024 * 1024
        private const val TOTAL_TIMEOUT_MILLIS = 20_000L
        private const val ACCEPT_IMAGE = "image/*,*/*;q=0.8"
        private const val ACCEPT_HTML = "text/html,application/xhtml+xml;q=0.9,image/*;q=0.8,*/*;q=0.1"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val DIRECT_IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".ico", ".svg")

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .dns(PublicOnlyDns())
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(TOTAL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            .cookieJar(CookieJar.NO_COOKIES)
            .build()
    }
}

internal object WebsiteIconParsing {
    fun extractHeadIconSources(bytes: ByteArray, base: HttpUrl): List<String> {
        val raw = bytes.toString(Charsets.UTF_8)
        val withoutComments = HTML_COMMENT_PATTERN.replace(raw, "")
        val headEnd = HEAD_END_PATTERN.find(withoutComments)?.range?.first
        val headSection = if (headEnd != null) withoutComments.substring(0, headEnd) else withoutComments

        val found = linkedMapOf<String, Int>()
        LINK_TAG_PATTERN.findAll(headSection).forEach { match ->
            val attrs = parseAttributes(match.groupValues[1])
            val relTokens = attrs["rel"].orEmpty().lowercase().split(REL_WHITESPACE).filter(String::isNotEmpty)
            if (relTokens.none { it in ICON_RELATIONS }) return@forEach
            val href = attrs["href"]?.let(::unescapeHtmlEntities) ?: return@forEach
            val resolved = resolveReference(base, href) ?: return@forEach
            val priority = iconPriority(relTokens, attrs["sizes"], resolved)
            val existing = found[resolved]
            if (existing == null || priority > existing) {
                found[resolved] = priority
            }
        }
        return found.entries
            .sortedByDescending { it.value }
            .map { it.key }
    }

    fun resolveReference(base: HttpUrl, reference: String): String? {
        val trimmed = reference.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("data:", true)) return trimmed
        return base.resolve(trimmed)?.newBuilder()?.fragment(null)?.build()?.toString()
    }

    fun decodeDataUrl(value: String): ByteArray {
        require(value.length <= MAX_DATA_URL_CHARS) { "内嵌图标过大" }
        val comma = value.indexOf(',')
        require(comma > 5) { "内嵌图标格式无效" }
        val metadata = value.substring(5, comma).split(';')
        require(metadata.lastOrNull().equals("base64", true)) { "内嵌图标必须使用 Base64" }
        require(metadata.first().lowercase() in ALLOWED_DATA_MIME) { "内嵌图标 MIME 无效" }
        val encoded = value.substring(comma + 1)
        require(BASE64_PATTERN.matches(encoded)) { "内嵌图标 Base64 无效" }
        val decoded = runCatching { Base64.getDecoder().decode(encoded) }
            .getOrElse { throw IllegalArgumentException("内嵌图标 Base64 无效") }
        require(decoded.size <= MAX_DATA_BYTES) { "内嵌图标过大" }
        return decoded
    }

    fun sortCandidates(candidates: List<WebsiteIconCandidate>): List<WebsiteIconCandidate> =
        candidates.sortedWith(
            compareByDescending<WebsiteIconCandidate> { it.icon.width.toLong() * it.icon.height }
                .thenByDescending { maxOf(it.icon.width, it.icon.height) }
                .thenByDescending { minOf(it.icon.width, it.icon.height) },
        )

    private fun parseAttributes(raw: String): Map<String, String> {
        val result = HashMap<String, String>()
        ATTR_PATTERN.findAll(raw).forEach { match ->
            val name = match.groupValues[1].lowercase()
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            result.putIfAbsent(name, value)
        }
        return result
    }

    private fun unescapeHtmlEntities(value: String): String = value
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&#38;", "&")
        .replace("&#x26;", "&", ignoreCase = true)

    private fun iconPriority(relTokens: List<String>, sizesAttr: String?, resolvedUrl: String): Int {
        val declaredSize = sizesAttr.orEmpty().let { sizes ->
            if (sizes.equals("any", ignoreCase = true)) {
                512
            } else {
                SIZE_PATTERN.findAll(sizes)
                    .mapNotNull { it.groupValues[1].toIntOrNull() }
                    .maxOrNull() ?: 0
            }
        }
        val relBonus = if ("apple-touch-icon" in relTokens || "apple-touch-icon-precomposed" in relTokens) 180 else 0
        val formatBonus = if (resolvedUrl.endsWith(".ico", ignoreCase = true)) 0 else 16
        return maxOf(declaredSize, relBonus) + formatBonus
    }

    private const val MAX_DATA_BYTES = 1024 * 1024
    private const val MAX_DATA_URL_CHARS = 1_500_000
    private val REL_WHITESPACE = Regex("\\s+")
    private val HTML_COMMENT_PATTERN = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val HEAD_END_PATTERN = Regex("</head\\s*>", RegexOption.IGNORE_CASE)
    private val LINK_TAG_PATTERN = Regex("<link\\b([^>]*)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ATTR_PATTERN = Regex("""([A-Za-z_:][A-Za-z0-9_.:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""")
    private val SIZE_PATTERN = Regex("""(\d+)\s*[xX]\s*(\d+)""")
    private val ICON_RELATIONS = setOf("icon", "shortcut", "apple-touch-icon", "apple-touch-icon-precomposed")
    private val BASE64_PATTERN = Regex("^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$")
    private val ALLOWED_DATA_MIME = setOf(
        "image/png", "image/jpeg", "image/webp", "image/gif", "image/bmp",
        "image/x-icon", "image/vnd.microsoft.icon", "image/svg+xml",
    )
}
