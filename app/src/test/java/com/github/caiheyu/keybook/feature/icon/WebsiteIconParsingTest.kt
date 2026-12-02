package com.github.caiheyu.keybook.feature.icon

import com.github.caiheyu.keybook.data.model.IconDraft
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteIconParsingTest {
    @Test
    fun extractsHeadIconsWithPriorityAndIgnoresCommentsAndBody() {
        val dataUrl = "data:image/png;base64,iVBORw0KGgo="
        val html = """
            <html><head>
              <!-- <link rel="icon" href="/commented.png"> -->
              <link rel="shortcut icon"
                    href="//www.microsoft.com/favicon.ico?v2&amp;a=1" />
              <link rel="icon" sizes="32x32" href="$dataUrl">
              <link rel="apple-touch-icon" href="/images/touch.png#old">
              <link rel="manifest" href="manifest.webmanifest#ignored">
            </head><body>
              <link rel="icon" href="/body-only.png">
            </body></html>
        """.trimIndent().toByteArray()

        val icons = WebsiteIconParsing.extractHeadIconSources(
            html,
            "https://example.com/account/page#fragment".toHttpUrl(),
        )

        assertEquals(
            listOf(
                "https://example.com/images/touch.png",
                dataUrl,
                "https://www.microsoft.com/favicon.ico?v2&a=1",
            ),
            icons,
        )
    }

    @Test
    fun decodesStrictImageBase64AndRejectsOtherData() {
        assertArrayEquals(
            byteArrayOf(1, 2, 3, 4),
            WebsiteIconParsing.decodeDataUrl("data:image/png;base64,AQIDBA=="),
        )
        assertThrows(IllegalArgumentException::class.java) {
            WebsiteIconParsing.decodeDataUrl("data:text/html;base64,AQIDBA==")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WebsiteIconParsing.decodeDataUrl("data:image/png;base64,AQIDBA%3D%3D")
        }
    }

    @Test
    fun ordersLargestDecodableCandidateFirstAndKeepsStableTies() {
        fun candidate(name: String, width: Int, height: Int) = WebsiteIconCandidate(
            source = name,
            icon = IconDraft(byteArrayOf(1), width, height),
        )
        val candidates = listOf(
            candidate("small", 32, 32),
            candidate("wide", 256, 128),
            candidate("square-first", 256, 256),
            candidate("square-second", 256, 256),
        )

        assertEquals(
            listOf("square-first", "square-second", "wide", "small"),
            WebsiteIconParsing.sortCandidates(candidates).map { it.source },
        )
    }

    @Test
    fun returnsHighResRootFaviconDirectlyEvenWhenHomePageIsForbidden() = runBlocking {
        val requested = mutableListOf<String>()
        val fetcher = fakeFetcher(requested) { url ->
            when (url) {
                "https://www.v2aky.com/favicon.ico" -> FakeHttpResponse(200, "ICON:256".toByteArray())
                "https://www.v2aky.com/" -> FakeHttpResponse(403, "<html>forbidden</html>".toByteArray())
                else -> FakeHttpResponse(404, ByteArray(0))
            }
        }

        val candidates = fetcher.fetch("https://www.v2aky.com", allowHttp = false)

        assertEquals(listOf("https://www.v2aky.com/favicon.ico"), requested)
        assertEquals(1, candidates.size)
        assertEquals(256, candidates.single().icon.width)
        assertEquals("来自 www.v2aky.com", candidates.single().source)
    }

    @Test
    fun fallsBackToHeadScanWhenRootFaviconMissingAndHandlesOversizedHtml() = runBlocking {
        val requested = mutableListOf<String>()
        val largeHtml = buildString {
            append("<html><head><link rel=\"apple-touch-icon\" href=\"https://cdn.example.com/icon.png\"></head><body>")
            repeat(200_000) { append('a') }
            append("</body></html>")
        }.toByteArray()
        val fetcher = fakeFetcher(requested) { url ->
            when (url) {
                "https://example.com/favicon.ico" -> FakeHttpResponse(404, ByteArray(0))
                "https://example.com/app" -> FakeHttpResponse(200, largeHtml)
                "https://cdn.example.com/icon.png" -> FakeHttpResponse(200, "ICON:180".toByteArray())
                else -> FakeHttpResponse(404, ByteArray(0))
            }
        }

        val candidates = fetcher.fetch("https://example.com/app", allowHttp = false)

        assertEquals(1, candidates.size)
        assertEquals(180, candidates.single().icon.width)
        assertEquals("来自 cdn.example.com", candidates.single().source)
    }

    @Test
    fun keepsSmallFaviconAndSupplementsHigherResHeadIcon() = runBlocking {
        val requested = mutableListOf<String>()
        val html = """
            <html><head>
              <link rel="apple-touch-icon" sizes="180x180" href="/apple-touch-icon.png">
            </head></html>
        """.trimIndent().toByteArray()
        val fetcher = fakeFetcher(requested) { url ->
            when (url) {
                "https://site.test/favicon.ico" -> FakeHttpResponse(200, "ICON:32".toByteArray())
                "https://site.test/" -> FakeHttpResponse(200, html)
                "https://site.test/apple-touch-icon.png" -> FakeHttpResponse(200, "ICON:180".toByteArray())
                else -> FakeHttpResponse(404, ByteArray(0))
            }
        }

        val candidates = fetcher.fetch("https://site.test", allowHttp = false)

        assertEquals(listOf(180, 32), candidates.map { it.icon.width })
    }

    @Test
    fun keepsSmallFaviconWhenHomePageReturnsForbidden() = runBlocking {
        val requested = mutableListOf<String>()
        val fetcher = fakeFetcher(requested) { url ->
            when (url) {
                "https://site.test/favicon.ico" -> FakeHttpResponse(200, "ICON:32".toByteArray())
                "https://site.test/" -> FakeHttpResponse(403, "blocked".toByteArray())
                else -> FakeHttpResponse(404, ByteArray(0))
            }
        }

        val candidates = fetcher.fetch("https://site.test", allowHttp = false)

        assertEquals(1, candidates.size)
        assertEquals(32, candidates.single().icon.width)
    }

    @Test
    fun rejectsHttpsDowngradeToHttp() = runBlocking {
        val requested = mutableListOf<String>()
        val fetcher = fakeFetcher(requested) { url ->
            when (url) {
                "https://downgrade.test/favicon.ico" -> FakeHttpResponse(
                    code = 302,
                    body = ByteArray(0),
                    location = "http://downgrade.test/favicon.ico",
                )
                "https://downgrade.test/" -> FakeHttpResponse(
                    code = 302,
                    body = ByteArray(0),
                    location = "http://downgrade.test/",
                )
                else -> FakeHttpResponse(404, ByteArray(0))
            }
        }

        val error = try {
            fetcher.fetch("https://downgrade.test", allowHttp = false)
            null
        } catch (e: IllegalArgumentException) {
            e
        }

        assertTrue(error?.message?.contains("降级") == true)
    }

    private data class FakeHttpResponse(
        val code: Int,
        val body: ByteArray,
        val location: String? = null,
    )

    private fun fakeFetcher(
        requested: MutableList<String>,
        handler: (String) -> FakeHttpResponse,
    ): WebsiteIconFetcher {
        val client = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requested += url
                val fake = handler(url)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(fake.code)
                    .message("FAKE")
                    .apply { fake.location?.let { header("Location", it) } }
                    .body(fake.body.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()
        return WebsiteIconFetcher(
            normalizeIcon = { bytes ->
                val text = bytes.toString(Charsets.UTF_8)
                require(text.startsWith("ICON:")) { "not an icon" }
                val size = text.removePrefix("ICON:").toInt()
                IconDraft(bytes, size, size)
            },
            client = client,
        )
    }
}
