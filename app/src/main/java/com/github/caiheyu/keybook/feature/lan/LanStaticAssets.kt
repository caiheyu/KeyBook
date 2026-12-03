package com.github.caiheyu.keybook.feature.lan

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal interface WebAssetProvider {
    fun open(relativePath: String): ByteArray?
}

@Singleton
class LanStaticAssets internal constructor(
    private val provider: WebAssetProvider,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        provider = object : WebAssetProvider {
            override fun open(relativePath: String): ByteArray? = runCatching {
                context.assets.open("web/$relativePath").use { it.readBytes() }
            }.getOrNull()
        },
    )

    internal fun serve(requestPath: String): LanHttpResponse.Bytes {
        if (requestPath.startsWith("/api/") || requestPath == "/api") {
            return LanHttpServer.jsonError(404, "Not Found", "接口不存在")
        }
        val clean = requestPath.removePrefix("/").ifEmpty { "index.html" }
        if (clean.contains("..") || clean.contains('\\') || clean.startsWith('/')) {
            return LanHttpServer.jsonError(403, "Forbidden", "禁止访问")
        }

        val direct = provider.open(clean)
        if (direct != null) {
            return assetResponse(clean, direct)
        }

        // SPA fallback for client-side routes without file extension.
        if (!clean.substringAfterLast('/').contains('.')) {
            val index = provider.open("index.html")
            if (index != null) {
                return assetResponse("index.html", index)
            }
            return htmlResponse(FALLBACK_HTML)
        }

        return LanHttpServer.jsonError(404, "Not Found", "资源不存在")
    }

    private fun assetResponse(path: String, bytes: ByteArray): LanHttpResponse.Bytes {
        val ext = path.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "html" -> "text/html; charset=utf-8"
            "js", "mjs" -> "application/javascript; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "ico" -> "image/x-icon"
            "json" -> "application/json; charset=utf-8"
            "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }
        val headers = buildMap {
            if (ext == "html") {
                put("Content-Security-Policy", HTML_CSP)
                put("Cache-Control", "no-store")
            } else {
                put("Cache-Control", "public, max-age=3600")
            }
        }
        return LanHttpResponse.Bytes(
            status = 200,
            statusText = "OK",
            contentType = mime,
            body = bytes,
            extraHeaders = headers,
        )
    }

    private fun htmlResponse(html: String): LanHttpResponse.Bytes = LanHttpResponse.Bytes(
        status = 200,
        statusText = "OK",
        contentType = "text/html; charset=utf-8",
        body = html.toByteArray(Charsets.UTF_8),
        extraHeaders = mapOf(
            "Content-Security-Policy" to HTML_CSP,
            "Cache-Control" to "no-store",
        ),
    )

    companion object {
        private const val HTML_CSP =
            "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; " +
                "img-src 'self' data: blob:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'"

        private const val FALLBACK_HTML = """<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>KeyBook 局域网访问</title></head>
<body style="font-family:sans-serif;padding:24px;background:#f5f8f6;color:#18201d;">
<h2>KeyBook 局域网 HTTPS 服务已就绪</h2>
<p>桌面 WebUI 资源尚未打包到 assets/web/。</p>
</body></html>"""
    }
}
